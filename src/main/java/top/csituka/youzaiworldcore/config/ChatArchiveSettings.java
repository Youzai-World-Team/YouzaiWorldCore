package top.csituka.youzaiworldcore.config;

/** 服务端聊天归档配置，位于 global_settings.json 的 chat_archive_module。 */
public final class ChatArchiveSettings {
    private static volatile boolean enabled = true;
    private static volatile String serverId = "YouzaiWorld";
    private ChatArchiveSettings() { }
    public static boolean enabled() { return enabled && ApiModuleSettings.isEnabled(); }
    public static String serverId() { return serverId; }
    public static void load() {
        var section = GlobalSettings.section(GlobalSettings.CHAT_ARCHIVE_MODULE);
        if (section.isEmpty()) { writeDefaults(); return; }
        enabled = section.getBoolean("enabled", true);
        serverId = section.getString("server_id", "YouzaiWorld").trim();
        if (serverId.isEmpty() || serverId.length() > 128)
            ConfigCrash.fail(GlobalSettings.file(), GlobalSettings.CHAT_ARCHIVE_MODULE + ".server_id", "服务器标识须为 1-128 个字符");
    }
    public static void writeDefaults() { enabled = true; serverId = "YouzaiWorld"; save(); }
    public static void save() {
        var section = GlobalSettings.section(GlobalSettings.CHAT_ARCHIVE_MODULE);
        section.set("enabled", enabled); section.set("server_id", serverId); GlobalSettings.save();
    }
}
