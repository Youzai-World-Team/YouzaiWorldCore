package top.csituka.youzaiworldcore.client.animation;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import org.jspecify.annotations.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.GuiAnimationMode;
import top.csituka.youzaiworldcore.client.config.YzuiVisualStyle;
import top.csituka.youzaiworldcore.client.render.YzuiBackdrop;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzHudSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.YzuiSettingsPage;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 统一管理客户端页面的进入、退出和切换动画。
 *
 * <p>动画覆盖的页面退出时先保留当前屏幕并等待退出动画完成，再提交目标屏幕；
 * 这样原版页面和模组页面都能复用同一套动画，不要求逐个重写页面绘制代码。</p>
 */
public final class GuiAnimationController {

    private static final String MODULE = "GuiAnimationController";

    private static Screen currentScreen;
    private static Screen exitingScreen;
    private static Gui pendingGui;
    private static Screen pendingScreen;
    private static long enterStartedAt;
    private static long exitStartedAt;
    // 1 为进入子页，-1 为返回，0 沿用普通页面动效。退出和进入分开记录以支持中途返回。
    private static int exitDirection, enterDirection;
    private static boolean transitionPending;
    private static boolean bypassSetScreen;
    private static boolean clientLevelTeardownInProgress;
    private static YzuiMotion.Frame exitStartFrame = YzuiMotion.Frame.IDENTITY;
    private static Screen lastRenderedScreen;
    private static YzuiMotion.Frame lastRenderedFrame = YzuiMotion.Frame.IDENTITY;
    private static ContentState content = new ContentState(YzuiMotion.Frame.IDENTITY, 1f, false);
    // 图片状态稍后才合成到屏幕，保存提取时的透明度；弱引用不保留离开的页面或实体。
    private static final Map<Object, Float> PICTURE_OPACITY = Collections.synchronizedMap(new WeakHashMap<>());

    /** 可嵌套的绘制上下文；背景层和弹窗退出时必须恢复前一层的透明度。 */
    public record ContentState(YzuiMotion.Frame frame, float opacity, boolean background) { }

    private GuiAnimationController() {
    }

    public static boolean isDisabled() {
        return getMode() == GuiAnimationMode.OFF;
    }

    public static boolean isFull() {
        return getMode() == GuiAnimationMode.FULL;
    }

    public static boolean isBasic() {
        return getMode() == GuiAnimationMode.BASIC;
    }

    /** 基础范围覆盖模组页面，完整范围还覆盖原版页面；两者共用同一套动效。 */
    public static boolean animates(Screen screen) {
        if (!ClientExternalSettings.usesNewLayout() && !YzuiTheme.isModScreen(screen)) return false;
        var mode = getMode();
        return screen != null && !(screen instanceof YzHudSettingsScreen) && (mode == GuiAnimationMode.FULL
                || mode == GuiAnimationMode.BASIC && (screen instanceof ChatScreen || YzuiTheme.isCustomScreen(screen)));
    }

    /** 当前是否允许项目原有的局部动画。关闭模式下所有局部动画都必须立即完成。 */
    public static boolean isEnabled() {
        return getMode() != GuiAnimationMode.OFF;
    }

    /**
     * 只反映用户的动效偏好，不含世界卸载期间的技术性禁用。
     * 几何加载指示器在等待期间应当继续变形，否则会停在静止帧上。
     */
    public static boolean prefersStaticVisuals() {
        return ClientExternalSettings.getYzuiVisualStyle() == YzuiVisualStyle.MINIMAL
                || ClientExternalSettings.getGuiAnimationMode() == GuiAnimationMode.OFF;
    }

    /** 只计算当前生效的动画范围。关闭 YZUI 时保留用户原先选择的动画档位。 */
    public static GuiAnimationMode getMode() {
        if (clientLevelTeardownInProgress || !ClientExternalSettings.isYzuiEnabled()
                || ClientExternalSettings.getYzuiVisualStyle() == YzuiVisualStyle.MINIMAL) {
            return GuiAnimationMode.OFF;
        }
        return ClientExternalSettings.getGuiAnimationMode();
    }

    /**
     * 跟随原版世界卸载标记取消旧页面，避免断线后容器继续访问已清空的玩家。
     * 此时还没有设置断线页面，只丢弃待完成的动画，不提交可能属于旧世界的目标页面。
     */
    public static void onClientLevelTeardownChanged(boolean inProgress) {
        clientLevelTeardownInProgress = inProgress;
        if (!inProgress) return;

        clearPendingTransition();
        currentScreen = null;
        enterStartedAt = 0L;
        enterDirection = 0;
        lastRenderedScreen = null;
        lastRenderedFrame = YzuiMotion.Frame.IDENTITY;
        PICTURE_OPACITY.clear();
        YzuiBackdrop.clearHistory();
        DebugLogger.CLIENT.debug(MODULE, "客户端世界开始卸载，已取消页面动画和旧背景层");
    }

    private static long enterDuration() {
        var style = ClientExternalSettings.getYzuiVisualStyle();
        return enterDirection == 0 ? YzuiMotion.enterDuration(style)
                : YzuiMotion.switchDuration(style) - YzuiMotion.switchExitDuration(style);
    }

    private static long exitDuration() {
        var style = ClientExternalSettings.getYzuiVisualStyle();
        return exitDirection == 0 ? YzuiMotion.exitDuration(style) : YzuiMotion.switchExitDuration(style);
    }

    private static int subpageDirection(Screen from, Screen to) {
        if (from == null || to == null || from == to || !isEnabled()
                || YzuiBackdrop.isPopup(from) || YzuiBackdrop.isPopup(to)) return 0;
        if (from instanceof PauseScreen pause && pause.showsPauseMenu() && to instanceof YzuiSettingsPage) return 1;
        if (to instanceof PauseScreen pause && pause.showsPauseMenu() && from instanceof YzuiSettingsPage) return -1;
        if (from instanceof YzuiSettingsPage page && to instanceof YzuiSettingsPage)
            return page.settingsParent() == to ? -1 : 1;
        return 0;
    }

    private static boolean switchingPage(Screen screen) {
        return screen != null && (transitionPending ? screen == exitingScreen && exitDirection != 0
                : screen == currentScreen && enterDirection != 0);
    }

    /** 配置在运行中变化时结束遗留切换，并避免当前页面突然重新播放进入动画。 */
    public static void onModeChanged(GuiAnimationMode mode) {
        if (mode != GuiAnimationMode.FULL && transitionPending) {
            finishPendingTransition();
        }
        enterStartedAt = 0L;
        enterDirection = 0;
        lastRenderedScreen = null;
    }

    /**
     * 在 {@code Gui.setScreen} 真正写入字段前拦截页面切换。
     *
     * @return 是否已经接管本次切换，调用方应取消原方法继续执行
     */
    public static boolean interceptScreenChange(Gui gui, Screen newScreen) {
        // 原版必须在清空玩家前完成断线页面切换，不能保留旧容器等待退出动画。
        if (clientLevelTeardownInProgress) return false;
        if (isBackgroundRendering()) return true;
        if (bypassSetScreen) return false;

        Screen oldScreen = gui.screen();
        if (oldScreen == newScreen || oldScreen == null) {
            return false;
        }
        // 基础档也允许菜单与独立子页交接，单独打开和关闭原版暂停菜单的策略保持原样。
        int direction = subpageDirection(oldScreen, newScreen);
        if (!animates(oldScreen) && direction == 0 && !transitionPending) return false;

        // 聊天中收到容器、死亡等原版页面时必须马上交还输入，丢弃尚未提交的关闭动作。
        if (oldScreen instanceof ChatScreen && newScreen != null && !YzuiTheme.isCustomScreen(newScreen)) {
            clearPendingTransition();
            return false;
        }

        // Mod Menu 在 onClose() 中先释放图标纹理再 setScreen，不能继续绘制退出帧。
        // 用类名判断避免统一动画控制器直接链接第三方类；目标页仍正常播放进入动画。
        if (oldScreen.getClass().getName().equals("com.terraformersmc.modmenu.gui.ModsScreen")) {
            DebugLogger.CLIENT.debug(MODULE, "Mod Menu 退出时立即切页，避免访问已释放的图标纹理");
            setScreenImmediately(gui, newScreen);
            return true;
        }

        if (transitionPending) {
            pendingGui = gui;
            pendingScreen = newScreen;
            exitDirection = direction;
            return true;
        }

        // 只有弹窗保留父页面，直接让新卡片进入；普通页面继续完成前一页的退出动画。
        if (YzuiBackdrop.willLayer(oldScreen, newScreen)) return false;

        pendingGui = gui;
        pendingScreen = newScreen;
        exitStartFrame = inputFrame(oldScreen);
        exitDirection = direction;
        exitingScreen = oldScreen;
        exitStartedAt = System.currentTimeMillis();
        transitionPending = true;
        DebugLogger.CLIENT.debug(MODULE, "接管页面切换：{} -> {}", oldScreen.getClass().getSimpleName(), newScreen == null ? "游戏画面" : newScreen.getClass().getSimpleName());
        return true;
    }

    /** 在屏幕字段写入后登记新的页面进入时间。 */
    public static void onScreenChanged(Screen newScreen) {
        boolean returning = YzuiBackdrop.isReturning(currentScreen, newScreen);
        enterDirection = subpageDirection(currentScreen, newScreen);
        YzuiBackdrop.onScreenChanged(currentScreen, newScreen);
        currentScreen = newScreen;
        lastRenderedScreen = null;
        enterStartedAt = returning || enterDirection == 0 && !animates(newScreen) ? 0L : System.currentTimeMillis();
        if (enterStartedAt != 0L) {
            DebugLogger.CLIENT.debug(MODULE, "页面进入动画开始：{}", newScreen.getClass().getSimpleName());
        }
    }

    /** 在每帧 GUI 提取前提交已经完成退出动画的目标页面。 */
    public static void tick() {
        if (!transitionPending) {
            return;
        }
        if (!isEnabled() || exitDirection == 0 && !animates(exitingScreen)) {
            finishPendingTransition();
            return;
        }
        if (progress(exitStartedAt, exitDuration()) >= 1.0F) {
            finishPendingTransition();
        }
    }

    /**
     * 普通页面缩放并上下移动。菜单子页只水平移动，背景与控件布局保持不变。
     */
    public static YzuiMotion.Frame frame(Screen screen) {
        if (isBackgroundRendering()) return YzuiMotion.Frame.IDENTITY;
        var style = ClientExternalSettings.getYzuiVisualStyle();
        if (switchingPage(screen) && isEnabled()) {
            if (transitionPending)
                return YzuiMotion.subpageExit(style, exitDirection < 0, exitStartFrame, progress(exitStartedAt, exitDuration()));
            float phase = progress(enterStartedAt, enterDuration());
            return YzuiMotion.subpage(style, enterDirection < 0, YzuiMotion.SWITCH_OUT + (1 - YzuiMotion.SWITCH_OUT) * phase);
        }
        if (!animates(screen)) return YzuiMotion.Frame.IDENTITY;
        var sample = transitionPending && screen == exitingScreen
                ? YzuiMotion.exit(style, exitStartFrame, progress(exitStartedAt, exitDuration()), screen.height)
                : screen == currentScreen
                ? YzuiMotion.enter(style, progress(enterStartedAt, enterDuration()), screen.height)
                : YzuiMotion.Frame.IDENTITY;
        // 聊天与原版文字采集、输入法、补全点击共用窗口坐标，只过渡透明度。
        return screen instanceof ChatScreen ? new YzuiMotion.Frame(sample.opacity(), 1f, 0f) : sample;
    }

    /**
     * 返回当前页面在进入或退出阶段的可见度，供固定遮罩执行淡入淡出。
     */
    public static float getScreenOpacity() {
        return switchingPage(currentScreen) ? 1f : inputFrame(currentScreen).opacity();
    }

    public static YzuiMotion.Frame sampleFrame(Screen screen) {
        lastRenderedScreen = screen;
        lastRenderedFrame = frame(screen);
        return lastRenderedFrame;
    }

    /** 输入使用刚刚显示的帧，而不是事件处理时重新采样动画，避免低帧率下的命中漂移。 */
    public static YzuiMotion.Frame inputFrame(Screen screen) {
        if (!isEnabled() || !switchingPage(screen) && !animates(screen)) return YzuiMotion.Frame.IDENTITY;
        return screen == lastRenderedScreen ? lastRenderedFrame : frame(screen);
    }

    public static ContentState pushContent(YzuiMotion.Frame frame) {
        ContentState previous = content;
        content = new ContentState(frame, previous.opacity() * frame.opacity(), previous.background());
        return previous;
    }

    public static ContentState suspendContent(boolean background) {
        ContentState previous = content;
        content = new ContentState(YzuiMotion.Frame.IDENTITY, 1f, background || previous.background());
        return previous;
    }

    public static void restoreContent(ContentState previous) { content = previous; }
    public static boolean isBackgroundRendering() { return content.background(); }
    public static float contentOpacity() { return content.opacity(); }
    public static int fadeColor(int color) {
        return (Math.round((color >>> 24) * content.opacity()) << 24) | (color & 0xFFFFFF);
    }

    public static boolean isExiting(Screen screen) { return transitionPending && exitingScreen == screen; }

    /** 主动关闭菜单时取消延迟切换；next 为 null 表示回到游戏，防止旧目标在下一帧重新打开。 */
    public static void setScreenImmediately(Gui gui, @Nullable Screen next) {
        if (isBackgroundRendering()) return;
        clearPendingTransition();
        lastRenderedScreen = null;
        boolean oldBypass = bypassSetScreen;
        bypassSetScreen = true;
        try {
            gui.setScreen(next);
        } finally {
            bypassSetScreen = oldBypass;
        }
    }

    /** 只清理过渡状态，不触发页面初始化或关闭旧容器。 */
    private static void clearPendingTransition() {
        transitionPending = false;
        pendingGui = null;
        pendingScreen = null;
        exitingScreen = null;
        exitStartedAt = 0L;
        exitDirection = 0;
        exitStartFrame = YzuiMotion.Frame.IDENTITY;
    }

    public static void capturePictureOpacity(Object state) {
        if (content.opacity() < 1f) PICTURE_OPACITY.put(state, content.opacity());
        else PICTURE_OPACITY.remove(state);
    }

    public static float pictureOpacity(Object state) { return PICTURE_OPACITY.getOrDefault(state, 1f); }

    /** 完成延迟切换；只在渲染线程调用。 */
    private static void finishPendingTransition() {
        if (!transitionPending || pendingGui == null) {
            return;
        }

        Gui gui = pendingGui;
        Screen next = pendingScreen;
        clearPendingTransition();

        boolean oldBypass = bypassSetScreen;
        bypassSetScreen = true;
        try {
            gui.setScreen(next);
        } finally {
            bypassSetScreen = oldBypass;
        }
    }

    private static float progress(long startedAt, long durationMs) {
        if (startedAt <= 0L) {
            return 1.0F;
        }
        return YzuiMotion.progress(System.currentTimeMillis() - startedAt, durationMs);
    }
}
