package top.csituka.youzaiworldcore.config;

import top.csituka.youzaiworldcore.util.DebugLogger;

/** 服务端聊天保护，保存于全局配置的 chat_privacy_module；参考 No Chat Reports。 */
public final class ChatPrivacySettings {
    private static final boolean DEFAULT_ENABLED = true;
    private static final boolean DEFAULT_REQUIRE_CLIENT = true;
    private static final int DEFAULT_HANDSHAKE_TIMEOUT_SECONDS = 10;
    private static volatile boolean enabled = DEFAULT_ENABLED;
    private static volatile boolean requireClient = DEFAULT_REQUIRE_CLIENT;
    private static volatile int handshakeTimeoutSeconds = DEFAULT_HANDSHAKE_TIMEOUT_SECONDS;

    private ChatPrivacySettings() { }

    public static boolean enabled() { return enabled; }
    public static boolean requireClient() { return enabled && requireClient; }
    public static int handshakeTimeoutTicks() { return handshakeTimeoutSeconds * 20; }

    /** 加载服务端保护开关；签名模式固定为剔除。 */
    public static void load() {
        var section = GlobalSettings.section(GlobalSettings.CHAT_PRIVACY_MODULE);
        if (section.isEmpty()) { writeDefaults(); return; }
        enabled = section.getBoolean("enabled", DEFAULT_ENABLED);
        requireClient = section.getBoolean("require_client", DEFAULT_REQUIRE_CLIENT);
        handshakeTimeoutSeconds = section.getInt("handshake_timeout_seconds", DEFAULT_HANDSHAKE_TIMEOUT_SECONDS, 1, 60);
        DebugLogger.SERVER.info("ChatPrivacy", "聊天保护={}，要求客户端保护={}", enabled, requireClient());
    }

    public static void writeDefaults() {
        enabled = DEFAULT_ENABLED;
        requireClient = DEFAULT_REQUIRE_CLIENT;
        handshakeTimeoutSeconds = DEFAULT_HANDSHAKE_TIMEOUT_SECONDS;
        save();
    }

    public static void save() {
        var section = GlobalSettings.section(GlobalSettings.CHAT_PRIVACY_MODULE);
        section.set("enabled", enabled);
        section.set("require_client", requireClient);
        section.set("handshake_timeout_seconds", handshakeTimeoutSeconds);
        GlobalSettings.save();
    }
}
