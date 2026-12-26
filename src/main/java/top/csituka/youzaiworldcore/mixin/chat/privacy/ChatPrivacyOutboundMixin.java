package top.csituka.youzaiworldcore.mixin.chat.privacy;

import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import top.csituka.youzaiworldcore.chat.ChatArchive;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;

/** 发送前再次剔除签名；保持玩家聊天包、频道、过滤结果和统一归档 ID。 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ChatPrivacyOutboundMixin {
    @ModifyVariable(method = "sendPlayerChatMessage", at = @At("HEAD"), argsOnly = true)
    private PlayerChatMessage youzaiworldcore$strip(PlayerChatMessage message) {
        if (!ChatPrivacySettings.enabled() || !message.hasSignature()) return message;
        ChatArchive.ensureMessageId(message);
        return message.removeSignature();
    }
}
