package top.csituka.youzaiworldcore.client.screen.widget;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MenuIcon;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

/** 共用 MD3 按钮，支持实时主题、键盘焦点、禁用状态和可选图标。 */
public class TransparentButton extends AbstractWidget {
    private final Runnable onPress;
    private float externalAlpha = 1f;
    private boolean backgroundVisible = true;
    private boolean textLeftAligned;
    private int textInsetLeft = -1;
    private int textInsetRight = -1;
    private IntSupplier textColor;
    private Identifier icon;
    private MenuIcon lineIcon;
    private MenuIcon leadingLineIcon;
    private MenuIcon trailingLineIcon;
    private final YzuiHover hoverState = new YzuiHover();
    private YzuiTheme.ButtonStyle style = YzuiTheme.ButtonStyle.TONAL;

    public TransparentButton(int x, int y, int width, int height, Component message, Runnable onPress) {
        super(x, y, width, height, message);
        this.onPress = onPress;
    }

    public void setExternalAlpha(float alpha) {
        externalAlpha = Math.clamp(alpha, 0f, 1f);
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

    public void setIcon(Identifier value) {
        icon = value;
    }

    /** 导航按钮只绘制线条图标，保留操作文案作为悬停提示与朗读内容。 */
    public TransparentButton setLineIcon(MenuIcon value) {
        lineIcon = value;
        setTooltip(Tooltip.create(getMessage()));
        DebugLogger.CLIENT.debug("YzuiButton", "设置线条图标：{}", value);
        return this;
    }

    /** 文案左侧绘制线条图标，并从文字可用宽度中预留空间。 */
    public TransparentButton setLeadingLineIcon(MenuIcon value) {
        leadingLineIcon = value;
        DebugLogger.CLIENT.debug("YzuiButton", "设置前置线条图标：{}", value);
        return this;
    }

    /** 文案右侧绘制线条图标，并从文字可用宽度中预留空间。 */
    public TransparentButton setTrailingLineIcon(MenuIcon value) {
        trailingLineIcon = value;
        DebugLogger.CLIENT.debug("YzuiButton", "设置行尾线条图标：{}", value);
        return this;
    }

    @SuppressWarnings("null")
    @Override
    protected void extractWidgetRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        if (!visible)
            return;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        isHovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        float hover = hoverState.sample(active && isHovered);
        float opacity = externalAlpha * getAlpha();
        YzuiTheme.ButtonStyle actualStyle = backgroundVisible ? style : YzuiTheme.ButtonStyle.TEXT;
        YzuiTheme.button(g, x, y, w, h, hover, isFocused(), active, opacity, actualStyle);

        int foreground = textColor == null ? YzuiTheme.buttonText(actualStyle, active) : textColor.getAsInt();
        if (!active)
            foreground = YzuiTheme.textMuted();
        foreground = YzuiTheme.alpha(foreground, opacity * (active ? 1f : 0.68f));
        if (lineIcon != null) {
            lineIcon.renderCentered(g, x, y, w, h, foreground);
            return;
        }
        int padding = w < 30 ? 2 : 8;
        int leftInset = textInsetLeft < 0 ? padding : textInsetLeft;
        int rightInset = textInsetRight < 0 ? padding : textInsetRight;
        int textX = x + leftInset;
        int available = Math.max(0, w - leftInset - rightInset);
        if (trailingLineIcon != null) {
            int size = Math.max(1, Math.min(16, Math.min(h - 4, available)));
            trailingLineIcon.render(g, x + w - rightInset - size, y + (h - size) / 2, size, foreground);
            available = Math.max(0, available - size - 6);
        }
        if (icon != null) {
            int size = Math.max(1, Math.min(24, Math.min(h - 8, w - 8)));
            boolean iconOnly = w < 76;
            int iconX = iconOnly ? x + (w - size) / 2 : x + 8;
            int iconY = y + (h - size) / 2;
            g.blit(GuiPipeline.TEXTURED, icon, iconX, iconY, 0, 0,
                    size, size, size, size, YzuiTheme.alpha(0xFFFFFFFF, opacity));
            if (iconOnly)
                return;
            textX += size + 6;
            available -= size + 6;
        }
        var font = Minecraft.getInstance().font;
        if (leadingLineIcon != null) {
            int size = Math.max(1, Math.min(16, h - 4));
            leadingLineIcon.render(g, textX, y + (h - size) / 2, size, foreground);
            textX += size + 6;
            available = Math.max(0, available - size - 6);
        }
        YzuiTheme.label(g, font, getMessage(), textX, y + (h - font.lineHeight) / 2,
                available, foreground, icon == null && leadingLineIcon == null && !textLeftAligned);
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractWidgetRenderState(g);
    }

    @Override
    public void onClick(@SuppressWarnings("null") MouseButtonEvent event, boolean isActuallyClick) {
        if (active && visible && onPress != null)
            onPress.run();
    }

    @Override
    public boolean keyPressed(@SuppressWarnings("null") net.minecraft.client.input.KeyEvent event) {
        if (!active || !visible || !isFocused())
            return false;
        if (event.key() != InputConstants.KEY_RETURN && event.key() != InputConstants.KEY_NUMPADENTER
                && event.key() != InputConstants.KEY_SPACE)
            return false;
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
