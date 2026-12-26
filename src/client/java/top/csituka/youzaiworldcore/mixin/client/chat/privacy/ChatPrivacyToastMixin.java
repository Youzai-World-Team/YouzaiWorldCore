package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 只隐藏聊天验证警告，其他系统通知照常显示；参考 No Chat Reports。 */
@Mixin(ToastManager.class)
public abstract class ChatPrivacyToastMixin {
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hideWarning(Toast toast, CallbackInfo ci) {
        if (ChatPrivacyClientSettings.hideWarningToast() && toast instanceof SystemToast system
                && system.getToken() == SystemToast.SystemToastId.UNSECURE_SERVER_WARNING) ci.cancel();
    }
}
