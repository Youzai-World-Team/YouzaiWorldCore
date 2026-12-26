package top.csituka.youzaiworldcore.mixin.chat;

import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.ChatType;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.chat.ChatArchive;

/** 记录实际发出的玩家聊天与私信，沿用玩家消息链路和统一归档 ID；聊天保护可移除签名。 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ChatArchivePlayerMixin {
    @Shadow public net.minecraft.server.level.ServerPlayer player;
    @Inject(method = "sendPlayerChatMessage", at = @At("HEAD"))
    private void youzaiworldcore$archive(PlayerChatMessage message, ChatType.Bound parameters, CallbackInfo ci) {
        ChatArchive.player(player, message, parameters);
    }
}
