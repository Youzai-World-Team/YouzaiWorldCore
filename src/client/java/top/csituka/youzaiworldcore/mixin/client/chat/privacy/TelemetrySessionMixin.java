package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import com.mojang.authlib.minecraft.TelemetrySession;
import com.mojang.authlib.services.MinecraftServicesUserApiService;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.TelemetryClientSettings;

/** 在 Authlib 会话源头禁用 Mojang 遥测；参考 No Chat Reports。 */
@Mixin(value = MinecraftServicesUserApiService.class, remap = false)
public abstract class TelemetrySessionMixin {
    @Inject(method = "newTelemetrySession", at = @At("HEAD"), cancellable = true, remap = false)
    private void youzaiworldcore$disable(CallbackInfoReturnable<TelemetrySession> cir) {
        if (TelemetryClientSettings.disabled()) cir.setReturnValue(TelemetrySession.DISABLED);
    }
}
