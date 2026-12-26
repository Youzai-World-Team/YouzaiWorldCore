package top.csituka.youzaiworldcore.mixin.chat.privacy;

import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;

/** 服务端有意移除签名时不在聊天日志附加未验证标记；参考 No Chat Reports。 */
@Mixin(PlayerList.class)
public abstract class ChatPrivacyServerLogMixin {
    @Inject(method = "verifyChatTrusted", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$trusted(CallbackInfoReturnable<Boolean> cir) {
        if (ChatPrivacySettings.enabled()) cir.setReturnValue(true);
    }
}
