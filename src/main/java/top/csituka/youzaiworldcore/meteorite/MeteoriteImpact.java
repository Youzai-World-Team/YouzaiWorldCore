package top.csituka.youzaiworldcore.meteorite;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import top.csituka.youzaiworldcore.block.ModBlocks;
import top.csituka.youzaiworldcore.util.LoadedChunks;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static top.csituka.youzaiworldcore.meteorite.MeteoriteHandler.PROTECTION_RADIUS;

/** 一次陨石的选址、异步预读保护位置和坠落过程。所有世界读写均在服务端主线程执行。 */
@SuppressWarnings("null")
final class MeteoriteImpact {
    enum Result { WAITING, CANCELLED, LANDED }

    private static final int RADIUS = 2;
    private static final int FLIGHT_TICKS = 70;
    private static final int POI_BATCH = 64;
    private static final List<BlockPos> SHAPE = shape();

    private final BlockPos center;
    private final List<ChunkPos> chunks;
    private int cursor;
    private CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);
    private int flight;

    MeteoriteImpact(BlockPos center) {
        this.center = center;
        // 床的兴趣点只记录床头。多预读一格，确保床尾也在保护范围内。
        int range = PROTECTION_RADIUS + RADIUS + 1;
        chunks = ChunkPos.rangeClosed(ChunkPos.containing(center.offset(-range, 0, -range)),
                        ChunkPos.containing(center.offset(range, 0, range)))
                .filter(pos -> protects(new BlockPos(Math.clamp(center.getX(), pos.getMinBlockX(), pos.getMaxBlockX()),
                        0, Math.clamp(center.getZ(), pos.getMinBlockZ(), pos.getMaxBlockZ())), PROTECTION_RADIUS + 1))
                .toList();
    }

    BlockPos center() {
        return center;
    }

    // 四层分别有 9、21、9、1 块，下半部嵌入地面。
    private static List<BlockPos> shape() {
        List<BlockPos> offsets = new ArrayList<>();
        for (int y = -1; y <= 2; y++) {
            for (int x = -RADIUS; x <= RADIUS; x++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    if (x * x + z * z <= (y == 0 ? 5 : y == 2 ? 0 : 2)) {
                        offsets.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        return List.copyOf(offsets);
    }

    static MeteoriteImpact find(ServerLevel level, BlockPos player) {
        var random = level.getRandom();
        for (int i = 0; i < 64; i++) {
            double angle = random.nextDouble() * Math.TAU;
            int distance = random.nextIntBetweenInclusive(32, 96);
            int x = player.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = player.getZ() + (int) Math.round(Math.sin(angle) * distance);
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) {
                continue;
            }
            var pos = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            if (suitable(level, pos)) {
                return new MeteoriteImpact(pos);
            }
        }
        return null;
    }

    private static boolean ground(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.SAND) || state.is(BlockTags.TERRACOTTA)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.CLAY);
    }

    static boolean suitable(ServerLevel level, BlockPos pos) {
        BlockPos min = pos.offset(-RADIUS, -1, -RADIUS);
        BlockPos max = pos.offset(RADIUS, 2, RADIUS);
        if (level.isOutsideBuildHeight(min) || level.isOutsideBuildHeight(max)
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)
                || !LoadedChunks.covers(level, min, max, 1)
                || !level.getEntities(null, new AABB(min).minmax(new AABB(max))).isEmpty()) {
            return false;
        }
        for (BlockPos offset : SHAPE) {
            BlockPos at = pos.offset(offset);
            var chunk = LoadedChunks.get(level, at);
            if (offset.getY() == 0) {
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
                if (Math.abs(top - at.getY()) > 1 || !ground(chunk.getBlockState(at.atY(top)))) {
                    return false;
                }
            }
            BlockState state = chunk.getBlockState(at);
            if (state.hasBlockEntity() || !state.getFluidState().isEmpty()
                    || !(state.isAir() || ground(state) || state.is(Blocks.SNOW)
                    || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS))) {
                return false;
            }
        }
        return true;
    }

    // 计算保护方块到整个落区包围盒的水平距离，地下和空中也有效。
    private boolean protects(BlockPos pos, int radius) {
        int dx = Math.max(0, Math.abs(pos.getX() - center.getX()) - RADIUS);
        int dz = Math.max(0, Math.abs(pos.getZ() - center.getZ()) - RADIUS);
        return dx * dx + dz * dz <= radius * radius;
    }

    private boolean isProtected(ServerLevel level, boolean includeUnloaded) {
        boolean[] found = {false};
        for (ChunkPos pos : chunks) {
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk != null) {
                // 原版 findBlocks 先过滤区段调色板，可查到本刻刚放下的床头、床尾和避陨针。
                chunk.findBlocks(state -> state.is(ModBlocks.METEORITE_ROD)
                                || state.getBlock() instanceof AbstractBedBlock || state.is(BlockTags.BEDS),
                        (at, state) -> found[0] |= protects(at, PROTECTION_RADIUS));
                if (found[0]) {
                    return true;
                }
            } else if (includeUnloaded && level.getPoiManager().getInChunk(
                            type -> type.is(PoiTypes.HOME) || type.is(MeteoriteHandler.STRAW_BED)
                                    || type.is(MeteoriteHandler.METEORITE_ROD),
                            pos, PoiManager.Occupancy.ANY)
                    // 床头记录需为床尾留一格，单格避陨针按实际位置判断。
                    .anyMatch(poi -> protects(poi.getPos(), poi.getPoiType().is(MeteoriteHandler.METEORITE_ROD)
                            ? PROTECTION_RADIUS : PROTECTION_RADIUS + 1))) {
                return true;
            }
        }
        return false;
    }

    Result tick(ServerLevel level) {
        if (!pending.isDone()) {
            return Result.WAITING;
        }
        if (pending.isCompletedExceptionally() || (cursor == 0 && isProtected(level, false))) {
            return Result.CANCELLED;
        }
        if (cursor < chunks.size()) {
            // 每刻只预读一批兴趣点，不请求地形区块，也不在服务器线程等待磁盘。
            int end = Math.min(cursor + POI_BATCH, chunks.size());
            pending = CompletableFuture.allOf(chunks.subList(cursor, end).stream()
                    .map(level.getPoiManager()::prefetch).toArray(CompletableFuture<?>[]::new));
            cursor = end;
            return Result.WAITING;
        }
        if (flight == 0 || flight == FLIGHT_TICKS) {
            if (level.players().stream().noneMatch(player -> MeteoriteHandler.nearby(player, center))
                    || !suitable(level, center) || isProtected(level, true)) {
                return Result.CANCELLED;
            }
        }
        if (flight == FLIGHT_TICKS) {
            land(level);
            return Result.LANDED;
        }
        if (flight == 0) {
            level.playSound(null, center, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 8, 1.4F);
        }
        double t = ++flight / (double) FLIGHT_TICKS;
        double x = center.getX() + 0.5 + 32 * (1 - t);
        double y = center.getY() + 1 + 96 * (1 - t * t);
        double z = center.getZ() + 0.5 - 16 * (1 - t);
        level.sendParticles(ParticleTypes.FLAME, true, false, x, y, z, 36, 0.65, 0.65, 0.65, 0.025);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, true, false, x, y + 1, z, 14, 0.8, 0.8, 0.8, 0.04);
        return Result.WAITING;
    }

    private void land(ServerLevel level) {
        BlockState meteorite = ModBlocks.METEORITE.defaultBlockState();
        for (BlockPos offset : SHAPE) {
            level.setBlock(center.offset(offset), meteorite, Block.UPDATE_ALL);
        }
        // 只有爆破音效和碎屑，不点火、不产生爆炸伤害。
        double x = center.getX() + 0.5;
        double y = center.getY() + 2.5;
        double z = center.getZ() + 0.5;
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, SoundSource.WEATHER, 8, 0.65F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false, x, y, z, 1, 0, 0, 0, 0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, meteorite), true, false,
                x, y, z, 120, 2.5, 1, 2.5, 0.4);
    }
}
