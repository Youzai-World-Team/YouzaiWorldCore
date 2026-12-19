package top.csituka.youzaiworldcore.skill;

import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 冒险等级数据持久化存储。
 * <p>
 * 数据文件：{@code yzwc/server/data/skill_module/data.json} 的 {@code levels} 块。
 * 格式：Map&lt;String, PlayerLevelData&gt;，key 为 UUID 字符串。
 * </p>
 */
@SuppressWarnings("null")
public class PlayerLevelStorage {

    private static final ReadWriteLock LOCK = new ReentrantReadWriteLock();

    /** 防抖：距上次保存至少间隔的毫秒数 */
    private static final long SAVE_DEBOUNCE_MS = 2000;
    private static volatile long lastSaveTime = 0;

    /** 内存缓存：UUID 字符串 -> PlayerLevelData */
    private static final ConcurrentHashMap<String, PlayerLevelData> CACHE = new ConcurrentHashMap<>();

    /**
     * 初始化存储路径并加载数据。
     */
    public static void initialize() {
        DebugLogger.SERVER.entering("PlayerLevelStorage", "initialize");
        DebugLogger.SERVER.debug("PlayerLevelStorage", "数据文件={}", SkillDataStore.file().toAbsolutePath());
        loadFromDisk();
        DebugLogger.SERVER.exiting("PlayerLevelStorage", "initialize");
    }

    private static void loadFromDisk() {
        DebugLogger.SERVER.entering("PlayerLevelStorage", "loadFromDisk");
        LOCK.writeLock().lock();
        try {
            CACHE.clear();
            SkillDataStore.refresh();
            JsonObject levels = SkillDataStore.read(SkillDataStore.KEY_LEVELS);
            if (levels == null) {
                DebugLogger.SERVER.branch("PlayerLevelStorage", "levels 块存在", false);
                forceSave();
                return;
            }
            DebugLogger.SERVER.branch("PlayerLevelStorage", "levels 块存在", true);

            java.lang.reflect.Type type = new TypeToken<Map<String, PlayerLevelData>>() {}.getType();
            Map<String, PlayerLevelData> loaded = PlayerLevelData.GSON.fromJson(levels, type);
            if (loaded != null) {
                loaded.forEach((key, data) -> {
                    if (data != null) {
                        if (data.uuid == null) {
                            try {
                                data.uuid = UUID.fromString(key);
                            } catch (IllegalArgumentException ignored) {
                            }
                        }
                        data.normalize();
                        CACHE.put(key, data);
                    }
                });
            }
            DebugLogger.SERVER.info("PlayerLevelStorage", "loaded {} player level records", CACHE.size());
        } finally {
            LOCK.writeLock().unlock();
            DebugLogger.SERVER.exiting("PlayerLevelStorage", "loadFromDisk");
        }
    }

    public static void saveToDisk() {
        DebugLogger.SERVER.entering("PlayerLevelStorage", "saveToDisk");
        LOCK.writeLock().lock();
        try {
            SkillDataStore.write(SkillDataStore.KEY_LEVELS,
                    PlayerLevelData.GSON.toJsonTree(CACHE).getAsJsonObject());
        } finally {
            LOCK.writeLock().unlock();
            DebugLogger.SERVER.exiting("PlayerLevelStorage", "saveToDisk");
        }
    }

    public static PlayerLevelData getOrCreate(UUID uuid, String username) {
        String key = uuid.toString();
        LOCK.readLock().lock();
        try {
            PlayerLevelData data = CACHE.get(key);
            if (data != null) {
                if (!username.equals(data.username)) {
                    data.username = username;
                }
                return data;
            }
        } finally {
            LOCK.readLock().unlock();
        }

        LOCK.writeLock().lock();
        try {
            PlayerLevelData data = CACHE.get(key);
            if (data == null) {
                data = new PlayerLevelData(uuid, username);
                CACHE.put(key, data);
                forceSave();
            }
            return data;
        } finally {
            LOCK.writeLock().unlock();
        }
    }

    /**
     * 获取玩家等级数据（不创建）。
     */
    public static PlayerLevelData get(UUID uuid) {
        LOCK.readLock().lock();
        try {
            return CACHE.get(uuid.toString());
        } finally {
            LOCK.readLock().unlock();
        }
    }

    /**
     * 标记数据已变更（防抖：至少间隔 2 秒才写盘一次）。
     * 多次修改会合并为一次写操作。
     */
    public static void markDirty(UUID uuid) {
        long now = System.currentTimeMillis();
        if (now - lastSaveTime < SAVE_DEBOUNCE_MS) return;
        lastSaveTime = now;
        saveToDisk();
    }

    /**
     * 强制立即保存到磁盘（无视防抖）。
     */
    public static void forceSave() {
        lastSaveTime = System.currentTimeMillis();
        saveToDisk();
    }

    public static int reload() {
        DebugLogger.SERVER.entering("PlayerLevelStorage", "reload");
        loadFromDisk();
        int count = CACHE.size();
        DebugLogger.SERVER.exiting("PlayerLevelStorage", "reload", "count=" + count);
        return count;
    }
}
