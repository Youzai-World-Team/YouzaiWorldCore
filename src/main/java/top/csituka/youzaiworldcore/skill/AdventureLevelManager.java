package top.csituka.youzaiworldcore.skill;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.network.LevelExpSyncPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("null")
public class AdventureLevelManager {

    /** 经验值、等级与属性点的共同上限（unsigned int 最大值）。 */
    public static final long UNSIGNED_INT_MAX = 0xFFFFFFFFL;
    /** 每提升 10 级发放 1 个属性点。 */
    public static final long LEVELS_PER_ATTRIBUTE_POINT = 10L;

    public static long expForNextLevel(long level) {
        if (level < 1) level = 1;
        double logVal = Math.log10(2.0 * level);
        double result = 200.0 + 20.0 * Math.pow(logVal, 20.0);
        if (!Double.isFinite(result) || result >= UNSIGNED_INT_MAX) return UNSIGNED_INT_MAX;
        return Math.max(1, Math.round(result));
    }

    public static long totalExpForLevel(long level) {
        if (level <= 1) return 0;
        long total = 0;
        for (long i = 1; i < level; i++) {
            long need = expForNextLevel(i);
            if (need > UNSIGNED_INT_MAX - total) return UNSIGNED_INT_MAX;
            total += need;
        }
        return total;
    }

    public static long getLevelFromExp(long totalExp) {
        totalExp = clampUnsigned(totalExp);
        if (totalExp <= 0) return 1;
        long accumulated = 0;
        long level = 1;
        while (level < UNSIGNED_INT_MAX) {
            long needed = expForNextLevel(level);
            if (needed > UNSIGNED_INT_MAX - accumulated) break;
            if (accumulated + needed > totalExp) break;
            accumulated += needed;
            level++;
        }
        return level;
    }

    public static long getCurrentLevelExp(long totalExp) {
        long level = getLevelFromExp(totalExp);
        long base = totalExpForLevel(level);
        return clampUnsigned(totalExp - base);
    }

    public static long getCurrentLevelExp(long totalExp, long level) {
        long base = totalExpForLevel(level);
        if (totalExp <= base) return 0;
        return clampUnsigned(totalExp - base);
    }

    public static long getPointsForLevel(long level) {
        if (level <= 0) return 0;
        return level / LEVELS_PER_ATTRIBUTE_POINT;
    }

    public static long clampUnsigned(long value) {
        return Math.max(0L, Math.min(UNSIGNED_INT_MAX, value));
    }

    public static long clampLevel(long level) {
        return Math.max(1L, Math.min(UNSIGNED_INT_MAX, level));
    }

    public static final int EXP_MINE_BATCH            = 25;
    public static final int EXP_PLACE_BATCH           = 25;
    public static final int EXP_DEATH                 = 10;
    public static final int EXP_HEART_OF_GUARDIANSHIP = 50;
    public static final int EXP_TOTEM_OF_UNDYING      = 500;
    public static final int EXP_ADVANCEMENT           = 50;

    private static final int COUNTER_THRESHOLD = 50;
    private static final Map<UUID, Integer> mineCounters  = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> placeCounters = new ConcurrentHashMap<>();

    public static void initialize() {
        DebugLogger.SERVER.entering("AdventureLevelManager", "initialize");
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(
                server -> PlayerLevelStorage.initialize());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PlayerLevelStorage.forceSave();
            PlayerAttributeStorage.forceSave();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            ServerPlayer player = handler.getPlayer();
            PlayerLevelData data = PlayerLevelStorage.getOrCreate(player.getUUID(), player.getName().getString());
            ServerPlayNetworking.send(player, new LevelExpSyncPayload(
                    data.getLevel(), data.getCurrentLevelExp(), data.getExpForNextLevel(), 0, false));
        }));
        registerBlockBreakEvent();
        DebugLogger.SERVER.exiting("AdventureLevelManager", "initialize");
    }

    private static void registerBlockBreakEvent() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayer sp) || sp.isCreative()) return;
            incrementMineCounter(sp);
        });
    }

    public static void incrementMineCounter(ServerPlayer player) {
        int count = mineCounters.merge(player.getUUID(), 1, Integer::sum);
        if (count >= COUNTER_THRESHOLD) {
            mineCounters.put(player.getUUID(), count - COUNTER_THRESHOLD);
            grantExp(player, EXP_MINE_BATCH);
        }
    }

    public static void incrementPlaceCounter(ServerPlayer player) {
        int count = placeCounters.merge(player.getUUID(), 1, Integer::sum);
        if (count >= COUNTER_THRESHOLD) {
            placeCounters.put(player.getUUID(), count - COUNTER_THRESHOLD);
            grantExp(player, EXP_PLACE_BATCH);
        }
    }

    public static void grantExp(ServerPlayer player, int amount) {
        addExp(player, amount);
    }

    public static void addExp(ServerPlayer player, long amount) {
        if (amount <= 0 || player == null) return;
        UUID uuid = player.getUUID();
        PlayerLevelData data = PlayerLevelStorage.getOrCreate(uuid, player.getName().getString());
        long oldLevel = data.getLevel();
        long oldExp = data.totalExp;
        data.addExp(amount);
        long newLevel = data.getLevel();
        long gained = data.totalExp - oldExp;
        boolean leveledUp = applyLevelProgression(player, data, oldLevel, newLevel);
        PlayerLevelStorage.markDirty(uuid);
        syncLevel(player, data, gained, leveledUp);

        if (leveledUp) {
            DebugLogger.SERVER.info("AdventureLevelManager", "玩家 {} 冒险等级提升：Lv.{} → Lv.{}", player.getName().getString(), oldLevel, newLevel);
        } else if (DebugLogger.SERVER.isEnabled(DebugLogger.LEVEL_DEBUG)) {
            DebugLogger.SERVER.trace("AdventureLevelManager", "玩家 {} 获得 {} 冒险经验 (Lv.{})", player.getName().getString(), gained, newLevel);
        }
    }

    public static void grantExpSilent(UUID uuid, String username, long amount) {
        if (amount <= 0 || uuid == null) return;
        PlayerLevelData data = PlayerLevelStorage.getOrCreate(uuid, username);
        long oldLevel = data.getLevel();
        data.addExp(amount);
        long newLevel = data.getLevel();
        awardMilestonePoints(data, oldLevel, newLevel);
        PlayerLevelStorage.markDirty(uuid);
    }

    public static void addLevel(ServerPlayer player, long amount) {
        if (amount <= 0 || player == null) return;
        UUID uuid = player.getUUID();
        PlayerLevelData data = PlayerLevelStorage.getOrCreate(uuid, player.getName().getString());
        long oldLevel = data.getLevel();
        data.addLevel(amount);
        long newLevel = data.getLevel();
        boolean leveledUp = applyLevelProgression(player, data, oldLevel, newLevel);
        PlayerLevelStorage.markDirty(uuid);
        syncLevel(player, data, 0, leveledUp);
        DebugLogger.SERVER.info("AdventureLevelManager", "管理员调整玩家 {} 等级：Lv.{} → Lv.{}", player.getName().getString(), oldLevel, newLevel);
    }

    public static void setExp(ServerPlayer player, long value) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PlayerLevelData data = PlayerLevelStorage.getOrCreate(uuid, player.getName().getString());
        long oldLevel = data.getLevel();
        long oldExp = data.totalExp;
        data.setExp(value);
        long newLevel = data.getLevel();
        long gained = Math.max(0L, data.totalExp - oldExp);
        boolean leveledUp = applyLevelProgression(player, data, oldLevel, newLevel);
        PlayerLevelStorage.markDirty(uuid);
        syncLevel(player, data, gained, leveledUp);
        DebugLogger.SERVER.info("AdventureLevelManager", "管理员设置玩家 {} 经验：{} → {} (Lv.{} → Lv.{})", player.getName().getString(), oldExp, data.totalExp, oldLevel, newLevel);
    }

    public static void setLevel(ServerPlayer player, long value) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PlayerLevelData data = PlayerLevelStorage.getOrCreate(uuid, player.getName().getString());
        long oldLevel = data.getLevel();
        data.setLevel(value);
        long newLevel = data.getLevel();
        boolean leveledUp = applyLevelProgression(player, data, oldLevel, newLevel);
        PlayerLevelStorage.markDirty(uuid);
        syncLevel(player, data, 0, leveledUp);
        DebugLogger.SERVER.info("AdventureLevelManager", "管理员设置玩家 {} 等级：Lv.{} → Lv.{}", player.getName().getString(), oldLevel, newLevel);
    }

    public static void reset(ServerPlayer player) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PlayerLevelData data = PlayerLevelStorage.getOrCreate(uuid, player.getName().getString());
        data.reset();
        PlayerLevelStorage.markDirty(uuid);
        AttributeManager.resetAttributes(player);
        syncLevel(player, data, 0, false);
        DebugLogger.SERVER.info("AdventureLevelManager", "管理员重置玩家 {} 的冒险等级与属性", player.getName().getString());
    }

    private static boolean applyLevelProgression(ServerPlayer player, PlayerLevelData data, long oldLevel, long newLevel) {
        boolean leveledUp = newLevel > oldLevel;
        awardMilestonePoints(data, oldLevel, newLevel);
        if (leveledUp) {
            AttributeManager.syncToClient(player);
        }
        return leveledUp;
    }

    private static boolean awardMilestonePoints(PlayerLevelData data, long oldLevel, long newLevel) {
        if (newLevel <= oldLevel) return false;
        long delta = getPointsForLevel(newLevel) - getPointsForLevel(oldLevel);
        if (delta <= 0) return false;
        AttributeManager.grantSkillPoints(data.uuid, data.username, delta);
        return true;
    }

    private static void syncLevel(ServerPlayer player, PlayerLevelData data, long gainedExp, boolean leveledUp) {
        long level = data.getLevel();
        ServerPlayNetworking.send(player, new LevelExpSyncPayload(
                level, data.getCurrentLevelExp(), data.getExpForNextLevel(), gainedExp, leveledUp));
    }
}
