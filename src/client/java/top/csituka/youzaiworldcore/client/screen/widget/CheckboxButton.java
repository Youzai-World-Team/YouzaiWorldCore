package top.csituka.youzaiworldcore.client.screen.widget;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

/** 设置行开关：清晰区分启用、禁用、键盘焦点与鼠标悬停。 */
public class CheckboxButton extends AbstractWidget {
    private boolean checked;
    private final YzuiHover switchState = new YzuiHover();
    private final Runnable onToggle;
    private float externalAlpha = 1f;
    private boolean wrapMessage;
    private boolean labelVisible = true;
    private boolean controlled;

    public CheckboxButton(int x, int y, int width, int height, Component message, boolean checked, Runnable onToggle) {
        super(x, y, width, height, message);
        this.checked = checked;
        this.onToggle = onToggle;
    }

    public boolean isChecked() {
        return checked;
    }

    /** 仅同步外部配置的显示状态，不触发点击回调。 */
    public void setChecked(boolean checked) {
        this.checked = checked;
    }

    public void setExternalAlpha(float alpha) {
        externalAlpha = Math.clamp(alpha, 0f, 1f);
    }

    public CheckboxButton setWrapMessage(boolean value) {
        wrapMessage = value;
        return this;
    }

    /** 由服务端回包驱动开关状态时，点击只提交请求。 */
    public CheckboxButton setControlled(boolean value) {
        controlled = value;
        return this;
    }

    /** 设置行单独绘制名称时隐藏控件内文字，保留原消息供旁白使用。 */
    public CheckboxButton setLabelVisible(boolean value) {
        labelVisible = value;
        return this;
    }

    @SuppressWarnings("null")
    @Override
    protected void extractWidgetRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g, int mouseX, int mouseY,
            float partialTick) {
        if (!visible)
            return;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        float opacity = externalAlpha * getAlpha() * (active ? 1f : YzuiControls.DISABLED_OPACITY);
        int trackW = Math.min(26, labelVisible ? w / 3 : Math.max(2, w - 12));
        int trackX = x + w - trackW - 6;
        float on = switchState.sample(checked);
        YzuiControls.toggle(g, trackX + trackW * 0.5f, y + h * 0.5f, trackW, h - 2, on,
                active && hovered, active && isFocused(), opacity);
        if (!labelVisible)
            return;
        var font = Minecraft.getInstance().font;
        int available = Math.max(1, trackX - x - 14);
        int textColor = YzuiTheme.alpha(YzuiTheme.text(), opacity);
        if (wrapMessage) {
            var lines = font.split(getMessage(), available);
            int lineHeight = font.lineHeight + 2;
            int textY = y + Math.max(0, (h - lines.size() * lineHeight + 2) / 2);
            for (var line : lines) {
                if (textY + font.lineHeight > y + h)
                    break;
                g.text(font, line, x + 6, textY, textColor, false);
                textY += lineHeight;
            }
        } else {
            YzuiTheme.label(g, font, getMessage(), x + 6, y + (h - font.lineHeight) / 2,
                    available, textColor, false);
        }
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractWidgetRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClick(@SuppressWarnings("null") MouseButtonEvent event, boolean isActuallyClick) {
        if (!active || !visible)
            return;
        toggle();
    }

    @Override
    public boolean keyPressed(@SuppressWarnings("null") net.minecraft.client.input.KeyEvent event) {
        if (!active || !visible || !isFocused())
            return false;
        if (event.key() != InputConstants.KEY_RETURN && event.key() != InputConstants.KEY_NUMPADENTER
                && event.key() != InputConstants.KEY_SPACE)
            return false;
        playDownSound(Minecraft.getInstance().getSoundManager());
        toggle();
        return true;
    }

    private void toggle() {
        if (!controlled)
            checked = !checked;
        if (onToggle != null)
            onToggle.run();
    }

    @SuppressWarnings("null")
    @Override
    protected void updateWidgetNarration(@SuppressWarnings("null") NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
