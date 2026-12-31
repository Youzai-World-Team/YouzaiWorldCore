package top.csituka.youzaiworldcore.client.screen.widget;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.YzuiControls;

/** 紧凑的可选按钮，状态由原调用方同步，选择不再使用警告红表示。 */
public final class ToggleButton extends TransparentButton {
    private boolean toggled;
    private final YzuiHover progress = new YzuiHover();
    public ToggleButton(int x, int y, int width, int height, Runnable onToggle) {
        super(x, y, width, height, Component.translatable("options.off"), onToggle);
        withoutRipple();
    }

    /** 状态变化时同步旁白文案。 */
    public void setToggled(boolean value) {
        if (toggled != value) {
            toggled = value;
            setMessage(Component.translatable(toggled ? "options.on" : "options.off"));
        }
    }
    public boolean isToggled() { return toggled; }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        YzuiControls.toggle(g, getX() + getWidth() * 0.5f, getY() + getHeight() * 0.5f,
                getWidth(), getHeight(), progress.sample(toggled), active && isMouseOver(mouseX, mouseY),
                active && isFocused(), getAlpha() * (active ? 1f : YzuiControls.DISABLED_OPACITY));
    }
}
