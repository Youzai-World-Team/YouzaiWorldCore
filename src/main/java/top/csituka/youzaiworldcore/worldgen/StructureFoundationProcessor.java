package top.csituka.youzaiworldcore.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 按刚性模板的实际底层轮廓补地基，材料由模板池引用的处理器列表指定。 */
@SuppressWarnings("null")
public record StructureFoundationProcessor(BlockState material) implements StructureProcessor {
    private static final MapCodec<StructureFoundationProcessor> CODEC = BlockState.CODEC.fieldOf("material")
            .xmap(StructureFoundationProcessor::new, StructureFoundationProcessor::material);
    // 流云群岛允许的地表落差为 20 格。超出探测范围时保留天然悬崖，避免向虚空伸出断柱。
    private static final int MAX_DEPTH = 24;

    /** 在世界生成数据包加载前注册，只有显式引用处理器的模板才会补地基。 */
    public static void register() {
        var id = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "foundation");
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id, CODEC);
        DebugLogger.bootstrap().debug("StructureFoundation", "注册结构地基处理器 {}", id);
    }

    /** 从数据包读取地基方块状态。 */
    @Override
    public MapCodec<StructureFoundationProcessor> codec() {
        return CODEC;
    }

    /** 只处理旋转、拼图替换和区块裁剪后的底层。地基先于模板放置，避免沙砾失去支撑。 */
    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos origin, BlockPos pivot,
            List<StructureBlockInfo> original, List<StructureBlockInfo> placed, StructurePlaceSettings settings) {
        var bounds = settings.getBoundingBox();
        int minY = Math.max(level.getMinY(), origin.getY() - MAX_DEPTH - 1);
        if (bounds != null) minY = Math.max(minY, bounds.minY());
        var foundation = new ArrayList<StructureBlockInfo>();
        var cursor = new BlockPos.MutableBlockPos();
        for (var block : placed) {
            var floor = block.pos();
            if (floor.getY() != origin.getY() || bounds != null && !bounds.isInside(floor)) continue;
            var state = block.state();
            if (state.isAir() || state.is(Blocks.STRUCTURE_VOID) || state.is(Blocks.JIGSAW)
                    || state.canBeReplaced() || state.hasBlockEntity()) continue;

            // 先找到能承重的落点，整列确认后再从下往上补齐。绝不写入邻区块或覆盖箱子。
            cursor.set(floor);
            while (cursor.getY() > minY) {
                cursor.move(Direction.DOWN);
                var below = level.getBlockState(cursor);
                if (below.hasBlockEntity()) break;
                if (below.isAir() || below.canBeReplaced()) continue;
                if (below.isFaceSturdy(level, cursor, Direction.UP)) {
                    for (int y = cursor.getY() + 1; y < floor.getY(); y++) {
                        foundation.add(new StructureBlockInfo(floor.atY(y), material, null));
                    }
                }
                break;
            }
        }
        if (foundation.isEmpty()) return placed;
        foundation.addAll(placed);
        return foundation;
    }
}
