package top.csituka.youzaiworldcore.dimension;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.TeleportTransition;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.mixin.dimension.TwilightTeleporterAccessor;

/** 暮色森林的受管理维度路由；只引用原版类型，暮色未安装时保留配置并禁用绑定。 */
@SuppressWarnings("null")
public final class TwilightDimensionPortals {
    private TwilightDimensionPortals() { }

    public static void requireInstalled() {
        if (!FabricLoader.getInstance().isModLoaded("twilightforest"))
            throw new IllegalArgumentException("未安装暮色森林模组，无法设置暮色森林传送门绑定");
    }

    private static @Nullable Identifier target(ManagedDimension definition) {
        return definition.kind == ManagedDimension.Kind.TWILIGHT_FOREST && definition.parent != null
                ? definition.parent : definition.twilightForest;
    }

    /** 激活范围使用实际绑定，不修改暮色的全局原点维度或其他维度开关。 */
    public static boolean hasDestination(ServerLevel level) {
        var definition = DimensionManager.find(level);
        return definition != null && target(definition) != null;
    }

    /** 沿用暮色寻找、创建传送门及安全落点逻辑，按原版维度类型换算坐标。 */
    public static @Nullable TeleportTransition destination(ServerLevel current, Entity entity, BlockPos entry) {
        var definition = DimensionManager.find(current);
        if (definition == null || target(definition) == null) return null;
        var next = DimensionManager.get(current.getServer()).level(target(definition));
        double scale = DimensionType.getTeleportationScale(current.dimensionType(), next.dimensionType());
        var approximate = next.getWorldBorder().clampToBounds(entry.getX() * scale, entry.getY(), entry.getZ() * scale);
        return TwilightTeleporterAccessor.youzaiworldcore$createTransition(entity, next, approximate, false);
    }

    /** 修正暮色备用建门路径中的固定维度比例，避免任意模板绑定后落到错误坐标。 */
    public static double scaleForDestination(ServerLevel destination) {
        var definition = DimensionManager.find(destination);
        if (definition == null || target(definition) == null) throw new IllegalArgumentException("维度没有暮色森林绑定");
        var source = DimensionManager.get(destination.getServer()).level(target(definition));
        return DimensionType.getTeleportationScale(source.dimensionType(), destination.dimensionType());
    }
}
