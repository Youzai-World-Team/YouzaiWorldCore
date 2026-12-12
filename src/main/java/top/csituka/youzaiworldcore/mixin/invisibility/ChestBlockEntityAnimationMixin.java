package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.invisibility.InvisibilityContainers;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 隐身者不参与箱子、木桶和末影箱的公开开启计数；普通玩家完全走原版逻辑。 */
@Mixin({ChestBlockEntity.class, BarrelBlockEntity.class, EnderChestBlockEntity.class})
public abstract class ChestBlockEntityAnimationMixin {
    @Shadow(remap = false) @Final private ContainerOpenersCounter openersCounter;

    @Inject(method = "startOpen", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$privateOpen(ContainerUser user, CallbackInfo ci) {
        youzaiworldcore$privateInteraction(user, true, ci);
    }

    @Inject(method = "stopOpen", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$privateClose(ContainerUser user, CallbackInfo ci) {
        youzaiworldcore$privateInteraction(user, false, ci);
    }

    private void youzaiworldcore$privateInteraction(ContainerUser user, boolean open, CallbackInfo ci) {
        if (user.getLivingEntity() instanceof ServerPlayer player && InvisibilityManager.isInvisible(player)) {
            InvisibilityContainers.show(player, (BlockEntity) (Object) this, open,
                    ((InvisibilityContainerCounterAccessor) openersCounter).youzaiworldcore$publicOpenCount());
            ci.cancel();
        }
    }
}
