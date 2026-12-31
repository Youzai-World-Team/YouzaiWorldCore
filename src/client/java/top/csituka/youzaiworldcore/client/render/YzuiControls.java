package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 对应 picpony-front 的 ToggleSwitch 与 CheckGlyph。标准控件用两个前端设计单位对应一个 GUI 单位。 */
public final class YzuiControls {
    /** 与前端 disabled-content 一致，文字、图标和控件整体降低不透明度。 */
    public static final float DISABLED_OPACITY = 0.38f;

    private static final MdiIcon SWITCH_CHECK = MdiIcon.of("check-bold");

    private YzuiControls() {}

    /** 只给键盘导航绘制焦点环，点击后的控件焦点不会留下亮边。 */
    public static boolean keyboardFocus(boolean focused) {
        return focused && Minecraft.getInstance().getLastInputType().isKeyboard();
    }

    /** 勾选状态使用统一字形，避免在小尺寸下出现两笔重叠。 */
    public static void check(GuiGraphicsExtractor g, float cx, float cy, float size, int color) {
        MdiIcon.CHECK.renderAt(g, cx, cy, size, 0, color);
    }

    /** 在给定区域内居中缩放，滑块中心从第 16 移至第 36 个设计单位。 */
    public static void toggle(GuiGraphicsExtractor g, float cx, float cy, float width, float height,
            float progress, boolean hovered, boolean focused, float opacity) {
        float u = Math.min(0.5f, Math.min(width / 52f, height / 32f));
        if (u <= 0 || opacity <= 0)
            return;
        boolean focus = keyboardFocus(focused);
        boolean down = hovered && Minecraft.getInstance().mouseHandler.isLeftPressed();
        int primary = YzuiTheme.primary();
        int ink = YzuiTheme.mix(primary, YzuiTheme.text(), 0.12f);
        int rim = YzuiTheme.mix(YzuiTheme.outline(), ink, progress);
        int fill = YzuiTheme.mix(YzuiTheme.surfaceHigh(), primary, progress);
        int thumb = YzuiTheme.mix(hovered ? YzuiTheme.textMuted() : YzuiTheme.outline(), YzuiTheme.onPrimary(), progress);
        float x = cx - 26 * u, y = cy - 16 * u;
        float tx = cx + (20 * progress - 10) * u;
        if (focus)
            RoundedRect.panel(g, x - 4 * u, y - 4 * u, 60 * u, 40 * u, 20 * u, 20 * u,
                    2 * u, YzuiTheme.alpha(primary, opacity));
        RoundedRect.pill(g, x, y, 52 * u, 32 * u, YzuiTheme.alpha(fill, opacity));
        RoundedRect.panel(g, x, y, 52 * u, 32 * u, 16 * u, 16 * u, 2 * u, YzuiTheme.alpha(rim, opacity));
        if (hovered || focus) {
            int tint = YzuiTheme.mix(YzuiTheme.text(), ink, progress);
            RoundedRect.pill(g, tx - 20 * u, cy - 20 * u, 40 * u, 40 * u,
                    YzuiTheme.alpha(tint, opacity * (down || focus ? 0.10f : 0.08f)));
        }
        float r = (down ? 14 : 8 + 4 * progress) * u;
        RoundedRect.pill(g, tx - r, cy - r, 2 * r, 2 * r, YzuiTheme.alpha(thumb, opacity));
        if (progress > 0) {
            // 前端的 16 dp 图标槽内，勾的实际宽度为 12 dp。MDI 粗勾在 24 格中宽约 19，
            // 墨迹中心为 (12.25, 12.66)。只随滑块移动和淡入淡出，按压时不跟着圆盘放大。
            float size = 16 * u * (18f / 19f);
            SWITCH_CHECK.renderAt(g, tx - size * 0.25f / 24, cy - size * 0.66f / 24, size, 0,
                    YzuiTheme.alpha(primary, opacity * progress));
        }
    }
}
