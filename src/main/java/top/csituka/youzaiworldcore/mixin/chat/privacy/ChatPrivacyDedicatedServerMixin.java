package top.csituka.youzaiworldcore.mixin.chat.privacy;

import net.minecraft.server.dedicated.DedicatedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;

/** 聊天保护开启时关闭运行期强制安全档案，不改写 server.properties；参考 No Chat Reports。 */
@Mixin(DedicatedServer.class)
public abstract class ChatPrivacyDedicatedServerMixin {
    @Inject(method = "enforceSecureProfile", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$allowUnsigned(CallbackInfoReturnable<Boolean> cir) {
        if (ChatPrivacySettings.enabled()) cir.setReturnValue(false);
    }
}
