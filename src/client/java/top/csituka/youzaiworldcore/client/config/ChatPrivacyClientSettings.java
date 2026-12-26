package top.csituka.youzaiworldcore.client.config;

/** 本机聊天保护，保存于 chat_privacy_module；开启时强制剔除签名，没有允许签名模式。 */
public final class ChatPrivacyClientSettings {
    private static final boolean DEFAULT_ENABLED = true;
    private static final boolean DEFAULT_REQUIRE_SERVER = true;
    private static final boolean DEFAULT_HIDE_INDICATORS = true;
    private static final boolean DEFAULT_HIDE_WARNING_TOAST = true;
    private static boolean loaded;
    private static boolean enabled = DEFAULT_ENABLED;
    private static boolean requireServer = DEFAULT_REQUIRE_SERVER;
    private static boolean hideIndicators = DEFAULT_HIDE_INDICATORS;
    private static boolean hideWarningToast = DEFAULT_HIDE_WARNING_TOAST;

    private ChatPrivacyClientSettings() { }

    private static void ensureLoaded() { if (!loaded) load(); }
    public static boolean enabled() { ensureLoaded(); return enabled; }
    public static boolean requireServer() { ensureLoaded(); return enabled && requireServer; }
    public static boolean hideIndicators() { ensureLoaded(); return enabled && hideIndicators; }
    public static boolean hideWarningToast() { ensureLoaded(); return enabled && hideWarningToast; }

    /** 也可由初始化前的遥测或聊天 Mixin 安全读取，不等待签名密钥。 */
    public static void load() {
        var section = ClientGlobalSettings.section(ClientGlobalSettings.CHAT_PRIVACY_MODULE);
        if (section.isEmpty()) { writeDefaults(); return; }
        enabled = section.getBoolean("enabled", DEFAULT_ENABLED);
        requireServer = section.getBoolean("require_server", DEFAULT_REQUIRE_SERVER);
        hideIndicators = section.getBoolean("hide_indicators", DEFAULT_HIDE_INDICATORS);
        hideWarningToast = section.getBoolean("hide_warning_toast", DEFAULT_HIDE_WARNING_TOAST);
        loaded = true;
    }

    public static void writeDefaults() {
        enabled = DEFAULT_ENABLED;
        requireServer = DEFAULT_REQUIRE_SERVER;
        hideIndicators = DEFAULT_HIDE_INDICATORS;
        hideWarningToast = DEFAULT_HIDE_WARNING_TOAST;
        loaded = true;
        save();
    }

    public static void save() {
        var section = ClientGlobalSettings.section(ClientGlobalSettings.CHAT_PRIVACY_MODULE);
        section.set("enabled", enabled);
        section.set("require_server", requireServer);
        section.set("hide_indicators", hideIndicators);
        section.set("hide_warning_toast", hideWarningToast);
        ClientGlobalSettings.save();
    }
}
