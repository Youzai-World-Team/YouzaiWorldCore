package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.screen.YzuiPopupScreen;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;

/** 绘制世界/原版全景图以及弹窗后面的页面，不重建父页面，也不转发父页面的输入。 */
public final class YzuiBackdrop {
    private static final YzuiLayerHistory<Screen> HISTORY = new YzuiLayerHistory<>();
    private static Object scene;

    private YzuiBackdrop() { }

    /** 世界卸载开始时释放所有旧页面，不能在断线进度页背后继续绘制容器或玩家预览。 */
    public static void clearHistory() {
        HISTORY.clear();
        scene = null;
    }

    /** 只为明确声明的弹窗保留父页面，不能按自定义屏幕或类名推断。 */
    public static boolean isPopup(Screen screen) {
        return screen instanceof YzuiPopupScreen popup && popup.isPopup();
    }

    public static boolean isReturning(Screen previous, Screen next) {
        return next != null && HISTORY.parents(previous).stream()
                .anyMatch(parent -> parent == next);
    }

    public static boolean willLayer(Screen previous, Screen next) {
        return previous != null && previous != next && isPopup(next) && !isReturning(previous, next);
    }

    public static Screen parent(Screen screen) { return HISTORY.parent(screen); }

    public static void onScreenChanged(Screen previous, Screen next) {
        Object nextScene = Minecraft.getInstance().level;
        if (scene != nextScene) {
            HISTORY.clear();
            previous = null;
            scene = nextScene;
        }
        // 默认按窗口实例保留嵌套关系。相互替换的表单不能把旧输入留在背景里。
        HISTORY.change(previous, next, isPopup(next), (first, second) ->
                first instanceof YzuiPopupScreen parent && second instanceof YzuiPopupScreen popup
                        && popup.replacesPopup(parent));
    }

    /** 调用方已经恢复物理 GUI 坐标；遮罩和全景图不参与卡片的位移与缩放。 */
    public static void render(GuiGraphicsExtractor g, Screen screen, float partialTick) {
        // 父页面只绘制内容；其背景请求可能指向当前弹窗，重新遍历父层会递归绘制自身。
        if (GuiAnimationController.isBackgroundRendering()) return;

        Minecraft client = Minecraft.getInstance();
        if (scene != client.level) {
            HISTORY.clear();
            scene = client.level;
        }
        if (client.level == null) {
            client.gameRenderer.panorama().extractRenderState(g, g.guiWidth(), g.guiHeight());
        }
        if (isPopup(screen)) {
            for (Screen parent : HISTORY.parents(screen)) {
                if (parent.width <= 0 || parent.height <= 0) continue;
                if (client.player == null && parent instanceof AbstractContainerScreen<?>) continue;
                renderParent(g, parent, partialTick);
            }
        }
        g.nextStratum();
        boolean settings = YzuiTheme.settingsOverlay(screen);
        boolean menu = !settings && !isPopup(screen) && screen instanceof YzuiMenuScreen page && page.usesMenuOverlay();
        if (!menu && YzuiTheme.frosted()) g.blurBeforeThisStratum();
        int color = settings ? YzuiTheme.settingsScrim() : menu ? 0x0C0B1912 : YzuiTheme.scrim();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), YzuiTheme.multiplyAlpha(color, GuiAnimationController.getScreenOpacity()));
    }

    private static void renderParent(GuiGraphicsExtractor g, Screen parent, float partialTick) {
        int width = g.guiWidth(), height = g.guiHeight();
        float scale = Math.min(width / (float) parent.width, height / (float) parent.height);
        g.nextStratum();
        // 弹窗只重绘父页内容，先恢复设置页自己的遮罩，不跟随弹窗淡入淡出。
        if (YzuiTheme.settingsOverlay(parent))
            g.fill(0, 0, width, height, YzuiTheme.settingsScrim());
        g.pose().pushMatrix();
        g.pose().translate((width - parent.width * scale) / 2f, (height - parent.height * scale) / 2f);
        g.pose().scale(scale, scale);
        Screen previousViewport = YzuiViewport.beginRendering(parent);
        var previousContent = GuiAnimationController.suspendContent(true);
        try {
            YzuiTheme.screenCard(g, parent);
            parent.extractRenderState(g, -10000, -10000, partialTick);
        } finally {
            GuiAnimationController.restoreContent(previousContent);
            YzuiViewport.beginRendering(previousViewport);
            g.pose().popMatrix();
        }
    }
}
