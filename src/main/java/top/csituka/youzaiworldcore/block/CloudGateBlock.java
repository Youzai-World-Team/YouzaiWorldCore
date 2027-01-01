package top.csituka.youzaiworldcore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;

/** 云渡门的三列四行共用一幅动态画面。由下至上编号，底边中央的第 1 号方块定位整座门。 */
@SuppressWarnings("null")
public final class CloudGateBlock extends Block {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final IntegerProperty TILE = IntegerProperty.create("tile", 0, 11);
    private static final VoxelShape ALONG_X = box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape ALONG_Z = box(6, 0, 0, 10, 16, 16);

    CloudGateBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.SOUTH).setValue(TILE, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TILE);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        int tile = state.getValue(TILE);
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
                .setValue(TILE, tile + 2 - 2 * (tile % 3));
    }

    private static VoxelShape plane(BlockState state) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG_X : ALONG_Z;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return plane(state);
    }

    @Override
    protected VoxelShape getEntityInsideCollisionShape(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return plane(state);
    }

    private static BlockPos anchor(BlockState state, BlockPos pos) {
        int tile = state.getValue(TILE);
        return pos.below(tile / 3).relative(state.getValue(FACING).getClockWise(), tile % 3 - 1).immutable();
    }

    /** 只对门底中央的方块做配对，避免把同一座门算作十二个入口。 */
    public static boolean isAnchor(BlockState state) {
        return state.is(YouzaiBlocks.CLOUD_GATE) && state.getValue(TILE) == 1;
    }

    /** 区块加载完成后复核整幅门面，残缺的门不能触发传送。 */
    public static boolean complete(BlockGetter level, BlockPos anchor) {
        BlockState base = level.getBlockState(anchor);
        if (!isAnchor(base)) return false;
        Direction right = base.getValue(FACING).getCounterClockWise();
        for (int tile = 0; tile < 12; tile++) {
            BlockPos pos = anchor.above(tile / 3).relative(right, tile % 3 - 1);
            if (level.getBlockState(pos) != base.setValue(TILE, tile)) return false;
        }
        return true;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                                InsideBlockEffectApplier effects, boolean inside) {
        if (entity instanceof ServerPlayer player && player.canUsePortal(false)
                && (level.dimension() == Level.OVERWORLD || level.dimension() == YouzaiTravel.WORLD)) {
            // 多个切片只触发一次。留在门内时维持冷却，走出后重新踏入才再次传送。
            if (player.isOnPortalCooldown()) {
                if (player.getPortalCooldown() < 5) player.setPortalCooldown(5);
                return;
            }
            player.setPortalCooldown(20);
            YouzaiTravel.enterGate(player, anchor(state, pos));
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        BlockPos base = anchor(state, pos);
        Direction right = state.getValue(FACING).getCounterClockWise();
        for (int tile = 0; tile < 12; tile++) {
            BlockPos part = base.above(tile / 3).relative(right, tile % 3 - 1);
            if (level.getBlockState(part) == state.setValue(TILE, tile)) {
                // 只清除此门其余切片，不递归触发拆除，也不改动门框和周围方块。
                level.setBlock(part, Blocks.AIR.defaultBlockState(), UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        Direction normal = state.getValue(FACING);
        double drift = (random.nextDouble() - 0.5) * 0.12;
        level.addParticle(ParticleTypes.END_ROD, pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(),
                pos.getZ() + random.nextDouble(), normal.getStepX() * drift, 0.035, normal.getStepZ() * drift);
        if (isAnchor(state) && random.nextInt(12) == 0) {
            level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.55F, 0.85F, false);
        }
    }
}
