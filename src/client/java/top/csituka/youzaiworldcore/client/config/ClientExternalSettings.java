package top.csituka.youzaiworldcore.client.config;


import top.csituka.youzaiworldcore.config.ConfigSection;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 客户端外部设置持久化配置。
 * <p>
 * 存放位置：{@code yzwc/client/global_settings.json} 的 {@code core_module} 分节。
 * <p>
 * 保存设置：
 * <ul>
 * <li>{@code dev_mode_enabled} — 启用开发者模式</li>
 * <li>{@code log_level} — 日志输出丰富度（0=关闭, 1=基本, 2=详细, 3=调试）</li>
 * <li>{@code debug_mode_type} — 调试方式 ("embedded" 内嵌服务端 / "dedicated"
 * 专用服务端)</li>
 * <li>{@code debug_address} — 调试服务器地址（专用服务端）</li>
 * <li>{@code debug_port} — 调试服务器端口（专用服务端）</li>
 * <li>{@code ignored_update_version} — 已忽略提示的更新版本号</li>
 * <li>{@code yzui_enabled} — 是否启用 YZUI 控件，关闭时同时停用切页动画</li>
 * <li>{@code yzui_vanilla_layout} — 启用 YZUI 时是否仅替换按钮并保留原版布局</li>
 * <li>{@code oppo_sans_enabled} — 所有界面独立选用 OPPO Sans，与布局无关</li>
 * <li>{@code left_hud_enabled} — 是否显示 YZHUD（背包、装备栏、状态效果与自定义记分板样式）</li>
 * <li>{@code welcome_guide_completed} — 是否已经完成首次启动欢迎导览</li>
 * <li>{@code cosmetic_enabled} — 是否启用自定义皮肤与披风</li>
 * <li>{@code auto_skip_experimental_warning} — 是否自动跳过实验性设置警告屏幕</li>
 * <li>{@code experimental_warning_skip_action} — 自动跳过时的操作（skip / backup）</li>
 * <li>{@code gui_animation_mode} — 界面动画作用范围（OFF / BASIC / FULL）</li>
 * </ul>
 */
public final class ClientExternalSettings {

    private static final String MODULE = "ClientExternalSettings";

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("ClientExternalSettings");

    /** 日志级别上限（3=调试） */
    private static final int MAX_LOG_LEVEL = 3;

    // ===== 默认值 =====
    private static final boolean DEFAULT_DEV_MODE_ENABLED = false;
    private static final int DEFAULT_LOG_LEVEL = 0;
    private static final String DEFAULT_DEBUG_MODE_TYPE = "embedded";
    private static final String DEFAULT_DEBUG_ADDRESS = "localhost";
    private static final String DEFAULT_DEBUG_PORT = "25703";
    private static final String DEFAULT_IGNORED_UPDATE_VERSION = "";
    private static final UiPreference DEFAULT_UI_PREFERENCE = UiPreference.NEW_LAYOUT;
    public static final String OPPO_SANS_KEY = "oppo_sans_enabled";
    public static final boolean DEFAULT_OPPO_SANS = false;
    private static final boolean DEFAULT_LEFT_HUD_ENABLED = true;
    private static final boolean DEFAULT_WELCOME_GUIDE_COMPLETED = false;
    private static final boolean DEFAULT_COSMETIC_ENABLED = true;
    private static final boolean DEFAULT_AUTO_SKIP_EXPERIMENTAL_WARNING = false;
    private static final String DEFAULT_EXPERIMENTAL_WARNING_SKIP_ACTION = "skip";
    private static final GuiAnimationMode DEFAULT_GUI_ANIMATION_MODE = GuiAnimationMode.FULL;
    private static final YzuiThemeMode DEFAULT_YZUI_THEME = YzuiThemeMode.LIGHT;
    private static final YzuiVisualStyle DEFAULT_YZUI_VISUAL_STYLE = YzuiVisualStyle.STANDARD;

    // ===== 运行时状态 =====
    private static boolean devModeEnabled = DEFAULT_DEV_MODE_ENABLED;
    /** 日志输出丰富度：0=关闭, 1=基本, 2=详细, 3=调试 */
    private static int logLevel = DEFAULT_LOG_LEVEL;
    private static String debugModeType = DEFAULT_DEBUG_MODE_TYPE; // "embedded" 或 "dedicated"
    private static String debugAddress = DEFAULT_DEBUG_ADDRESS;
    private static String debugPort = DEFAULT_DEBUG_PORT;

    /** 已忽略提示的更新版本号（非空表示不再在标题界面提示该版本）；仅非强制更新时可忽略 */
    private static String ignoredUpdateVersion = DEFAULT_IGNORED_UPDATE_VERSION;

    private static UiPreference uiPreference = DEFAULT_UI_PREFERENCE;
    private static boolean oppoSansEnabled = DEFAULT_OPPO_SANS;

    /** 是否显示 YZHUD（背包、装备栏、状态效果与自定义记分板样式） */
    private static boolean leftHudEnabled = DEFAULT_LEFT_HUD_ENABLED;

    private static boolean welcomeGuideCompleted = DEFAULT_WELCOME_GUIDE_COMPLETED;
    private static boolean cosmeticEnabled = DEFAULT_COSMETIC_ENABLED;

    /** 是否自动跳过"使用实验性设置的世界不受支持"屏幕 */
    private static boolean autoSkipExperimentalWarning = DEFAULT_AUTO_SKIP_EXPERIMENTAL_WARNING;

    /** 自动跳过时执行的操作：{@code "skip"} = 我知道我在做什么（不备份），{@code "backup"} = 创建备份并进入 */
    private static String experimentalWarningSkipAction = DEFAULT_EXPERIMENTAL_WARNING_SKIP_ACTION;

    /** 界面动画作用范围，默认完整动画。 */
    private static GuiAnimationMode guiAnimationMode = DEFAULT_GUI_ANIMATION_MODE;
    private static YzuiThemeMode yzuiTheme = DEFAULT_YZUI_THEME;
    private static YzuiVisualStyle yzuiVisualStyle = DEFAULT_YZUI_VISUAL_STYLE;

    private ClientExternalSettings() {
    }

    // ===== 读取 =====

    public static boolean isDevModeEnabled() {
        return devModeEnabled;
    }

    /** 获取日志输出丰富度等级（0=关闭, 1=基本, 2=详细, 3=调试） */
    public static int getLogLevel() {
        return logLevel;
    }

    public static String getDebugModeType() {
        return debugModeType;
    }

    public static String getDebugAddress() {
        return debugAddress;
    }

    public static String getDebugPort() {
        return debugPort;
    }

    public static String getDebugServerAddress() {
        return getDebugAddress() + ":" + getDebugPort();
    }

    /** @return 已忽略提示的更新版本号（空字符串表示未忽略任何版本） */
    public static String getIgnoredUpdateVersion() {
        return ignoredUpdateVersion;
    }

    /** 只返回已应用的偏好，设置界面的待选项不参与渲染判定。 */
    public static UiPreference getUiPreference() {
        return uiPreference;
    }

    /** 两种布局都可使用 YZUI 按钮。 */
    public static boolean isYzuiEnabled() {
        return uiPreference != UiPreference.VANILLA_UI;
    }

    /** 仅全新布局替换原版页面、HUD 和其他界面绘制。 */
    public static boolean usesNewLayout() {
        return uiPreference == UiPreference.NEW_LAYOUT;
    }

    /** 默认使用游戏或资源包字体，界面样式不会覆盖此选择。 */
    public static boolean isOppoSansEnabled() {
        return oppoSansEnabled;
    }

    /** 即时切换全局界面字体，不提交设置页中尚未应用的布局。 */
    public static void setOppoSansEnabled(boolean enabled) {
        if (oppoSansEnabled == enabled) return;
        DebugLogger.CLIENT.stateChange(MODULE, "字体", OPPO_SANS_KEY, oppoSansEnabled, enabled);
        oppoSansEnabled = enabled;
        save();
    }

    /** @return 是否显示 YZHUD（背包、装备栏、状态效果与自定义记分板样式） */
    public static boolean isLeftHudEnabled() {
        return leftHudEnabled;
    }

    public static boolean isWelcomeGuideCompleted() {
        return welcomeGuideCompleted;
    }

    public static boolean isCosmeticEnabled() {
        return cosmeticEnabled;
    }

    public static boolean isAutoSkipExperimentalWarning() {
        return autoSkipExperimentalWarning;
    }

    /** @return 自动跳过时执行的操作（"skip" 或 "backup"） */
    public static String getExperimentalWarningSkipAction() {
        return experimentalWarningSkipAction;
    }

    /** @return 自动跳过时是否应创建备份 */
    public static boolean isExperimentalWarningSkipBackup() {
        return "backup".equals(experimentalWarningSkipAction);
    }

    public static GuiAnimationMode getGuiAnimationMode() {
        return guiAnimationMode;
    }

    /** 当前明暗主题；与原有 YZUI 开关和 HUD 布局分别保存。 */
    public static YzuiThemeMode getYzuiTheme() {
        return yzuiTheme;
    }

    public static YzuiVisualStyle getYzuiVisualStyle() {
        return yzuiVisualStyle;
    }

    /** 即时切换明暗主题并保存到客户端 core_module.yzui_theme。 */
    public static void setYzuiTheme(YzuiThemeMode value) {
        java.util.Objects.requireNonNull(value, "YZUI 主题");
        DebugLogger.CLIENT.stateChange(MODULE, "yzui", "theme", yzuiTheme, value);
        yzuiTheme = value;
        save();
    }

    /** 即时切换效果，并完成可能正在等待的页面退出动画。 */
    public static void setYzuiVisualStyle(YzuiVisualStyle value) {
        java.util.Objects.requireNonNull(value, "YZUI 视觉效果");
        DebugLogger.CLIENT.stateChange(MODULE, "yzui", "visual_style", yzuiVisualStyle, value);
        yzuiVisualStyle = value;
        GuiAnimationController.onModeChanged(GuiAnimationController.getMode());
        save();
    }

    /** 设置被忽略的更新版本号（空值将忽略为 ""）并持久化 */
    public static void setIgnoredUpdateVersion(String value) {
        ignoredUpdateVersion = (value == null) ? "" : value;
        save();
    }

    // ===== 写入 =====

    public static void setDevModeEnabled(boolean value) {
        devModeEnabled = value;
        syncRuntimeFlags();
        save();
    }

    /** 设置日志输出丰富度等级（0=关闭, 1=基本, 2=详细, 3=调试） */
    public static void setLogLevel(int level) {
        logLevel = Math.max(0, Math.min(MAX_LOG_LEVEL, level));
        syncRuntimeFlags();
        save();
    }

    public static void setDebugModeType(String value) {
        debugModeType = value;
        save();
    }

    public static void setDebugAddress(String value) {
        debugAddress = value;
        save();
    }

    public static void setDebugPort(String value) {
        debugPort = value;
        save();
    }

    /** 确认后一次性应用和保存布局与按钮样式，保留独立的动画偏好。 */
    public static void setUiPreference(UiPreference value) {
        java.util.Objects.requireNonNull(value, "UI 偏好");
        if (uiPreference == value) return;
        DebugLogger.CLIENT.stateChange(MODULE, "yzui", "ui_preference", uiPreference, value);
        uiPreference = value;
        GuiAnimationController.onModeChanged(GuiAnimationController.getMode());
        save();
    }

    /** 设置 YZHUD（背包、装备栏、状态效果与自定义记分板样式）的显示状态并持久化 */
    public static void setLeftHudEnabled(boolean value) {
        leftHudEnabled = value;
        DebugLogger.CLIENT.info(MODULE, "YZHUD 已" + (value ? "启用" : "禁用"));
        save();
    }

    /** 完成首次启动欢迎导览，一次性保存界面、字体选择和导览状态。 */
    public static void completeWelcomeGuide(boolean yzuiEnabledValue, boolean useOppoSans) {
        UiPreference previous = uiPreference;
        boolean previousFont = oppoSansEnabled;
        boolean oldWelcomeGuideCompleted = welcomeGuideCompleted;
        uiPreference = UiPreference.fromSettings(yzuiEnabledValue, previous == UiPreference.VANILLA_LAYOUT);
        oppoSansEnabled = useOppoSans;
        welcomeGuideCompleted = true;
        GuiAnimationController.onModeChanged(GuiAnimationController.getMode());
        DebugLogger.CLIENT.stateChange(MODULE, "welcome_guide", "ui_preference", previous, uiPreference);
        DebugLogger.CLIENT.stateChange(MODULE, "welcome_guide", OPPO_SANS_KEY, previousFont, oppoSansEnabled);
        DebugLogger.CLIENT.stateChange(MODULE, "welcome_guide", "completed",
                oldWelcomeGuideCompleted, welcomeGuideCompleted);
        DebugLogger.CLIENT.info(MODULE, "首次启动欢迎导览已完成");
        save();
    }

    /** 重置欢迎导览完成状态，以便从开发者页面重新进行 OOBE 流程。 */
    public static void resetWelcomeGuide() {
        boolean oldWelcomeGuideCompleted = welcomeGuideCompleted;
        welcomeGuideCompleted = false;
        DebugLogger.CLIENT.stateChange(MODULE, "welcome_guide", "completed",
                oldWelcomeGuideCompleted, welcomeGuideCompleted);
        DebugLogger.CLIENT.info(MODULE, "欢迎导览完成状态已重置");
        save();
    }

    /** 设置自定义皮肤与披风启用状态并持久化。 */
    public static void setCosmeticEnabled(boolean value) {
        cosmeticEnabled = value;
        DebugLogger.CLIENT.info(MODULE, "自定义皮肤与披风已" + (value ? "启用" : "禁用"));
        save();
    }

    /** 设置是否自动跳过实验性设置警告并持久化 */
    public static void setAutoSkipExperimentalWarning(boolean value) {
        autoSkipExperimentalWarning = value;
        DebugLogger.CLIENT.debug(MODULE, "自动跳过实验性设置警告已" + (value ? "启用" : "禁用"));
        save();
    }

    /** 设置自动跳过时的操作（"skip" 或 "backup"）并持久化 */
    public static void setExperimentalWarningSkipAction(String value) {
        experimentalWarningSkipAction = ("backup".equals(value)) ? "backup" : "skip";
        DebugLogger.CLIENT.debug(MODULE, "自动跳过操作已设为：" + experimentalWarningSkipAction);
        save();
    }

    /** 设置界面动画作用范围并持久化。 */
    public static void setGuiAnimationMode(GuiAnimationMode value) {
        GuiAnimationMode old = guiAnimationMode;
        guiAnimationMode = value == null ? DEFAULT_GUI_ANIMATION_MODE : value;
        DebugLogger.CLIENT.stateChange(MODULE, "visual", "gui_animation_mode", old, guiAnimationMode);
        GuiAnimationController.onModeChanged(GuiAnimationController.getMode());
        save();
    }

    // ===== 持久化 =====

    /** 从客户端配置的 {@code core_module} 分节加载（分节缺失则写入默认值） */
    @SuppressWarnings("null")
    public static void load() {
        ConfigSection section = ClientGlobalSettings.section(ClientGlobalSettings.CORE_MODULE);
        if (section.isEmpty()) {
            writeDefaults();
            return;
        }

        devModeEnabled = section.getBoolean("dev_mode_enabled", DEFAULT_DEV_MODE_ENABLED);
        logLevel = section.getIntExact("log_level", DEFAULT_LOG_LEVEL, 0, MAX_LOG_LEVEL);
        debugModeType = section.getString("debug_mode_type", debugModeType);
        debugAddress = section.getString("debug_address", debugAddress);
        debugPort = section.getString("debug_port", debugPort);
        ignoredUpdateVersion = section.getString("ignored_update_version", ignoredUpdateVersion);
        uiPreference = UiPreference.fromSettings(
                section.getBoolean("yzui_enabled", DEFAULT_UI_PREFERENCE != UiPreference.VANILLA_UI),
                section.getBoolean("yzui_vanilla_layout", DEFAULT_UI_PREFERENCE == UiPreference.VANILLA_LAYOUT));
        oppoSansEnabled = section.getBoolean(OPPO_SANS_KEY, DEFAULT_OPPO_SANS);
        leftHudEnabled = section.getBoolean("left_hud_enabled", leftHudEnabled);
        welcomeGuideCompleted = section.getBoolean("welcome_guide_completed", welcomeGuideCompleted);
        cosmeticEnabled = section.getBoolean("cosmetic_enabled", cosmeticEnabled);
        autoSkipExperimentalWarning = section.getBoolean("auto_skip_experimental_warning", autoSkipExperimentalWarning);
        guiAnimationMode = section.getEnum("gui_animation_mode", DEFAULT_GUI_ANIMATION_MODE,
                GuiAnimationMode.class);
        yzuiTheme = section.getEnum("yzui_theme", DEFAULT_YZUI_THEME, YzuiThemeMode.class);
        yzuiVisualStyle = section.getEnum("yzui_visual_style", DEFAULT_YZUI_VISUAL_STYLE, YzuiVisualStyle.class);

        String action = section.getString("experimental_warning_skip_action", experimentalWarningSkipAction);
        if (!"skip".equals(action) && !"backup".equals(action)) {
            section.fail("experimental_warning_skip_action",
                    "取值 \"" + action + "\" 不是合法选项，允许的取值：skip / backup");
        }
        experimentalWarningSkipAction = action;

        if (!section.has("dev_mode_enabled") || !section.has("log_level")) save();
        syncRuntimeFlags();
        LOGGER.info("已从 {} 加载客户端核心设置，日志级别={}", ClientGlobalSettings.file(), logLevel);
    }

    /** 重置为默认值并写入 {@code core_module} 分节（首次安装 / 坏文件恢复用） */
    public static void writeDefaults() {
        devModeEnabled = DEFAULT_DEV_MODE_ENABLED;
        logLevel = DEFAULT_LOG_LEVEL;
        debugModeType = DEFAULT_DEBUG_MODE_TYPE;
        debugAddress = DEFAULT_DEBUG_ADDRESS;
        debugPort = DEFAULT_DEBUG_PORT;
        ignoredUpdateVersion = DEFAULT_IGNORED_UPDATE_VERSION;
        uiPreference = DEFAULT_UI_PREFERENCE;
        oppoSansEnabled = DEFAULT_OPPO_SANS;
        leftHudEnabled = DEFAULT_LEFT_HUD_ENABLED;
        welcomeGuideCompleted = DEFAULT_WELCOME_GUIDE_COMPLETED;
        cosmeticEnabled = DEFAULT_COSMETIC_ENABLED;
        autoSkipExperimentalWarning = DEFAULT_AUTO_SKIP_EXPERIMENTAL_WARNING;
        experimentalWarningSkipAction = DEFAULT_EXPERIMENTAL_WARNING_SKIP_ACTION;
        guiAnimationMode = DEFAULT_GUI_ANIMATION_MODE;
        yzuiTheme = DEFAULT_YZUI_THEME;
        yzuiVisualStyle = DEFAULT_YZUI_VISUAL_STYLE;
        save();
        syncRuntimeFlags();
    }

    /** 保存配置到客户端配置文件的 {@code core_module} 分节 */
    public static void save() {
        ConfigSection section = ClientGlobalSettings.section(ClientGlobalSettings.CORE_MODULE);
        section.set("dev_mode_enabled", devModeEnabled);
        section.set("log_level", logLevel);
        section.set("debug_mode_type", debugModeType);
        section.set("debug_address", debugAddress);
        section.set("debug_port", debugPort);
        section.set("ignored_update_version", ignoredUpdateVersion);
        section.set("yzui_enabled", isYzuiEnabled());
        section.set("yzui_vanilla_layout", uiPreference == UiPreference.VANILLA_LAYOUT);
        section.set(OPPO_SANS_KEY, oppoSansEnabled);
        section.set("left_hud_enabled", leftHudEnabled);
        section.set("welcome_guide_completed", welcomeGuideCompleted);
        section.set("cosmetic_enabled", cosmeticEnabled);
        section.set("auto_skip_experimental_warning", autoSkipExperimentalWarning);
        section.set("experimental_warning_skip_action", experimentalWarningSkipAction);
        section.set("gui_animation_mode", guiAnimationMode.name());
        section.set("yzui_theme", yzuiTheme.name());
        section.set("yzui_visual_style", yzuiVisualStyle.name());
        ClientGlobalSettings.save();
    }

    /** 只应用客户端日志设置，集成服务器使用独立的服务端配置。 */
    private static void syncRuntimeFlags() {
        DebugLogger.CLIENT.configure(devModeEnabled, logLevel);
    }
}
