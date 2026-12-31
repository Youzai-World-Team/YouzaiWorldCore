package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;

/** 原版通知的 MD3 外观。尺寸、排版和队列全部沿用各类 Toast 的计算结果。 */
public final class YzuiToast {
    private YzuiToast() {}

    /** 只填充圆角表面，上下各留一像素用于分隔相邻通知。 */
    public static void card(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        RoundedRect.fill(g, x, y + 1, width, height - 2, 10, YzuiTheme.palette().surface());
    }

    /** 原版标题使用彩色前景，普通正文为黑白。保留长成就的淡入淡出和富文本自身的颜色。 */
    public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence line, int x, int y, int color) {
        var palette = YzuiTheme.palette();
        int rgb = color & 0xFFFFFF;
        int foreground = rgb == 0 || rgb == 0xFFFFFF ? palette.text() : palette.primary();
        g.text(font, YzuiTheme.readableText(line, foreground, palette.surface()), x, y,
                (color & 0xFF000000) | (foreground & 0xFFFFFF), false);
    }

    /** 教程进度沿用原版的平滑值和前进、回退两种状态。 */
    public static void progress(GuiGraphicsExtractor g, int width, int height, float value, boolean decreasing) {
        var palette = YzuiTheme.palette();
        int length = width - 20;
        YzuiTheme.hudProgress(g, 10, height - 5, length, 2, length * value,
                palette.surfaceHigh(), decreasing ? palette.error() : palette.primary());
    }
}
