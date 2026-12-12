package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 已锁定的目标和新目标都不向隐身玩家追击。 */
@Mixin(Mob.class)
public abstract class InvisibilityMobTargetMixin {
    @Inject(method = "getTarget", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$hideExistingTarget(CallbackInfoReturnable<LivingEntity> cir) {
        if (cir.getReturnValue() != null && InvisibilityManager.isInvisible(cir.getReturnValue())) cir.setReturnValue(null);
    }

    @ModifyVariable(method = "setTarget", at = @At("HEAD"), argsOnly = true)
    private @Nullable LivingEntity youzaiworldcore$rejectHiddenTarget(@Nullable LivingEntity target) {
        return target != null && InvisibilityManager.isInvisible(target) ? null : target;
    }
}
