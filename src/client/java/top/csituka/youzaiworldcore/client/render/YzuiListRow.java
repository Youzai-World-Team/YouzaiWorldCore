package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 设置列表和主菜单共用的分组行：组外大圆角，行间小圆角。 */
public record YzuiListRow(int topLeft, int topRight, int bottomLeft, int bottomRight) {
    public static final int GAP = 1;
    public static final int PADDING = 8;
    public static final int MIN_HEIGHT = 36;
    private static final int OUTER = 8, INNER = 2;
    // 长列表逐帧绘制时复用四种纵向轮廓。
    private static final YzuiListRow SINGLE = cell(true, true, true, true);
    private static final YzuiListRow FIRST = cell(true, false, true, true);
    private static final YzuiListRow LAST = cell(false, true, true, true);
    private static final YzuiListRow MIDDLE = cell(false, false, true, true);

    /** 只有同时位于两条外边缘的角才使用大圆角。 */
    public static YzuiListRow cell(boolean top, boolean bottom, boolean left, boolean right) {
        return new YzuiListRow(radius(top && left), radius(top && right), radius(bottom && left), radius(bottom && right));
    }

    /** 单排操作栏，首尾朝外，中间保留小圆角。 */
    public static YzuiListRow horizontal(boolean first, boolean last) {
        return cell(true, true, first, last);
    }

    /** 纵向分组的首行和末行与设置列表共用轮廓。 */
    public static YzuiListRow vertical(boolean first, boolean last) {
        return first ? (last ? SINGLE : FIRST) : (last ? LAST : MIDDLE);
    }

    /** 状态层与实际列表行共用边缘轮廓。 */
    public static int radius(boolean outer) { return outer ? OUTER : INNER; }

    /** 高度只包含本行，绘制和点击区域均不包含行间空隙。 */
    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean first, boolean last,
            float hover, boolean focused, float opacity) {
        vertical(first, last).draw(g, x, y, w, h, hover, focused, opacity);
    }

    /** 背景和焦点共用本格的四角。 */
    public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float hover, boolean focused, float opacity) {
        draw(g, x, y, w, h, hover, focused, false, opacity);
    }

    /** 选中行使用主题强调底色，键盘焦点仍独立描边。 */
    public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float hover, boolean focused,
            boolean selected, float opacity) {
        int surface = selected ? YzuiTheme.primaryContainer() : YzuiTheme.surfaceLow();
        int fill = YzuiTheme.mix(surface, YzuiTheme.text(), focused ? 0.10f : hover * 0.08f);
        RoundedRect.panel(g, x, y, w, h, topLeft, topRight, bottomLeft, bottomRight, 0, YzuiTheme.alpha(fill, opacity));
        if (focused)
            RoundedRect.panel(g, x, y, w, h, topLeft, topRight, bottomLeft, bottomRight, 1,
                    YzuiTheme.alpha(YzuiTheme.primary(), opacity));
    }
}
