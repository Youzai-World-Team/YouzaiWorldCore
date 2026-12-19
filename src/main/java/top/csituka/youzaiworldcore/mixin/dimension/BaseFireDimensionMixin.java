package top.csituka.youzaiworldcore.mixin.dimension;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.dimension.DimensionManager;
import top.csituka.youzaiworldcore.dimension.ManagedDimension;

/** 按实际下界绑定开放原版点火和门框检测，保留原版尺寸、方块与点火规则。 */
@Mixin(BaseFireBlock.class)
public abstract class BaseFireDimensionMixin {
    @Inject(method = "inPortalDimension", at = @At("HEAD"), cancellable = true)
    private static void youzaiworldcore$allowBoundNether(Level level, CallbackInfoReturnable<Boolean> result) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        var definition = DimensionManager.find(serverLevel);
        if (definition != null) {
            result.setReturnValue(definition.nether != null
                    || definition.kind == ManagedDimension.Kind.NETHER && definition.parent != null);
        }
    }
}
