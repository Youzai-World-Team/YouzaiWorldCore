package top.csituka.youzaiworldcore.mixin.dimension;

import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.dimension.TwilightDimensionPortals;

/** 暮色传送器备用建门时按绑定两端的维度类型换算坐标。 */
@Pseudo
@Mixin(targets = "twilightforest.world.TFTeleporter", remap = false)
public abstract class TwilightTeleporterScaleMixin {
    @Inject(method = "getHorizontalScale", at = @At("HEAD"), cancellable = true, remap = false)
    private static void youzaiworldcore$boundScale(ServerLevel level, CallbackInfoReturnable<Double> result) {
        if (TwilightDimensionPortals.hasDestination(level))
            result.setReturnValue(TwilightDimensionPortals.scaleForDestination(level));
    }
}
