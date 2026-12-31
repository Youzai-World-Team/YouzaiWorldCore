package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.ClientNotice;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;

/** 邮件操作成功与加载进度在页内短暂显示，失败通过原版通知队列反馈。 */
@SuppressWarnings("null")
public final class MailToast {

    private static final long HOLD_MS = 3000L;
    private static final long FADE_IN_MS = 150L;
    private static final long FADE_OUT_MS = 400L;

    private static String message = "";
    private static long shownAt = -1L;

    private MailToast() {
    }

    /**
     * 显示一条提示。
     *
     * @param text      提示文本（空白则忽略）
     * @param isSuccess 成功或进行中的状态为 true，失败为 false
     */
    public static void show(String text, boolean isSuccess) {
        if (text == null || text.isBlank()) {
            return;
        }
        if (!isSuccess) {
            clear();
            ClientNotice.MAIL.show(text);
            return;
        }
        message = text;
        shownAt = System.currentTimeMillis();
    }

    /** 立即清除当前提示（切换界面时调用，避免残留）。 */
    public static void clear() {
        shownAt = -1L;
        message = "";
    }

    /** 当前是否有任意邮件界面处于打开状态（决定反馈走提示条还是聊天栏）。 */
    public static boolean isMailScreenOpen() {
        var screen = Minecraft.getInstance().gui.screen();
        return screen instanceof MenuScreen menu && menu.isMailOpen()
                || screen instanceof MailScreen
                || screen instanceof MailSentScreen
                || screen instanceof MailComposeScreen;
    }

    /**
     * 在设计空间坐标系内绘制提示条（由各邮件界面在缩放矩阵内调用）。
     *
     * @param graphics    绘制上下文
     * @param font        字体
     * @param designWidth 设计空间宽度，用于水平居中
     */
    public static void render(GuiGraphicsExtractor graphics, Font font, int designWidth) {
        float alpha = currentAlpha();
        if (alpha <= 0.01f) {
            return;
        }

        int textWidth = font.width(message);
        int boxWidth = Math.min(designWidth - 24, Math.max(160, textWidth + 46));
        var lines = font.split(net.minecraft.network.chat.Component.literal(message), boxWidth - 48);
        int boxHeight = 16 + Math.min(3, lines.size()) * 11;
        int x = (designWidth - boxWidth) / 2;
        int y = 12;

        int accent = MailUi.green();
        YzuiTheme.hudTextCard(graphics, x, y, boxWidth, boxHeight, alpha);
        MailUi.roundedRect(graphics, x, y, 4, boxHeight, 2, withAlpha(accent, alpha));
        MdiIcon.CHECK_CIRCLE.renderCentered(graphics, x + 7, y, 24, boxHeight,
                withAlpha(accent, alpha));
        for (int row = 0; row < Math.min(3, lines.size()); row++) {
            graphics.text(font, lines.get(row), x + 32, y + 8 + row * 11, withAlpha(YzuiTheme.text(), alpha), false);
        }
    }

    /** 按「淡入 / 停留 / 淡出」三段计算当前透明度。 */
    private static float currentAlpha() {
        if (shownAt < 0 || message.isBlank()) {
            return 0f;
        }
        long elapsed = System.currentTimeMillis() - shownAt;
        if (elapsed < 0) {
            return 0f;
        }
        if (!GuiAnimationController.isEnabled()) {
            if (elapsed < HOLD_MS) {
                return 1.0f;
            }
            shownAt = -1L;
            return 0.0f;
        }
        if (elapsed < FADE_IN_MS) {
            return elapsed / (float) FADE_IN_MS;
        }
        if (elapsed < FADE_IN_MS + HOLD_MS) {
            return 1f;
        }
        long fadeElapsed = elapsed - FADE_IN_MS - HOLD_MS;
        if (fadeElapsed >= FADE_OUT_MS) {
            shownAt = -1L;
            return 0f;
        }
        return 1f - fadeElapsed / (float) FADE_OUT_MS;
    }

    private static int withAlpha(int argb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round((argb >>> 24) * alpha)));
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
