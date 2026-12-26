package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 同时覆盖原版与 YZUI 接收的系统、未签名和修改消息标记。 */
@Mixin(GuiMessageTag.class)
public abstract class ChatPrivacyTagMixin {
    @Inject(method = {"system", "systemSinglePlayer", "chatNotSecure", "chatModified"}, at = @At("HEAD"), cancellable = true)
    private static void youzaiworldcore$hide(CallbackInfoReturnable<GuiMessageTag> cir) {
        if (ChatPrivacyClientSettings.hideIndicators()) cir.setReturnValue(null);
    }
}
