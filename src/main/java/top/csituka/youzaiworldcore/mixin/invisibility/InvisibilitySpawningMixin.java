package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 隐身者不单独激活原版自然刷怪范围。 */
@Mixin(ChunkMap.class)
public abstract class InvisibilitySpawningMixin {
    @Inject(method = "playerIsCloseEnoughForSpawning", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$ignoreHiddenSpawningPlayer(ServerPlayer player, ChunkPos chunk,
            CallbackInfoReturnable<Boolean> cir) {
        if (InvisibilityManager.isInvisible(player)) cir.setReturnValue(false);
    }
}
