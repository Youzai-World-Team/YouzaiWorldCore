package top.csituka.youzaiworldcore.client.screen.options;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen;
import top.csituka.youzaiworldcore.mixin.client.ScreenAccessor;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 在原版「选项」页的标题文本下方、其余按钮上方放置一个独占一行的 300×20 按钮。
 * <p>
 * 必须在原版布局完成之后调用（每帧渲染前）。方法幂等：已存在的按钮只会被重新摆位；
 * 只有在检测到与目标行重叠时才会把标题下方的控件整体下移，因此窗口缩放、布局重建、
 * 重复调用都不会产生累积位移。
 */
public final class OptionsSettingsButtonPlacer {

    /** 按钮翻译键 */
    public static final String KEY = "options.youzaiworldcore.settings";
    /** 按钮宽度 */
    private static final int WIDTH = 308;
    /** 按钮高度 */
    private static final int HEIGHT = 20;
    /** 标题底边与按钮、按钮与原版控件之间的间距 */
    private static final int GAP = 4;

    private static final DebugLogger.ModuleLogger LOGGER =
            DebugLogger.CLIENT.module("OptionsSettingsButton");

    private OptionsSettingsButtonPlacer() {
    }

    /**
     * 放置或重新摆位「YouzaiWorldCore 设置…」按钮。
     *
     * @param screen 原版选项页
     */
    public static void place(OptionsScreen screen) {
        Minecraft minecraft = Minecraft.getInstance();
        ScreenAccessor accessor = (ScreenAccessor) screen;
        List<GuiEventListener> children = accessor.youzaiworldcore$getChildren();
        List<Renderable> renderables = accessor.youzaiworldcore$getRenderables();
        List<NarratableEntry> narratables = accessor.youzaiworldcore$getNarratables();

        // ===== 1. 找出已存在的设置按钮与标题控件 =====
        AbstractWidget existing = null;
        AbstractWidget title = null;
        for (GuiEventListener child : children) {
            if (!(child instanceof AbstractWidget widget)) continue;
            if (KEY.equals(key(widget.getMessage()))) {
                existing = widget;
            } else if (widget.getMessage().equals(screen.getTitle())) {
                title = widget;
            }
        }
        if (title == null) {
            // 回退：取最靠上的其它控件当锚点
            for (GuiEventListener child : children) {
                if (!(child instanceof AbstractWidget widget) || widget == existing) continue;
                if (title == null || widget.getY() < title.getY()) {
                    title = widget;
                }
            }
        }
        if (title == null) {
            LOGGER.warn("未找到选项页标题控件，跳过 YouzaiWorldCore 设置按钮");
            return;
        }

        int titleBottom = title.getY() + title.getHeight();
        int buttonY = titleBottom + GAP;
        int bandBottom = buttonY + HEIGHT + GAP;

        // ===== 2. 仅在重叠时把标题下方的控件整体下移（幂等，不累积） =====
        // 页脚按钮（完成/返回/取消）固定在屏幕底部，不参与下移，否则会被挤出屏幕。
        int firstBelow = Integer.MAX_VALUE;
        for (GuiEventListener child : children) {
            if (!(child instanceof AbstractWidget widget) || widget == title || widget == existing) continue;
            if (isFooter(widget)) continue;
            if (widget.getY() >= titleBottom) {
                firstBelow = Math.min(firstBelow, widget.getY());
            }
        }
        int needed = firstBelow == Integer.MAX_VALUE ? 0 : bandBottom - firstBelow;
        if (needed > 0) {
            int lowest = 0;
            for (GuiEventListener child : children) {
                if (!(child instanceof AbstractWidget widget) || widget == title || widget == existing) continue;
                if (isFooter(widget)) continue;
                if (widget.getY() >= titleBottom) {
                    widget.setY(widget.getY() + needed);
                }
                lowest = Math.max(lowest, widget.getY() + widget.getHeight());
            }
            if (lowest > screen.height) {
                LOGGER.warn("插入设置按钮后底部控件超出屏幕：{} > {}", lowest, screen.height);
            }
        }

        // ===== 3. 复用或新建按钮，并写入绝对坐标 =====
        int buttonX = (screen.width - WIDTH) / 2;
        if (existing == null) {
            Button button = Button.builder(
                    Component.translatable(KEY),
                    _ -> minecraft.gui.setScreen(new YouzaiWorldCoreSettingsScreen(screen))
            ).bounds(buttonX, buttonY, WIDTH, HEIGHT).build();
            children.add(button);
            renderables.add(button);
            narratables.add(button);
        } else {
            existing.setRectangle(WIDTH, HEIGHT, buttonX, buttonY);
        }

        if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DEBUG)) {
            LOGGER.debug("已放置 YouzaiWorldCore 设置按钮：x={}, y={}, 下移 {}px",
                    buttonX, buttonY, Math.max(needed, 0));
        }
    }

    private static String key(Component component) {
        if (component == null) return null;
        ComponentContents contents = component.getContents();
        return contents instanceof TranslatableContents translatable ? translatable.getKey() : null;
    }

    /**
     * 判断是否为页脚固定按钮（完成/返回/取消）。这些按钮固定在屏幕底部，不参与下移，
     * 否则会被挤出屏幕。
     */
    private static boolean isFooter(AbstractWidget widget) {
        String key = key(widget.getMessage());
        return "gui.done".equals(key) || "gui.back".equals(key) || "gui.cancel".equals(key);
    }
}
