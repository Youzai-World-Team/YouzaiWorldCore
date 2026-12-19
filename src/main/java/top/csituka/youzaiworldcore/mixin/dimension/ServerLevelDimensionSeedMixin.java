package top.csituka.youzaiworldcore.mixin.dimension;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.dimension.DimensionManager;

/** 独立种子覆盖原版区块随机状态和结构检查；受管理维度不启动末影龙战斗。 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelDimensionSeedMixin {
    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$seed(CallbackInfoReturnable<Long> cir) {
        var level = (ServerLevel) (Object) this;
        var definition = DimensionManager.find(level);
        if (definition != null)
            cir.setReturnValue(definition.seed);
    }

    @SuppressWarnings("null")
    @Inject(method = "getRespawnData", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$spawn(
            CallbackInfoReturnable<net.minecraft.world.level.storage.LevelData.RespawnData> cir) {
        var level = (ServerLevel) (Object) this;
        var definition = DimensionManager.find(level);
        if (definition != null)
            cir.setReturnValue(net.minecraft.world.level.storage.LevelData.RespawnData.of(
                    level.dimension(), definition.spawn, 0, 0));
    }

    @SuppressWarnings("null")
    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getWorldGenSettings()Lnet/minecraft/world/level/levelgen/WorldGenSettings;"))
    private WorldGenSettings youzaiworldcore$generationSettings(WorldGenSettings original) {
        var definition = DimensionManager.find((ServerLevel) (Object) this);
        return definition == null ? original
                : new WorldGenSettings(original.options().withSeed(java.util.OptionalLong.of(definition.seed))
                        .withStructures(definition.structures), original.dimensions());
    }

    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;hasEnderDragonFight()Z"))
    private boolean youzaiworldcore$disableDragon(boolean original) {
        return original && DimensionManager.find((ServerLevel) (Object) this) == null;
    }
}
