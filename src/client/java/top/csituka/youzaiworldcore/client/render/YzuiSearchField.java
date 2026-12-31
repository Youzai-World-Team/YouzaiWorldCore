package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 工具栏搜索框共用轮廓和操作槽；极窄布局优先保证文字与清除操作。 */
public final class YzuiSearchField {
    private YzuiSearchField() { }

    /** 图标和清除键与输入行等高，正文在两槽之间滚动。 */
    public static int leading(int width, int height) {
        return width < 2 * height + 12 ? 5 : height;
    }

    public static int trailing(int width, int height) {
        return Math.min(height, Math.max(4, width / 3));
    }

    public static boolean overClear(int x, int y, int width, int height, double mx, double my) {
        return mx >= x + width - trailing(width, height) && mx < x + width && my >= y && my < y + height;
    }

    /** 外部模组已自行布局正文时，仅替换底板，保留其原有搜索图标和操作。 */
    public static void surface(GuiGraphicsExtractor g, int x, int y, int w, int h, float hover,
            boolean focused, boolean enabled, float alpha) {
        surface(g, x, y, w, h, h / 2f, hover, focused, enabled, alpha);
    }

    private static void surface(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, float hover,
            boolean focused, boolean enabled, float alpha) {
        int color = YzuiTheme.mix(YzuiTheme.surfaceHigh(), YzuiTheme.text(), enabled ? hover * 0.08f : 0);
        RoundedRect.panel(g, x, y, w, h, radius, radius, 0, YzuiTheme.alpha(color, alpha * (enabled ? 1f : 0.45f)));
        if (focused && enabled)
            RoundedRect.panel(g, x, y, w, h, radius, radius, 1, YzuiTheme.alpha(YzuiTheme.primary(), alpha));
    }

    /** 放大镜与清除图标使用同一主题色，清除按钮只在有内容时显示。 */
    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, float hover,
            boolean focused, boolean enabled, float alpha, boolean filled, boolean clearHover) {
        surface(g, x, y, w, h, radius, hover, focused, enabled, alpha);
        int ink = YzuiTheme.alpha(YzuiTheme.textMuted(), alpha * (enabled ? 1f : 0.45f));
        if (leading(w, h) == h)
            MdiIcon.SEARCH.renderCentered(g, x, y, h, h, ink);
        if (!filled) return;
        int slot = trailing(w, h), cx = x + w - slot / 2, cy = y + h / 2;
        if (clearHover && enabled)
            RoundedRect.pill(g, cx - slot / 2f + 2, cy - slot / 2f + 2, slot - 4, slot - 4,
                    YzuiTheme.alpha(YzuiTheme.text(), 0.10f * alpha));
        MdiIcon.CLOSE.renderCentered(g, x + w - slot, y, slot, h, ink);
    }
}
