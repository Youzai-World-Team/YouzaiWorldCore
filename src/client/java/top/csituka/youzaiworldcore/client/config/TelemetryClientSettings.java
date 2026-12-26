package top.csituka.youzaiworldcore.client.config;

/** Mojang 遥测保护，保存于 telemetry_module，与聊天保护及服务器 Api 归档独立。 */
public final class TelemetryClientSettings {
    private static final boolean DEFAULT_DISABLED = true;
    private static final boolean DEFAULT_HIDE_BUTTON = true;
    private static boolean loaded;
    private static boolean disabled = DEFAULT_DISABLED;
    private static boolean hideButton = DEFAULT_HIDE_BUTTON;

    private TelemetryClientSettings() { }

    private static void ensureLoaded() { if (!loaded) load(); }
    public static boolean disabled() { ensureLoaded(); return disabled; }
    public static boolean hideButton() { ensureLoaded(); return disabled && hideButton; }

    public static void load() {
        var section = ClientGlobalSettings.section(ClientGlobalSettings.TELEMETRY_MODULE);
        if (section.isEmpty()) { writeDefaults(); return; }
        disabled = section.getBoolean("disabled", DEFAULT_DISABLED);
        hideButton = section.getBoolean("hide_button", DEFAULT_HIDE_BUTTON);
        loaded = true;
    }

    public static void writeDefaults() {
        disabled = DEFAULT_DISABLED;
        hideButton = DEFAULT_HIDE_BUTTON;
        loaded = true;
        save();
    }

    public static void save() {
        var section = ClientGlobalSettings.section(ClientGlobalSettings.TELEMETRY_MODULE);
        section.set("disabled", disabled);
        section.set("hide_button", hideButton);
        ClientGlobalSettings.save();
    }
}
