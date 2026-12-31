package top.csituka.youzaiworldcore.client.screen.map;

import org.jspecify.annotations.NonNull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiListButton;

/** 全屏地图底部图文按钮，按行连接，保留提示、朗读与键盘激活。 */
final class MapIconButton extends YzuiListButton {
    private final MdiIcon icon;
    private final YzuiHover hover = new YzuiHover();

    MapIconButton(int x, int y, int width, int height, @NonNull Component label, MdiIcon icon,
                  boolean first, boolean last, Runnable action) {
        super(x, y, width, height, label, YzuiListRow.horizontal(first, last), action);
        this.icon = icon;
        setTooltip(Tooltip.create(label));
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        isHovered = isMouseOver(mx, my);
        float opacity = getAlpha() * externalAlpha();
        float state = hover.sample(active && isHovered);
        drawBackground(g, state, opacity, YzuiTheme.ButtonStyle.TONAL);
        int foreground = grouped() ? (active ? YzuiTheme.text() : YzuiTheme.textMuted())
                : YzuiTheme.buttonText(YzuiTheme.ButtonStyle.TONAL, active);
        int color = YzuiTheme.alpha(foreground, opacity);
        var font = Minecraft.getInstance().font;
        icon.renderCentered(g, getX(), getY(), getWidth(), getHeight() - font.lineHeight - 8, color);
        YzuiTheme.label(g, font, getMessage(), getX() + 6, getBottom() - font.lineHeight - 6,
                getWidth() - 12, color, true);
    }
}
