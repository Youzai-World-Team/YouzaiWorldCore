package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 不自动吸走附近掉落物和经验，避免玩家通过物品消失发现管理员。 */
@Mixin(Player.class)
public abstract class InvisibilityPlayerTouchMixin {
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$notPickable(CallbackInfoReturnable<Boolean> cir) {
        if (InvisibilityManager.isInvisible((Player) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "touch", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noPassivePickup(Entity entity, CallbackInfo ci) {
        if (InvisibilityManager.isInvisible((Player) (Object) this)) ci.cancel();
    }
}
