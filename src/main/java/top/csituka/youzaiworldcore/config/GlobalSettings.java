package top.csituka.youzaiworldcore.config;

import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 全局配置（与世界无关，任何存档下都生效）。
 * <p>
 * 唯一文件：{@code <gameDir>/yzwc/server/config/global_settings.json}，
 * 内部先按<b>功能模块</b>分节，再写各模块自己的配置项：
 * </p>
 *
 * <pre>
 * {
 *   "core_module":   { "dev_mode_enabled": false, "log_level": 0 },
 *   "api_module":    { "base_url": "https://api.mcyzw.top", ... },
 *   "afk_module":    { "enabled": true, "threshold_seconds": 300, ... },
 *   ...
 * }
 * </pre>
 *
 * <p>
 * 玩家<b>个人</b>配置不放这里，见 {@link UserSettings}。
 * </p>
 * <p>
 * 使用方式：{@link #load()} 必须在任何模块 {@code load()} 之前调用一次
 * （已在 {@code YouzaiworldCore.onInitialize()} 最开头完成）。
 * 文件不存在（新开服）时会直接写出一份<b>包含全部模块默认值</b>的完整配置；
 * 各模块随后取自己的分节 {@code GlobalSettings.section(GlobalSettings.AFK_MODULE)} 读写，
 * 改完调用 {@link #save()} 整体落盘。
 * </p>
 */
public final class GlobalSettings {

    private static final String MODULE = "GlobalSettings";

    // ===== 模块分节名（新增模块时在此登记，保持与 data/ backup/ temp/ 下的文件夹名一致）=====

    /** 模组核心（开发者模式 / 日志开关） */
    public static final String CORE_MODULE = "core_module";
    /** 世界内的游玩指引手册进度及奖励历史。 */
    public static final String GUIDE_BOOK_MODULE = "guide_book_module";
    public static final String AFK_MODULE = "afk_module";
    public static final String NET_MUSIC_MODULE = "netmusic_module";
    public static final String EVENT_MODULE = "event_module";
    public static final String CHARGED_CREEPER_MODULE = "charged_creeper_module";
    public static final String END_PORTAL_MODULE = "end_portal_module";
    public static final String LAOWU_MEME_MODULE = "laowu_meme_module";
    public static final String TRIAL_VAULT_MODULE = "trial_vault_module";
    public static final String UPDATE_MODULE = "update_module";
    public static final String RESPAWN_MODULE = "respawn_module";
    public static final String MAIL_MODULE = "mail_module";
    public static final String PET_MODULE = "pet_module";
    public static final String BACKUP_MODULE = "backup_module";
    public static final String COSMETIC_MODULE = "cosmetic_module";
    /** 维度池（跨维度独立背包） */
    public static final String DIMENSIONAL_INVENTORIES_MODULE = "dimensional_inventories_module";
    /** 动态维度管理（模板；维度配置随世界保存，区块使用原版格式）。 */
    public static final String DIMENSION_MANAGEMENT_MODULE = "dimension_management_module";
    public static final String STATUS_MODULE = "status_module";
    /** 冒险等级与属性加点 */
    public static final String SKILL_MODULE = "skill_module";
    /** 双开门（玩家个人配置，见 {@link UserSettings}） */
    public static final String DOUBLE_DOORS_MODULE = "double_doors_module";
    /** 单玩家功能开关（玩家个人配置，见 {@link UserSettings}） */
    public static final String FUNCTION_MODULE = "function_module";
    /** 聊天事件样式开关及事件正文模板 */
    public static final String CHAT_FORMAT_MODULE = "chat_format_module";
    public static final String CHAT_ARCHIVE_MODULE = "chat_archive_module";
    /** 聊天去签名与客户端能力要求。 */
    public static final String CHAT_PRIVACY_MODULE = "chat_privacy_module";
    /** Api 服务端账户与装扮网桥配置 */
    public static final String API_MODULE = "api_module";

    private static final JsonFileStore STORE = new JsonFileStore(ModPaths.globalSettingsFile());

    static {
        STORE.setDefaultsWriter(DefaultSettingsWriter::writeAllDefaults);
    }

    /**
     * 批量写入模式：为 true 时各模块的 {@link #save()} 只改内存不落盘，
     * 由批量操作结束时统一写一次，避免生成默认文件时反复写盘。
     */
    private static boolean batching = false;

    private GlobalSettings() {
    }

    /**
     * 从磁盘读取全局配置；文件不存在时（新开服）写出一份包含全部模块默认值的完整配置。
     * <p>
     * 必须在任何模块 {@code load()} 之前调用；重复调用等同于重新加载。
     * </p>
     */
    public static void load() {
        DebugLogger.SERVER.entering(MODULE, "load", "file=" + STORE.file());
        boolean created = STORE.loadOrCreateDefaults();
        ServerExternalSettings.load();
        if (created) {
            DebugLogger.SERVER.notice(MODULE, "未检测到全局配置，已写出默认配置：{}", STORE.file());
        }
        DebugLogger.SERVER.info(MODULE, "全局配置已加载：{}（模块分节 {} 个）", STORE.file(), STORE.moduleNames().size());
        DebugLogger.SERVER.exiting(MODULE, "load", created ? "created default" : "loaded");
    }

    /**
     * 取某个模块的配置分节；不存在时自动创建空分节。
     *
     * @param moduleName 模块名，用本类里的常量
     */
    public static ConfigSection section(String moduleName) {
        if (!STORE.isLoaded()) {
            // 兜底：极少数早于 onInitialize 触发类加载的路径（如 Mixin）也能拿到正确数据
            load();
        }
        return STORE.section(moduleName);
    }

    /** 把内存中的全局配置整体写回磁盘（批量写入模式下只改内存）。 */
    public static void save() {
        if (batching) {
            return;
        }
        STORE.save();
    }

    /**
     * 清空全部内容、写入全部模块的默认值并落盘。
     * <p>供新开服首次生成与坏文件恢复使用。</p>
     */
    public static void resetToDefaults() {
        STORE.writeDefaults();
    }

    public static java.nio.file.Path file() {
        return STORE.file();
    }

    /** 供 {@link DefaultSettingsWriter} 在批量模式下写默认值 */
    static void runBatched(Runnable action) {
        boolean outer = batching;
        batching = true;
        try {
            action.run();
        } finally {
            batching = outer;
        }
    }
}
