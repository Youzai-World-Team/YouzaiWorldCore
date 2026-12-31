package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.ClientNotice;
import top.csituka.youzaiworldcore.client.cosmetic.CosmeticClientManager;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.screen.widget.WidgetFocus;
import top.csituka.youzaiworldcore.client.screen.widget.SecretEditBox;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.network.AccountManagementRequestPayload;
import top.csituka.youzaiworldcore.network.AccountManagementStatePayload;

import java.util.Locale;
import java.util.regex.Pattern;

/** 已登录玩家的账户管理页面。 */
@SuppressWarnings("null")
public class AccountManagementScreen extends AccountDialogScreen {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private enum Mode {
        HOME,
        CHANGE_PASSWORD,
        CHANGE_EMAIL,
        DEACTIVATE
    }

    private final Screen parent;
    private final String playerName;

    private Mode mode = Mode.HOME;
    private boolean loaded;
    private boolean loadRequested;
    private boolean processing;
    private boolean completed;
    private String currentEmail = "";
    private String statusMessage = "";
    private String emailChangeSessionId = "";
    private boolean emailCodeSent;
    private long emailSessionExpiresAtMillis;
    private long resendAvailableAtMillis;

    private String passwordCurrentValue = "";
    private String passwordNewValue = "";
    private String passwordConfirmationValue = "";
    private String emailCurrentPasswordValue = "";
    private String newEmailValue = "";
    private String emailCodeValue = "";
    private String deactivatePasswordValue = "";

    private EditBox currentPasswordField;
    private EditBox newPasswordField;
    private EditBox confirmPasswordField;
    private EditBox emailField;
    private EditBox codeField;
    private EditBox deactivatePasswordField;

    private TransparentButton changePasswordButton;
    private TransparentButton changeEmailButton;
    private TransparentButton deactivateModeButton;
    private TransparentButton closeButton;
    private MenuCloseButton windowCloseButton;
    private TransparentButton submitPasswordButton;
    private TransparentButton sendCodeButton;
    private TransparentButton verifyEmailButton;
    private TransparentButton confirmDeactivateButton;
    private TransparentButton backButton;

    public AccountManagementScreen(Screen parent) {
        super(Component.translatable("screen.youzaiworldcore.account_management.title"));
        this.parent = parent;
        var player = Minecraft.getInstance().player;
        this.playerName = player == null ? "" : player.getScoreboardName();
    }

    /** 应用服务端返回的账户快照或操作结果。 */
    public void applyState(AccountManagementStatePayload payload) {
        switch (payload.state()) {
            case LOADED -> {
                this.loaded = true;
                this.loadRequested = true;
                this.processing = false;
                this.currentEmail = payload.email();
                this.statusMessage = "";
            }
            case PASSWORD_CHANGED -> {
                this.processing = false;
                this.completed = true;
                showSuccess(
                        Component.translatable(
                                "screen.youzaiworldcore.account_management.password_changed").getString(),
                        () -> Minecraft.getInstance().setScreenAndShow(new LoginScreen(this.playerName)));
            }
            case EMAIL_CODE_SENT -> {
                this.processing = false;
                this.emailCodeSent = true;
                this.emailChangeSessionId = payload.sessionId();
                this.emailSessionExpiresAtMillis = System.currentTimeMillis()
                        + Math.max(1, payload.expiresInSeconds()) * 1000L;
                this.resendAvailableAtMillis = System.currentTimeMillis()
                        + payload.resendAfterSeconds() * 1000L;
                this.statusMessage = Component.translatable(
                        "screen.youzaiworldcore.account_management.status_code_sent").getString();
                if (this.codeField != null)
                    focus(this.codeField);
            }
            case EMAIL_CHANGED -> {
                this.processing = false;
                this.currentEmail = payload.email();
                this.emailCodeSent = false;
                this.emailChangeSessionId = "";
                this.emailCodeValue = "";
                this.statusMessage = "";
                showSuccess(
                        Component.translatable(
                                "screen.youzaiworldcore.account_management.email_changed").getString(),
                        () -> switchMode(Mode.HOME));
            }
            case DEACTIVATED -> {
                this.processing = false;
                this.completed = true;
                showSuccess(
                        Component.translatable(
                                "screen.youzaiworldcore.account_management.deactivated").getString(),
                        () -> Minecraft.getInstance().setScreenAndShow(null));
            }
            case ERROR -> {
                this.processing = false;
                if (payload.resendAfterSeconds() > 0) {
                    this.resendAvailableAtMillis = System.currentTimeMillis()
                            + payload.resendAfterSeconds() * 1000L;
                }
                showRequestError(payload.message());
            }
            case EXPIRED -> {
                this.processing = false;
                this.emailCodeSent = false;
                this.emailChangeSessionId = "";
                this.emailCodeValue = "";
                showError(payload.message());
            }
        }
        updateButtonState();
    }

    @Override
    protected void init() {
        super.init();
        captureValues();
        dialog = YzuiDialog.fit(width, height, switch (mode) {
            case HOME -> 164;
            case CHANGE_PASSWORD -> 148;
            case CHANGE_EMAIL -> 192;
            case DEACTIVATE -> 130;
        });
        clearWidgetReferences();
        this.allWidgets.clear();

        switch (this.mode) {
            case HOME -> initHome();
            case CHANGE_PASSWORD -> initPasswordForm();
            case CHANGE_EMAIL -> initEmailForm();
            case DEACTIVATE -> initDeactivateForm();
        }
        arrangeForm();
        windowCloseButton = createCloseButton();
        allWidgets.add(windowCloseButton);
        if (this.currentDialog != null)
            this.currentDialog.init(this.width, this.height);
        updateButtonState();
        if (!CosmeticClientManager.isLocalTestEnvironment() && !this.loaded && !this.loadRequested)
            requestLoad();
    }

    private void initHome() {
        this.changePasswordButton = button(
                "screen.youzaiworldcore.account_management.button_change_password",
                () -> switchMode(Mode.CHANGE_PASSWORD));
        this.changeEmailButton = button(
                "screen.youzaiworldcore.account_management.button_change_email",
                () -> switchMode(Mode.CHANGE_EMAIL));
        this.deactivateModeButton = button(
                "screen.youzaiworldcore.account_management.button_deactivate",
                () -> switchMode(Mode.DEACTIVATE));
        this.closeButton = button(
                "gui.back", () -> Minecraft.getInstance().setScreenAndShow(parent));
    }

    private void initPasswordForm() {
        this.currentPasswordField = passwordBox(
                "screen.youzaiworldcore.account_management.label_current_password",
                this.passwordCurrentValue);
        this.newPasswordField = passwordBox(
                "screen.youzaiworldcore.account_management.label_new_password",
                this.passwordNewValue);
        this.confirmPasswordField = passwordBox(
                "screen.youzaiworldcore.register.label_confirm_password",
                this.passwordConfirmationValue);

        this.submitPasswordButton = button(
                "screen.youzaiworldcore.account_management.button_save_password",
                this::onChangePassword);
        this.backButton = button(
                "screen.youzaiworldcore.account_management.button_back", this::onBack);
        focus(this.currentPasswordField);
    }

    private void initEmailForm() {
        this.currentPasswordField = passwordBox(
                "screen.youzaiworldcore.account_management.label_current_password",
                this.emailCurrentPasswordValue);
        this.emailField = editBox(
                "screen.youzaiworldcore.account_management.label_new_email",
                this.newEmailValue, 254);
        this.codeField = editBox(
                "screen.youzaiworldcore.register_email.label_code",
                this.emailCodeValue, 6);
        this.sendCodeButton = button(
                "screen.youzaiworldcore.register_email.button_send_code", this::onSendEmailCode);

        this.verifyEmailButton = button(
                "screen.youzaiworldcore.account_management.button_verify_email",
                this::onVerifyEmail);
        this.backButton = button(
                "screen.youzaiworldcore.account_management.button_back", this::onBack);
        focus(this.emailCodeSent ? this.codeField : this.currentPasswordField);
    }

    private void initDeactivateForm() {
        this.deactivatePasswordField = passwordBox(
                "screen.youzaiworldcore.account_management.label_current_password",
                this.deactivatePasswordValue);

        this.confirmDeactivateButton = button(
                "screen.youzaiworldcore.account_management.button_deactivate_confirm",
                this::onDeactivate);
        this.backButton = button(
                "screen.youzaiworldcore.account_management.button_back", this::onBack);
        focus(this.deactivatePasswordField);
    }

    @Override
    public void tick() {
        super.tick();
        updateButtonState();
        if (this.emailCodeSent
                && System.currentTimeMillis() >= this.emailSessionExpiresAtMillis) {
            this.emailCodeSent = false;
            this.emailChangeSessionId = "";
            this.emailCodeValue = "";
            if (this.codeField != null)
                this.codeField.setValue("");
            showError(Component.translatable(
                    "screen.youzaiworldcore.account_management.email_session_expired").getString());
        }
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        updateButtonState();
        int x = dialog.left(), y = dialog.bodyY(), w = dialog.innerWidth();
        String key = switch (mode) {
            case HOME -> "title";
            case CHANGE_PASSWORD -> "change_password_title";
            case CHANGE_EMAIL -> "change_email_title";
            case DEACTIVATE -> "deactivate_title";
        };
        dialog.drawForm(graphics, font, Component.translatable("screen.youzaiworldcore.account_management." + key),
                Component.translatable("screen.youzaiworldcore.account_management.subtitle", playerName));
        if (mode == Mode.HOME) {
            String email = CosmeticClientManager.isLocalTestEnvironment()
                    ? Component.translatable("screen.youzaiworldcore.cosmetic_settings.local_test").getString()
                    : !loaded ? Component.translatable("screen.youzaiworldcore.account_management.email_loading").getString()
                    : Component.translatable("screen.youzaiworldcore.account_management.current_email",
                        currentEmail.isBlank() ? Component.translatable("screen.youzaiworldcore.account_management.email_unbound").getString() : currentEmail).getString();
            YzuiTheme.wrapped(graphics, font, Component.literal(email), x, y + 28, w, 3, YzuiTheme.textMuted());
        } else if (mode == Mode.DEACTIVATE) {
            YzuiTheme.wrapped(graphics, font, Component.translatable("screen.youzaiworldcore.account_management.deactivate_warning"),
                    x, y + 28, w, 5, YzuiTheme.error());
        } else if (mode == Mode.CHANGE_EMAIL && emailCodeSent) {
            int seconds = remainingEmailSessionSeconds();
            drawVerification(graphics, y + 156, Component.translatable(
                    "screen.youzaiworldcore.account_management.email_session_remaining", formatDuration(seconds)),
                    seconds, statusMessage);
        }
        drawWidgets(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (this.currentDialog != null && this.currentDialog.isVisible()) {
            return this.currentDialog.mouseClicked(event.x(), event.y());
        }
        WidgetFocus.mouseFocus(event.x(), event.y(), allWidgets);
        for (AbstractWidget widget : this.allWidgets) {
            if (widget instanceof EditBox editBox
                    && editBox.mouseClicked(event, isActuallyClick)) {
                focus(editBox);
                return true;
            }
        }
        for (AbstractWidget widget : this.allWidgets) {
            if (widget instanceof TransparentButton button
                    && button.active
                    && isMouseOverButton(button, event.x(), event.y())) {
                button.onClick(event, isActuallyClick);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (YzuiMenuScreen.handleEscape(this, event)) return true;
        if (currentDialog != null && currentDialog.isVisible()) return currentDialog.keyPressed(event);
        if (WidgetFocus.keyPressed(event, allWidgets)) return true;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onBack();
            return true;
        }
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            switch (this.mode) {
                case HOME -> {
                }
                case CHANGE_PASSWORD -> onChangePassword();
                case CHANGE_EMAIL -> {
                    if (this.emailCodeSent)
                        onVerifyEmail();
                    else
                        onSendEmailCode();
                }
                case DEACTIVATE -> onDeactivate();
            }
            return true;
        }
        for (AbstractWidget widget : this.allWidgets) {
            if (widget instanceof EditBox editBox
                    && editBox.isFocused()
                    && editBox.keyPressed(event))
                return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (currentDialog != null && currentDialog.isVisible()) return true;
        for (AbstractWidget widget : this.allWidgets) {
            if (widget instanceof EditBox editBox
                    && editBox.isFocused()
                    && editBox.charTyped(event))
                return true;
        }
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !processing && !completed;
    }

    @Override
    public boolean isPauseScreen() {
        // 页面需要持续处理 C2S/S2C 账户请求，不能暂停集成服务端。
        return false;
    }

    @Override
    public void removed() {
        captureValues();
        this.currentDialog = null;
        super.removed();
    }

    private void requestLoad() {
        this.loadRequested = true;
        this.processing = true;
        send(AccountManagementRequestPayload.load());
        updateButtonState();
    }

    private void onChangePassword() {
        if (this.processing || !this.loaded)
            return;
        captureValues();
        if (this.passwordCurrentValue.isEmpty()
                || this.passwordNewValue.isEmpty()
                || this.passwordConfirmationValue.isEmpty()) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register.error_empty").getString());
            return;
        }
        if (!this.passwordNewValue.equals(this.passwordConfirmationValue)) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register.error_mismatch").getString());
            return;
        }
        if (this.passwordNewValue.length() < 4) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register.error_too_short").getString());
            return;
        }
        if (this.passwordNewValue.length() > 128) {
            showError(Component.translatable(
                    "youzaiworldcore.message.account.password_too_long").getString());
            return;
        }
        this.processing = true;
        send(AccountManagementRequestPayload.changePassword(
                this.passwordCurrentValue, this.passwordNewValue));
        updateButtonState();
    }

    private void onSendEmailCode() {
        if (this.processing || !this.loaded
                || System.currentTimeMillis() < this.resendAvailableAtMillis)
            return;
        captureValues();
        if (this.emailCurrentPasswordValue.isEmpty()) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register.error_empty").getString());
            return;
        }
        String email = this.newEmailValue.trim();
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register_email.error_invalid_email").getString());
            return;
        }
        this.processing = true;
        send(AccountManagementRequestPayload.sendEmailCode(
                this.emailCurrentPasswordValue, email));
        updateButtonState();
    }

    private void onVerifyEmail() {
        if (this.processing || !this.emailCodeSent || this.emailChangeSessionId.isBlank()) {
            if (!this.processing) {
                showError(Component.translatable(
                        "screen.youzaiworldcore.account_management.error_send_first").getString());
            }
            return;
        }
        captureValues();
        String code = this.emailCodeValue.trim();
        if (!code.matches("\\d{6}")) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register_email.error_invalid_code").getString());
            return;
        }
        this.processing = true;
        send(AccountManagementRequestPayload.verifyEmailCode(
                this.emailChangeSessionId, code));
        updateButtonState();
    }

    private void onDeactivate() {
        if (this.processing || !this.loaded)
            return;
        captureValues();
        if (this.deactivatePasswordValue.isEmpty()) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register.error_empty").getString());
            return;
        }
        this.currentDialog = new ConfirmationDialog(
                Component.translatable(
                        "screen.youzaiworldcore.account_management.confirm_deactivate_title").getString(),
                new String[] {
                        Component.translatable(
                                "screen.youzaiworldcore.account_management.confirm_deactivate_line1").getString(),
                        Component.translatable(
                                "screen.youzaiworldcore.account_management.confirm_deactivate_line2").getString(),
                },
                () -> {
                    this.processing = true;
                    send(AccountManagementRequestPayload.deactivate(
                            this.deactivatePasswordValue));
                    updateButtonState();
                },
                () -> focus(this.deactivatePasswordField));
        this.currentDialog.init(this.width, this.height);
        this.currentDialog.show();
    }

    private void onBack() {
        onClose();
    }

    @Override
    public void onClose() {
        if (this.processing || this.completed) return;
        if (currentDialog != null && currentDialog.isVisible()) {
            currentDialog.hide();
            return;
        }
        if (mode != Mode.HOME) switchMode(Mode.HOME);
        else top.csituka.youzaiworldcore.client.animation.GuiAnimationController.setScreenImmediately(
                Minecraft.getInstance().gui, parent);
    }

    private void send(AccountManagementRequestPayload payload) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.connection != null) {
            ClientPlayNetworking.send(payload);
            return;
        }
        this.processing = false;
        showRequestError(Component.translatable(
                "screen.youzaiworldcore.account_management.no_connection").getString());
    }

    private void showRequestError(String message) {
        if (!this.loaded && this.mode == Mode.HOME) {
            // 首次读取失败时，确认按钮负责重新请求账户。
            this.loadRequested = false;
            showError(message);
            return;
        }
        if (message == null || message.isBlank())
            ClientNotice.ACCOUNT.show(Component.translatable("screen.youzaiworldcore.account_management.error_unknown"));
        else ClientNotice.ACCOUNT.show(message);
        focusFirstField();
    }

    private void switchMode(Mode nextMode) {
        if (this.processing || this.completed)
            return;
        Mode previousMode = this.mode;
        captureValues();
        if (previousMode != nextMode)
            clearFormValues(previousMode);
        clearWidgetReferences();
        this.currentDialog = null;
        this.statusMessage = "";
        this.mode = nextMode;
        this.init();
    }

    private void showError(String message) {
        this.processing = false;
        this.currentDialog = new ConfirmationDialog(
                Component.translatable(
                        "screen.youzaiworldcore.account_management.error_title").getString(),
                new String[] { message == null || message.isBlank()
                        ? Component.translatable(
                                "screen.youzaiworldcore.account_management.error_unknown").getString()
                        : message },
                Component.translatable("screen.youzaiworldcore.login.dialog_ok").getString(),
                () -> {
                    if (!this.loaded && this.mode == Mode.HOME && !this.loadRequested) {
                        requestLoad();
                    } else {
                        focusFirstField();
                    }
                });
        this.currentDialog.init(this.width, this.height);
        this.currentDialog.show();
    }

    private void showSuccess(String message, Runnable onConfirm) {
        this.currentDialog = new ConfirmationDialog(
                Component.translatable(
                        "screen.youzaiworldcore.account_management.success_title").getString(),
                new String[] { message },
                Component.translatable("screen.youzaiworldcore.login.dialog_ok").getString(),
                onConfirm);
        this.currentDialog.init(this.width, this.height);
        this.currentDialog.show();
    }

    private void updateButtonState() {
        long now = System.currentTimeMillis();
        int resendSeconds = (int) Math.max(0L,
                (this.resendAvailableAtMillis - now + 999L) / 1000L);
        if (this.changePasswordButton != null) {
            this.changePasswordButton.active = this.loaded && !this.processing && !this.completed;
        }
        if (this.changeEmailButton != null) {
            this.changeEmailButton.active = this.loaded && !this.processing && !this.completed;
        }
        if (this.deactivateModeButton != null) {
            this.deactivateModeButton.active = this.loaded && !this.processing && !this.completed;
        }
        if (this.closeButton != null)
            this.closeButton.active = this.closeButton.visible = canCloseMenu();
        if (windowCloseButton != null) windowCloseButton.refresh();
        if (this.submitPasswordButton != null) {
            this.submitPasswordButton.active = this.loaded && !this.processing && !this.completed;
        }
        if (this.sendCodeButton != null) {
            this.sendCodeButton.active = this.loaded && !this.processing
                    && resendSeconds == 0 && !this.completed;
            if (resendSeconds > 0) {
                this.sendCodeButton.setMessage(Component.translatable(
                        "screen.youzaiworldcore.register_email.button_resend_countdown",
                        resendSeconds));
            } else {
                this.sendCodeButton.setMessage(Component.translatable(this.emailCodeSent
                        ? "screen.youzaiworldcore.register_email.button_resend_code"
                        : "screen.youzaiworldcore.register_email.button_send_code"));
            }
        }
        if (this.verifyEmailButton != null) {
            this.verifyEmailButton.active = this.loaded && this.emailCodeSent
                    && now < this.emailSessionExpiresAtMillis
                    && !this.processing && !this.completed;
        }
        if (this.confirmDeactivateButton != null) {
            this.confirmDeactivateButton.active = this.loaded && !this.processing && !this.completed;
        }
        if (this.backButton != null)
            this.backButton.active = !this.processing && !this.completed;
    }

    private TransparentButton button(
            String translationKey, Runnable onClick) {
        TransparentButton button = new TransparentButton(
                0, 0, dialog.innerWidth(), 30, Component.translatable(translationKey), onClick);
        this.allWidgets.add(button);
        return button;
    }

    private EditBox passwordBox(String translationKey, String value) {
        return setupField(new SecretEditBox(font, 0, 0, dialog.innerWidth(), 26, Component.translatable(translationKey)),
                value, 128);
    }

    private EditBox editBox(String translationKey, String value, int maxLength) {
        return setupField(new EditBox(font, 0, 0, dialog.innerWidth(), 26, Component.translatable(translationKey)),
                value, maxLength);
    }

    private EditBox setupField(EditBox editBox, String value, int maxLength) {
        editBox.setMaxLength(maxLength);
        editBox.setHint(editBox.getMessage());
        editBox.setValue(value == null ? "" : value);
        this.allWidgets.add(editBox);
        return editBox;
    }

    private void captureValues() {
        if (this.mode == Mode.CHANGE_PASSWORD) {
            if (this.currentPasswordField != null) {
                this.passwordCurrentValue = this.currentPasswordField.getValue();
            }
            if (this.newPasswordField != null)
                this.passwordNewValue = this.newPasswordField.getValue();
            if (this.confirmPasswordField != null) {
                this.passwordConfirmationValue = this.confirmPasswordField.getValue();
            }
        } else if (this.mode == Mode.CHANGE_EMAIL) {
            if (this.currentPasswordField != null) {
                this.emailCurrentPasswordValue = this.currentPasswordField.getValue();
            }
            if (this.emailField != null)
                this.newEmailValue = this.emailField.getValue();
            if (this.codeField != null)
                this.emailCodeValue = this.codeField.getValue();
        } else if (this.mode == Mode.DEACTIVATE && this.deactivatePasswordField != null) {
            this.deactivatePasswordValue = this.deactivatePasswordField.getValue();
        }
    }

    private void clearWidgetReferences() {
        this.currentPasswordField = null;
        this.newPasswordField = null;
        this.confirmPasswordField = null;
        this.emailField = null;
        this.codeField = null;
        this.deactivatePasswordField = null;
        this.changePasswordButton = null;
        this.changeEmailButton = null;
        this.deactivateModeButton = null;
        this.closeButton = null;
        this.submitPasswordButton = null;
        this.sendCodeButton = null;
        this.verifyEmailButton = null;
        this.confirmDeactivateButton = null;
        this.backButton = null;
    }

    /** 离开子页时清空密码、验证码等敏感输入，服务端会话仍可在有效期内继续使用。 */
    private void clearFormValues(Mode previousMode) {
        switch (previousMode) {
            case HOME -> {
            }
            case CHANGE_PASSWORD -> {
                this.passwordCurrentValue = "";
                this.passwordNewValue = "";
                this.passwordConfirmationValue = "";
            }
            case CHANGE_EMAIL -> {
                this.emailCurrentPasswordValue = "";
                this.newEmailValue = "";
                this.emailCodeValue = "";
            }
            case DEACTIVATE -> this.deactivatePasswordValue = "";
        }
    }

    private void focus(EditBox target) {
        for (AbstractWidget widget : this.allWidgets) {
            widget.setFocused(widget == target);
        }
    }

    private void focusFirstField() {
        for (AbstractWidget widget : this.allWidgets) {
            if (widget instanceof EditBox editBox) {
                focus(editBox);
                return;
            }
        }
    }

    private boolean isMouseOverButton(
            TransparentButton button, double mouseX, double mouseY) {
        return mouseX >= button.getX() && mouseX < button.getX() + button.getWidth()
                && mouseY >= button.getY() && mouseY < button.getY() + button.getHeight();
    }

    private int remainingEmailSessionSeconds() {
        return (int) Math.max(0L,
                (this.emailSessionExpiresAtMillis - System.currentTimeMillis() + 999L) / 1000L);
    }

    private String formatDuration(int seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private void arrangeForm() {
        int x = dialog.left(), y = dialog.bodyY(), w = dialog.innerWidth();
        switch (mode) {
            case HOME -> {
                changePasswordButton.setRectangle(w, 28, x, y + 68);
                changePasswordButton.setLeadingIcon(MdiIcon.LOCK).setTrailingIcon(MdiIcon.CHEVRON_RIGHT);
                changeEmailButton.setRectangle(w, 28, x, y + 102);
                changeEmailButton.setLeadingIcon(MdiIcon.MAIL).setTrailingIcon(MdiIcon.CHEVRON_RIGHT);
                deactivateModeButton.setRectangle(w, 28, x, y + 136);
                deactivateModeButton.setStyle(YzuiTheme.ButtonStyle.TEXT).setLeadingIcon(MdiIcon.TRASH)
                        .setTrailingIcon(MdiIcon.CHEVRON_RIGHT).setTextColor(YzuiTheme::error);
                placeAction(closeButton, 0, YzuiTheme.ButtonStyle.TEXT);
                return;
            }
            case CHANGE_PASSWORD -> {
                currentPasswordField.setRectangle(w, 24, x, y + 40);
                newPasswordField.setRectangle(w, 24, x, y + 82);
                confirmPasswordField.setRectangle(w, 24, x, y + 124);
                placeAction(submitPasswordButton, 0, YzuiTheme.ButtonStyle.FILLED);
            }
            case CHANGE_EMAIL -> {
                currentPasswordField.setRectangle(w, 24, x, y + 40);
                emailField.setRectangle(w, 24, x, y + 82);
                codeField.setRectangle(w - 120, 24, x, y + 124);
                sendCodeButton.setRectangle(112, 24, x + w - 112, y + 124);
                placeAction(verifyEmailButton, 0, YzuiTheme.ButtonStyle.FILLED);
            }
            case DEACTIVATE -> {
                deactivatePasswordField.setRectangle(w, 24, x, y + 106);
                placeAction(confirmDeactivateButton, 0, YzuiTheme.ButtonStyle.DANGER);
            }
        }
        placeAction(backButton, 1, YzuiTheme.ButtonStyle.TEXT);
    }
}
