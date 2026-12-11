package top.csituka.youzaiworldcore.client.screen.map;

import org.jspecify.annotations.NonNull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.YzuiLineIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 全屏地图的线条图标按钮；底部入口可显示图标和文字，保留提示、朗读与键盘激活。 */
final class MapIconButton extends TransparentButton {
    enum Icon {
        MAP, PLUS, MINUS, CENTER, SETTINGS, PIN, PLAYERS, RADAR, DIMENSION
    }

    private final Icon icon;
    private final boolean labeled;
    private final YzuiHover hover = new YzuiHover();

    MapIconButton(int x, int y, int size, @NonNull Component label, Icon icon, Runnable action) {
        this(x, y, size, size, label, icon, false, action);
    }

    /** 底部图文入口使用独立宽高，上方图标、下方完整名称。 */
    MapIconButton(int x, int y, int width, int height, @NonNull Component label, Icon icon, Runnable action) {
        this(x, y, width, height, label, icon, true, action);
    }

    private MapIconButton(int x, int y, int width, int height, @NonNull Component label,
                          Icon icon, boolean labeled, Runnable action) {
        super(x, y, width, height, label, action);
        this.icon = icon;
        this.labeled = labeled;
        setTooltip(Tooltip.create(label));
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        float delta = g.partialTicks();
        isHovered = isMouseOver(mx, my);
        float opacity = getAlpha() * externalAlpha();
        YzuiTheme.button(g, getX(), getY(), getWidth(), getHeight(), hover.sample(active && isHovered),
                isFocused(), active, opacity, YzuiTheme.ButtonStyle.TONAL);
        int color = YzuiTheme.alpha(YzuiTheme.buttonText(YzuiTheme.ButtonStyle.TONAL, active), opacity);
        g.pose().pushMatrix();
        float size = labeled ? Math.max(1, Math.min(18, getWidth() - 12)) : getWidth() * 0.6f;
        g.pose().translate(getX() + (getWidth() - size) / 2, labeled ? getY() + 6 : getY() + getHeight() * 0.2f);
        float scale = size / 16;
        g.pose().scale(scale, scale);
        switch (icon) {
            case MAP -> {
                YzuiLineIcon.line(g, 1, 3, 5, 1, color);
                YzuiLineIcon.line(g, 5, 1, 11, 4, color);
                YzuiLineIcon.line(g, 11, 4, 15, 2, color);
                YzuiLineIcon.line(g, 1, 3, 1, 14, color);
                YzuiLineIcon.line(g, 5, 1, 5, 12, color);
                YzuiLineIcon.line(g, 11, 4, 11, 15, color);
                YzuiLineIcon.line(g, 15, 2, 15, 13, color);
                YzuiLineIcon.line(g, 1, 14, 5, 12, color);
                YzuiLineIcon.line(g, 5, 12, 11, 15, color);
                YzuiLineIcon.line(g, 11, 15, 15, 13, color);
            }
            case PLUS, MINUS -> {
                YzuiLineIcon.line(g, 2, 8, 14, 8, color);
                if (icon == Icon.PLUS)
                    YzuiLineIcon.line(g, 8, 2, 8, 14, color);
            }
            case CENTER -> {
                YzuiLineIcon.circle(g, 8, 8, 5, color);
                YzuiLineIcon.circle(g, 8, 8, 1, color);
                YzuiLineIcon.line(g, 8, 0, 8, 4, color);
                YzuiLineIcon.line(g, 8, 12, 8, 16, color);
                YzuiLineIcon.line(g, 0, 8, 4, 8, color);
                YzuiLineIcon.line(g, 12, 8, 16, 8, color);
            }
            case SETTINGS -> {
                YzuiLineIcon.circle(g, 8, 8, 5, color);
                YzuiLineIcon.circle(g, 8, 8, 2, color);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    YzuiLineIcon.line(g, 8 + (int) Math.round(Math.cos(a) * 5), 8 + (int) Math.round(Math.sin(a) * 5),
                            8 + (int) Math.round(Math.cos(a) * 7), 8 + (int) Math.round(Math.sin(a) * 7), color);
                }
            }
            case PIN -> {
                YzuiLineIcon.circle(g, 8, 6, 5, color);
                YzuiLineIcon.circle(g, 8, 6, 1, color);
                YzuiLineIcon.line(g, 4, 9, 8, 15, color);
                YzuiLineIcon.line(g, 12, 9, 8, 15, color);
            }
            case PLAYERS -> {
                YzuiLineIcon.circle(g, 5, 5, 3, color);
                YzuiLineIcon.circle(g, 12, 5, 3, color);
                YzuiLineIcon.line(g, 3, 9, 0, 15, color);
                YzuiLineIcon.line(g, 7, 9, 10, 15, color);
                YzuiLineIcon.line(g, 0, 15, 10, 15, color);
                YzuiLineIcon.line(g, 14, 9, 16, 15, color);
                YzuiLineIcon.line(g, 12, 15, 16, 15, color);
            }
            case RADAR -> {
                YzuiLineIcon.circle(g, 8, 8, 7, color);
                YzuiLineIcon.circle(g, 8, 8, 4, color);
                YzuiLineIcon.line(g, 8, 8, 13, 2, color);
            }
            case DIMENSION -> {
                YzuiLineIcon.line(g, 2, 4, 8, 1, color);
                YzuiLineIcon.line(g, 8, 1, 14, 4, color);
                YzuiLineIcon.line(g, 14, 4, 8, 7, color);
                YzuiLineIcon.line(g, 8, 7, 2, 4, color);
                YzuiLineIcon.line(g, 2, 8, 8, 11, color);
                YzuiLineIcon.line(g, 8, 11, 14, 8, color);
                YzuiLineIcon.line(g, 2, 12, 8, 15, color);
                YzuiLineIcon.line(g, 8, 15, 14, 12, color);
            }
        }
        g.pose().popMatrix();
        if (labeled) {
            var font = Minecraft.getInstance().font;
            YzuiTheme.label(g, font, getMessage(), getX() + 6, getY() + getHeight() - font.lineHeight - 6,
                    getWidth() - 12, color, true);
        }
    }
}
