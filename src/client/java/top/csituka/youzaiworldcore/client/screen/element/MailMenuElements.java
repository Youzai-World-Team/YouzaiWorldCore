package top.csituka.youzaiworldcore.client.screen.element;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.screen.MailInbox;
import top.csituka.youzaiworldcore.client.screen.MailNavigationRequests;
import top.csituka.youzaiworldcore.client.screen.MailToast;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** Shift+F 收件箱。菜单管理标题和返回栈，发布与已发送页返回同一个收件箱。 */
@SuppressWarnings("null")
public final class MailMenuElements implements MenuElementGroup {
    private static final int MAX_WIDTH = 680;
    private static final int MAX_HEIGHT = 412;
    private final MailInbox inbox = new MailInbox();

    @Override public boolean isRoot() { return false; }
    @Override public String getTitleText() { return I18n.get("screen.youzaiworldcore.navigation.mail"); }

    @Override
    public String getSubtitleText() {
        return MailClientState.unreadCount > 0
                ? I18n.get("screen.youzaiworldcore.home.mail_pending", MailClientState.unreadCount)
                : I18n.get("screen.youzaiworldcore.home.mail_clear");
    }

    @Override
    public void onShown() {
        MailInbox.request();
    }

    @Override
    public void onHidden(MenuScreen screen) {
        MailNavigationRequests.cancel(screen);
        MailToast.clear();
    }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        var layout = new MenuLayout(width, height);
        int top = layout.centeredTop(MAX_HEIGHT);
        int right = layout.left(MAX_WIDTH) + layout.contentWidth(MAX_WIDTH);
        // 最小逻辑视口宽 480，左侧为三个分类保留 231 个单位。
        int buttonWidth = Math.min(104, (layout.contentWidth(MAX_WIDTH) - 248) / 2);
        return List.of(new TransparentButton(right - 2 * buttonWidth - 8, top, buttonWidth, 24,
                        Component.translatable("youzaiworldcore.message.gui.mail.compose.title"),
                        () -> MailNavigationRequests.compose(screen)),
                new TransparentButton(right - buttonWidth, top, buttonWidth, 24,
                        Component.translatable("youzaiworldcore.message.gui.mail.sent.title"),
                        () -> MailNavigationRequests.sent(screen)));
    }

    @Override
    public void updateButtons(List<AbstractWidget> buttons) {
        for (AbstractWidget button : buttons)
            button.visible = button.active = MailClientState.canSend;
    }

    @Override
    public void renderCustomContent(GuiGraphicsExtractor graphics, int width, int height, float alpha,
            float xOffset, int mouseX, int mouseY) {
        var layout = new MenuLayout(width, height);
        int w = layout.contentWidth(MAX_WIDTH);
        int h = Math.min(layout.contentHeight(), MAX_HEIGHT);
        inbox.render(graphics, layout.left(MAX_WIDTH), layout.centeredTop(h), w, h, w < 600, mouseX, mouseY);
    }

    @Override public boolean handleBack() { return inbox.backToList(); }

    @Override
    public boolean mouseClicked(MouseButtonEvent event) {
        return inbox.click(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        return inbox.scroll(mouseX, mouseY, scrollY);
    }
}
