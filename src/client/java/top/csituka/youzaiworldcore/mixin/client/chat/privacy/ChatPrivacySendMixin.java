package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatSessionUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyPackets;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 最终发送入口强制剔除普通聊天和命令签名，并阻止聊天公钥会话发送。 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ChatPrivacySendMixin {
    @ModifyVariable(method = "send", at = @At("HEAD"), argsOnly = true)
    private Packet<?> youzaiworldcore$strip(Packet<?> packet) {
        return ChatPrivacyClientSettings.enabled() ? ChatPrivacyPackets.strip(packet) : packet;
    }

    @Inject(method = "send", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$blockSession(Packet<?> packet, CallbackInfo ci) {
        if (ChatPrivacyClientSettings.enabled() && packet instanceof ServerboundChatSessionUpdatePacket) ci.cancel();
    }
}
