package top.csituka.youzaiworldcore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.NonNull;
import org.jetbrains.annotations.Nullable;
import top.csituka.youzaiworldcore.block.entity.DuplicateBlockEntity;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.util.LoadedChunks;

import java.util.UUID;

/**
 * 复制方块。
 * <p>
 * 放置后默认为普通态；若放置瞬间正上方已有可复制方块，也会先按普通态处理，
 * 直到上方经历一次移除并重新放回目标方块后才进入激活态。
 * 玩家再在 16 格范围内放置另一个复制方块时，会寻找同玩家最近的激活复制方块，
 * 并用该起点上方方块填充两点之间的矩形区域。起点和终点本身也会一并替换。
 */
@SuppressWarnings("null")
public final class DuplicateBlock extends BaseEntityBlock {

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final int RANGE = 16;
    private static final DustParticleOptions EDGE_PARTICLE = new DustParticleOptions(0xA8E6CF, 0.65f);

    public DuplicateBlock(BlockBehaviour.Properties properties) {
        super(properties);
        DebugLogger.SERVER.entering("DuplicateBlock", "constructor");
        this.registerDefaultState(this.stateDefinition.any().setValue(ACTIVE, false));
        DebugLogger.SERVER.exiting("DuplicateBlock", "constructor");
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    @NonNull
    public BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state) {
        return new DuplicateBlockEntity(pos, state);
    }

    @Override
    @NonNull
    public RenderShape getRenderShape(@NonNull BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public void animateTick(@NonNull BlockState state, @NonNull Level level, @NonNull BlockPos pos,
                            @NonNull RandomSource random) {
        if (state.getValue(ACTIVE)) {
            return;
        }

        // 每 10 tick 切换一次粒子显示状态；关闭阶段不生成新粒子。
        if ((level.getGameTime() / 10L) % 2L != 0L) {
            return;
        }

        // 沿复制方块顶面四条边均匀布点，角点只生成一次，减少粒子实体数量。
        final int segments = 3;
        final double y = pos.getY() + 1.015;
        for (int i = 0; i < segments; i++) {
            double t = i / (double) segments;
            double x = pos.getX() + 0.04 + t * 0.92;
            double z = pos.getZ() + 0.04 + t * 0.92;

            level.addParticle(EDGE_PARTICLE, x, y, pos.getZ() + 0.04, 0.0, 0.008, 0.0);
            level.addParticle(EDGE_PARTICLE, pos.getX() + 0.96, y, z, 0.0, 0.008, 0.0);
            level.addParticle(EDGE_PARTICLE, pos.getX() + 0.96 - t * 0.92, y, pos.getZ() + 0.96,
                    0.0, 0.008, 0.0);
            level.addParticle(EDGE_PARTICLE, pos.getX() + 0.04, y, pos.getZ() + 0.96 - t * 0.92,
                    0.0, 0.008, 0.0);
        }
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(@NonNull BlockPlaceContext context) {
        return this.defaultBlockState().setValue(ACTIVE, false);
    }

    @Override
    public void setPlacedBy(@NonNull Level level, @NonNull BlockPos pos, @NonNull BlockState state,
            LivingEntity placer, @NonNull ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        DebugLogger.SERVER.entering("DuplicateBlock", "setPlacedBy", "pos=" + pos);

        if (!(level instanceof ServerLevel serverLevel)) {
            DebugLogger.SERVER.exiting("DuplicateBlock", "setPlacedBy", "client side");
            return;
        }

        if (level.getBlockEntity(pos) instanceof DuplicateBlockEntity blockEntity
                && placer instanceof ServerPlayer player) {
            UUID playerUuid = player.getUUID();
            blockEntity.setOwner(playerUuid);
            blockEntity.initializeActivation(isCopyableTarget(level.getBlockState(pos.above())));

            DuplicateBlockEntity source = findNearestActiveSource(serverLevel, pos, playerUuid);
            if (source != null) {
                BlockPos sourcePos = source.getBlockPos();
                BlockState copyState = level.getBlockState(sourcePos.above());
                if (isCopyableTarget(copyState)) {
                    int replaced = fillBetween(serverLevel, sourcePos, pos, copyState);
                    DebugLogger.SERVER.debug("DuplicateBlock", "玩家 {} 使用复制方块填充 {} 个方块：起点={}, 终点={}, 方块={}", player.getName().getString(), replaced, sourcePos.toShortString(), pos.toShortString(), copyState.getBlock());
                }
            }
        }

        DebugLogger.SERVER.exiting("DuplicateBlock", "setPlacedBy");
    }

    @Override
    @NonNull
    protected BlockState updateShape(@NonNull BlockState state, @NonNull LevelReader level,
            @NonNull ScheduledTickAccess scheduledTickAccess,
            @NonNull BlockPos pos, @NonNull Direction direction,
            @NonNull BlockPos neighborPos, @NonNull BlockState neighborState,
            @NonNull RandomSource random) {
        return super.updateShape(state, level, scheduledTickAccess, pos,
                direction, neighborPos, neighborState, random);
    }

    @Override
    protected void neighborChanged(@NonNull BlockState state, @NonNull Level level, @NonNull BlockPos pos,
            @NonNull Block block, net.minecraft.world.level.redstone.Orientation orientation,
            boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        if (level.isClientSide()) {
            return;
        }

        if (level.getBlockEntity(pos) instanceof DuplicateBlockEntity blockEntity) {
            blockEntity.refreshActivation(isCopyableTarget(level.getBlockState(pos.above())));
        }
    }

    private static DuplicateBlockEntity findNearestActiveSource(ServerLevel level,
            BlockPos targetPos, UUID ownerUuid) {
        DuplicateBlockEntity nearest = null;
        long nearestDistance = Long.MAX_VALUE;

        for (BlockPos candidate : BlockPos.betweenClosed(
                targetPos.offset(-RANGE, -RANGE, -RANGE),
                targetPos.offset(RANGE, RANGE, RANGE))) {
            if (candidate.equals(targetPos)) {
                continue;
            }

            var chunk = LoadedChunks.get(level, candidate);
            if (chunk == null) {
                continue;
            }
            BlockState candidateState = chunk.getBlockState(candidate);
            if (!candidateState.is(ModBlocks.DUPLICATE_BLOCK)
                    || !candidateState.getValue(ACTIVE)
                    || !isWithinRange(candidate, targetPos)) {
                continue;
            }

            if (!(chunk.getBlockEntity(candidate) instanceof DuplicateBlockEntity candidateEntity)
                    || !candidateEntity.isOwnedBy(ownerUuid)
                    || !isCopyableTarget(chunk.getBlockState(candidate.above()))) {
                continue;
            }

            long distance = distanceSqr(candidate, targetPos);
            if (distance < nearestDistance) {
                nearest = candidateEntity;
                nearestDistance = distance;
            }
        }

        return nearest;
    }

    private static int fillBetween(ServerLevel level, BlockPos sourcePos,
            BlockPos targetPos, BlockState copyState) {
        int minX = Math.min(sourcePos.getX(), targetPos.getX());
        int maxX = Math.max(sourcePos.getX(), targetPos.getX());
        int minY = Math.min(sourcePos.getY(), targetPos.getY());
        int maxY = Math.max(sourcePos.getY(), targetPos.getY());
        int minZ = Math.min(sourcePos.getZ(), targetPos.getZ());
        int maxZ = Math.max(sourcePos.getZ(), targetPos.getZ());
        if (!LoadedChunks.covers(level, new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ), 1)) {
            return 0;
        }
        int replaced = 0;

        for (BlockPos fillPos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            level.setBlock(fillPos, copyState, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            replaced++;
        }

        return replaced;
    }

    private static boolean isCopyableTarget(BlockState state) {
        return !state.isAir() && !state.is(ModBlocks.DUPLICATE_BLOCK);
    }

    private static boolean isWithinRange(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) <= RANGE
                && Math.abs(a.getY() - b.getY()) <= RANGE
                && Math.abs(a.getZ() - b.getZ()) <= RANGE;
    }

    private static long distanceSqr(BlockPos a, BlockPos b) {
        long dx = a.getX() - b.getX();
        long dy = a.getY() - b.getY();
        long dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }
}
