package top.csituka.youzaiworldcore.client.netmusic;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 音乐专用图标和滑轨；配色、圆角与状态反馈均复用菜单主题。 */
@SuppressWarnings("null")
final class MusicMenuControls {
    private MusicMenuControls() {}

    enum Icon {
        NOTE, SEARCH, QUEUE, HISTORY, HEART, PLAY, PAUSE, NEXT, VOLUME, LYRICS;

        void draw(GuiGraphicsExtractor g, int x, int y, int color) {
            switch (this) {
                case NOTE -> {
                    g.fill(x + 5, y + 3, x + 7, y + 12, color);
                    g.fill(x + 12, y + 1, x + 14, y + 10, color);
                    line(g, x + 5, y + 3, x + 13, y + 1, color);
                    RoundedRect.fillOrSquare(g, x + 1, y + 10, 6, 4, 2, color);
                    RoundedRect.fillOrSquare(g, x + 8, y + 8, 6, 4, 2, color);
                }
                case SEARCH -> {
                    YzuiTheme.border(g, x + 1, y + 1, 10, 10, 5, color);
                    line(g, x + 10, y + 10, x + 14, y + 14, color);
                }
                case QUEUE, LYRICS -> {
                    for (int i = 0; i < 3; i++) {
                        if (this == QUEUE) g.fill(x + 1, y + 3 + i * 5, x + 3, y + 5 + i * 5, color);
                        g.fill(x + (this == QUEUE ? 5 : 2), y + 3 + i * 5,
                                x + (i == 2 ? 11 : 15), y + 4 + i * 5, color);
                    }
                }
                case HISTORY -> {
                    YzuiTheme.border(g, x + 1, y + 1, 14, 14, 7, color);
                    line(g, x + 8, y + 4, x + 8, y + 8, color);
                    line(g, x + 8, y + 8, x + 11, y + 10, color);
                }
                case HEART -> {
                    line(g, x + 1, y + 4, x + 4, y + 2, color);
                    line(g, x + 4, y + 2, x + 8, y + 5, color);
                    line(g, x + 8, y + 5, x + 12, y + 2, color);
                    line(g, x + 12, y + 2, x + 15, y + 4, color);
                    line(g, x + 1, y + 4, x + 2, y + 8, color);
                    line(g, x + 15, y + 4, x + 14, y + 8, color);
                    line(g, x + 2, y + 8, x + 8, y + 14, color);
                    line(g, x + 14, y + 8, x + 8, y + 14, color);
                }
                case PLAY, NEXT -> {
                    for (int i = 0; i < 9; i++) {
                        int extent = Math.min(i, 8 - i);
                        g.fill(x + 4, y + 4 + i, x + 6 + extent * 2, y + 5 + i, color);
                    }
                    if (this == NEXT) g.fill(x + 13, y + 4, x + 15, y + 13, color);
                }
                case PAUSE -> {
                    g.fill(x + 4, y + 3, x + 7, y + 14, color);
                    g.fill(x + 10, y + 3, x + 13, y + 14, color);
                }
                case VOLUME -> {
                    g.fill(x + 1, y + 6, x + 4, y + 11, color);
                    line(g, x + 3, y + 6, x + 8, y + 2, color);
                    line(g, x + 8, y + 2, x + 8, y + 14, color);
                    line(g, x + 8, y + 14, x + 3, y + 10, color);
                    line(g, x + 11, y + 5, x + 13, y + 8, color);
                    line(g, x + 13, y + 8, x + 11, y + 11, color);
                }
            }
        }
    }

    static final class IconButton extends TransparentButton {
        private final Icon icon;
        private final YzuiHover hover = new YzuiHover();
        private YzuiTheme.ButtonStyle style = YzuiTheme.ButtonStyle.TEXT;

        IconButton(int x, int y, int size, String caption, Icon icon, Runnable run) {
            this(x, y, size, size, caption, icon, run);
        }

        IconButton(int x, int y, int width, int height, String caption, Icon icon, Runnable run) {
            super(x, y, width, height, Component.literal(caption), run);
            this.icon = icon;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override public IconButton setStyle(YzuiTheme.ButtonStyle style) {
            this.style = style;
            return this;
        }

        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        float tick = g.partialTicks();
            isHovered = isMouseOver(mx, my);
            YzuiTheme.button(g, getX(), getY(), getWidth(), getHeight(), hover.sample(active && isHovered),
                    isFocused(), active, getAlpha(), style);
            icon.draw(g, getX() + (getWidth() - 16) / 2, getY() + (getHeight() - 16) / 2,
                    YzuiTheme.alpha(YzuiTheme.buttonText(style, active), active ? 1f : 0.5f));
        }
    }

    static final class NavigationButton extends TransparentButton {
        private final Icon icon;
        private final YzuiHover hover = new YzuiHover();
        private final boolean selected;

        NavigationButton(int x, int y, int width, String caption, Icon icon, boolean selected, Runnable run) {
            super(x, y, width, 24, Component.literal(caption), run);
            this.icon = icon;
            this.selected = selected;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        float tick = g.partialTicks();
            isHovered = isMouseOver(mx, my);
            var style = selected ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT;
            YzuiTheme.button(g, getX(), getY(), getWidth(), getHeight(), hover.sample(active && isHovered),
                    isFocused(), active, getAlpha(), style);
            int color = YzuiTheme.buttonText(style, active);
            icon.draw(g, getX() + 8, getY() + 4, color);
            YzuiTheme.label(g, net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                    getX() + 30, getY() + 8, getWidth() - 38, color, false);
        }
    }

    /** 鼠标松开时只提交一次；键盘方向键也可以调整，播放时钟不会覆盖拖动中的值。 */
    static final class Slider extends AbstractSliderButton {
        private final DoubleFunction<String> caption;
        private final DoubleConsumer commit;
        private boolean dragging;

        Slider(int x, int y, int width, double initial, DoubleFunction<String> caption, DoubleConsumer commit) {
            super(x, y, width, 14, Component.literal(caption.apply(initial)), initial);
            this.caption = caption;
            this.commit = commit;
            updateMessage();
        }

        void sync(double current) {
            if (!dragging) { value = Math.clamp(current, 0, 1); updateMessage(); }
        }

        double position() { return value; }
        boolean dragging() { return dragging; }
        @Override protected void applyValue() {}
        @Override protected void updateMessage() {
            if (caption != null) {
                setMessage(Component.literal(caption.apply(value)));
                setTooltip(Tooltip.create(getMessage()));
            }
        }
        @Override public void onClick(MouseButtonEvent event, boolean actual) {
            dragging = true;
            super.onClick(event, actual);
        }
        @Override public void onRelease(MouseButtonEvent event) {
            super.onRelease(event);
            if (dragging && active) commit.accept(value);
            dragging = false;
        }
        @Override public boolean keyPressed(KeyEvent event) {
            double before = value;
            boolean handled = super.keyPressed(event);
            if (active && value != before) commit.accept(value);
            return handled;
        }
        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        float tick = g.partialTicks();
            isHovered = isMouseOver(mx, my);
            int x = getX() + 4, y = getY() + 6, extent = Math.max(1, getWidth() - 8);
            int filled = (int) Math.round(extent * value);
            RoundedRect.fillOrSquare(g, x, y, extent, 3, 1, YzuiTheme.alpha(YzuiTheme.textMuted(), 0.24f));
            if (filled > 0) RoundedRect.fillOrSquare(g, x, y, filled, 3, 1,
                    YzuiTheme.alpha(YzuiTheme.primary(), active ? 1f : 0.45f));
            if (active && (isHovered || isFocused() || dragging)) {
                RoundedRect.fillOrSquare(g, x + filled - 3, y - 2, 7, 7, 3, YzuiTheme.primary());
            }
            if (isFocused()) YzuiTheme.border(g, getX(), getY(), getWidth(), getHeight(), 4, YzuiTheme.primary());
        }
    }

    private static void line(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0 : (float) i / steps;
            int x = Math.round(x1 + (x2 - x1) * t), y = Math.round(y1 + (y2 - y1) * t);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
}
