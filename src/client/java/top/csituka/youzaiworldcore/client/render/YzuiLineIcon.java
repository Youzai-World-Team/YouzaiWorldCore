package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 16×16 设计网格上的 1 像素线条描边，全屏地图按钮与传送确认条共用同一套笔画，
 * 调用方负责用 {@code pose().scale} 把网格放大到实际图标尺寸。
 */
public final class YzuiLineIcon {

    private YzuiLineIcon() {
    }

    public static void line(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        if (x1 == x2 || y1 == y2) {
            g.fill(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2) + 1, Math.max(y1, y2) + 1, color);
            return;
        }
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            int x = steps == 0 ? x1 : x1 + Math.round((x2 - x1) * (float) i / steps);
            int y = steps == 0 ? y1 : y1 + Math.round((y2 - y1) * (float) i / steps);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    public static void circle(GuiGraphicsExtractor g, int x, int y, int radius, int color) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16, b = (i + 1) * Math.PI / 16;
            line(g, x + (int) Math.round(Math.cos(a) * radius), y + (int) Math.round(Math.sin(a) * radius),
                    x + (int) Math.round(Math.cos(b) * radius), y + (int) Math.round(Math.sin(b) * radius), color);
        }
    }
}
