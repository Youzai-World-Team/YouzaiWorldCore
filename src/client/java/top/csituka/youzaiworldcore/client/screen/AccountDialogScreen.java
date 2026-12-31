package top.csituka.youzaiworldcore.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 账户流程使用屏幕级公共弹窗。各步骤保留自己的提交、校验和关闭权限。 */
@SuppressWarnings("null")
abstract class AccountDialogScreen extends Screen implements YzuiPopupScreen, YzuiMenuScreen {
    protected final List<AbstractWidget> allWidgets = new ArrayList<>();
    protected YzuiDialog dialog;
    protected ConfirmationDialog currentDialog;

    protected AccountDialogScreen(Component title) {
        super(title);
    }

    @Override
    public boolean replacesPopup(YzuiPopupScreen previous) {
        return previous instanceof AccountDialogScreen;
    }

    protected final MenuCloseButton createCloseButton() {
        return new MenuCloseButton(dialog.x() + dialog.width() - 32, dialog.y() + 2, this);
    }

    /** 主操作靠右，返回或断开连接放在相邻位置。 */
    protected final void placeAction(TransparentButton button, int fromRight, YzuiTheme.ButtonStyle style) {
        button.setRectangle(dialog.actionWidth(), YzuiDialog.ACTION_HEIGHT, dialog.actionX(fromRight), dialog.actionY());
        button.setStyle(style);
    }

    protected final void drawVerification(GuiGraphicsExtractor g, int y, Component countdown, int seconds, String status) {
        YzuiTheme.label(g, font, countdown, dialog.left(), y, dialog.innerWidth(),
                seconds <= 60 ? YzuiTheme.error() : YzuiTheme.primary(), false);
        YzuiTheme.wrapped(g, font, Component.literal(status), dialog.left(), y + 14, dialog.innerWidth(),
                2, YzuiTheme.success());
    }

    protected final void drawPreviewNotice(GuiGraphicsExtractor g) {
        YzuiTheme.label(g, font, Component.translatable("screen.youzaiworldcore.test.local_notice"),
                dialog.left(), dialog.bodyY() + dialog.bodyHeight() - 11, dialog.innerWidth(), YzuiTheme.textMuted(), true);
    }

    /** 反馈弹窗在表单上方绘制，避免下层按钮响应悬停。 */
    protected final void drawWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        boolean covered = currentDialog != null && currentDialog.isVisible();
        for (AbstractWidget widget : allWidgets) {
            if (widget instanceof EditBox field)
                YzuiTheme.label(g, font, field.getMessage(), field.getX(), field.getY() - 12, field.getWidth(),
                        field.isFocused() ? YzuiTheme.primary() : YzuiTheme.textMuted(), false);
            widget.extractRenderState(g, covered ? -1 : mouseX, covered ? -1 : mouseY, partialTick);
        }
        if (covered) {
            currentDialog.render(g, width, height);
            currentDialog.renderButtons(g, mouseX, mouseY, partialTick);
        } else {
            currentDialog = null;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (currentDialog != null && currentDialog.isVisible())
            return currentDialog.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
