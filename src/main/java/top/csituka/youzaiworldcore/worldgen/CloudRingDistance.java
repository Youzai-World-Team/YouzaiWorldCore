package top.csituka.youzaiworldcore.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Interval;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 悠哉世界云环的有符号水平距离（格）。环内为负，环外为正。
 * 湖盆、空岛和地下回廊共享同一条轮廓线，宽度、高度与侵蚀仍由数据包决定。
 */
@SuppressWarnings("null")
public record CloudRingDistance(int spacing) implements DensityFunction {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "cloud_ring_distance");
    private static final MapCodec<CloudRingDistance> CODEC = Codec.intRange(96, 512).fieldOf("spacing")
            .xmap(CloudRingDistance::new, CloudRingDistance::spacing);

    /** 在两端加载维度数据包之前注册密度函数类型。 */
    public static void register() {
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, ID, CODEC);
        DebugLogger.bootstrap().debug("CloudRingDistance", "注册云环距离函数 {}", ID);
    }

    @Override public MapCodec<CloudRingDistance> codec() { return CODEC; }
    @Override public int domainAxes() { return AXIS_X | AXIS_Z; }
    @Override public Interval range() { return Interval.of(-spacing * 0.5F, spacing * 0.5F); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { return this; }

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        // 随机源使用当前维度的实际种子。编译后仅保留不可变参数，区块生成顺序不影响结果。
        return new Sampler(spacing, context.createRandom(ID).nextInt());
    }

    private record Sampler(int spacing, int salt) implements DensitySampler {
        @Override
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            int cellX = Math.floorDiv(x, spacing);
            int cellZ = Math.floorDiv(z, spacing);
            float localX = x - cellX * spacing;
            float localZ = z - cellZ * spacing;
            float best = spacing * 0.5F;
            // 圆心限在单元的 18%～82%，半径不超过 37%。再远的圆不可能影响截断距离内的列。
            for (int dz = -1; dz <= 1; ++dz) {
                int row = Mth.murmurHash3Mixer(salt ^ (cellZ + dz));
                for (int dx = -1; dx <= 1; ++dx) {
                    int bits = Mth.murmurHash3Mixer(row + cellX + dx);
                    float cx = spacing * (dx + 0.18F + (bits & 1023) * (0.64F / 1023));
                    float cz = spacing * (dz + 0.18F + (bits >>> 10 & 1023) * (0.64F / 1023));
                    float radius = spacing * (0.23F + (bits >>> 20) * (0.14F / 4095));
                    float u = localX - cx;
                    float v = localZ - cz;
                    best = Math.min(best, Mth.sqrt(u * u + v * v) - radius);
                }
            }
            return best;
        }

        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
            // 同列共用一次计算，兼容原版插值网格和逐点地表探测。
            for (int z = 0; z < volume.sizeZ(); ++z) {
                for (int x = 0; x < volume.sizeX(); ++x) {
                    float value = sampleValue(context, volume.blockX(x), 0, volume.blockZ(z));
                    output.setRange(volume.indexUnchecked(x, 0, z), volume.sizeY(), value);
                }
            }
        }
    }
}
