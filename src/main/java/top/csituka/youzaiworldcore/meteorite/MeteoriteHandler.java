package top.csituka.youzaiworldcore.meteorite;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.block.ModBlocks;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * 每个存档共用一份主世界陨石日程。只保存倒计时和上次采样的时钟，
 * 选址或坠落中途关服时保留到期状态，下次重新检查地形、床和避陨针。
 */
@SuppressWarnings("null")
public final class MeteoriteHandler extends SavedData {
    /** 床和避陨针到整个落区的最小水平保护距离，含边界。 */
    public static final int PROTECTION_RADIUS = 300;
    private static final String MODULE = "MeteoriteHandler";
    private static final long DAY = 24_000L;
    private static final int RETRY_TICKS = 20 * 30;
    static final Identifier STRAW_BED = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "straw_bed");
    static final Identifier METEORITE_ROD = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "meteorite_rod");
    static final SavedDataType<MeteoriteHandler> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "meteorite_schedule"),
            () -> new MeteoriteHandler(0, -1),
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.LONG.fieldOf("clock").forGetter(data -> data.clock),
                    Codec.LONG.fieldOf("remaining").forGetter(data -> data.remaining)
            ).apply(instance, MeteoriteHandler::new)), DataFixTypes.LEVEL);

    private long clock;
    private long remaining;
    private long retryAfter;
    private MeteoriteImpact impact;

    private MeteoriteHandler(long clock, long remaining) {
        this.clock = clock;
        this.remaining = remaining;
    }

    /** 在两端公共初始化时登记草床和避陨针。内置服务器创建命令树时，兴趣点注册表已经冻结。 */
    public static void registerProtectionPois() {
        // 草床不属于原版 HOME，单独索引，不给村民增加新的可认领床位。
        var states = Blocks.STRAW_BED.getStateDefinition().getPossibleStates().stream()
                .filter(state -> !PoiTypes.hasPoi(state)).collect(Collectors.toUnmodifiableSet());
        if (!states.isEmpty()) {
            PoiTypes.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE,
                    ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, STRAW_BED), states, 0, 1);
        }
        PoiTypes.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE,
                ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, METEORITE_ROD),
                Set.copyOf(ModBlocks.METEORITE_ROD.getStateDefinition().getPossibleStates()), 0, 1);
    }

    /** 仅在逻辑服务端挂载一次陨石计时，避免多维度或多人在线时重复触发。 */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel level = server.overworld();
            if (level.tickRateManager().runsNormally()) {
                level.getDataStorage().computeIfAbsent(TYPE).tick(level);
            }
        });
    }

    private void schedule(ServerLevel level) {
        int days = level.getRandom().nextIntBetweenInclusive(40, 100);
        remaining = days * DAY;
        clock = level.getOverworldClockTime();
        setDirty();
        DebugLogger.SERVER.info(MODULE, "下一颗陨石将在 {} 个游戏日后到期", days);
    }

    private void tick(ServerLevel level) {
        long time = level.getGameTime();
        if (remaining < 0) {
            schedule(level);
            return;
        }
        if (impact == null) {
            if (time % 20 != 0 || time < retryAfter) {
                return;
            }
            // 睡眠快进计入天数。调回清晨不会让已过去的天数失效。
            long now = level.getOverworldClockTime();
            if (remaining > 0 && now != clock) {
                remaining = Math.max(0, remaining - Math.max(0, now - clock));
                clock = now;
                setDirty();
            }
            if (remaining > 0) {
                return;
            }
            var players = level.getPlayers(MeteoriteHandler::eligible);
            if (players.isEmpty()) {
                return;
            }
            var player = players.get(level.getRandom().nextInt(players.size()));
            impact = MeteoriteImpact.find(level, player.blockPosition());
            if (impact == null) {
                retryAfter = time + RETRY_TICKS;
                return;
            }
        }

        switch (impact.tick(level)) {
            case WAITING -> { }
            case CANCELLED -> {
                impact = null;
                retryAfter = time + RETRY_TICKS;
            }
            case LANDED -> {
                BlockPos pos = impact.center();
                impact = null;
                schedule(level);
                DebugLogger.SERVER.info(MODULE, "陨石落在主世界 {}", pos);
                var message = Component.translatable("message.youzaiworldcore.meteorite.landed",
                        pos.getX(), pos.getY(), pos.getZ());
                for (ServerPlayer player : level.players()) {
                    if (nearby(player, pos)) {
                        player.sendSystemMessage(message);
                    }
                }
            }
        }
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.hasDisconnected();
    }

    static boolean nearby(ServerPlayer player, BlockPos center) {
        double dx = player.getX() - center.getX() - 0.5;
        double dz = player.getZ() - center.getZ() - 0.5;
        return eligible(player) && dx * dx + dz * dz <= 128 * 128;
    }
}
