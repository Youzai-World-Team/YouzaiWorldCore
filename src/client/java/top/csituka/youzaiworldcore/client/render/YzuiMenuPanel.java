package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 菜单专用的单层半透明表面，不叠加阴影或模糊游戏画面。 */
public final class YzuiMenuPanel {
    private YzuiMenuPanel() { }

    public static float opacity() { return YzuiTheme.frosted() ? 0.70f : 0.74f; }

    /** 悬停色会改变底色，按当前表面与最不利的世界底色重新保证文字对比度。 */
    public static int textOn(int color, int surface) {
        int world = YzuiPalette.luminance(YzuiTheme.palette().surface()) < 0.18 ? 0xFFFFFF : 0;
        return YzuiPalette.readable(color, YzuiPalette.composite(surface, world, opacity()));
    }

    public static void card(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        RoundedRect.fill(g, x, y, width, height, 16,
                YzuiTheme.alpha(YzuiTheme.palette().surface(), opacity()));
    }
}
