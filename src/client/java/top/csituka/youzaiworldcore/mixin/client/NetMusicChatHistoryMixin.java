package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.netmusic.NetMusicClientCommand;

/** 本机音乐密钥不进入原版聊天和指令历史。 */
@Mixin(ChatComponent.class)
abstract class NetMusicChatHistoryMixin {
    @Inject(method = "addRecentChat", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$skipMusicCredential(String message, CallbackInfo callback) {
        if (NetMusicClientCommand.isSecretChat(message)) callback.cancel();
    }
}
