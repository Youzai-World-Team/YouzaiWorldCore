package top.csituka.youzaiworldcore.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 按维度类型限制矿脉生成，避免复用下界生物群系的其他维度也生成烈焰矿。 */
public enum NetherPlacementFilter implements PlacementFilter {
    INSTANCE;

    private static final MapCodec<NetherPlacementFilter> CODEC = MapCodec.unit(INSTANCE);

    /** 在两端注册表冻结前登记过滤器，供放置特征 JSON 使用。 */
    public static void register() {
        Registry.register(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "nether_only"), CODEC);
    }

    /** 原版下界和使用原版下界维度类型的独立下界均可生成。 */
    @Override
    public boolean shouldPlace(@NonNull PlacementContext context, @NonNull RandomSource random, @NonNull BlockPos pos) {
        return context.getLevel().getLevel().dimensionTypeRegistration().is(BuiltinDimensionTypes.NETHER);
    }

    /** 此过滤器无需额外参数。 */
    @Override
    public @NonNull MapCodec<NetherPlacementFilter> codec() {
        return CODEC;
    }
}
