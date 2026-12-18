package top.csituka.youzaiworldcore.mixin.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.dimension.DimensionManager;
import top.csituka.youzaiworldcore.dimension.DimensionPortals;

/** 受管理维度的末地进入和返回；未配置绑定时阻止传送。 */
@Mixin(EndPortalBlock.class)
public abstract class EndPortalDimensionMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$route(ServerLevel current, Entity entity, BlockPos entry,
            CallbackInfoReturnable<TeleportTransition> cir) {
        if (DimensionManager.find(current) != null) cir.setReturnValue(DimensionPortals.endDestination(current, entity));
    }
}
