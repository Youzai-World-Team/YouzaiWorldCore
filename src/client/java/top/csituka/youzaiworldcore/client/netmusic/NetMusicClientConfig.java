package top.csituka.youzaiworldcore.client.netmusic;

import com.google.gson.JsonPrimitive;
import top.csituka.youzaiworldcore.client.config.ClientGlobalSettings;
import top.csituka.youzaiworldcore.config.ConfigSection;

/** 本机音量与音乐服务凭据，仅保存在客户端的 global_settings.json。 */
public final class NetMusicClientConfig {
    private static final int DEFAULT_VOLUME = 100;
    private static final String COOKIE = "netease_cookie";
    private static final String KEY = "chksz_api_key";
    private static final String VOLUME = "volume";

    private static volatile String cookie = "";
    private static volatile String key = "";
    private static volatile int volume = DEFAULT_VOLUME;

    private NetMusicClientConfig() {
    }

    static void load() {
        ConfigSection section = section();
        cookie = credential(section, COOKIE);
        key = credential(section, KEY);
        volume = section.getIntExact(VOLUME, DEFAULT_VOLUME, 0, 100);
    }

    private static String credential(ConfigSection section, String entry) {
        if (!section.has(entry)) return "";
        if (!(section.raw().get(entry) instanceof JsonPrimitive value) || !value.isString()) {
            section.fail(entry, "凭据应为字符串");
            return "";
        }
        return value.getAsString();
    }

    /** 供客户端统一设置写入器创建默认值。 */
    public static void writeDefaults() {
        section().remove(COOKIE);
        section().remove(KEY);
        section().set(VOLUME, DEFAULT_VOLUME);
        ClientGlobalSettings.save();
    }

    static String cookie() { return cookie; }
    static String key() { return key; }
    static int volume() { return volume; }

    static void setCookie(String value) {
        credential(COOKIE, value);
        cookie = value;
    }

    static void setKey(String value) {
        credential(KEY, value);
        key = value;
        ChkszMusicApi.reset();
    }

    static void setVolume(int value) {
        section().set(VOLUME, value);
        ClientGlobalSettings.save();
        volume = value;
    }

    private static void credential(String entry, String value) {
        if (value.isEmpty()) section().remove(entry);
        else section().set(entry, value);
        ClientGlobalSettings.save();
    }

    private static ConfigSection section() {
        return ClientGlobalSettings.section(ClientGlobalSettings.NET_MUSIC_MODULE);
    }
}
