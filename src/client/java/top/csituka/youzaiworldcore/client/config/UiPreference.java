package top.csituka.youzaiworldcore.client.config;

/** 界面偏好按下拉框顺序排列。原版布局只接管按钮，不替换游戏页面。 */
public enum UiPreference {
    NEW_LAYOUT,
    VANILLA_LAYOUT,
    VANILLA_UI;

    /** 旧配置只有启用状态，未指定布局时仍对应全新布局或原版 UI。 */
    static UiPreference fromSettings(boolean enabled, boolean vanillaLayout) {
        if (!enabled) return VANILLA_UI;
        return vanillaLayout ? VANILLA_LAYOUT : NEW_LAYOUT;
    }
}
