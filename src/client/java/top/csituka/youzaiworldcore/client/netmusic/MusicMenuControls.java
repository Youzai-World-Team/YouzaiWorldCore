package top.csituka.youzaiworldcore.client.netmusic;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.LoadingProgress;
import top.csituka.youzaiworldcore.client.render.YzuiLoadingIndicator;
import top.csituka.youzaiworldcore.client.render.YzuiProgressBar;
import top.csituka.youzaiworldcore.client.render.YzuiSlider;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 音乐播放滑轨；配色、圆角与状态反馈均复用菜单主题。 */
@SuppressWarnings("null")
final class MusicMenuControls {
    private MusicMenuControls() {}

    /** 音乐页等待时只显示居中的世界加载动画。 */
    static void loading(GuiGraphicsExtractor g, int left, int cy, int width) {
        YzuiLoadingIndicator.draw(g, left + width / 2, cy, YzuiTheme.textMuted());
    }

    /** 鼠标松开时只提交一次；键盘方向键也可以调整，播放时钟不会覆盖拖动中的值。 */
    static final class Slider extends AbstractSliderButton {
        enum Kind { PROGRESS, VOLUME }
        private final YzuiSlider volume;
        private final DoubleFunction<String> caption;
        private final DoubleConsumer commit;
        private boolean dragging;

        Slider(Kind kind, int x, int y, int width, double initial, DoubleFunction<String> caption, DoubleConsumer commit) {
            super(x, y, width, 14, Component.literal(caption.apply(initial)), initial);
            volume = kind == Kind.VOLUME ? new YzuiSlider() : null;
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
        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
            isHovered = isMouseOver(mx, my);
            if (volume != null) {
                volume.draw(g, this, value, dragging, false);
                return;
            }
            int extent = Math.max(1, getWidth() - 8);
            var frame = LoadingProgress.frame((float) value, extent, GuiAnimationController.isEnabled(), System.nanoTime());
            YzuiProgressBar.draw(g, getX() + 4, getY() + getHeight() / 2f, extent, frame, getAlpha());
            if (isFocused()) YzuiTheme.border(g, getX(), getY(), getWidth(), getHeight(), 4, YzuiTheme.primary());
        }
    }

}
