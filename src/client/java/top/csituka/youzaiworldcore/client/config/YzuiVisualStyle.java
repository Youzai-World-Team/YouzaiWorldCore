package top.csituka.youzaiworldcore.client.config;

/** YZUI 视觉效果，保存于客户端 core_module.yzui_visual_style。 */
public enum YzuiVisualStyle {
    /** 半透明卡片、暗化背景和短过渡。 */
    STANDARD,
    /** 半透明卡片、原版背景模糊和较明显的过渡。 */
    FROSTED,
    /** 半透明卡片，关闭模糊和页面动画。 */
    MINIMAL;

    public float surfaceOpacity() { return this == FROSTED ? 0.82f : 0.86f; }
    public float layerOpacity() { return this == FROSTED ? 0.42f : 0.52f; }
    public float controlOpacity() { return this == FROSTED ? 0.78f : 0.86f; }

    /** 设置页只铺一层全屏遮罩，磨砂模式由模糊分离文字与场景。 */
    public float settingsOpacity() { return this == FROSTED ? 0.66f : 0.70f; }

    /** HUD 底板和槽位分别着色，叠加后仍能看见世界；不影响图标和文字。 */
    public float hudPanelOpacity() {
        return switch (this) { case STANDARD -> 0.28f; case FROSTED -> 0.20f; case MINIMAL -> 0.32f; };
    }
    public float hudSlotOpacity() { return this == FROSTED ? 0.14f : 0.18f; }
    public float hudSelectionOpacity() { return this == FROSTED ? 0.18f : 0.24f; }

    /** 无阴影文字使用局部对比底色，面板和槽位继续透景。 */
    public float hudLabelOpacity() { return this == FROSTED ? 0.66f : 0.70f; }
}
