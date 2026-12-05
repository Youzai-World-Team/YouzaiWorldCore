package top.csituka.youzaiworldcore.client.config;

import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLights;
import top.csituka.youzaiworldcore.config.ConfigSection;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 动态光源配置，保存于 yzwc/client/global_settings.json 的 dynamic_lights_module；默认关闭。 */
public final class DynamicLightsConfig {
    private static final String MODULE = "DynamicLightsConfig";
    private static final boolean DEFAULT_ENABLED = false;
    private static volatile boolean enabled = DEFAULT_ENABLED;

    private DynamicLightsConfig() {
    }

    /** 当前本机是否使用动态光源，与其他玩家的设置独立。 */
    public static boolean isEnabled() {
        return enabled;
    }

    /** 从统一存放层加载；缺失分节写出默认值，格式错误走统一失败流程。 */
    public static void load() {
        ConfigSection section = ClientGlobalSettings.section(ClientGlobalSettings.DYNAMIC_LIGHTS_MODULE);
        if (section.isEmpty()) {
            writeDefaults();
        } else {
            enabled = section.getBoolean("enabled", DEFAULT_ENABLED);
        }
        DebugLogger.CLIENT.info(MODULE, "动态光源配置已加载：{}", enabled);
    }

    /** 在客户端主线程切换、保存并刷新受影响的光照区域，无需 OP 权限。 */
    public static void setEnabled(boolean value) {
        boolean previous = enabled;
        if (previous == value) return;
        enabled = value;
        save();
        DynamicLights.refresh(Minecraft.getInstance());
        DebugLogger.CLIENT.stateChange(MODULE, "本机", "enabled", previous, value);
    }

    /** 为首次安装和坏配置重建写入关闭状态。 */
    public static void writeDefaults() {
        enabled = DEFAULT_ENABLED;
        save();
    }

    /** 只更新本模块分节，保留其他客户端配置。 */
    public static void save() {
        ClientGlobalSettings.section(ClientGlobalSettings.DYNAMIC_LIGHTS_MODULE).set("enabled", enabled);
        ClientGlobalSettings.save();
    }
}
