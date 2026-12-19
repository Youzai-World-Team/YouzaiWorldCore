package top.csituka.youzaiworldcore.mixin.dimension;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.dimension.DimensionManager;
import top.csituka.youzaiworldcore.dimension.TwilightDimensionPortals;

/** 将受管理维度的激活范围接入暮色的实际玩家检测，权限、材料和检测频率仍由暮色负责。 */
@Pseudo
@Mixin(targets = "twilightforest.events.ProgressionEvents", remap = false)
public abstract class TwilightPortalActivationMixin {
    @Inject(method = "checkForPortalCreation", at = @At("HEAD"), cancellable = true, remap = false)
    private static void youzaiworldcore$requireBinding(ServerPlayer player, ServerLevel level, float range, CallbackInfo result) {
        if (DimensionManager.find(level) != null && !TwilightDimensionPortals.hasDestination(level)) result.cancel();
    }

    @ModifyExpressionValue(method = "checkForPortalCreation", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/resources/Identifier;equals(Ljava/lang/Object;)Z"), remap = false)
    private static boolean youzaiworldcore$allowBoundOrigin(boolean original, ServerPlayer player, ServerLevel level, float range) {
        return original || TwilightDimensionPortals.hasDestination(level);
    }
}
