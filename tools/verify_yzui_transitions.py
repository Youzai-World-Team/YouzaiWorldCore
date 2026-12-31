"""用实际页面控制器、背景层与弹窗源码验证生命周期；不启动游戏或下载依赖。"""

from pathlib import Path
import argparse
import os
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/client/java/top/csituka/youzaiworldcore/client"


def theme_methods():
    # 执行实际的开关、绘制层和遮罩判断，隔离无关的 GPU 绘制入口。
    source = (CLIENT / "render/YzuiTheme.java").read_text(encoding="utf-8")
    result = []
    for name in ("enabled", "isModScreen", "styleContent", "styleButtons", "styleWidgets", "palette", "isCustomScreen",
                 "settingsOverlay", "settingsScrim", "visualStyle", "frosted", "scrim", "alpha", "multiplyAlpha"):
        method = re.search(r"^    (?:public )?static \w+ " + name + r"\(.*?^    \}", source, re.M | re.S)
        assert method, f"未找到 YzuiTheme.{name}"
        result.append(method.group().replace("    static int settingsScrim()", "    public static int settingsScrim()"))
    return "\n".join(result)


STUBS = {
    "net/minecraft/client/gui/screens/PauseScreen.java": """
package net.minecraft.client.gui.screens;
public class PauseScreen extends Screen {
    private final boolean full;
    public PauseScreen(boolean full) { this.full = full; }
    public boolean showsPauseMenu() { return full; }
}
""",
    "org/jspecify/annotations/Nullable.java": """
package org.jspecify.annotations;
@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE)
public @interface Nullable {}
""",
    "net/minecraft/client/gui/screens/Screen.java": """
package net.minecraft.client.gui.screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
public class Screen {
    public int width = 854, height = 480, inits, renders;
    public Runnable onRender = () -> {};
    public void init() { inits++; }
    public void tick() {}
    public boolean shouldCloseOnEsc() { return true; }
    public void onClose() {}
    public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float tick) {
        renders++;
        if (!GuiAnimationController.isBackgroundRendering() || x >= 0 || y >= 0)
            throw new AssertionError("背景页面不能获得正常鼠标坐标");
        if (GuiAnimationController.contentOpacity() != 1f)
            throw new AssertionError("父页面不应继承子页面淡入透明度");
        g.trace.add(getClass().getSimpleName());
        onRender.run();
    }
}
""",
    "net/minecraft/client/gui/screens/ChatScreen.java": """
package net.minecraft.client.gui.screens;
public class ChatScreen extends Screen {}
""",
    "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java": """
package net.minecraft.client.gui.screens.inventory;
public class AbstractContainerScreen<T> extends net.minecraft.client.gui.screens.Screen {
    public int ticks;
    // 原版 26.3 的容器 tick 直接访问玩家，不对断线后的 null 做容错。
    @Override public void tick() {
        net.minecraft.client.Minecraft.getInstance().player.isAlive();
        ticks++;
    }
}
""",
    "net/minecraft/client/gui/Gui.java": """
package net.minecraft.client.gui;
import net.minecraft.client.gui.screens.Screen;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
public class Gui {
    private Screen screen;
    private boolean clientLevelTeardownInProgress;
    public Screen screen() { return screen; }
    public void tick() { if (screen != null) screen.tick(); }
    public void setClientLevelTeardownInProgress(boolean inProgress) {
        GuiAnimationController.onClientLevelTeardownChanged(inProgress);
        clientLevelTeardownInProgress = inProgress;
    }
    public void setScreen(Screen next) {
        if (GuiAnimationController.interceptScreenChange(this, next)) return;
        if (next == null && clientLevelTeardownInProgress)
            throw new IllegalStateException("Trying to return to in-game GUI during disconnection");
        screen = next;
        GuiAnimationController.onScreenChanged(next);
        if (next != null) next.init();
    }
}
""",
    "net/minecraft/client/gui/GuiGraphicsExtractor.java": """
package net.minecraft.client.gui;
import java.util.ArrayList;
import java.util.List;
import top.csituka.youzaiworldcore.client.render.YzuiViewport;
public class GuiGraphicsExtractor {
    public final List<String> trace = new ArrayList<>();
    public int strata, blurs, panoramas, fills, lastFill;
    private final Pose pose = new Pose();
    public int guiWidth() { var s = YzuiViewport.renderingScreen(); return s == null ? 854 : s.width; }
    public int guiHeight() { var s = YzuiViewport.renderingScreen(); return s == null ? 480 : s.height; }
    public Pose pose() { return pose; }
    public void nextStratum() { strata++; }
    public void blurBeforeThisStratum() { blurs++; }
    public void fill(int x, int y, int right, int bottom, int color) {
        fills++;
        lastFill = color;
        if (x != 0 || y != 0 || right != guiWidth() || bottom != guiHeight()) throw new AssertionError("遮罩应覆盖整个视口");
        if ((color >>> 24) >= 255) throw new AssertionError("背景不得使用纯色覆盖");
    }
    public static final class Pose {
        public int depth, maxDepth;
        public void pushMatrix() {
            if (depth == 16) throw new IllegalStateException("max stack size of 16 reached");
            maxDepth = Math.max(maxDepth, ++depth);
        }
        public void popMatrix() { if (--depth < 0) throw new AssertionError("矩阵栈不平衡"); }
        public void translate(float x, float y) {}
        public void scale(float x, float y) {}
    }
}
""",
    "net/minecraft/client/Minecraft.java": """
package net.minecraft.client;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
public class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    public Object level;
    public net.minecraft.client.player.LocalPlayer player;
    public final Gui gui = new Gui();
    public final Renderer gameRenderer = new Renderer();
    public static Minecraft getInstance() { return INSTANCE; }
    public static final class Renderer {
        private final Panorama panorama = new Panorama();
        public Panorama panorama() { return panorama; }
    }
    public static final class Panorama {
        public void extractRenderState(GuiGraphicsExtractor g, int width, int height) {
            if (width != 854 || height != 480) throw new AssertionError("全景图使用物理 GUI 尺寸");
            g.panoramas++;
        }
    }
}
""",
    "net/minecraft/client/player/LocalPlayer.java": """
package net.minecraft.client.player;
public class LocalPlayer {
    public boolean isAlive() { return true; }
}
""",
    "top/csituka/youzaiworldcore/client/config/ClientExternalSettings.java": """
package top.csituka.youzaiworldcore.client.config;
public class ClientExternalSettings {
    public static YzuiThemeMode theme = YzuiThemeMode.LIGHT;
    public static YzuiThemeMode getYzuiTheme() { return theme; }
    public static boolean enabled = true;
    public static boolean vanillaLayout;
    public static boolean usesNewLayout() { return enabled && !vanillaLayout; }
    public static boolean isYzuiEnabled() { return enabled; }
    public static GuiAnimationMode mode = GuiAnimationMode.BASIC;
    public static YzuiVisualStyle style = YzuiVisualStyle.STANDARD;
    public static GuiAnimationMode getGuiAnimationMode() { return mode; }
    public static YzuiVisualStyle getYzuiVisualStyle() { return style; }
}
""",
    "top/csituka/youzaiworldcore/client/render/YzuiTheme.java": """
package top.csituka.youzaiworldcore.client.render;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.client.config.*;
import top.csituka.youzaiworldcore.client.screen.*;
public class YzuiTheme {
""" + theme_methods() + """
    public static void screenCard(GuiGraphicsExtractor g, Screen s) {}
    public static void backdrop(GuiGraphicsExtractor g) {
        YzuiBackdrop.render(g, net.minecraft.client.Minecraft.getInstance().gui.screen(), 0f);
    }
}
""",
    "top/csituka/youzaiworldcore/util/DebugLogger.java": """
package top.csituka.youzaiworldcore.util;
public final class DebugLogger { public static final int LEVEL_OFF=0,LEVEL_BASIC=1,LEVEL_DETAILED=2,LEVEL_DEBUG=3; public static final DebugLogger SERVER=new DebugLogger(),CLIENT=new DebugLogger(); private boolean developer; private int level; public void configure(boolean d,int l){developer=d;level=l;} public boolean isDevModeEnabled(){return developer;} public int getLogLevel(){return level;} public static boolean isEnabled(int l){return false;} public static boolean isEnabled(){return false;} public static DebugLogger bootstrap(){return CLIENT;} public static DebugLogger forFile(java.nio.file.Path p){return SERVER;} public ModuleLogger module(String m){return new ModuleLogger();} public static void notice(String m,String s,Object...a){} public static void warn(String m,String s,Object...a){} public static void error(String m,String s,Object...a){} public static void exception(String m,String s,Object...a){} public static void exceptionSummary(String m,String s,Object...a){} public static void info(String m,String s,Object...a){} public static void stateChange(String m,String s,Object...a){} public static void debug(String m,String s,Object...a){} public static void branch(String m,String s,Object...a){} public static void debugStateChange(String m,String s,Object...a){} public static void trace(String m,String s,Object...a){} public static void entering(String m,String s,Object...a){} public static void exiting(String m,String s,Object...a){} public static void traceBranch(String m,String s,Object...a){} public static void traceStateChange(String m,String s,Object...a){} public static final class ModuleLogger { public void notice(String s,Object...a){} public void info(String s,Object...a){} public void debug(String s,Object...a){} public void trace(String s,Object...a){} public void warn(String s,Object...a){} public void error(String s,Object...a){} public boolean isInfoEnabled(){return false;} public boolean isDebugEnabled(){return false;} public boolean isTraceEnabled(){return false;} } }
""",
}
for name in ("MailBaseScreen", "YzHudSettingsScreen", "RootPage", "ChildPage", "DialogPage"):
    popup = " implements YzuiPopupScreen" if name == "DialogPage" else ""
    STUBS[f"top/csituka/youzaiworldcore/client/screen/{name}.java"] = f"""
package top.csituka.youzaiworldcore.client.screen;
public class {name} extends net.minecraft.client.gui.screens.Screen{popup} {{}}
"""

STUBS["net/minecraft/client/gui/screens/achievement/StatsScreen.java"] = """
package net.minecraft.client.gui.screens.achievement;
public class StatsScreen extends net.minecraft.client.gui.screens.Screen {}
"""
STUBS["top/csituka/youzaiworldcore/client/screen/YzuiStatsScreen.java"] = """
package top.csituka.youzaiworldcore.client.screen;
public class YzuiStatsScreen extends net.minecraft.client.gui.screens.achievement.StatsScreen implements YzuiSettingsPage {
    public net.minecraft.client.gui.screens.Screen settingsParent() { return null; }
}
"""
STUBS["top/csituka/youzaiworldcore/client/screen/YzuiAdvancementsScreen.java"] = """
package top.csituka.youzaiworldcore.client.screen;
public class YzuiAdvancementsScreen extends net.minecraft.client.gui.screens.Screen implements YzuiSettingsPage {
    public net.minecraft.client.gui.screens.Screen settingsParent() { return null; }
}
"""

for name in ("YzuiGameRulesScreen", "YzuiMapSettingsScreen", "YouzaiWorldCoreSettingsScreen", "WelcomeGuideScreen",
             "ChatHudSettingsScreen"):
    STUBS[f"top/csituka/youzaiworldcore/client/screen/{name}.java"] = f"""
package top.csituka.youzaiworldcore.client.screen;
public class {name} extends net.minecraft.client.gui.screens.Screen {{}}
"""
STUBS["top/csituka/youzaiworldcore/client/screen/MenuScreen.java"] = """
package top.csituka.youzaiworldcore.client.screen;
public class MenuScreen extends MenuPage {}
"""
STUBS["top/csituka/youzaiworldcore/client/guidebook/GuideBookScreen.java"] = """
package top.csituka.youzaiworldcore.client.guidebook;
public class GuideBookScreen extends net.minecraft.client.gui.screens.Screen {}
"""
STUBS["top/csituka/youzaiworldcore/client/screen/YzuiOptionsScreen.java"] = """
package top.csituka.youzaiworldcore.client.screen;
public class YzuiOptionsScreen extends net.minecraft.client.gui.screens.Screen implements YzuiPopupScreen, YzuiSettingsPage {
    private final boolean popup;
    public net.minecraft.client.gui.screens.Screen parent;
    @Override public net.minecraft.client.gui.screens.Screen settingsParent() { return parent; }
    public YzuiOptionsScreen(boolean popup) { this.popup = popup; }
    @Override public boolean isPopup() { return popup; }
}
"""

STUBS["net/minecraft/client/input/KeyEvent.java"] = """
package net.minecraft.client.input;
public record KeyEvent(int key) {}
"""
STUBS["com/mojang/blaze3d/platform/InputConstants.java"] = """
package com.mojang.blaze3d.platform;
// 26.3 改用 SDL：键值为 SDL 扫描码，鼠标左/中/右键为 1/2/3；数值与原版 InputConstants 一致。
public class InputConstants {
    public static final int KEY_ESCAPE=41, KEY_RETURN=40, KEY_NUMPADENTER=88, KEY_SPACE=44, KEY_TAB=43, KEY_UP=82, KEY_DOWN=81,
        KEY_LEFT=80, KEY_RIGHT=79, KEY_BACKSPACE=42, KEY_DELETE=76, KEY_HOME=74, KEY_END=77, KEY_PAGEUP=75,
        KEY_PAGEDOWN=78, MOUSE_BUTTON_LEFT=1, MOUSE_BUTTON_MIDDLE=2, MOUSE_BUTTON_RIGHT=3,
        PRESS=1, RELEASE=0, REPEAT=-1;
}
"""
STUBS["top/csituka/youzaiworldcore/client/screen/MenuPage.java"] = """
package top.csituka.youzaiworldcore.client.screen;
public class MenuPage extends net.minecraft.client.gui.screens.Screen implements YzuiMenuScreen {
    public boolean locked;
    public boolean shouldCloseOnEsc() { return !locked; }
    public void onClose() { closeMenu(); }
}
"""
STUBS["top/csituka/youzaiworldcore/client/screen/SurvivalContainerPage.java"] = """
package top.csituka.youzaiworldcore.client.screen;
public class SurvivalContainerPage
        extends net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<Object> {}
"""

CHECK = """
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import top.csituka.youzaiworldcore.client.animation.*;
import top.csituka.youzaiworldcore.client.config.*;
import top.csituka.youzaiworldcore.client.render.*;
import top.csituka.youzaiworldcore.client.screen.*;

public final class YzuiTransitionCheck {
    private static int checks;
    private static void require(boolean value, String reason) {
        checks++;
        if (!value) throw new AssertionError(reason);
    }
    private static void age(Object target, String name, long elapsed) throws Exception {
        Class<?> type = target == null ? GuiAnimationController.class : target.getClass();
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.setLong(target, System.currentTimeMillis() - elapsed);
    }
    private static void finishExit() throws Exception {
        age(null, "exitStartedAt", 10000);
        GuiAnimationController.tick();
    }
    private static void checkBackdropReentry(GuiAnimationMode mode, YzuiVisualStyle style,
            boolean inWorld) {
        var client = Minecraft.getInstance();
        var gui = client.gui;
        ClientExternalSettings.mode = mode;
        ClientExternalSettings.style = style;
        client.level = inWorld ? new Object() : null;
        client.player = inWorld ? new net.minecraft.client.player.LocalPlayer() : null;
        ChildPage guide = new ChildPage();
        DialogPage options = new DialogPage(), nested = new DialogPage();
        GuiAnimationController.setScreenImmediately(gui, guide);
        GuiAnimationController.setScreenImmediately(gui, options);
        GuiAnimationController.setScreenImmediately(gui, nested);
        var graphics = new GuiGraphicsExtractor();
        // 手册作为设置弹窗的背景时仍会请求当前弹窗的背景，必须在公共入口终止重入。
        Runnable backdrop = () -> {
            int strata = graphics.strata, blurs = graphics.blurs;
            int panoramas = graphics.panoramas, fills = graphics.fills;
            YzuiTheme.backdrop(graphics);
            YzuiBackdrop.render(graphics, guide, 0f);
            require(graphics.strata == strata && graphics.blurs == blurs
                    && graphics.panoramas == panoramas && graphics.fills == fills,
                    "父页面重复请求背景不能添加分层、模糊、全景图或遮罩");
        };
        guide.onRender = backdrop;
        options.onRender = backdrop;
        for (int frame = 0; frame < 2; frame++) {
            graphics.trace.clear();
            YzuiBackdrop.render(graphics, nested, 0f);
            require(graphics.trace.equals(java.util.List.of("ChildPage", "DialogPage"))
                    && graphics.panoramas == (inWorld ? 0 : frame + 1)
                    && graphics.fills == frame + 1,
                    "每帧父页面和父弹窗各绘制一次，场景背景与遮罩只提交一次");
            require(graphics.pose().depth == 0 && graphics.pose().maxDepth == 1
                    && YzuiViewport.renderingScreen() == null
                    && !GuiAnimationController.isBackgroundRendering(),
                    "重入后恢复矩阵、视口与背景状态，下一帧可以继续绘制");
        }
        guide.onRender = () -> { backdrop.run(); throw new IllegalStateException("expected"); };
        try { YzuiBackdrop.render(graphics, nested, 0f); throw new AssertionError("应传播父页面异常"); }
        catch (IllegalStateException expected) {
            require("expected".equals(expected.getMessage()), "不能把重入矩阵溢出误判为预期异常");
        }
        require(graphics.pose().depth == 0 && YzuiViewport.renderingScreen() == null
                && !GuiAnimationController.isBackgroundRendering(), "重入后父页面抛异常仍恢复上下文");
        guide.onRender = backdrop;
        graphics.trace.clear();
        YzuiBackdrop.render(graphics, nested, 0f);
        require(graphics.trace.equals(java.util.List.of("ChildPage", "DialogPage")),
                "父页面异常后下一帧仍可正常绘制全部背景层");
        GuiAnimationController.setScreenImmediately(gui, null);
    }
    private static void checkContainerDisconnect(GuiAnimationMode mode, boolean custom,
            boolean pending) throws Exception {
        var client = Minecraft.getInstance();
        var gui = client.gui;
        ClientExternalSettings.mode = mode;
        ClientExternalSettings.style = YzuiVisualStyle.STANDARD;
        client.level = new Object();
        client.player = new net.minecraft.client.player.LocalPlayer();
        var container = custom ? new SurvivalContainerPage()
                : new net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<Object>();
        GuiAnimationController.setScreenImmediately(gui, container);
        gui.tick();
        int ticks = container.ticks;
        var obsoleteTarget = new ChildPage();
        if (pending) {
            gui.setScreen(obsoleteTarget);
            require(gui.screen() == container && GuiAnimationController.isExiting(container),
                    "断线前正在播放容器退出动画：" + mode);
        }

        // 跟随原版 disconnect 顺序：标记卸载、清空世界、切换页面、清空玩家。
        gui.setClientLevelTeardownInProgress(true);
        require(GuiAnimationController.isDisabled() && !GuiAnimationController.isExiting(container),
                "世界卸载立即取消容器动画：" + mode);
        client.level = null;
        Screen disconnected = new Screen();
        gui.setScreen(disconnected);
        require(gui.screen() == disconnected, "清空玩家前已切换断线页面：" + mode);
        client.player = null;
        gui.tick();
        require(container.ticks == ticks, "断线后不得再更新旧容器：" + mode);
        gui.setClientLevelTeardownInProgress(false);
        finishExit();
        require(gui.screen() == disconnected && obsoleteTarget.inits == 0,
                "过期目标不得在后续帧重新打开：" + mode);
        require(GuiAnimationController.getMode() == mode
                        && GuiAnimationController.frame(disconnected).equals(YzuiMotion.Frame.IDENTITY),
                "断线后恢复动画设置且不补播断线页动画：" + mode);

        // 重连后保留正常页面退出效果，确认临时关闭动画不会污染下一次会话。
        client.level = new Object();
        client.player = new net.minecraft.client.player.LocalPlayer();
        var reopened = new SurvivalContainerPage();
        GuiAnimationController.setScreenImmediately(gui, reopened);
        gui.setScreen(new ChildPage());
        require((gui.screen() == reopened) == (mode != GuiAnimationMode.OFF),
                "重连后正常容器过渡恢复：" + mode);
        finishExit();
        GuiAnimationController.setScreenImmediately(gui, null);
    }
    private static void checkSubpages() throws Exception {
        var client = Minecraft.getInstance();
        var gui = client.gui;
        ClientExternalSettings.enabled = true;
        var pause = new net.minecraft.client.gui.screens.PauseScreen(true);
        var root = new YzuiOptionsScreen(false);
        root.parent = pause;
        var child = new YzuiOptionsScreen(false);
        child.parent = root;
        for (var style : YzuiVisualStyle.values()) {
            ClientExternalSettings.style = style;
            for (var mode : GuiAnimationMode.values()) {
                ClientExternalSettings.mode = mode;
                boolean animated = style != YzuiVisualStyle.MINIMAL && mode != GuiAnimationMode.OFF;
                for (var target : new Screen[]{new YzuiStatsScreen(), new YzuiAdvancementsScreen(), root, child}) {
                    Screen parent = target == child ? root : pause;
                    GuiAnimationController.setScreenImmediately(gui, parent);
                    age(null, "enterStartedAt", 10000);
                    for (boolean returning : new boolean[]{false, true}) {
                        Screen from = returning ? target : parent, to = returning ? parent : target;
                        int before = to.inits;
                        GuiAnimationController.sampleFrame(from);
                        gui.setScreen(to);
                        if (!animated) {
                            require(gui.screen() == to && !GuiAnimationController.isExiting(from)
                                    && GuiAnimationController.frame(to).equals(YzuiMotion.Frame.IDENTITY), "静态模式直接换页");
                            continue;
                        }
                        require(gui.screen() == from && GuiAnimationController.isExiting(from) && to.inits == before,
                                "交接前不初始化目标页：" + mode);
                        long exit = YzuiMotion.switchExitDuration(style), total = YzuiMotion.switchDuration(style);
                        require(exit * 5 == total * 2 && total == (style == YzuiVisualStyle.FROSTED ? 260 : 200),
                                "沿用 Shift+F 的 40% 和 60% 两阶段");
                        age(null, "exitStartedAt", exit / 2);
                        var out = GuiAnimationController.sampleFrame(from);
                        require(out.opacity() > 0 && out.opacity() < 1 && out.scale() == 1 && out.offsetY() == 0
                                && (returning ? out.offsetX() > 0 : out.offsetX() < 0), "旧页只横向淡出");
                        require(GuiAnimationController.getScreenOpacity() == 1, "旧页退出时遮罩保持稳定");
                        age(null, "exitStartedAt", exit);
                        GuiAnimationController.tick();
                        require(gui.screen() == to && to.inits == before + 1, "完全淡出后只初始化一次目标页");
                        age(null, "enterStartedAt", (total - exit) / 3);
                        var in = GuiAnimationController.sampleFrame(to);
                        require(in.opacity() > 0 && in.opacity() < 1 && in.scale() == 1 && in.offsetY() == 0
                                && (returning ? in.offsetX() < 0 : in.offsetX() > 0), "新页从另一侧淡入");
                        require(GuiAnimationController.getScreenOpacity() == 1 && GuiAnimationController.inputFrame(to) == in
                                && Math.abs(in.toLocalX(in.toScreenX(93, to.width), to.width) - 93) < 0.001,
                                "遮罩不闪烁，命中使用最后绘制的水平位移");
                        age(null, "enterStartedAt", total - exit);
                        require(GuiAnimationController.sampleFrame(to).equals(YzuiMotion.Frame.IDENTITY), "结束时回到原布局");
                    }
                }
            }
        }
        ClientExternalSettings.style = YzuiVisualStyle.STANDARD;
        ClientExternalSettings.mode = GuiAnimationMode.BASIC;
        GuiAnimationController.setScreenImmediately(gui, pause);
        gui.setScreen(root);
        finishExit();
        age(null, "enterStartedAt", 38);
        var frame = GuiAnimationController.sampleFrame(root);
        gui.setScreen(pause);
        age(null, "exitStartedAt", -1000);
        require(GuiAnimationController.sampleFrame(root).equals(frame), "快速返回从当前亮度和横向位置继续");
        finishExit();
        GuiAnimationController.setScreenImmediately(gui, null);
    }
    private static void checkThemeScope() {
        var gui = Minecraft.getInstance().gui;
        var menu = new MenuScreen();
        var stats = new YzuiStatsScreen();
        var advancements = new YzuiAdvancementsScreen();
        require(!YzuiTheme.settingsOverlay(new net.minecraft.client.gui.screens.achievement.StatsScreen()),
                "原版统计页沿用原有背景");
        var vanilla = new Screen();
        var book = new top.csituka.youzaiworldcore.client.guidebook.GuideBookScreen();
        ClientExternalSettings.enabled = false;
        var pause = new net.minecraft.client.gui.screens.PauseScreen(true);
        require(!YzuiTheme.settingsOverlay(pause), "关闭 YZUI 时保留原版暂停背景");
        require(!YzuiTheme.styleWidgets() && !YzuiTheme.styleContent(), "无页面时不接管原版 HUD");
        require(YzuiTheme.isModScreen(book) && !YzuiTheme.isCustomScreen(book), "手册保留独立视口和主题");
        gui.setScreen(menu);
        require(YzuiTheme.styleWidgets() && !YzuiTheme.styleContent(), "模组页输入沿用主题，不改变背后的原版 HUD");
        YzuiViewport.beginRendering(menu);
        require(YzuiTheme.styleWidgets() && YzuiTheme.styleContent(), "菜单文字与控件保留样式");
        Screen previous = YzuiViewport.beginRendering(vanilla);
        require(!YzuiTheme.styleWidgets() && !YzuiTheme.styleContent(), "弹窗下的原版父页保留原有绘制");
        YzuiViewport.beginRendering(previous);
        require(YzuiTheme.styleContent(), "还原弹窗绘制层");
        YzuiViewport.endRendering();
        for (var theme : YzuiThemeMode.values()) {
            ClientExternalSettings.theme = theme;
            var palette = theme == YzuiThemeMode.LIGHT ? YzuiPalette.LIGHT : YzuiPalette.DARK;
            require(YzuiTheme.palette() == palette, "关闭后保留所选主题");
            for (var style : YzuiVisualStyle.values()) {
                ClientExternalSettings.style = style;
                var g = new GuiGraphicsExtractor();
                YzuiBackdrop.render(g, menu, 0);
                require(g.fills == 1 && g.lastFill == YzuiTheme.alpha(palette.surface(), style.settingsOpacity())
                        && g.blurs == (style == YzuiVisualStyle.FROSTED ? 1 : 0), "菜单只使用一层主题遮罩");
                ClientExternalSettings.enabled = true;
                var pauseGraphics = new GuiGraphicsExtractor();
                YzuiBackdrop.render(pauseGraphics, pause, 0);
                require(pauseGraphics.fills == 1 && pauseGraphics.lastFill == g.lastFill && pauseGraphics.blurs == g.blurs,
                        "暂停菜单与设置页共用单层遮罩和磨砂预设");
                require(!YzuiTheme.settingsOverlay(new net.minecraft.client.gui.screens.PauseScreen(false)), "保留后台暂停提示");
                ClientExternalSettings.enabled = false;
                var statsGraphics = new GuiGraphicsExtractor();
                YzuiBackdrop.render(statsGraphics, stats, 0);
                require(statsGraphics.fills == 1 && statsGraphics.lastFill == g.lastFill && statsGraphics.blurs == g.blurs,
                        "统计页与设置页共用单层遮罩和磨砂预设");
                var progressGraphics = new GuiGraphicsExtractor();
                YzuiBackdrop.render(progressGraphics, advancements, 0);
                require(progressGraphics.fills == 1 && progressGraphics.lastFill == g.lastFill && progressGraphics.blurs == g.blurs,
                        "进度页与统计页共用单层遮罩和磨砂预设");
            }
        }
        gui.setScreen(vanilla);
        require(!YzuiTheme.styleWidgets() && !YzuiTheme.styleButtons(), "离开模组页面后恢复原版控件");
        ClientExternalSettings.enabled = true;
        ClientExternalSettings.vanillaLayout = true;
        require(!YzuiTheme.enabled() && YzuiTheme.styleButtons() && !YzuiTheme.styleWidgets()
                && !YzuiTheme.styleContent() && !GuiAnimationController.animates(vanilla), "原版布局只替换按钮");
        ClientExternalSettings.vanillaLayout = false;
        ClientExternalSettings.enabled = false;
        YzuiViewport.beginRendering(book);
        require(YzuiTheme.styleWidgets() && YzuiTheme.styleContent(), "独立布局采用模组主题");
        YzuiViewport.endRendering();
        gui.setScreen(null);
        ClientExternalSettings.enabled = true;
        ClientExternalSettings.theme = YzuiThemeMode.LIGHT;
        ClientExternalSettings.style = YzuiVisualStyle.STANDARD;
        require(YzuiTheme.styleWidgets() && YzuiTheme.styleContent(), "重新开启后恢复全局重绘");
    }
    public static void main(String[] args) throws Exception {
        checkThemeScope();
        checkSubpages();
        var client = Minecraft.getInstance();
        var gui = client.gui;
        for (var mode : GuiAnimationMode.values()) {
            ClientExternalSettings.mode = mode;
            var chat = new net.minecraft.client.gui.screens.ChatScreen();
            GuiAnimationController.setScreenImmediately(gui, chat);
            boolean animated = mode != GuiAnimationMode.OFF;
            require(GuiAnimationController.animates(chat) == animated, "聊天遵循动画开关：" + mode);
            if (animated) age(null, "enterStartedAt", 50);
            var entering = GuiAnimationController.sampleFrame(chat);
            require(entering.scale() == 1f && entering.offsetY() == 0
                    && (animated ? entering.opacity() > 0 && entering.opacity() < 1 : entering.opacity() == 1),
                    "聊天淡入保持文字采集与输入法坐标：" + mode);
            gui.setScreen(null);
            require(GuiAnimationController.isExiting(chat) == animated, "关闭时锁定退出中的聊天输入：" + mode);
            if (animated) {
                age(null, "exitStartedAt", 75);
                var leaving = GuiAnimationController.sampleFrame(chat);
                require(leaving.opacity() > 0 && leaving.opacity() < entering.opacity() && leaving.scale() == 1f
                        && leaving.offsetY() == 0, "聊天从上一显示帧淡出，不移动命中区域");
                finishExit();
                GuiAnimationController.setScreenImmediately(gui, chat);
                gui.setScreen(null);
                Screen forced = new Screen();
                gui.setScreen(forced);
                finishExit();
                require(gui.screen() == forced && !GuiAnimationController.isExiting(chat), "外部页面打断聊天退出后不再被旧目标覆盖");
                GuiAnimationController.setScreenImmediately(gui, chat);
                gui.setScreen(null);
                GuiAnimationController.setScreenImmediately(gui, null);
                require(!GuiAnimationController.isExiting(chat), "受伤打断聊天立即返回游戏");
            }
            require(gui.screen() == null, "聊天关闭后返回游戏：" + mode);
            var source = new RootPage();
            var next = new Screen();
            GuiAnimationController.setScreenImmediately(gui, source);
            GuiAnimationController.sampleFrame(source);
            gui.setScreen(next);
            ClientExternalSettings.enabled = false;
            require(!GuiAnimationController.animates(chat), "关闭 YZUI 后聊天遵循原版行为");
            GuiAnimationController.onModeChanged(GuiAnimationController.getMode());
            require(gui.screen() == next && !GuiAnimationController.isExiting(source)
                    && GuiAnimationController.isDisabled(), "热关闭立即完成等待的切页：" + mode);
            gui.setScreen(source);
            require(gui.screen() == source && GuiAnimationController.inputFrame(source).equals(YzuiMotion.Frame.IDENTITY)
                    && GuiAnimationController.sampleFrame(source).equals(YzuiMotion.Frame.IDENTITY), "关闭后直接打开模组页：" + mode);
            gui.setScreen(next);
            require(gui.screen() == next && !GuiAnimationController.animates(next), "关闭后直接返回原版页：" + mode);
            ClientExternalSettings.enabled = true;
            GuiAnimationController.onModeChanged(GuiAnimationController.getMode());
            require(GuiAnimationController.getMode() == mode && GuiAnimationController.frame(next).equals(YzuiMotion.Frame.IDENTITY),
                    "重新启用沿用动画偏好且不重播当前页：" + mode);
            GuiAnimationController.setScreenImmediately(gui, null);
        }
        ClientExternalSettings.mode = GuiAnimationMode.BASIC;
        Screen title = new Screen();
        RootPage root = new RootPage();
        ChildPage child = new ChildPage();
        DialogPage dialog = new DialogPage();
        gui.setScreen(title);
        require(!GuiAnimationController.animates(title), "基础范围保留原版页面布局和过渡设置");
        gui.setScreen(root);
        require(YzuiBackdrop.parent(root) == null && GuiAnimationController.animates(root), "普通页面不保留标题屏幕控件");
        var graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, root, 0);
        require(graphics.panoramas == 1 && graphics.trace.isEmpty(), "游戏外普通页面只使用全景背景");
        age(null, "enterStartedAt", 80);
        var rendered = GuiAnimationController.sampleFrame(root);
        age(null, "enterStartedAt", 10000);
        require(GuiAnimationController.inputFrame(root).equals(rendered), "点击沿用最后显示的帧，不重新采样时钟");
        gui.setScreen(child);
        require(gui.screen() == root && GuiAnimationController.isExiting(root), "普通页面切换先完成旧页面的退出动画");
        finishExit();
        require(gui.screen() == child && YzuiBackdrop.parent(child) == null, "普通子页面开始独立背景，不叠加上一页");
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, child, 0);
        require(graphics.panoramas == 1 && graphics.trace.isEmpty(), "游戏外连续打开普通页面仍只绘制全景背景");
        gui.setScreen(dialog);
        require(gui.screen() == dialog && YzuiBackdrop.parent(dialog) == child, "弹窗立即进入并保留直接父页面");
        graphics = new GuiGraphicsExtractor();
        int titleInits = title.inits, rootInits = root.inits, childInits = child.inits;
        child.onRender = () -> gui.setScreen(null);
        YzuiBackdrop.render(graphics, dialog, 0);
        require(gui.screen() == dialog, "背景渲染不能触发页面导航");
        require(graphics.panoramas == 1 && graphics.trace.equals(java.util.List.of("ChildPage")),
                "弹窗显示直接父页，不重新叠加父页之前的普通窗口");
        require(title.inits == titleInits && root.inits == rootInits && child.inits == childInits,
                "背景绘制不重新 init，不重新请求数据或清空表单");
        require(graphics.pose().depth == 0 && YzuiViewport.renderingScreen() == null
                && !GuiAnimationController.isBackgroundRendering(), "恢复视口、矩阵和背景标志");

        // 背景绘制中异常也必须恢复上下文，避免下一帧永久变暗或失去输入。
        var outer = GuiAnimationController.pushContent(new YzuiMotion.Frame(0.6f, 1, 0));
        child.onRender = () -> { throw new IllegalStateException("expected"); };
        try { YzuiBackdrop.render(graphics, dialog, 0); throw new AssertionError("应传播渲染异常"); }
        catch (IllegalStateException expected) {}
        require(Math.abs(GuiAnimationController.contentOpacity() - 0.6f) < 1e-6
                && graphics.pose().depth == 0 && YzuiViewport.renderingScreen() == null,
                "异常路径恢复原来的透明度与矩阵");
        GuiAnimationController.restoreContent(outer);
        child.onRender = () -> {};

        DialogPage nested = new DialogPage();
        gui.setScreen(nested);
        require(gui.screen() == nested && YzuiBackdrop.parent(nested) == dialog,
                "同一类的不同弹窗可以嵌套，不误判为返回或替换");
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, nested, 0);
        require(graphics.panoramas == 1 && graphics.trace.equals(java.util.List.of("ChildPage", "DialogPage")),
                "嵌套弹窗按从页面到父弹窗的顺序绘制");
        gui.setScreen(dialog);
        require(gui.screen() == nested && GuiAnimationController.isExiting(nested), "返回同类父弹窗仍完成退出动画");
        finishExit();
        require(gui.screen() == dialog && YzuiBackdrop.parent(dialog) == child
                && GuiAnimationController.frame(dialog).equals(YzuiMotion.Frame.IDENTITY), "返回实际父弹窗保留其背景且不重复淡入");

        age(null, "enterStartedAt", 50);
        var interrupted = GuiAnimationController.sampleFrame(dialog);
        age(null, "enterStartedAt", 10000);
        gui.setScreen(child);
        age(null, "exitStartedAt", -1000);
        require(gui.screen() == dialog && GuiAnimationController.isExiting(dialog), "返回父页前保留退出卡片");
        require(GuiAnimationController.frame(dialog).equals(interrupted), "实际控制器打断淡入时从最后显示帧淡出");
        finishExit();
        require(gui.screen() == child && !GuiAnimationController.isExiting(dialog), "退出完成才提交页面切换");
        require(GuiAnimationController.frame(child).equals(YzuiMotion.Frame.IDENTITY), "父层返回时不重新淡入");
        ChildPage replacement = new ChildPage();
        gui.setScreen(replacement);
        require(gui.screen() == child, "同类页面替换保留退出过渡");
        finishExit();
        require(YzuiBackdrop.parent(replacement) == null, "普通页面同类替换也不保留旧窗口背景");
        gui.setScreen(null);
        ClientExternalSettings.style = YzuiVisualStyle.MINIMAL;
        GuiAnimationController.tick();
        require(gui.screen() == null && YzuiBackdrop.parent(replacement) == null, "切换低特效后立即结束遗留过渡");

        // 设置页面和确认框共用同一屏幕类，必须按实例内容判断是否为弹窗。
        ClientExternalSettings.style = YzuiVisualStyle.STANDARD;
        var options = new YzuiOptionsScreen(false);
        var confirmation = new YzuiOptionsScreen(true);
        var secondConfirmation = new YzuiOptionsScreen(true);
        var nextOptions = new YzuiOptionsScreen(false);
        gui.setScreen(options);
        gui.setScreen(confirmation);
        require(gui.screen() == confirmation && YzuiBackdrop.parent(confirmation) == options,
                "普通设置页面能打开同类确认框并保留父页面");
        var behind = new GuiGraphicsExtractor();
        options.onRender = () -> require(behind.fills == 1 && behind.lastFill == YzuiTheme.settingsScrim(),
                "弹窗后面的设置内容绘制前须恢复整屏主题遮罩");
        YzuiBackdrop.render(behind, confirmation, 0);
        require(behind.fills == 2 && behind.trace.size() == 1, "父设置页与弹窗各画一次遮罩");
        gui.setScreen(secondConfirmation);
        require(YzuiBackdrop.parent(secondConfirmation) == confirmation, "同类确认框嵌套按实例保留父层");
        gui.setScreen(nextOptions);
        require(gui.screen() == secondConfirmation, "确认后进入普通页面仍先关闭弹窗");
        finishExit();
        require(gui.screen() == nextOptions && YzuiBackdrop.parent(nextOptions) == null,
                "从多层弹窗进入普通页面清空整条旧背景链");
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, nextOptions, 0);
        require(graphics.panoramas == 1 && graphics.trace.isEmpty(), "共用屏幕类的普通页面不绘制任何旧窗口");
        gui.setScreen(null);
        finishExit();

        ClientExternalSettings.mode = GuiAnimationMode.OFF;
        for (boolean world : new boolean[]{false, true}) {
            client.level = world ? new Object() : null;
            for (var style : YzuiVisualStyle.values()) {
                ClientExternalSettings.style = style;
                gui.setScreen(options);
                graphics = new GuiGraphicsExtractor();
                YzuiBackdrop.render(graphics, options, 0);
                require(graphics.fills == 1 && graphics.lastFill == YzuiTheme.settingsScrim()
                        && graphics.panoramas == (world ? 0 : 1) && graphics.blurs == (style == YzuiVisualStyle.FROSTED ? 1 : 0),
                        "设置页在世界或全景图上只绘制一次主题遮罩，仅磨砂模式模糊");
                gui.setScreen(null);
            }
        }
        client.level = null;
        ClientExternalSettings.style = YzuiVisualStyle.STANDARD;
        gui.setScreen(root);
        gui.setScreen(child);
        require(gui.screen() == child && YzuiBackdrop.parent(child) == null, "关闭动画仍区分普通页面背景");
        gui.setScreen(dialog);
        require(gui.screen() == dialog && YzuiBackdrop.parent(dialog) == child, "关闭动画仍保留弹窗父页面");
        class Form extends DialogPage {
            public boolean replacesPopup(YzuiPopupScreen previous) { return previous instanceof Form; }
        }
        var login = new Form();
        var reset = new Form();
        gui.setScreen(login);
        gui.setScreen(reset);
        require(YzuiBackdrop.parent(reset) == dialog && YzuiBackdrop.parent(login) == null, "找回密码替换原登录表单");
        gui.setScreen(login);
        require(YzuiBackdrop.parent(login) == dialog && YzuiBackdrop.parent(reset) == null, "返回登录不保留上一步输入");
        gui.setScreen(root);
        require(gui.screen() == root && YzuiBackdrop.parent(root) == null, "关闭动画时离开弹窗也清除旧背景");
        gui.setScreen(null);

        ClientExternalSettings.style = YzuiVisualStyle.FROSTED;
        ClientExternalSettings.mode = GuiAnimationMode.FULL;
        gui.setScreen(title);
        require(GuiAnimationController.animates(title), "完整范围也覆盖原版页面");
        gui.setScreen(root);
        finishExit();
        client.level = new Object();
        client.player = new net.minecraft.client.player.LocalPlayer();
        gui.setScreen(child);
        finishExit();
        require(YzuiBackdrop.parent(child) == null, "进入新世界清空标题页面历史");
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, child, 0);
        require(graphics.panoramas == 0 && graphics.trace.isEmpty() && graphics.blurs == 1,
                "游戏内普通页面只保留世界背景，磨砂预设使用原版模糊");
        gui.setScreen(dialog);
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, dialog, 0);
        require(graphics.panoramas == 0 && graphics.trace.equals(java.util.List.of("ChildPage")),
                "游戏内弹窗以世界和直接父页面为背景");
        client.level = null;
        client.player = null;
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, dialog, 0);
        require(graphics.panoramas == 1 && graphics.trace.isEmpty(), "离开世界后清空弹窗父层并恢复全景背景");
        gui.setScreen(null);
        finishExit();

        // 弹窗的变换和 Alpha 可嵌套；关闭动画期间保持模态，不向表单泄漏输入。
        ClientExternalSettings.style = YzuiVisualStyle.STANDARD;
        var popup = new YzuiPopupAnimation();
        popup.show(960, 540);
        require(popup.isVisible() && popup.acceptsInput(), "弹窗打开可操作");
        age(popup, "startedAt", 100);
        require(popup.update(960, 540), "弹窗淡入可见");
        double localX = popup.toLocalX(390), localY = popup.toLocalY(245);
        require(Double.isFinite(localX) && Double.isFinite(localY), "动画中的命中坐标有效");
        outer = GuiAnimationController.pushContent(new YzuiMotion.Frame(0.5f, 1, 0));
        var prior = popup.begin(graphics);
        float opacity = GuiAnimationController.contentOpacity();
        require(opacity > 0 && opacity < 0.5f, "弹窗 Alpha 与页面 Alpha 叠乘一次");
        Object picture = new Object();
        GuiAnimationController.capturePictureOpacity(picture);
        popup.end(graphics, prior);
        require(GuiAnimationController.pictureOpacity(picture) == opacity
                && GuiAnimationController.contentOpacity() == 0.5f, "延迟图片保留采样透明度，绘制上下文正确恢复");
        GuiAnimationController.restoreContent(outer);
        popup.hide();
        require(popup.isVisible() && !popup.acceptsInput(), "弹窗淡出保留模态，禁止重复确认");
        require(popup.toLocalX(390) == localX && popup.toLocalY(245) == localY, "退出从最后显示的帧开始");
        age(popup, "startedAt", 10000);
        require(!popup.update(960, 540) && !popup.isVisible(), "淡出结束解除模态");
        ClientExternalSettings.style = YzuiVisualStyle.MINIMAL;
        popup.show(960, 540);
        require(popup.toLocalX(390) == 390 && popup.toLocalY(245) == 245, "低特效不改变命中坐标");
        popup.hide();
        require(!popup.isVisible(), "低特效立即关闭弹窗");
        var hover = new YzuiHover();
        require(hover.sample(true) == 1 && hover.sample(false) == 0, "低特效仍有即时悬停反馈");
        for (var style : YzuiVisualStyle.values()) {
            ClientExternalSettings.style = style;
            client.level = new Object();
            var menu = new MenuPage();
            GuiAnimationController.setScreenImmediately(gui, menu);
            age(null, "enterStartedAt", 10000);
            GuiAnimationController.sampleFrame(menu);
            graphics = new GuiGraphicsExtractor();
            YzuiBackdrop.render(graphics, menu, 0);
            require(graphics.blurs == 0 && graphics.panoramas == 0,
                    "游戏菜单在所有效果预设中都保留清晰游戏画面");
            require((graphics.lastFill >>> 24) <= 12, "菜单遮罩不应遮住世界");
            gui.setScreen(new ChildPage());
            require(YzuiMenuScreen.handleEscape(menu, new net.minecraft.client.input.KeyEvent(41)),
                    "Esc 在退出动画期间仍可关闭菜单");
            require(gui.screen() == null && !GuiAnimationController.isExiting(menu), "关闭立即生效");
            finishExit();
            require(gui.screen() == null, "下一帧不得重新打开已取消的目标页面");
            GuiAnimationController.setScreenImmediately(gui, menu);
            menu.locked = true;
            require(!YzuiMenuScreen.handleEscape(menu, new net.minecraft.client.input.KeyEvent(41)),
                    "受限页面不能通过 Esc 退出");
            menu.closeMenu();
            require(gui.screen() == menu, "受限页面直接关闭调用也必须被拒绝");
            menu.locked = false;
            menu.closeMenu();
            gui.setScreen(new ChildPage());
            require(gui.screen() instanceof ChildPage, "立即关闭不能遗留动画旁路状态");
            GuiAnimationController.setScreenImmediately(gui, null);
        }
        // 生存容器断线回归：完整/基础模式、原版/YZUI 容器、退出动画被网络断线打断。
        checkContainerDisconnect(GuiAnimationMode.FULL, false, false);
        checkContainerDisconnect(GuiAnimationMode.FULL, false, true);
        checkContainerDisconnect(GuiAnimationMode.FULL, true, true);
        checkContainerDisconnect(GuiAnimationMode.BASIC, true, false);
        checkContainerDisconnect(GuiAnimationMode.BASIC, true, true);
        checkContainerDisconnect(GuiAnimationMode.OFF, true, false);

        ClientExternalSettings.mode = GuiAnimationMode.FULL;
        client.level = new Object();
        client.player = new net.minecraft.client.player.LocalPlayer();
        var container = new SurvivalContainerPage();
        GuiAnimationController.setScreenImmediately(gui, container);
        var overlay = new DialogPage();
        gui.setScreen(overlay);
        require(YzuiBackdrop.parent(overlay) == container, "断线前弹窗保留容器背景");
        var priorContent = GuiAnimationController.pushContent(new YzuiMotion.Frame(0.5f, 1, 0));
        Object oldPicture = new Object();
        GuiAnimationController.capturePictureOpacity(oldPicture);
        GuiAnimationController.restoreContent(priorContent);
        gui.setScreen(container);
        gui.setClientLevelTeardownInProgress(true);
        require(YzuiBackdrop.parent(overlay) == null
                        && GuiAnimationController.pictureOpacity(oldPicture) == 1f,
                "卸载开始即清除容器背景和旧玩家预览透明度，不等待世界变成 null");
        graphics = new GuiGraphicsExtractor();
        YzuiBackdrop.render(graphics, overlay, 0);
        require(container.renders == 0 && graphics.trace.isEmpty(), "卸载时不再绘制旧容器背景");
        gui.setScreen(new Screen());
        client.level = null;
        client.player = null;
        gui.setClientLevelTeardownInProgress(false);
        finishExit();
        require(gui.screen() != container, "卸载前的返回目标不能复活旧容器");

        for (var mode : GuiAnimationMode.values())
            for (var style : YzuiVisualStyle.values())
                for (boolean inWorld : new boolean[] {false, true})
                    checkBackdropReentry(mode, style, inWorld);

        System.out.println("PASS YZUI backdrop lifecycle: " + checks + " assertions (native client and rendering stubbed)");
    }
}
"""


def main():
    assert Path.cwd().resolve() == ROOT.resolve(), "请在 YouzaiWorldCore 仓库根目录执行"
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", default=os.environ.get("JAVA_HOME"))
    options = parser.parse_args()
    binary = Path(options.java_home) / "bin" if options.java_home else None
    suffix = ".exe" if os.name == "nt" else ""
    javac = str(binary / ("javac" + suffix)) if binary else "javac"
    java = str(binary / ("java" + suffix)) if binary else "java"
    sources = [CLIENT / path for path in (
        "animation/GuiAnimationController.java", "animation/YzuiMotion.java", "animation/YzuiPopupAnimation.java",
        "animation/YzuiHover.java", "render/YzuiBackdrop.java", "render/YzuiLayerHistory.java",
        "render/YzuiViewport.java", "render/YzuiLayout.java", "screen/YzuiPopupScreen.java", "screen/YzuiMenuScreen.java",
        "screen/YzuiSettingsPage.java", "render/YzuiPalette.java", "config/YzuiThemeMode.java", "config/GuiAnimationMode.java", "config/YzuiVisualStyle.java")]
    with tempfile.TemporaryDirectory(prefix=".tmp-yzui-transition-", dir=ROOT) as directory:
        temporary = Path(directory).resolve()
        assert temporary.is_relative_to(ROOT.resolve())
        for relative, source in {**STUBS, "YzuiTransitionCheck.java": CHECK}.items():
            path = temporary / relative
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source, encoding="utf-8")
        subprocess.run([javac, "--release", "25", "-encoding", "UTF-8", "-d", str(temporary),
                        *map(str, sources), *map(str, temporary.rglob("*.java")), str(Path(__file__).resolve().parents[1] / "src/main/java/top/csituka/youzaiworldcore/util/LogValues.java")], cwd=ROOT, check=True)
        subprocess.run([java, "-cp", str(temporary), "YzuiTransitionCheck"], cwd=ROOT, check=True)
    print("页面生命周期回归通过：普通页面场景背景、弹窗与同类窗口嵌套、父页面背景重入与矩阵栈上限、延迟切换、返回/替换、模式与世界切换、异常恢复、模态及图片透明度，以及生存容器断线和重连。")


if __name__ == "__main__":
    main()
