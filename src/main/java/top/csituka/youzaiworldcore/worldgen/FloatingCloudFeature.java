package top.csituka.youzaiworldcore.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.block.YouzaiBlocks;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 流云群岛上空的实体云。位置由放置特征指定，云形和矿簇共用本次生成的随机源。 */
@SuppressWarnings("null")
public record FloatingCloudFeature() implements Feature {
    private static final MapCodec<FloatingCloudFeature> TYPE = MapCodec.unit(FloatingCloudFeature::new);
    // 最远的云瓣中心偏移 9 格，半径 6 格，始终落在当前区块和紧邻区块的可写范围内。
    private static final int RADIUS = 15;
    private static final int WIDTH = 2 * RADIUS + 1;

    /** 在加载群系数据前注册云团特征类型。 */
    public static void register() {
        var id = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "floating_cloud");
        Registry.register(BuiltInRegistries.FEATURE_TYPE, id, TYPE);
        DebugLogger.bootstrap().debug("FloatingCloudFeature", "注册悠哉世界云团特征 {}", id);
    }

    @Override
    public MapCodec<FloatingCloudFeature> codec() {
        return TYPE;
    }

    /** 先检查整团云和上下各一格的净空，避开浮岛、树冠、建筑和其他云团。 */
    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (level.getLevel().dimension() != YouzaiTravel.WORLD) return false;

        int[] heights = new int[WIDTH * WIDTH];
        puff(heights, 0, 0, 8 + random.nextInt(3), 5 + random.nextInt(2));
        boolean alongX = random.nextBoolean();
        for (int sign : new int[]{-1, 1}) {
            int offset = sign * (8 + random.nextInt(2));
            int drift = random.nextIntBetweenInclusive(-3, 3);
            puff(heights, alongX ? offset : drift, alongX ? drift : offset, 5 + random.nextInt(2), 3 + random.nextInt(2));
            offset = sign * (5 + random.nextInt(2));
            drift = random.nextIntBetweenInclusive(-5, 5);
            puff(heights, alongX ? drift : offset, alongX ? offset : drift, 4 + random.nextInt(2), 2 + random.nextInt(2));
        }

        var cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < heights.length; i++) {
            int height = heights[i];
            if (height == 0) continue;
            for (int y = -height / 3 - 1; y <= height; y++) {
                cursor.setWithOffset(origin, i % WIDTH - RADIUS, y, i / WIDTH - RADIUS);
                if (level.isOutsideBuildHeight(cursor) || !level.isEmptyBlock(cursor)) return false;
            }
        }
        for (int i = 0; i < heights.length; i++) {
            int height = heights[i];
            for (int y = -height / 3; y < height; y++) {
                cursor.setWithOffset(origin, i % WIDTH - RADIUS, y, i / WIDTH - RADIUS);
                setBlock(level, cursor, YouzaiBlocks.CLOUD_BLOCK.defaultBlockState());
            }
        }

        // 云顶露出一块矿石，其下相连的 2～5 块埋在厚实的云心，挖完整簇后仍有云底。
        int x = random.nextIntBetweenInclusive(-3, 3);
        int z = random.nextIntBetweenInclusive(-3, 3);
        BlockPos top = origin.offset(x, heights[index(x, z)] - 1, z);
        var ore = YouzaiBlocks.YUNFU_ORE.defaultBlockState();
        setBlock(level, top, ore);
        setBlock(level, top.below(), ore);
        BlockPos core = top.below(2);
        setBlock(level, core, ore);
        Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        for (int count = random.nextInt(4); count > 0; count--) {
            setBlock(level, core.relative(side), ore);
            side = side.getClockWise();
        }
        return true;
    }

    /** 叠加半椭球的上轮廓，云底只随厚度稍微下沉。 */
    private static void puff(int[] heights, int cx, int cz, int radius, int height) {
        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                double depth = 1.0 - (double) (x * x + z * z) / (radius * radius);
                if (depth <= 0) continue;
                int index = index(cx + x, cz + z);
                heights[index] = Math.max(heights[index], (int) Math.ceil(height * Math.sqrt(depth)));
            }
        }
    }

    private static int index(int x, int z) {
        return (z + RADIUS) * WIDTH + x + RADIUS;
    }
}
