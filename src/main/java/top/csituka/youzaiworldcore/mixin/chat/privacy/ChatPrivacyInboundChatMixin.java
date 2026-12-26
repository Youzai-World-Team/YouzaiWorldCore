package top.csituka.youzaiworldcore.mixin.chat.privacy;

import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyPackets;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;

/** 解码前剔除客户端聊天签名，仍由原版处理正文和最后已见确认；参考 No Chat Reports。 */
@Mixin(ServerboundChatPacket.class)
public abstract class ChatPrivacyInboundChatMixin {
    @SuppressWarnings("null")
    @Inject(method = "handle(Lnet/minecraft/network/protocol/game/ServerGamePacketListener;)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$strip(ServerGamePacketListener listener, CallbackInfo ci) {
        if (!ChatPrivacySettings.enabled())
            return;
        ServerboundChatPacket packet = (ServerboundChatPacket) (Object) this;
        ServerboundChatPacket stripped = ChatPrivacyPackets.strip(packet);
        if (stripped != packet) {
            ci.cancel();
            listener.handleChat(stripped);
        }
    }
}
