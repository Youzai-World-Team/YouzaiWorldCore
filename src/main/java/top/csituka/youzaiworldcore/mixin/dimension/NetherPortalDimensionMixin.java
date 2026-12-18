package top.csituka.youzaiworldcore.mixin.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.TeleportTransition;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.dimension.DimensionManager;
import top.csituka.youzaiworldcore.dimension.ManagedDimension;

/** 只改受管理维度的目的地与固定 8:1 比例，寻找、创建传送门及实体姿态沿用原版。 */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalDimensionMixin {
    @Invoker("getExitPortal")
    public abstract @Nullable TeleportTransition youzaiworldcore$getExitPortal(ServerLevel level, Entity entity,
            BlockPos entry, BlockPos approximateExit, boolean toNether, WorldBorder border);

    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$route(ServerLevel current, Entity entity, BlockPos entry,
            CallbackInfoReturnable<TeleportTransition> cir) {
        var definition = DimensionManager.find(current);
        if (definition == null) return;
        boolean returning = definition.kind == ManagedDimension.Kind.NETHER && definition.parent != null;
        var targetId = returning ? definition.parent : definition.nether;
        if (targetId == null) { cir.setReturnValue(null); return; }
        var target = DimensionManager.get(current.getServer()).level(targetId);
        var border = target.getWorldBorder();
        double scale = returning ? 8.0 : 0.125;
        var approximate = border.clampToBounds(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
        cir.setReturnValue(youzaiworldcore$getExitPortal(target, entity, entry, approximate, !returning, border));
    }
}
