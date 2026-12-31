package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** 弹窗只负责高层表面、内容间距和右对齐操作区，遮罩与动画由拥有者统一绘制。 */
public record YzuiDialog(int x, int y, int width, int height) {
    public static final int PADDING = 12;
    public static final int ACTION_HEIGHT = 22;
    public static final int GAP = 4;
    public static final int BODY_TOP = 30;
    public static final int FOOTER = PADDING * 2 + ACTION_HEIGHT;

    /** 对应参考项目 560 设计单位的正文弹窗上限。 */
    public static int widthFor(int screenWidth) {
        return Math.max(1, Math.min(280, screenWidth - 2 * PADDING));
    }

    /** 正文按换行高度收缩，滚动内容由调用方按实际可用高度裁切。 */
    public static YzuiDialog fit(int screenWidth, int screenHeight, int bodyHeight) {
        int w = widthFor(screenWidth);
        int h = Math.min(Math.max(1, screenHeight - 2 * PADDING), BODY_TOP + Math.max(16, bodyHeight) + FOOTER);
        return new YzuiDialog((screenWidth - w) / 2, (screenHeight - h) / 2, w, h);
    }

    /** 按本地化消息所需的实际行数排版。 */
    public static YzuiDialog message(int screenWidth, int screenHeight, Font font, Component body) {
        int lines = font.split(body, Math.max(1, widthFor(screenWidth) - 2 * PADDING)).size();
        return fit(screenWidth, screenHeight, lines * (font.lineHeight + 2));
    }

    public int left() { return x + PADDING; }
    public int innerWidth() { return Math.max(1, width - 2 * PADDING); }
    public int bodyY() { return y + BODY_TOP; }
    public int bodyHeight() { return Math.max(1, height - BODY_TOP - FOOTER); }
    public int actionY() { return y + height - PADDING - ACTION_HEIGHT; }
    public int actionWidth() { return Math.max(1, Math.min(92, (innerWidth() - GAP) / 2)); }
    public int actionX(int fromRight) { return x + width - PADDING - actionWidth() - fromRight * (actionWidth() + GAP); }

    /** 只绘制弹窗本体，供地图、邮件等自排版弹层复用。 */
    public static void surface(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        RoundedRect.fill(g, x, y, width, height, 14, YzuiTheme.alpha(YzuiTheme.surfaceHigh(), 1f));
    }

    /** 普通消息弹窗，标题与正文分别使用主、次文字色。 */
    public void draw(GuiGraphicsExtractor g, Font font, Component title, Component body) {
        draw(g, font, title, body, innerWidth(), Math.max(1, bodyHeight() / (font.lineHeight + 2)));
    }

    /** 表单与普通消息共用弹窗表面，标题行给关闭按钮留位，说明最多两行。 */
    public void drawForm(GuiGraphicsExtractor g, Font font, Component title, Component description) {
        draw(g, font, title, description, innerWidth() - 28, 2);
    }

    private void draw(GuiGraphicsExtractor g, Font font, Component title, Component body, int titleWidth, int lines) {
        surface(g, x, y, width, height);
        YzuiTheme.label(g, font, title, left(), y + PADDING, titleWidth, YzuiTheme.text(), false);
        YzuiTheme.wrapped(g, font, body, left(), bodyY(), innerWidth(), lines, YzuiTheme.textMuted());
    }
}
