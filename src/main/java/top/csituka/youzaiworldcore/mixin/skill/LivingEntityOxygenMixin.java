package top.csituka.youzaiworldcore.mixin.skill;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.skill.AttributeManager;

@Mixin(LivingEntity.class)
public class LivingEntityOxygenMixin {

    @Inject(method = "decreaseAirSupply", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$slowOxygenConsumption(int currentAir, CallbackInfoReturnable<Integer> cir) {
        int result = cir.getReturnValue();
        int baseDecrease = currentAir - result;
        if (baseDecrease <= 0) return;
        if (!((Object) this instanceof ServerPlayer player)) return;
        int decrease = AttributeManager.applyOxygenConsumption(player.getUUID(), baseDecrease);
        cir.setReturnValue(currentAir - decrease);
    }
}
