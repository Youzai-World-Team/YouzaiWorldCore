package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.screen.widget.WidgetFocus;
import top.csituka.youzaiworldcore.client.screen.widget.SecretEditBox;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.network.AuthRequestPayload;

import java.util.List;

/**
 * 账户登入 GUI
 * 在玩家传送到虚空维度且已注册但未登录时显示。
 * 正式认证时不能关闭；显式创建的本地预览不发包，可通过 ESC 返回测试页。
 */
@SuppressWarnings("null")
public class LoginScreen extends AccountDialogScreen {

    private final String playerName;
    private final Screen previewParent;
    private MenuCloseButton previewCloseButton;

    private EditBox usernameField;
    private EditBox passwordField;
    private TransparentButton loginButton;
    private TransparentButton disconnectButton;
    private TransparentButton forgotPasswordButton;

    private boolean processing = false;

    public LoginScreen(String playerName) {
        this(playerName, null);
    }

    /** 使用真实表单的本地预览；预览实例不会发送账户请求或断开连接。 */
    public static LoginScreen preview(String playerName, Screen parent) {
        return new LoginScreen(playerName, java.util.Objects.requireNonNull(parent));
    }

    private LoginScreen(String playerName, Screen previewParent) {
        super(Component.translatable("screen.youzaiworldcore.login.title"));
        this.playerName = playerName;
        this.previewParent = previewParent;
    }

    @Override
    protected void init() {
        super.init();
        String savedPassword = passwordField == null ? "" : passwordField.getValue();

        dialog = YzuiDialog.fit(width, height, previewParent == null ? 132 : 154);
        int fieldWidth = dialog.innerWidth();
        // 用户名输入框（只读，预填玩家名）
        this.usernameField = new EditBox(this.font, 0, 0, fieldWidth, 26,
                Component.translatable("screen.youzaiworldcore.login.label_username"));
        this.usernameField.setValue(this.playerName);
        this.usernameField.setEditable(false);
        this.usernameField.setCanLoseFocus(false);
        this.usernameField.setTextColor(YzuiTheme.textMuted());

        this.passwordField = new SecretEditBox(this.font, 0, 0, fieldWidth, 26,
                Component.translatable("screen.youzaiworldcore.login.label_password"));
        this.passwordField.setMaxLength(128);
        this.passwordField.setHint(Component.translatable("screen.youzaiworldcore.login.hint_password"));

        this.loginButton = new TransparentButton(0, 0, fieldWidth, 24,
                Component.translatable("screen.youzaiworldcore.login.button_login"),
                this::onLoginClick);

        this.disconnectButton = new TransparentButton(0, 0, fieldWidth, 24,
                Component.translatable("screen.youzaiworldcore.login.button_disconnect"),
                this::onDisconnectClick);

        this.forgotPasswordButton = new TransparentButton(0, 0, fieldWidth, 24,
                Component.translatable("screen.youzaiworldcore.login.button_forgot_password"),
                this::onForgotPasswordClick);

        this.allWidgets.clear();
        this.allWidgets.add(this.usernameField);
        this.allWidgets.add(this.passwordField);
        this.allWidgets.add(this.loginButton);
        this.allWidgets.add(this.disconnectButton);
        this.allWidgets.add(this.forgotPasswordButton);

        passwordField.setValue(savedPassword);
        arrangeForm();
        if (previewParent != null) {
            previewCloseButton = createCloseButton();
            allWidgets.add(previewCloseButton);
        }
        if (currentDialog != null)
            currentDialog.init(width, height);
        this.passwordField.setFocused(true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        dialog.drawForm(g, font, title,
                Component.translatable("screen.youzaiworldcore.login.subtitle"));
        if (previewParent != null) drawPreviewNotice(g);
        drawWidgets(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && previewCloseButton != null
                && previewCloseButton.mouseClicked(event, isActuallyClick))
            return true;
        if (currentDialog == null || !currentDialog.isVisible())
            WidgetFocus.mouseFocus(event.x(), event.y(), interactiveWidgets());
        // 弹窗优先
        if (currentDialog != null && currentDialog.isVisible()) {
            return currentDialog.mouseClicked(event.x(), event.y());
        }

        double mx = event.x();
        double my = event.y();

        // 转发到 EditBox（需手动管理焦点，只读账户框忽略点击以免出现光标闪烁）
        if (this.passwordField.mouseClicked(event, isActuallyClick)) {
            this.passwordField.setFocused(true);
            this.usernameField.setFocused(false);
            return true;
        }
        // 账户输入框为只读，不转发点击，避免出现光标闪烁标记
        if (isMouseOverEditBox(this.usernameField, mx, my)) {
            this.passwordField.setFocused(true);
            this.usernameField.setFocused(false);
            return true;
        }

        if (isMouseOverButton(this.loginButton, mx, my)) {
            this.loginButton.onClick(event, isActuallyClick);
            return true;
        }
        if (isMouseOverButton(this.disconnectButton, mx, my)) {
            this.disconnectButton.onClick(event, isActuallyClick);
            return true;
        }
        if (isMouseOverButton(this.forgotPasswordButton, mx, my)) {
            this.forgotPasswordButton.onClick(event, isActuallyClick);
            return true;
        }

        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent keyEvent) {
        if (YzuiMenuScreen.handleEscape(this, keyEvent))
            return true;
        if (currentDialog != null && currentDialog.isVisible())
            return currentDialog.keyPressed(keyEvent);
        if (WidgetFocus.keyPressed(keyEvent, interactiveWidgets()))
            return true;
        if (currentDialog != null && currentDialog.isVisible()) {
            return true;
        }

        // 拦截 ESC
        if (keyEvent.key() == InputConstants.KEY_ESCAPE) { // GLFW_KEY_ESCAPE
            return true;
        }

        // Enter 键触发登入
        if (keyEvent.key() == InputConstants.KEY_RETURN || keyEvent.key() == InputConstants.KEY_NUMPADENTER) { // GLFW_KEY_ENTER,
                                                                                                               // GLFW_KEY_KP_ENTER
            onLoginClick();
            return true;
        }

        // 转发到当前聚焦的 EditBox（账户只读，不转发）
        if (this.passwordField.isFocused() && this.passwordField.keyPressed(keyEvent))
            return true;

        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent charEvent) {
        if (currentDialog != null && currentDialog.isVisible())
            return true;
        if (this.passwordField.isFocused() && this.passwordField.charTyped(charEvent))
            return true;
        return false;
    }

    @Override
    public void onClose() {
        closeMenu();
    }

    @Override
    public void closeMenu() {
        if (previewParent != null)
            GuiAnimationController.setScreenImmediately(Minecraft.getInstance().gui, previewParent);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return previewParent != null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        this.processing = false;
        this.currentDialog = null;
    }

    // ===== 按钮回调 =====

    private void onLoginClick() {
        if (processing)
            return;

        String password = this.passwordField.getValue();

        if (password.isEmpty()) {
            showErrorDialog(
                    Component.translatable("screen.youzaiworldcore.login.error_title").getString(),
                    new String[] { Component.translatable("screen.youzaiworldcore.login.error_empty").getString() });
            return;
        }

        processing = true;
        sendAuthRequest(new AuthRequestPayload(AuthRequestPayload.Action.LOGIN, password, ""));
    }

    private void onDisconnectClick() {
        if (previewParent != null) {
            closeMenu();
            return;
        }
        if (processing)
            return;

        Minecraft.getInstance().disconnectFromWorld(
                Component.translatable("screen.youzaiworldcore.login.disconnect_message"));
    }

    private void onForgotPasswordClick() {
        if (previewParent != null) {
            showPreviewResult();
            return;
        }
        if (processing)
            return;
        Minecraft.getInstance().setScreenAndShow(new PasswordResetScreen(this.playerName));
    }

    // ===== 工具方法 =====

    private void sendAuthRequest(AuthRequestPayload payload) {
        if (previewParent != null) {
            showPreviewResult();
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player != null && player.connection != null) {
            ClientPlayNetworking.send(payload);
        }
        if (Minecraft.getInstance().gui.screen() == this) {
            Minecraft.getInstance().setScreenAndShow(null);
        }
    }

    private List<AbstractWidget> interactiveWidgets() {
        return allWidgets.stream().filter(widget -> widget != usernameField).toList();
    }

    private void showPreviewResult() {
        processing = false;
        DebugLogger.CLIENT.debug("AuthPreview", "本地预览按钮反馈：{}", getClass().getSimpleName());
        showErrorDialog(Component.translatable("screen.youzaiworldcore.test.local_notice").getString(),
                new String[] { Component.translatable("screen.youzaiworldcore.test.local_result").getString() });
    }

    private void showErrorDialog(String title, String[] messages) {
        this.currentDialog = new ConfirmationDialog(
                title,
                messages,
                Component.translatable("screen.youzaiworldcore.login.dialog_ok").getString(),
                () -> {
                    this.passwordField.setFocused(true);
                    this.processing = false;
                });
        this.currentDialog.init(this.width, this.height);
        this.currentDialog.show();
    }

    private boolean isMouseOverButton(TransparentButton button, double mx, double my) {
        return mx >= button.getX() && mx < button.getX() + button.getWidth()
                && my >= button.getY() && my < button.getY() + button.getHeight();
    }

    private boolean isMouseOverEditBox(EditBox box, double mx, double my) {
        return mx >= box.getX() && mx < box.getX() + box.getWidth()
                && my >= box.getY() && my < box.getY() + box.getHeight();
    }

    private void arrangeForm() {
        int x = dialog.left(), y = dialog.bodyY(), w = dialog.innerWidth();
        usernameField.setRectangle(w, 24, x, y + 40);
        passwordField.setRectangle(w, 24, x, y + 82);
        forgotPasswordButton.setRectangle(w / 2, 22, x + w / 2, y + 110);
        forgotPasswordButton.setStyle(YzuiTheme.ButtonStyle.TEXT);
        placeAction(loginButton, 0, YzuiTheme.ButtonStyle.FILLED);
        placeAction(disconnectButton, 1, YzuiTheme.ButtonStyle.TEXT);
    }
}
