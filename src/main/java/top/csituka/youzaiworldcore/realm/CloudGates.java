package top.csituka.youzaiworldcore.realm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.block.CloudGateBlock;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.util.LoadedChunks;

import java.util.ArrayList;
import java.util.Comparator;

/** 在已加载区块中按水平位置配对云渡门。只在悠哉世界的空地生成返程门。 */
@SuppressWarnings("null")
final class CloudGates {
    private static final Identifier RETURN_GATE = Identifier.fromNamespaceAndPath(
            YouzaiworldCore.MOD_ID, "cloud_gate/return_gate");
    private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "cloud_gate_ground"));
    private static final Vec3i SIZE = new Vec3i(5, 6, 5);
    private static final int SEARCH = 12;
    private static final int MAX_SLOPE = 4;

    private CloudGates() {}

    /** 门底中心、可通行一侧和实际落脚点。原门消失时以主世界的安全地表为准。 */
    record Destination(BlockPos anchor, Direction facing, BlockPos feet) {}

    /** 预览与穿越走相同的选址逻辑，只有真正穿越才放置返程门。 */
    @Nullable
    static Destination resolve(ServerPlayer player, ServerLevel level, BlockPos origin, boolean create) {
        // 票覆盖 3×3 区块。配对范围和建门范围相同，返程总能搜到入口所在的列。
        if (!LoadedChunks.covers(level, origin, origin, SEARCH + 3)) return null;
        var gates = new ArrayList<BlockPos>();
        for (var pos : ChunkPos.rangeClosed(ChunkPos.containing(origin), 1).toList()) {
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk == null) continue;
            chunk.findBlocks(CloudGateBlock::isAnchor, (base, state) -> {
                if (Math.abs(base.getX() - origin.getX()) <= SEARCH && Math.abs(base.getZ() - origin.getZ()) <= SEARCH) {
                    gates.add(base.immutable());
                }
            });
        }
        gates.sort(Comparator.comparingDouble(base -> base.distSqr(origin.atY(base.getY()))));
        for (var gate : gates) {
            if (CloudGateBlock.complete(level, gate)) {
                var exit = beside(player, level, gate);
                if (exit != null || level.dimension() != Level.OVERWORLD) return exit;
                break;
            }
        }
        if (level.dimension() == Level.OVERWORLD) {
            BlockPos feet = YouzaiTravel.landing(player, level, origin);
            if (feet == null) return null;
            var facing = player.level().getBlockState(origin).getValue(CloudGateBlock.FACING).getOpposite();
            return new Destination(feet, facing, feet);
        }
        if (level.dimension() != YouzaiTravel.WORLD) return null;

        // 所有请求都在服务器主线程完成查找及建门，同行玩家可直接复用刚生成的门。
        var template = level.getStructureTemplateManager().get(RETURN_GATE).orElse(null);
        if (template == null || !SIZE.equals(template.getSize())) {
            DebugLogger.SERVER.warn("CloudGates", "返程门模板 {} 缺失或尺寸不符", RETURN_GATE);
            return null;
        }
        BlockPos floor = site(level, origin);
        if (floor == null) return null;
        if (!create) {
            // return_gate 模板底边中心朝南，前方第一格是栈台。
            return new Destination(floor.above(), Direction.SOUTH, floor.above().south());
        }
        BlockPos min = floor.offset(-2, 0, -2);
        var settings = new StructurePlaceSettings().setIgnoreEntities(true)
                .setBoundingBox(BoundingBox.fromCorners(min, floor.offset(2, 5, 2)));
        if (!template.placeInWorld(level, min, min, settings, level.getRandom(), Block.UPDATE_CLIENTS)
                || !CloudGateBlock.complete(level, floor.above())) {
            return null;
        }
        supportPlatform(level, floor);
        DebugLogger.SERVER.info("CloudGates", "悠哉世界返程门已生成于 {}", floor);
        return beside(player, level, floor.above());
    }

    /** 返程门可建在已探索区域。用栈台原材填坡面空隙，不挖掉植被、云块或水源。 */
    private static void supportPlatform(ServerLevel level, BlockPos floor) {
        for (var tile : BlockPos.betweenClosed(floor.offset(-2, 0, -2), floor.offset(2, 0, 2))) {
            var base = tile.below();
            while (base.getY() >= floor.getY() - MAX_SLOPE && level.isEmptyBlock(base)) {
                base = base.below();
            }
            var ground = level.getBlockState(base);
            if (!ground.is(GROUND) && !ground.is(BlockTags.LOGS) && !ground.is(BlockTags.LEAVES)
                    && !ground.is(Blocks.WATER)) continue;
            for (int y = base.getY() + 1; y < floor.getY(); y++) {
                level.setBlock(tile.atY(y), level.getBlockState(tile), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** 两侧各留一排落点，避开门面本身及被封住的出口。 */
    @Nullable
    private static Destination beside(ServerPlayer player, ServerLevel level, BlockPos base) {
        Direction front = level.getBlockState(base).getValue(CloudGateBlock.FACING);
        for (Direction side : new Direction[]{front, front.getOpposite()}) {
            for (int dx : new int[]{0, -1, 1}) {
                BlockPos feet = base.relative(side).relative(side.getClockWise(), dx);
                BlockPos floor = feet.below();
                if (YouzaiTravel.safeFloor(level, floor, level.getBlockState(floor))
                        && YouzaiTravel.hasRoom(player, level, feet)) {
                    return new Destination(base, side, feet);
                }
            }
        }
        return null;
    }

    /** 优先平坦陆地，海上或密林树冠上可建栈台。整座门必须高于地表，不能覆盖已有方块或实体。 */
    @Nullable
    private static BlockPos site(ServerLevel level, BlockPos origin) {
        BlockPos fallback = null;
        int best = Integer.MAX_VALUE;
        var cursor = new BlockPos.MutableBlockPos();
        candidates:
        for (var pos : BlockPos.spiralAround(origin, SEARCH, Direction.EAST, Direction.SOUTH)) {
            int high = level.getMinY() - 1;
            int low = level.getMaxY();
            int penalty = 0;
            boolean hasSupport = false;
            for (int x = pos.getX() - 2; x <= pos.getX() + 2; x++) {
                for (int z = pos.getZ() - 2; z <= pos.getZ() + 2; z++) {
                    var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                    if (chunk == null) continue candidates;
                    int y = YouzaiTravel.surfaceHeight(chunk, Heightmap.Types.MOTION_BLOCKING, x, z);
                    var ground = chunk.getBlockState(cursor.set(x, y, z));
                    if (ground.is(Blocks.WATER) && ground.getFluidState().isSource()) {
                        penalty = Math.max(penalty, 4);
                    } else if (ground.is(BlockTags.LEAVES) || ground.is(BlockTags.LOGS)) {
                        penalty = 8;
                    } else if (!ground.is(GROUND)) {
                        continue candidates;
                    }
                    low = Math.min(low, y);
                    int surface = YouzaiTravel.surfaceHeight(chunk, Heightmap.Types.WORLD_SURFACE, x, z);
                    if (surface == y) hasSupport = true;
                    high = Math.max(high, surface);
                    if (high - low > MAX_SLOPE || penalty + high - low >= best) continue candidates;
                }
            }
            // 草丛等非承重方块占满栈台下方时，换一个位置，保留原有植被。
            if (!hasSupport) continue;
            BlockPos floor = new BlockPos(pos.getX(), high + 1, pos.getZ());
            BlockPos min = floor.offset(-2, 0, -2);
            BlockPos max = floor.offset(2, 5, 2);
            if (level.isOutsideBuildHeight(max) || !level.getWorldBorder().isWithinBounds(min)
                    || !level.getWorldBorder().isWithinBounds(max)
                    || !level.getEntities(null, new AABB(min.atY(low + 1)).minmax(new AABB(max))).isEmpty()) continue;
            // 低悬的云或玩家放置的云块不能被门框覆盖。
            for (var block : BlockPos.betweenClosed(min, max)) {
                if (!level.isEmptyBlock(block)) continue candidates;
            }
            if (penalty == 0 && high - low <= 1) return floor;
            fallback = floor;
            best = penalty + high - low;
        }
        return fallback;
    }
}
