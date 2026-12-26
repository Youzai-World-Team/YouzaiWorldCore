package top.csituka.youzaiworldcore.mixin.chat.privacy;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;

/** 忽略客户端聊天公钥会话，使原版继续使用无签名解码器；参考 No Chat Reports。 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ChatPrivacySessionMixin {
    @Inject(method = "handleChatSessionUpdate", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$ignoreSession(CallbackInfo ci) {
        if (ChatPrivacySettings.enabled()) ci.cancel();
    }
}
