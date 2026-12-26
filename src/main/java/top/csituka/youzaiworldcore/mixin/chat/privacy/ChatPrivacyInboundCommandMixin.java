package top.csituka.youzaiworldcore.mixin.chat.privacy;

import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyPackets;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;

/** 剔除聊天命令参数签名，保留原版命令执行与权限检查；参考 No Chat Reports。 */
@Mixin(ServerboundChatCommandSignedPacket.class)
public abstract class ChatPrivacyInboundCommandMixin {
    @SuppressWarnings("null")
    @Inject(method = "handle(Lnet/minecraft/network/protocol/game/ServerGamePacketListener;)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$strip(ServerGamePacketListener listener, CallbackInfo ci) {
        if (!ChatPrivacySettings.enabled())
            return;
        ServerboundChatCommandSignedPacket packet = (ServerboundChatCommandSignedPacket) (Object) this;
        ServerboundChatCommandSignedPacket stripped = ChatPrivacyPackets.strip(packet);
        if (stripped != packet) {
            ci.cancel();
            listener.handleSignedChatCommand(stripped);
        }
    }
}
