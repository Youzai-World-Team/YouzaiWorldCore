package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.invisibility.InvisibilityContainers;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 跳过隐身者对公开 openCount 的修改，关闭也不会向其他人发送动画和声音。 */
@Mixin(ShulkerBoxBlockEntity.class)
public abstract class ShulkerBoxBlockEntityInteractionMixin {
    @Shadow private int openCount;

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
            InvisibilityContainers.show(player, (ShulkerBoxBlockEntity) (Object) this, open, Math.max(0, openCount));
            ci.cancel();
        }
    }
}
