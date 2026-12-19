package top.csituka.youzaiworldcore.mixin.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.dimension.DimensionManager;
import top.csituka.youzaiworldcore.dimension.TwilightDimensionPortals;

/** 可选暮色兼容：管理创建入口和双向目的地，保留原模组的水池及实体进门规则。 */
@Pseudo
@Mixin(targets = "twilightforest.block.TFPortalBlock", remap = false)
public abstract class TwilightPortalDimensionMixin {
    @Inject(method = "tryToCreatePortal", at = @At("HEAD"), cancellable = true, remap = false)
    private void youzaiworldcore$requireBinding(ServerLevel level, BlockPos pos, ItemEntity catalyst, Player player,
            CallbackInfoReturnable<Boolean> result) {
        if (DimensionManager.find(level) != null && !TwilightDimensionPortals.hasDestination(level))
            result.setReturnValue(false);
    }

    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true, remap = false)
    private void youzaiworldcore$route(ServerLevel level, Entity entity, BlockPos pos,
            CallbackInfoReturnable<TeleportTransition> result) {
        if (DimensionManager.find(level) != null)
            result.setReturnValue(TwilightDimensionPortals.destination(level, entity, pos));
    }
}
