package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 所有后续入服、换维度和重新接近都经过同一可见性判断。 */
@Mixin(ServerPlayer.class)
public abstract class InvisibilityServerPlayerMixin {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hideFromTracking(ServerPlayer observer, CallbackInfoReturnable<Boolean> cir) {
        if (!InvisibilityManager.canSee(observer, ((ServerPlayer) (Object) this).getUUID())) {
            cir.setReturnValue(false);
        }
    }

    @WrapMethod(method = {"tick", "doTick"})
    private void youzaiworldcore$ownTickEffects(Operation<Void> original) {
        InvisibilityManager.withActor((ServerPlayer) (Object) this, () -> {
            original.call();
            return null;
        });
    }
}
