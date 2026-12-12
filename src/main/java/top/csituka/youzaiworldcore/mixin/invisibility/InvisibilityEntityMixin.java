package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 隐身者不会被碰撞、推动、压力板或绊线被动暴露；不改变其创造模式。 */
@Mixin(Entity.class)
public abstract class InvisibilityEntityMixin {
    @Inject(method = "isIgnoringBlockTriggers", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$ignoreTriggers(CallbackInfoReturnable<Boolean> cir) {
        if (InvisibilityManager.isInvisible((Entity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "isSilent", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$quietEntity(CallbackInfoReturnable<Boolean> cir) {
        if (InvisibilityManager.isInvisible((Entity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = {"canCollideWith", "canBeCollidedWith"}, at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noCollision(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (InvisibilityManager.isInvisible((Entity) (Object) this) || InvisibilityManager.isInvisible(other)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noPushing(Entity other, CallbackInfo ci) {
        if (InvisibilityManager.isInvisible((Entity) (Object) this) || InvisibilityManager.isInvisible(other)) ci.cancel();
    }

    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hideEvenFromTeam(Player observer, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self != observer && InvisibilityManager.isInvisible(self)) cir.setReturnValue(true);
    }
}
