package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 取消实体接触与敌对目标资格，避免其他实体对隐身者产生被动反应。 */
@Mixin(LivingEntity.class)
public abstract class InvisibilityLivingEntityMixin {
    @Inject(method = {"canBeSeenAsEnemy", "canBeSeenByAnyone", "isPushable", "isPickable"},
            at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$excludeHiddenPlayer(CallbackInfoReturnable<Boolean> cir) {
        if (InvisibilityManager.isInvisible((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noEntityContacts(CallbackInfo ci) {
        if (InvisibilityManager.isInvisible((LivingEntity) (Object) this)) ci.cancel();
    }
}
