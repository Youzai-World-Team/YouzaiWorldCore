package top.csituka.youzaiworldcore.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.dimensionalinventories.PoolRespawnPoints;

import java.util.Optional;

/** 受管理维度的出生点、贴合地形的末地出口及原版重生点返回规则。 */
@SuppressWarnings("null")
public final class DimensionPortals {
    private DimensionPortals() { }

    public static void initialize(ServerLevel level, ManagedDimension definition) {
        if (definition.template.equals("youzaiworldcore:void")) {
            level.setBlock(new BlockPos(0, 0, 0), Blocks.BEDROCK.defaultBlockState(), 3);
            definition.spawn = new BlockPos(0, 1, 0);
        } else {
            definition.spawn = safeLanding(level, 0, 0);
        }
        if (definition.template.equals("youzaiworldcore:end") || definition.kind == ManagedDimension.Kind.END) ensureExit(level, definition);
    }

    /** 不使用固定 Y；在地表放置床岩出口，虚空地形提供必要的支撑。 */
    public static void ensureExit(ServerLevel level, ManagedDimension definition) {
        if (definition.exit != null && level.getBlockState(definition.exit).is(Blocks.END_PORTAL)) return;
        int x = definition.spawn.getX(), z = definition.spawn.getZ();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int floor = Math.clamp(surface <= level.getMinY() ? 0 : surface - 1, level.getMinY(), level.getMaxY() - 5);
        BlockPos center = new BlockPos(x, floor + 1, z);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var pos = center.offset(dx, 0, dz);
            level.setBlock(pos.below(), Blocks.BEDROCK.defaultBlockState(), 3);
            level.setBlock(pos, Math.abs(dx) <= 1 && Math.abs(dz) <= 1
                    ? Blocks.END_PORTAL.defaultBlockState() : Blocks.BEDROCK.defaultBlockState(), 3);
            for (int dy = 1; dy <= 3; dy++) level.setBlock(pos.above(dy), Blocks.AIR.defaultBlockState(), 3);
        }
        definition.exit = center;
        definition.spawn = safeLanding(level, x + 5, z);
    }

    private static BlockPos safeLanding(ServerLevel level, int x, int z) {
        int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int y = Math.clamp(height <= level.getMinY() ? 1 : height, level.getMinY() + 1, level.getMaxY() - 3);
        var pos = new BlockPos(x, y, z);
        if (level.getBlockState(pos.below()).isAir() || !level.getFluidState(pos.below()).isEmpty()) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                level.setBlock(pos.offset(dx, -1, dz), Blocks.OBSIDIAN.defaultBlockState(), 3);
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
        return pos;
    }

    public static @Nullable TeleportTransition endDestination(ServerLevel current, Entity entity) {
        var definition = DimensionManager.find(current);
        if (definition == null) return null;
        var manager = DimensionManager.get(current.getServer());
        boolean returning = definition.kind == ManagedDimension.Kind.END && definition.parent != null;
        var targetId = returning ? definition.parent : definition.end;
        if (targetId == null) return null;
        var target = manager.level(targetId);
        var targetDefinition = manager.definition(targetId);
        if (targetDefinition == null) return null;
        var post = TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET);
        if (returning && entity instanceof ServerPlayer player) {
            ServerPlayer.RespawnConfig config = PoolRespawnPoints.get(player, target.dimension());
            if (config != null && config.respawnData().dimension().equals(target.dimension())) {
                Optional<Vec3> position = respawn(target, config);
                if (position.isPresent()) return new TeleportTransition(target, position.get(), Vec3.ZERO,
                        config.respawnData().yaw(), config.respawnData().pitch(), post);
            }
        }
        BlockPos spawn = targetDefinition.spawn;
        return new TeleportTransition(target, Vec3.atBottomCenterOf(entity.adjustSpawnLocation(target, spawn)),
                Vec3.ZERO, 0, 0, post);
    }

    /** 与原版末地返回一致，不消耗重生锚充能。 */
    private static Optional<Vec3> respawn(ServerLevel level, ServerPlayer.RespawnConfig config) {
        var data = config.respawnData();
        var pos = data.pos();
        var state = level.getBlockState(pos);
        var block = state.getBlock();
        if (block instanceof RespawnAnchorBlock && (config.forced() || state.getValue(RespawnAnchorBlock.CHARGE) > 0)
                && RespawnAnchorBlock.canSetSpawn(level, pos))
            return RespawnAnchorBlock.findStandUpPosition(EntityTypes.PLAYER, level, pos);
        if (block instanceof AbstractBedBlock bed && bed.getBedRule(level, pos).canSetSpawn(level))
            return AbstractBedBlock.findStandUpPosition(EntityTypes.PLAYER, level, pos, state.getValue(AbstractBedBlock.FACING), data.yaw());
        if (config.forced() && block.isPossibleToRespawnInThis(state)
                && level.getBlockState(pos.above()).getBlock().isPossibleToRespawnInThis(level.getBlockState(pos.above())))
            return Optional.of(new Vec3(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5));
        return Optional.empty();
    }
}
