package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.ClientNotice;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.screen.widget.WidgetFocus;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.network.RegistrationEmailRequestPayload;
import top.csituka.youzaiworldcore.network.RegistrationEmailStatePayload;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 邮箱注册 GUI：发送验证码并完成账户注册。 */
@SuppressWarnings("null")
public class RegistrationEmailScreen extends AccountDialogScreen {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final String playerName;
    private final String sessionId;

    private EditBox emailField;
    private EditBox codeField;
    private TransparentButton sendCodeButton;
    private TransparentButton verifyButton;
    private TransparentButton disconnectButton;

    private long sessionExpiresAtMillis;
    private long resendAvailableAtMillis;
    private boolean codeSent;
    private boolean processing;
    private boolean expiryHandled;
    private String statusMessage = "";

    public RegistrationEmailScreen(String playerName, String sessionId, int expiresInSeconds) {
        super(Component.translatable("screen.youzaiworldcore.register.title"));
        this.playerName = playerName;
        this.sessionId = sessionId;
        updateSessionExpiry(expiresInSeconds);
    }

    public boolean matchesSession(String candidate) {
        return this.sessionId.equals(candidate);
    }

    /** 应用服务端返回的邮箱注册状态。 */
    public void applyState(RegistrationEmailStatePayload payload) {
        if (!matchesSession(payload.sessionId()))
            return;
        switch (payload.state()) {
            case REQUIRED -> updateSessionExpiry(payload.expiresInSeconds());
            case CODE_SENT -> {
                this.processing = false;
                this.codeSent = true;
                this.resendAvailableAtMillis = System.currentTimeMillis()
                        + payload.resendAfterSeconds() * 1000L;
                this.statusMessage = Component.translatable(
                        "screen.youzaiworldcore.register_email.status_code_sent").getString();
                if (this.codeField != null) {
                    focus(this.codeField);
                }
            }
            case ERROR -> {
                this.processing = false;
                if (payload.resendAfterSeconds() > 0) {
                    this.resendAvailableAtMillis = System.currentTimeMillis()
                            + payload.resendAfterSeconds() * 1000L;
                }
                ClientNotice.REGISTER.show(payload.message());
                focus(this.codeSent ? this.codeField : this.emailField);
            }
            case COMPLETED -> {
                this.processing = false;
                if (Minecraft.getInstance().gui.screen() == this) {
                    Minecraft.getInstance().setScreenAndShow(null);
                }
            }
            case EXPIRED -> showExpired(payload.message());
        }
        updateButtonState();
    }

    @Override
    protected void init() {
        super.init();
        String email = this.emailField == null ? "" : this.emailField.getValue();
        String code = this.codeField == null ? "" : this.codeField.getValue();

        dialog = YzuiDialog.fit(width, height, 176);
        int fieldWidth = dialog.innerWidth();
        this.emailField = new EditBox(this.font, 0, 0, fieldWidth, 26,
                Component.translatable("screen.youzaiworldcore.register_email.label_email"));
        this.emailField.setMaxLength(254);
        this.emailField.setHint(Component.translatable("screen.youzaiworldcore.register_email.hint_email"));
        this.emailField.setValue(email);

        this.codeField = new EditBox(this.font, 0, 0, fieldWidth - 120, 26,
                Component.translatable("screen.youzaiworldcore.register_email.label_code"));
        this.codeField.setMaxLength(6);
        this.codeField.setHint(Component.translatable("screen.youzaiworldcore.register_email.hint_code"));
        this.codeField.setValue(code);

        this.sendCodeButton = new TransparentButton(0, 0, fieldWidth, 24,
                Component.translatable("screen.youzaiworldcore.register_email.button_send_code"),
                this::onSendCodeClick);

        this.verifyButton = new TransparentButton(0, 0, fieldWidth, 24,
                Component.translatable("screen.youzaiworldcore.register_email.button_verify"),
                this::onVerifyClick);

        this.disconnectButton = new TransparentButton(0, 0, fieldWidth, 24,
                Component.translatable("screen.youzaiworldcore.register.button_disconnect"),
                this::onDisconnectClick);

        this.allWidgets.clear();
        this.allWidgets.add(this.emailField);
        this.allWidgets.add(this.codeField);
        this.allWidgets.add(this.sendCodeButton);
        this.allWidgets.add(this.verifyButton);
        this.allWidgets.add(this.disconnectButton);

        arrangeForm();
        focus(this.codeSent ? this.codeField : this.emailField);
        if (this.currentDialog != null)
            this.currentDialog.init(this.width, this.height);
        updateButtonState();
    }

    @Override
    public void tick() {
        super.tick();
        updateButtonState();
        if (!this.expiryHandled && System.currentTimeMillis() >= this.sessionExpiresAtMillis) {
            showExpired(Component.translatable(
                    "screen.youzaiworldcore.register_email.session_expired").getString());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        dialog.drawForm(g, font, title,
                Component.translatable("screen.youzaiworldcore.register_email.subtitle"));
        updateButtonState();
        if (!expiryHandled) {
            int seconds = remainingSessionSeconds();
            drawVerification(g, dialog.bodyY() + 114, Component.translatable(
                    "screen.youzaiworldcore.register_email.session_remaining", formatDuration(seconds)),
                    seconds, statusMessage);
        }
        YzuiTheme.wrapped(g, font, Component.translatable("screen.youzaiworldcore.register_email.hint_line"),
                dialog.left(), dialog.bodyY() + 154, dialog.innerWidth(), 2, YzuiTheme.textMuted());
        drawWidgets(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (currentDialog == null || !currentDialog.isVisible())
            WidgetFocus.mouseFocus(event.x(), event.y(), allWidgets);
        if (this.currentDialog != null && this.currentDialog.isVisible()) {
            return this.currentDialog.mouseClicked(event.x(), event.y());
        }

        if (this.emailField.mouseClicked(event, isActuallyClick)) {
            focus(this.emailField);
            return true;
        }
        if (this.codeField.mouseClicked(event, isActuallyClick)) {
            focus(this.codeField);
            return true;
        }

        double mouseX = event.x();
        double mouseY = event.y();
        if (this.sendCodeButton.active && isMouseOverButton(this.sendCodeButton, mouseX, mouseY)) {
            this.sendCodeButton.onClick(event, isActuallyClick);
            return true;
        }
        if (this.verifyButton.active && isMouseOverButton(this.verifyButton, mouseX, mouseY)) {
            this.verifyButton.onClick(event, isActuallyClick);
            return true;
        }
        if (this.disconnectButton.active && isMouseOverButton(this.disconnectButton, mouseX, mouseY)) {
            this.disconnectButton.onClick(event, isActuallyClick);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent keyEvent) {
        if (currentDialog != null && currentDialog.isVisible())
            return currentDialog.keyPressed(keyEvent);
        if (WidgetFocus.keyPressed(keyEvent,
                List.of(emailField, codeField, sendCodeButton, verifyButton, disconnectButton)))
            return true;
        if (this.currentDialog != null && this.currentDialog.isVisible())
            return true;
        if (keyEvent.key() == InputConstants.KEY_ESCAPE)
            return true;
        if (keyEvent.key() == InputConstants.KEY_RETURN || keyEvent.key() == InputConstants.KEY_NUMPADENTER) {
            if (this.codeField.isFocused() || !this.codeField.getValue().isBlank()) {
                onVerifyClick();
            } else {
                onSendCodeClick();
            }
            return true;
        }
        if (this.emailField.isFocused() && this.emailField.keyPressed(keyEvent))
            return true;
        if (this.codeField.isFocused() && this.codeField.keyPressed(keyEvent))
            return true;
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent charEvent) {
        if (currentDialog != null && currentDialog.isVisible())
            return true;
        if (this.emailField.isFocused() && this.emailField.charTyped(charEvent))
            return true;
        if (this.codeField.isFocused() && this.codeField.charTyped(charEvent))
            return true;
        return false;
    }

    @Override
    public void onClose() {
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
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

    private void onSendCodeClick() {
        if (this.processing || System.currentTimeMillis() < this.resendAvailableAtMillis)
            return;
        String email = this.emailField.getValue().trim();
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register_email.error_invalid_email").getString());
            return;
        }
        this.processing = true;
        send(new RegistrationEmailRequestPayload(
                RegistrationEmailRequestPayload.Action.SEND_CODE, this.sessionId, email));
        updateButtonState();
    }

    private void onVerifyClick() {
        if (this.processing)
            return;
        String code = this.codeField.getValue().trim();
        if (!code.matches("\\d{6}")) {
            showError(Component.translatable(
                    "screen.youzaiworldcore.register_email.error_invalid_code").getString());
            return;
        }
        this.processing = true;
        send(new RegistrationEmailRequestPayload(
                RegistrationEmailRequestPayload.Action.VERIFY_CODE, this.sessionId, code));
        updateButtonState();
    }

    private void onDisconnectClick() {
        if (this.processing)
            return;
        Minecraft.getInstance().disconnectFromWorld(
                Component.translatable("screen.youzaiworldcore.register.disconnect_message"));
    }

    private void send(RegistrationEmailRequestPayload payload) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.connection != null) {
            ClientPlayNetworking.send(payload);
        } else {
            this.processing = false;
            ClientNotice.REGISTER.show(Component.translatable("screen.youzaiworldcore.account_management.no_connection"));
        }
    }

    private void showError(String message) {
        this.processing = false;
        this.currentDialog = new ConfirmationDialog(
                Component.translatable("screen.youzaiworldcore.register.error_title").getString(),
                new String[] { message },
                Component.translatable("screen.youzaiworldcore.register.dialog_ok").getString(),
                () -> focus(this.codeSent ? this.codeField : this.emailField));
        this.currentDialog.init(this.width, this.height);
        this.currentDialog.show();
    }

    private void showExpired(String message) {
        if (this.expiryHandled)
            return;
        this.expiryHandled = true;
        this.processing = false;
        this.currentDialog = new ConfirmationDialog(
                Component.translatable("screen.youzaiworldcore.register.error_title").getString(),
                new String[] { message == null || message.isBlank()
                        ? Component.translatable(
                                "screen.youzaiworldcore.register_email.session_expired").getString()
                        : message },
                Component.translatable("screen.youzaiworldcore.register.dialog_ok").getString(),
                () -> Minecraft.getInstance().setScreenAndShow(new RegisterScreen(this.playerName)));
        this.currentDialog.init(this.width, this.height);
        this.currentDialog.show();
    }

    private void updateSessionExpiry(int expiresInSeconds) {
        int safeSeconds = Math.max(1, Math.min(86_400, expiresInSeconds));
        this.sessionExpiresAtMillis = System.currentTimeMillis() + safeSeconds * 1000L;
    }

    private void updateButtonState() {
        if (this.sendCodeButton == null || this.verifyButton == null || this.disconnectButton == null)
            return;
        long now = System.currentTimeMillis();
        int resendSeconds = (int) Math.max(0L,
                (this.resendAvailableAtMillis - now + 999L) / 1000L);
        if (resendSeconds > 0) {
            this.sendCodeButton.setMessage(Component.translatable(
                    "screen.youzaiworldcore.register_email.button_resend_countdown", resendSeconds));
        } else {
            this.sendCodeButton.setMessage(Component.translatable(codeSent
                    ? "screen.youzaiworldcore.register_email.button_resend_code"
                    : "screen.youzaiworldcore.register_email.button_send_code"));
        }
        boolean sessionActive = now < this.sessionExpiresAtMillis && !this.expiryHandled;
        this.sendCodeButton.active = sessionActive && !this.processing && resendSeconds == 0;
        this.verifyButton.active = sessionActive && !this.processing;
        this.disconnectButton.active = !this.processing;
    }

    private int remainingSessionSeconds() {
        return (int) Math.max(0L,
                (this.sessionExpiresAtMillis - System.currentTimeMillis() + 999L) / 1000L);
    }

    private String formatDuration(int seconds) {
        int minutes = seconds / 60;
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60);
    }

    private void focus(EditBox target) {
        if (this.emailField != null)
            this.emailField.setFocused(target == this.emailField);
        if (this.codeField != null)
            this.codeField.setFocused(target == this.codeField);
    }

    private boolean isMouseOverButton(TransparentButton button, double mouseX, double mouseY) {
        return mouseX >= button.getX() && mouseX < button.getX() + button.getWidth()
                && mouseY >= button.getY() && mouseY < button.getY() + button.getHeight();
    }

    private void arrangeForm() {
        int x = dialog.left(), y = dialog.bodyY(), w = dialog.innerWidth();
        emailField.setRectangle(w, 24, x, y + 40);
        codeField.setRectangle(w - 120, 24, x, y + 82);
        sendCodeButton.setRectangle(112, 24, x + w - 112, y + 82);
        placeAction(verifyButton, 0, YzuiTheme.ButtonStyle.FILLED);
        placeAction(disconnectButton, 1, YzuiTheme.ButtonStyle.TEXT);
    }
}
