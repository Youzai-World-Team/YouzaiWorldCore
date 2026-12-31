package top.csituka.youzaiworldcore.client.screen.widget;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 与全屏地图共用的关闭按钮：主题圆角底色、MDI 图标、悬停提示与键盘激活。 */
public final class YzuiCloseButton extends TransparentButton {
    private static final int FORM_INSET = 6;
    public static final int FORM_SIZE = 24;
    public static final int FORM_CENTER_Y = FORM_INSET + FORM_SIZE / 2;
    private final YzuiHover hover = new YzuiHover();
    private final int radius;

    /** 表单按钮沿卡片右上角等距内收，内外圆角共用圆心。 */
    public static YzuiCloseButton forCard(int left, int top, int width, Runnable action) {
        return new YzuiCloseButton(left + width - FORM_INSET - FORM_SIZE, top + FORM_INSET,
                FORM_SIZE, YzuiTheme.CARD_RADIUS - FORM_INSET, action);
    }

    /** 使用已有的多语言关闭文案，不将字形作为按钮图标。 */
    public YzuiCloseButton(int x, int y, int size, Runnable action) {
        this(x, y, size, size / 2, action);
    }

    /** 嵌入面板时，底色、键盘焦点与涟漪沿用所在行的圆角。 */
    public YzuiCloseButton(int x, int y, int size, int radius, Runnable action) {
        this(x, y, size, radius, Component.translatable("screen.youzaiworldcore.account_management.button_close"), action);
    }

    /** 允许地图保留自身提示文案，所有界面共用同一套图标与交互样式。 */
    public YzuiCloseButton(int x, int y, int size, @NonNull Component label, Runnable action) {
        this(x, y, size, size / 2, label, action);
    }

    private YzuiCloseButton(int x, int y, int size, int radius, @NonNull Component label, Runnable action) {
        super(x, y, size, size, label, () -> {
            DebugLogger.CLIENT.debug("YzuiCloseButton", "激活关闭按钮");
            action.run();
        });
        this.radius = Math.clamp(radius, 0, size / 2);
        setTooltip(Tooltip.create(label));
    }

    @SuppressWarnings("null")
    @Override
    protected void extractWidgetRenderState(@Nullable GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (!visible)
            return;
        isHovered = isMouseOver(mouseX, mouseY);
        float opacity = getAlpha() * externalAlpha();
        YzuiTheme.button(g, getX(), getY(), getWidth(), getHeight(), radius, hover.sample(active && isHovered),
                isFocused(), active, opacity, YzuiTheme.ButtonStyle.TONAL);
        int ink = YzuiTheme.buttonText(YzuiTheme.ButtonStyle.TONAL, active);
        YzuiRipple.draw(g, this, getX(), getY(), getWidth(), getHeight(), radius, radius, ink, opacity);
        MdiIcon.CLOSE.renderCentered(g, getX(), getY(), getWidth(), getHeight(), YzuiTheme.alpha(ink, opacity));
    }
}
