package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;
import top.csituka.youzaiworldcore.client.config.TelemetryClientSettings;

/** 禁用聊天签名密钥及 Mojang 遥测能力，不请求或同步等待签名密钥；参考 No Chat Reports。 */
@Mixin(Minecraft.class)
public abstract class ChatPrivacyMinecraftMixin {
    @Inject(method = "getProfileKeyPairManager", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noKeys(CallbackInfoReturnable<ProfileKeyPairManager> cir) {
        if (ChatPrivacyClientSettings.enabled()) cir.setReturnValue(ProfileKeyPairManager.EMPTY_KEY_MANAGER);
    }

    @Inject(method = {"allowsTelemetry", "extraTelemetryAvailable"}, at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noTelemetry(CallbackInfoReturnable<Boolean> cir) {
        if (TelemetryClientSettings.disabled()) cir.setReturnValue(false);
    }
}
