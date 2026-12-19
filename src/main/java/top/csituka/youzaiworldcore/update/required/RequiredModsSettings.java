package top.csituka.youzaiworldcore.update.required;

import java.net.URI;
import top.csituka.youzaiworldcore.config.ConfigSection;
import top.csituka.youzaiworldcore.config.JsonFileStore;
import top.csituka.youzaiworldcore.config.ModPaths;

/** PreLaunch 独立读取两端既有分节，遵守客户端开关，避免提前初始化 Minecraft 注册表或读取 HMAC 密钥。 */
public record RequiredModsSettings(boolean enabled, boolean announce, URI baseUrl, int timeoutSeconds) {
    /** 每次从磁盘读取；客户端关闭时直接跳过，服务端分节继续提供原有开关与 API 地址。 */
    public static RequiredModsSettings read() {
        if (!clientChecksEnabled()) return disabled();
        JsonFileStore store = new JsonFileStore(ModPaths.globalSettingsFile());
        store.setDefaultsWriter(() -> {
            ConfigSection update = store.section("update_module");
            update.set("enabled", true);
            update.set("check_on_startup_client", true);
            update.set("check_on_startup_server", true);
            update.set("show_on_title_screen", true);
            update.set("announce_to_console", true);
            ConfigSection api = store.section("api_module");
            api.set("base_url", "https://api.mcyzw.top");
            api.set("timeout_seconds", 10);
        });
        // 首次启动留给原有初始化生成完整默认文件；这里读取默认值即可。
        store.load();
        ConfigSection update = store.section("update_module");
        boolean enabled = update.getBoolean("enabled", true) && update.getBoolean("check_on_startup_client", true);
        if (!enabled) return disabled();
        ConfigSection api = store.section("api_module");
        URI uri = URI.create(api.getString("base_url", "https://api.mcyzw.top"));
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))) {
            throw new IllegalArgumentException("api_module.base_url 必须是 HTTPS 源站地址");
        }
        return new RequiredModsSettings(true, update.getBoolean("announce_to_console", true),
                URI.create(uri.toString().replaceAll("/+$", "")), api.getInt("timeout_seconds", 10, 1, 30));
    }

    /** 仅读取客户端更新分节，不加载尚未进入初始化阶段的客户端配置类。 */
    private static boolean clientChecksEnabled() {
        JsonFileStore store = new JsonFileStore(ModPaths.clientSettingsFile());
        store.setDefaultsWriter(() -> {
            ConfigSection update = store.section("update_module");
            update.set("enabled", true);
            update.set("check_on_startup", true);
            update.set("show_on_title_screen", true);
        });
        // 文件不存在时不写盘，完整默认配置仍由客户端正常初始化生成。
        store.load();
        ConfigSection update = store.section("update_module");
        return update.getBoolean("enabled", true) && update.getBoolean("check_on_startup", true);
    }

    private static RequiredModsSettings disabled() {
        return new RequiredModsSettings(false, false, URI.create("https://api.mcyzw.top"), 10);
    }
}
