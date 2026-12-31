package top.csituka.youzaiworldcore.client.screen.widget;

import java.util.List;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.UiPreference;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 下拉框暂存选择，只有同一行的勾选按钮可以写入客户端偏好。 */
public final class UiPreferenceDropdown extends DropdownButton {
    private static final String KEY = "screen.youzaiworldcore.settings.ui_preference";
    private static final List<UiPreference> CHOICES = List.of(UiPreference.values());
    private final YzuiHover reveal = new YzuiHover();
    private final TransparentButton apply;

    public UiPreferenceDropdown(int x, int y, int width, int height) {
        super(x, y, width, 144, height, Component.translatable(KEY),
                List.of(Component.translatable(KEY + ".new_layout").getString(),
                        Component.translatable(KEY + ".vanilla_layout").getString(),
                        Component.translatable(KEY + ".vanilla_ui").getString()),
                ClientExternalSettings.getUiPreference().ordinal(), false, null, null);
        Component label = Component.translatable(KEY + ".apply");
        apply = new TransparentButton(x, y, height, height, label, this::applySelection)
                .setStyle(YzuiTheme.ButtonStyle.FILLED).setIcon(MdiIcon.CHECK);
        apply.setTooltip(Tooltip.create(label));
        layout(x, y, width, height);
    }

    /** 作为独立子控件参与鼠标、键盘和朗读导航。 */
    public TransparentButton applyButton() {
        return apply;
    }

    private void applySelection() {
        ClientExternalSettings.setUiPreference(CHOICES.get(getSelectedIndex()));
        apply.active = false;
    }

    /** 以整行可用宽度为基准，同步动画和两个控件的真实命中范围。 */
    public void layout(int x, int y, int width, int height) {
        boolean changed = CHOICES.get(getSelectedIndex()) != ClientExternalSettings.getUiPreference();
        float progress = reveal.sample(changed, !GuiAnimationController.prefersStaticVisuals());
        int size = Math.min(Math.min(height, 24), width / 3);
        int shown = Math.round(size * progress);
        int gap = Math.round(Math.min(6, width / 8) * progress);
        setRectangle(Math.max(1, width - shown - gap), height, x, y);
        apply.setRectangle(shown, shown, x + width - shown, y + (height - shown) / 2);
        apply.setExternalAlpha(progress);
        apply.visible = visible && shown > 1;
        apply.active = active && changed && apply.visible;
    }
}
