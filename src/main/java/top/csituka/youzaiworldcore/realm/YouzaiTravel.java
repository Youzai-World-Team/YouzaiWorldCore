package top.csituka.youzaiworldcore.realm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.block.CloudGateBlock;
import top.csituka.youzaiworldcore.block.YouzaiBlocks;
import top.csituka.youzaiworldcore.item.ModItems;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** 云渡门、罗盘与归潮石共用的服务端传送逻辑，维度池切换仍由原版传送路径上的钩子处理。 */
@SuppressWarnings("null")
public final class YouzaiTravel {
    public static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "youzai_world"));
    private static final Set<ServerPlayer> PENDING = Collections.newSetFromMap(new WeakHashMap<>());
    private static final int COOLDOWN = 100;
    private enum Passage { COMPASS, STONE, GATE }

    private YouzaiTravel() {}

    /** 归潮石只供返程，未指定石头坐标时需要一直手持罗盘。 */
    public static void request(ServerPlayer player, @Nullable BlockPos stone) {
        if (stone == null) {
            request(player, Passage.COMPASS, player.blockPosition());
        } else {
            request(player, Passage.STONE, stone.immutable());
        }
    }

    /** 踏入门面后，以整座门的底边中心作为配对坐标。 */
    public static void enterGate(ServerPlayer player, BlockPos anchor) {
        request(player, Passage.GATE, anchor.immutable());
    }

    private static void request(ServerPlayer player, Passage passage, BlockPos start) {
        ServerLevel source = player.level();
        boolean returning = source.dimension() == WORLD;
        if (!returning && (passage == Passage.STONE || source.dimension() != Level.OVERWORLD)) {
            message(player, "wrong_dimension");
            return;
        }
        if (PENDING.contains(player)) return;
        if (player.getCooldowns().isOnCooldown(new ItemStack(ModItems.CLOUD_COMPASS))) {
            if (passage == Passage.GATE) message(player, "gate_cooldown");
            return;
        }
        if (!ready(player, passage, start)) {
            message(player, "cancelled");
            return;
        }

        var server = source.getServer();
        ServerLevel target = returning ? server.overworld() : server.getLevel(WORLD);
        BlockPos origin = passage == Passage.GATE ? start : player.blockPosition();
        if (target == null || !target.getWorldBorder().isWithinBounds(origin)) {
            message(player, "unavailable");
            return;
        }

        // 只加载目标周围九个区块，原版传送票会自动到期。加载期间不阻塞服务端。
        message(player, passage == Passage.GATE ? "gate_loading" : "loading");
        PENDING.add(player);
        target.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, ChunkPos.containing(origin), 1)
                .whenCompleteAsync((ignored, error) -> {
                    PENDING.remove(player);
                    if (player.hasDisconnected() || player.isRemoved() || player.level() != source) {
                        return;
                    }
                    if (error != null || server.getLevel(target.dimension()) != target) {
                        if (error != null) {
                            DebugLogger.SERVER.exception("YouzaiTravel", "加载目标区块", error);
                        }
                        message(player, "unavailable");
                    } else if (!origin.closerToCenterThan(player.position(), 8) || !ready(player, passage, start)) {
                        message(player, "cancelled");
                    } else {
                        arrive(player, target, origin, passage);
                    }
                }, server);
    }

    private static boolean ready(ServerPlayer player, Passage passage, BlockPos start) {
        if (!player.isAlive() || player.isSleeping() || player.isPassenger() || player.isVehicle()
                || player.isSpectator() || player.isChangingDimension() || AuthPlayerHelper.shouldBlockActions(player)) {
            return false;
        }
        return switch (passage) {
            case COMPASS -> player.isHolding(ModItems.CLOUD_COMPASS);
            case STONE -> start.closerToCenterThan(player.position(), 6)
                    && player.level().getBlockState(start).is(YouzaiBlocks.HOMEWARD_STONE);
            case GATE -> start.closerToCenterThan(player.position(), 8)
                    && CloudGateBlock.complete(player.level(), start);
        };
    }

    private static void arrive(ServerPlayer player, ServerLevel target, BlockPos origin, Passage passage) {
        boolean gate = passage == Passage.GATE;
        BlockPos feet = gate ? CloudGates.exit(player, target, origin) : landing(player, target, origin);
        if (feet == null && gate && target.dimension() == Level.OVERWORLD) {
            // 即使原遗迹被拆除，也允许玩家回到对应的主世界地表，不在主世界补建门。
            feet = landing(player, target, origin);
        }
        if (feet == null) {
            message(player, gate ? "gate_unsafe" : "unsafe");
            return;
        }
        var transition = new TeleportTransition(target, Vec3.atBottomCenterOf(feet), Vec3.ZERO,
                player.getYRot(), player.getXRot(), TeleportTransition.PLACE_PORTAL_TICKET);
        if (player.teleport(transition) == null || player.level() != target) {
            message(player, "unavailable");
            return;
        }
        player.resetFallDistance();
        player.getCooldowns().addCooldown(new ItemStack(ModItems.CLOUD_COMPASS), COOLDOWN);
        target.playSound(null, feet, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.9F);
        target.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(),
                24, 0.45, 0.65, 0.45, 0.03);
        message(player, target.dimension() != WORLD ? "returned" : gate ? "gate_arrived" : "arrived");
        DebugLogger.SERVER.info("YouzaiTravel", "玩家 {} 到达 {} 的 {}", player.getUUID(), target.dimension(), feet);
    }

    /** 世界菜单首次到访且未指定出生点时，按实际地貌选择落点，避免固定高度导致摔落或窒息。 */
    @Nullable
    public static BlockPos firstPoolLanding(ServerPlayer player, ServerLevel level) {
        level.getChunk(0, 0);
        return landing(player, level, BlockPos.ZERO);
    }

    /** 从近到远寻找坚实地面。整片都是海时只接受上方开阔、可浮出水面的静水。 */
    @Nullable
    private static BlockPos landing(ServerPlayer player, ServerLevel target, BlockPos origin) {
        BlockPos water = null;
        for (var pos : BlockPos.spiralAround(origin, 16, Direction.EAST, Direction.SOUTH)) {
            int x = pos.getX();
            int z = pos.getZ();
            var chunk = target.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) {
                continue;
            }
            int y = surfaceHeight(chunk, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y < target.getMinY() || y + 2 > target.getMaxY()) {
                continue;
            }
            BlockPos ground = new BlockPos(x, y, z);
            BlockState state = chunk.getBlockState(ground);
            boolean sea = state.is(Blocks.WATER) && state.getFluidState().isSource()
                    && chunk.getBlockState(ground.below()).is(Blocks.WATER);
            if (sea ? water != null : !safeFloor(target, ground, state)) {
                continue;
            }
            BlockPos feet = ground.above();
            if (!hasRoom(player, target, feet)) continue;
            if (!sea) {
                return feet;
            }
            water = feet;
        }
        return water;
    }

    /** 云团不作为初次到访和建门的地表。仅被云挡住的列需要按原高度图规则继续向下找。 */
    static int surfaceHeight(LevelChunk chunk, Heightmap.Types type, int x, int z) {
        int y = chunk.getHeight(type, x, z);
        if (chunk.getLevel().dimension() != WORLD) return y;
        var pos = new BlockPos.MutableBlockPos(x, y, z);
        if (!isCloud(chunk.getBlockState(pos))) return y;
        while (--y >= chunk.getMinY()) {
            BlockState state = chunk.getBlockState(pos.setY(y));
            if (!isCloud(state) && type.isOpaque().test(state)) break;
        }
        return y;
    }

    private static boolean isCloud(BlockState state) {
        return state.is(YouzaiBlocks.CLOUD_BLOCK) || state.is(YouzaiBlocks.YUNFU_ORE);
    }

    static boolean hasRoom(ServerPlayer player, ServerLevel target, BlockPos feet) {
        var box = player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(feet));
        return target.getWorldBorder().isWithinBounds(box) && clear(target.getBlockState(feet))
                && clear(target.getBlockState(feet.above())) && target.noCollision(box)
                && !target.containsAnyLiquid(box);
    }

    static boolean safeFloor(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getFluidState().isEmpty() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)
                && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CACTUS) && !state.is(Blocks.POWDER_SNOW)
                && !state.is(BlockTags.CAMPFIRES) && state.isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean clear(BlockState state) {
        return state.isAir() || state.is(BlockTags.SMALL_FLOWERS) && !state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS);
    }

    private static void message(ServerPlayer player, String key) {
        player.sendOverlayMessage(Component.translatable("message.youzaiworldcore.cloud_compass." + key));
    }
}
