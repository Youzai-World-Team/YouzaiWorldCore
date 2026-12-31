package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 从独立发布页或已发送页返回的信箱。收件操作与 Shift+F 子页共用。 */
@SuppressWarnings("null")
public class MailScreen extends MailBaseScreen {
    private static final String MODULE = "MailScreen";
    private final MailUi actions = new MailUi();
    private final MailInbox inbox = new MailInbox(viewport);

    private boolean compact() {
        return pageRect.width() < 700 || pageRect.height() < 360;
    }

    private int padding() {
        return compact() ? 12 : 34;
    }

    private MailUi.Rect pageRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect composeRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect sentRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect backRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect closeRect = new MailUi.Rect(0, 0, 0, 0);

    public MailScreen() {
        this(null);
    }

    public MailScreen(net.minecraft.client.gui.screens.Screen parent) {
        super(Component.translatable("youzaiworldcore.message.gui.mail.title"), parent);
    }

    @Override
    protected void init() {
        super.init();
        MailInbox.request();
    }

    @Override
    protected void renderMailContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        pageRect = MailUi.centeredPage(822, 464, viewport.width(), viewport.height());
        MailUi.drawPage(graphics, pageRect);
        renderHeader(graphics, mouseX, mouseY);
        int top = pageRect.y() + 74;
        inbox.render(graphics, pageRect.x() + padding(), top, pageRect.width() - 2 * padding(),
                pageRect.bottom() - top - (compact() ? 9 : 23), compact(), mouseX, mouseY);
        renderWidgets(graphics, mouseX, mouseY, partialTick);
    }

    private void renderHeader(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int titleX = pageRect.x() + padding();
        int titleY = pageRect.y() + (compact() ? 16 : 34);
        MdiIcon.MAIL.render(graphics, titleX, titleY, 14, MailUi.textPrimary());

        graphics.pose().pushMatrix();
        graphics.pose().scale(1.45f, 1.45f);
        graphics.text(font, "邮件", (int) ((titleX + 28) / 1.45f), (int) (titleY / 1.45f),
                MailUi.textPrimary(), false);
        graphics.pose().popMatrix();

        int unread = MailClientState.unreadCount;
        if (unread > 0) {
            int badgeX = titleX + 102;
            graphics.fill(badgeX, titleY + 5, badgeX + 8, titleY + 13, MailUi.red());
            graphics.text(font, String.valueOf(unread), badgeX + 12, titleY + 4, MailUi.red(), false);
        }

        // ===== 右上角操作区：[发布邮件] [已发送] [返回] [关闭] =====
        int buttonY = pageRect.y() + (compact() ? 42 : 34);
        closeRect = new MailUi.Rect(pageRect.right() - padding() - 46, buttonY, 46, 22);
        backRect = new MailUi.Rect(closeRect.x() - 54, buttonY, 46, 22);
        actions.button(graphics, font, backRect, compact() && inbox.showingDetail() ? "列表" : "返回", YzuiTheme.primaryContainer(),
                YzuiTheme.onPrimaryContainer(),
                backRect.contains(mouseX, mouseY), true);
        actions.button(graphics, font, closeRect, "关闭", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                closeRect.contains(mouseX, mouseY), true);

        if (MailClientState.canSend) {
            sentRect = new MailUi.Rect(backRect.x() - 64, buttonY, 56, 22);
            composeRect = new MailUi.Rect(sentRect.x() - 72, buttonY, 64, 22);
            actions.button(graphics, font, composeRect, "发布邮件", YzuiTheme.primaryContainer(),
                    YzuiTheme.onPrimaryContainer(),
                    composeRect.contains(mouseX, mouseY), true);
            actions.button(graphics, font, sentRect, "已发送", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                    sentRect.contains(mouseX, mouseY), true);
        } else {
            composeRect = new MailUi.Rect(0, 0, 0, 0);
            sentRect = new MailUi.Rect(0, 0, 0, 0);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (isExiting())
            return true;
        double mouseX = viewport.toDesignX(event.x());
        double mouseY = viewport.toDesignY(event.y());

        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT)
            return inbox.click(mouseX, mouseY, event.button());
        if (actions.press(backRect, mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (actions.press(closeRect, mouseX, mouseY)) {
            closeToGame();
            return true;
        }
        if (MailClientState.canSend && actions.press(composeRect, mouseX, mouseY)) {
            MailNavigationRequests.compose(this);
            DebugLogger.CLIENT.debug(MODULE, "请求打开发布邮件页面");
            return true;
        }
        if (MailClientState.canSend && actions.press(sentRect, mouseX, mouseY)) {
            MailNavigationRequests.sent(this);
            DebugLogger.CLIENT.debug(MODULE, "请求打开已发送邮件页面");
            return true;
        }

        return inbox.click(mouseX, mouseY, event.button()) || super.mouseClicked(event, isActuallyClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return isExiting() || inbox.scroll(viewport.toDesignX(mouseX), viewport.toDesignY(mouseY), scrollY);
    }

    @Override
    public void onClose() {
        if (!inbox.backToList())
            super.onClose();
    }
}
