package top.csituka.youzaiworldcore.client.screen.widget;

import top.csituka.youzaiworldcore.client.render.MdiFont;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

/** 共用 MD3 按钮，支持实时主题、键盘焦点、禁用状态和可选图标。 */
public class TransparentButton extends AbstractWidget implements YzuiRipple.Target {
    private final Runnable onPress;
    private Object rippleKey = this;
    private boolean rippleEnabled = true;
    private float externalAlpha = 1f;
    private boolean backgroundVisible = true;
    private boolean textLeftAligned;
    private int textInsetLeft = -1;
    private int textInsetRight = -1;
    private IntSupplier textColor;
    private MdiIcon icon;
    private MdiIcon leadingIcon;
    private MdiIcon trailingIcon;
    private final YzuiHover hoverState = new YzuiHover();
    private YzuiTheme.ButtonStyle style = YzuiTheme.ButtonStyle.TONAL;

    public TransparentButton(int x, int y, int width, int height, Component message, Runnable onPress) {
        super(x, y, width, height, message);
        this.onPress = onPress;
    }

    public void setExternalAlpha(float alpha) {
        externalAlpha = Math.clamp(alpha, 0f, 1f);
    }

    /** 页面重建且操作文案发生变化时继续播放同一次按压。标识由页面持有，各操作独立。 */
    public TransparentButton setRippleKey(Object key) {
        rippleKey = java.util.Objects.requireNonNull(key);
        return this;
    }

    @Override public Object rippleKey() { return rippleKey; }

    /** 开关由自身状态提供反馈，鼠标和键盘激活时都不触发涟漪。 */
    public TransparentButton withoutRipple() {
        rippleEnabled = false;
        return this;
    }

    protected float externalAlpha() {
        return externalAlpha;
    }

    public void setBackgroundVisible(boolean visible) {
        backgroundVisible = visible;
    }

    public void setTextLeftAligned(boolean aligned) {
        textLeftAligned = aligned;
    }

    /** 为行内状态、距离等附加信息留出独立空间。 */
    public void setTextInsets(int left, int right) {
        textInsetLeft = Math.max(0, left);
        textInsetRight = Math.max(0, right);
    }

    public void setTextColor(int color) {
        textColor = () -> YzuiTheme.legacyText(color);
    }

    public void setTextColor(IntSupplier color) {
        textColor = color;
    }

    public TransparentButton setStyle(YzuiTheme.ButtonStyle value) {
        style = value;
        textColor = null;
        return this;
    }

    /** 纯图标按钮保留操作文案作为悬停提示与朗读内容。 */
    public TransparentButton setIcon(MdiIcon value) {
        icon = value;
        setTooltip(Tooltip.create(getMessage()));
        DebugLogger.CLIENT.debug("YzuiButton", "设置 MDI 图标：{}", value);
        return this;
    }

    /** 文案左侧绘制 MDI 图标，并从文字可用宽度中预留空间。 */
    public TransparentButton setLeadingIcon(MdiIcon value) {
        leadingIcon = value;
        DebugLogger.CLIENT.debug("YzuiButton", "设置前置 MDI 图标：{}", value);
        return this;
    }

    /** 文案右侧绘制 MDI 图标，并从文字可用宽度中预留空间。 */
    public TransparentButton setTrailingIcon(MdiIcon value) {
        trailingIcon = value;
        DebugLogger.CLIENT.debug("YzuiButton", "设置行尾 MDI 图标：{}", value);
        return this;
    }

    @SuppressWarnings("null")
    @Override
    protected void extractWidgetRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g, int mouseX, int mouseY,
            float partialTick) {
        if (!visible)
            return;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        isHovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        float hover = hoverState.sample(active && isHovered);
        float opacity = externalAlpha * getAlpha();
        YzuiTheme.ButtonStyle actualStyle = backgroundVisible ? style : YzuiTheme.ButtonStyle.TEXT;
        drawBackground(g, hover, opacity, actualStyle);

        int foreground = textColor == null ? YzuiTheme.buttonText(actualStyle, active) : textColor.getAsInt();
        if (!active)
            foreground = YzuiTheme.textMuted();
        foreground = YzuiTheme.alpha(foreground, opacity * (active ? 1f : 0.68f));
        if (icon != null) {
            icon.renderCentered(g, x, y, w, h, foreground);
            return;
        }
        int padding = w < 30 ? 2 : 8;
        int leftInset = textInsetLeft < 0 ? padding : textInsetLeft;
        int rightInset = textInsetRight < 0 ? padding : textInsetRight;
        int textX = x + leftInset;
        int available = Math.max(0, w - leftInset - rightInset);
        if (leadingIcon != null || trailingIcon != null) {
            int count = leadingIcon != null && trailingIcon != null ? 2 : 1;
            int slot = (available - 6 * (count - 1)) / count;
            float size = Math.min(MdiFont.sizeFor(w, h), slot);
            if (size > 0) {
                int reserved = (int) Math.ceil(size) + 6;
                float top = y + (h - size) / 2;
                if (trailingIcon != null) {
                    trailingIcon.render(g, x + w - rightInset - size, top, size, foreground);
                    available -= reserved;
                }
                if (leadingIcon != null) {
                    leadingIcon.render(g, textX, top, size, foreground);
                    textX += reserved;
                    available -= reserved;
                }
            }
        }
        var font = Minecraft.getInstance().font;
        if (available > 0)
            YzuiTheme.label(g, font, getMessage(), textX, y + (h - font.lineHeight) / 2,
                    available, foreground, leadingIcon == null && !textLeftAligned);
    }

    /** 列表操作可复用按钮的悬停、键盘和图标布局，仅替换行的轮廓。 */
    protected void drawBackground(GuiGraphicsExtractor g, float hover, float opacity, YzuiTheme.ButtonStyle actualStyle) {
        YzuiTheme.button(g, getX(), getY(), getWidth(), getHeight(), hover, isFocused(), active, opacity, actualStyle);
        if (rippleEnabled)
            YzuiRipple.draw(g, this, getX(), getY(), getWidth(), getHeight(), getHeight() / 2f, getHeight() / 2f,
                    YzuiTheme.buttonText(actualStyle, active), opacity);
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractWidgetRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClick(@SuppressWarnings("null") MouseButtonEvent event, boolean isActuallyClick) {
        if (active && visible && onPress != null) {
            if (rippleEnabled) YzuiRipple.press(this, event);
            onPress.run();
        }
    }

    @Override
    public boolean keyPressed(@SuppressWarnings("null") net.minecraft.client.input.KeyEvent event) {
        if (!active || !visible || !isFocused())
            return false;
        if (event.key() != InputConstants.KEY_RETURN && event.key() != InputConstants.KEY_NUMPADENTER
                && event.key() != InputConstants.KEY_SPACE)
            return false;
        if (rippleEnabled) YzuiRipple.center(this);
        playDownSound(Minecraft.getInstance().getSoundManager());
        if (onPress != null)
            onPress.run();
        return true;
    }

    @SuppressWarnings("null")
    @Override
    protected void updateWidgetNarration(@SuppressWarnings("null") NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
