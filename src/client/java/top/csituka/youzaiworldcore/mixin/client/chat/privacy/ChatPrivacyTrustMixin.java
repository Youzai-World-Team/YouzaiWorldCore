package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.client.multiplayer.chat.ChatTrustLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 有意去签名时隐藏未验证及已修改显示标记，消息正文仍交给原版处理。 */
@Mixin(ChatListener.class)
public abstract class ChatPrivacyTrustMixin {
    @Inject(method = "evaluateTrustLevel", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hideIndicators(CallbackInfoReturnable<ChatTrustLevel> cir) {
        if (ChatPrivacyClientSettings.hideIndicators()) cir.setReturnValue(ChatTrustLevel.SECURE);
    }
}
