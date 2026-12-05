package top.csituka.youzaiworldcore.mixin.client.dynamiclight;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLights;

/** 26.3 的方块与流体光照共同入口；只修饰渲染结果，不写入 LevelLightEngine。 */
@Mixin(LightCoordsUtil.class)
public abstract class LightCoordsUtilMixin {
    @ModifyReturnValue(method = "getLightCoords(Lnet/minecraft/util/LightCoordsUtil$BrightnessGetter;"
            + "Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"))
    private static int youzaiworldcore$dynamicLight(int original, LightCoordsUtil.BrightnessGetter brightness,
            BlockAndLightGetter view, BlockState state, BlockPos pos) {
        // 直接修饰 int 返回值，关闭时也不产生 CallbackInfo 或整数装箱。
        return DynamicLights.apply(view, pos, original);
    }
}
