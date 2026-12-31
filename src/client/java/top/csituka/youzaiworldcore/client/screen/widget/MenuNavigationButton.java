package top.csituka.youzaiworldcore.client.screen.widget;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** Shift+F 入口卡片：图标和本地化文字独立绘制，焦点与悬停共用 MD3 状态层。 */
public final class MenuNavigationButton extends YzuiListButton {
    private final MdiIcon icon;
    private final YzuiHover hoverState = new YzuiHover();
    private Component detail = Component.empty();
    private Component tooltipTitle;

    public MenuNavigationButton(int x, int y, int width, int height, String name, MdiIcon icon, Runnable action) {
        this(x, y, width, height, name, icon, null, action);
    }

    /** 首页传入六宫格轮廓，独立导航入口继续使用卡片。 */
    public MenuNavigationButton(int x, int y, int width, int height, String name, MdiIcon icon,
            @Nullable YzuiListRow cell, Runnable action) {
        super(x, y, width, height, Component.translatable("screen.youzaiworldcore.navigation." + name), cell, action);
        this.icon = icon;
        setTooltip(Tooltip.create(getMessage()));
    }

    /** 动态状态同时用于文字和提示，保留完整内容供窄卡片查看。 */
    public void setDetail(@NonNull Component detail) {
        if (this.detail.equals(detail) && getMessage().equals(tooltipTitle))
            return;
        this.detail = detail;
        tooltipTitle = getMessage();
        setTooltip(Tooltip.create(getMessage().copy().append("\n").append(detail)));
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        float hover = hoverState.sample(active && isMouseOver(mouseX, mouseY));
        float opacity = externalAlpha() * getAlpha() * (active ? 1f : 0.45f);
        if (grouped()) {
            drawBackground(g, hover, opacity, YzuiTheme.ButtonStyle.TONAL);
            var font = Minecraft.getInstance().font;
            int pad = YzuiListRow.PADDING;
            icon.renderCentered(g, x + pad, y + (h - 24) / 2, 24, 24, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
            int textX = x + pad + 28, textWidth = w - 2 * pad - 28;
            YzuiTheme.label(g, font, getMessage(), textX, y + h / 2 - font.lineHeight - 2, textWidth,
                    YzuiTheme.alpha(YzuiTheme.text(), opacity), false);
            YzuiTheme.label(g, font, detail, textX, y + h / 2 + 2, textWidth,
                    YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), false);
            return;
        }
        int surface = YzuiTheme.mix(YzuiTheme.palette().surface(), YzuiTheme.primaryContainer(),
                0.08f + hover * 0.18f + (isFocused() ? 0.08f : 0));
        RoundedRect.fill(g, x, y, w, h, 12, YzuiTheme.alpha(surface, YzuiMenuPanel.opacity() * opacity));
        YzuiRipple.draw(g, this, x, y, w, h, 12, 12, YzuiTheme.text(), opacity);
        if (isFocused())
            YzuiTheme.border(g, x, y, w, h, 12, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
        icon.renderCentered(g, x + 8, y + 5, Math.min(24, w - 16), Math.min(24, h - 10), YzuiTheme.alpha(YzuiTheme.primary(), opacity));
        var font = Minecraft.getInstance().font;
        boolean hasDetail = !detail.getString().isBlank();
        int titleY = hasDetail ? y + 12 : y + h - font.lineHeight - 10;
        YzuiTheme.label(g, font, getMessage(), x + (hasDetail ? 36 : 12), titleY, w - (hasDetail ? 48 : 24),
                YzuiTheme.alpha(YzuiMenuPanel.textOn(YzuiTheme.text(), surface), opacity), false);
        if (hasDetail) {
            YzuiTheme.label(g, font, detail, x + 12, y + h - font.lineHeight - 9, w - 24,
                    YzuiTheme.alpha(YzuiMenuPanel.textOn(YzuiTheme.textMuted(), surface), opacity), false);
        }
    }
}
