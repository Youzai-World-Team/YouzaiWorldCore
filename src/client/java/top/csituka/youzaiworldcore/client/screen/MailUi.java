package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.RoundedRect;

/**
 * 邮件界面的共享视觉常量与绘制工具。
 */
@SuppressWarnings("null")
final class MailUi {

    static int pageBackground() { return YzuiTheme.surface(); }
    static int panelBackground() { return YzuiTheme.alpha(YzuiTheme.palette().surfaceLow(), 0.18f); }
    static int panelHeader() { return YzuiTheme.surfaceLow(); }
    static int rowSelected() { return YzuiTheme.primaryContainer(); }
    static int rowHovered() { return YzuiTheme.surfaceHigh(); }
    static int rowAlternate() { return YzuiTheme.surfaceLow(); }
    static int inputBackground() { return YzuiTheme.slot(); }
    static int divider() { return YzuiTheme.outlineVariant(); }
    static int textPrimary() { return YzuiTheme.text(); }
    static int textSecondary() { return YzuiTheme.textMuted(); }
    static int textMuted() { return YzuiTheme.textMuted(); }
    static int green() { return YzuiTheme.success(); }
    static int yellow() { return YzuiTheme.warning(); }
    static int red() { return YzuiTheme.error(); }
    static int orange() { return YzuiTheme.warning(); }

    // 每页独立保存近期按压。固定按钮按矩形匹配，滚动行按内容标识匹配。
    private final java.util.SequencedMap<Object, Object> presses = new java.util.LinkedHashMap<>();

    boolean press(Rect rect, double mouseX, double mouseY) {
        if (!rect.contains(mouseX, mouseY)) return false;
        press(rect, rect, mouseX, mouseY);
        return true;
    }

    void press(Object id, Rect rect, double mouseX, double mouseY) {
        Object key = presses.computeIfAbsent(id, ignored -> new Object());
        presses.putLast(id, key);
        if (presses.size() > 8) presses.pollFirstEntry();
        YzuiRipple.press(key, mouseX - rect.x(), mouseY - rect.y(), rect.width(), rect.height());
    }

    void rowWave(GuiGraphicsExtractor g, Object id, Rect rect) {
        Object key = presses.get(id);
        if (key != null) YzuiRipple.draw(g, key, rect.x(), rect.y(), rect.width(), rect.height(), 0, 0, textPrimary(), 1f);
    }

    void wave(GuiGraphicsExtractor g, Rect rect, int top, int bottom, int foreground) {
        Object key = presses.get(rect);
        if (key != null) YzuiRipple.draw(g, key, rect.x(), rect.y(), rect.width(), rect.height(), top, bottom, foreground, 1f);
    }

    static void drawPage(GuiGraphicsExtractor graphics, Rect page) {
        YzuiMenuPanel.card(graphics, page.x(), page.y(), page.width(), page.height());
    }

    /** 在当前视口内计算页面边界，排版由各页面按可用宽高调整。 */
    static Rect centeredPage(int maxWidth, int maxHeight, int canvasWidth, int canvasHeight) {
        int pageWidth = Math.min(maxWidth, canvasWidth - 28);
        int pageHeight = Math.min(maxHeight, canvasHeight - 28);
        return new Rect((canvasWidth - pageWidth) / 2, (canvasHeight - pageHeight) / 2, pageWidth, pageHeight);
    }

    /** 通过共用轮廓一次绘制，避免半透明背景重复混合。 */
    static void roundedRect(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int color) {
        RoundedRect.fill(graphics, x, y, width, height, radius, color);
    }

    void button(GuiGraphicsExtractor graphics, Font font, Rect rect, String label,
                       int background, int textColor, boolean hovered, boolean enabled) {
        int color = enabled ? background : YzuiTheme.surfaceHigh();
        int foreground = enabled ? textColor : textMuted();
        if (hovered && enabled) color = YzuiTheme.mix(color, foreground, 0.08f);
        boolean filled = enabled && (background & 0xFFFFFF) == (YzuiTheme.primary() & 0xFFFFFF);
        int radius = Math.min(10, rect.height() / 2);
        RoundedRect.fill(graphics, rect.x(), rect.y(), rect.width(), rect.height(), radius,
                YzuiTheme.multiplyAlpha(color, filled ? 1f : YzuiTheme.visualStyle().controlOpacity()));
        if (YzuiTheme.light() && enabled && !filled) {
            YzuiTheme.border(graphics, rect.x(), rect.y(), rect.width(), rect.height(), radius,
                    hovered ? YzuiTheme.primary() : YzuiTheme.controlOutline());
        } else if (hovered && enabled) {
            YzuiTheme.border(graphics, rect.x(), rect.y(), rect.width(), rect.height(), radius,
                    YzuiTheme.alpha(filled ? YzuiTheme.onPrimary() : YzuiTheme.primary(), 0.32f));
        }
        if (enabled) wave(graphics, rect, radius, radius, foreground);
        YzuiTheme.label(graphics, font, Component.literal(label), rect.x() + 8,
                rect.y() + (rect.height() - font.lineHeight) / 2, rect.width() - 16, foreground, true);
    }

    /** 将文本裁剪为指定宽度并追加省略号。 */
    static String ellipsize(Font font, String text, int maxWidth) {
        String value = text == null || text.isBlank() ? "-" : text;
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String suffix = "...";
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width(suffix))) + suffix;
    }

    static void centeredText(GuiGraphicsExtractor graphics, Font font, Component text, Rect rect, int color) {
        int x = rect.x() + (rect.width() - font.width(text)) / 2;
        int y = rect.y() + (rect.height() - font.lineHeight) / 2;
        graphics.text(font, text, x, y, color, false);
    }

    /** 绘制 YZUI 风格圆角输入框背景。 */
    static void yzuiInputBackground(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                    boolean enabled) {
        YzuiTheme.field(graphics, x, y, width, height, false, enabled, enabled ? 1f : 0.65f);
    }

    record Rect(int x, int y, int width, int height) {
        int right() {
            return x + width;
        }

        int bottom() {
            return y + height;
        }

        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < right() && mouseY >= y && mouseY < bottom();
        }
    }
}
