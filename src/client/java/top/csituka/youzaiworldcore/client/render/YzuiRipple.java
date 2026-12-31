package top.csituka.youzaiworldcore.client.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;

/** 按下时记录控件局部坐标。每个控件有独立的涟漪，页面关闭后不持有控件或回调。 */
@SuppressWarnings("null")
public final class YzuiRipple {
    private static final Identifier WAVE = Identifier.fromNamespaceAndPath("youzaiworldcore", "textures/gui/press_wave.png");
    private static final Map<Object, YzuiRipple> WAVES = new WeakHashMap<>();
    private final long start = System.nanoTime();
    private final float u, v;
    private final boolean pointer;
    private long released = -1;
    private long lastPaint = start;
    private boolean cancelled;
    private int ink;

    private YzuiRipple(float u, float v, boolean pointer) {
        this.u = Math.clamp(u, 0f, 1f);
        this.v = Math.clamp(v, 0f, 1f);
        this.pointer = pointer;
    }

    /** 文案和实例都会变化的控件可提供生命周期与所属页面一致的操作标识。 */
    public interface Target {
        /** 返回与本次操作绑定的标识，默认使用控件本身。 */
        Object rippleKey();
    }

    private static Object resolveKey(Object control) {
        return control instanceof Target target ? target.rippleKey() : control;
    }

    /** 同一容器重建时只交接仍在播放的按压，不保留控件、回调或其他页面的状态。 */
    public static final class Rebuild {
        private record Press(Class<?> type, int x, int y, int width, int height, String label, YzuiRipple wave) {
            boolean matches(AbstractWidget widget) {
                return widget.getClass() == type && widget.getX() == x && widget.getY() == y
                        && widget.getWidth() == width && widget.getHeight() == height
                        && widget.getMessage().getString().equals(label);
            }
        }

        private final List<Press> pending = new ArrayList<>();

        /** 清空容器前记录按压。已有稳定标识的控件无需按位置移交。 */
        public void capture(List<?> children) {
            finish();
            if (WAVES.isEmpty() || !GuiAnimationController.isEnabled()) return;
            for (Object child : children) {
                if (!(child instanceof AbstractWidget widget) || resolveKey(widget) != widget) continue;
                var wave = WAVES.get(widget);
                if (wave != null) pending.add(new Press(widget.getClass(), widget.getX(), widget.getY(),
                        widget.getWidth(), widget.getHeight(), widget.getMessage().getString(), wave));
            }
        }

        /** 保留原始起点和计时；同位置但用途不同的按钮不能接续上次点击。 */
        public void restore(Object child) {
            if (pending.isEmpty() || !(child instanceof AbstractWidget widget) || resolveKey(widget) != widget) return;
            for (int i = 0; i < pending.size(); i++) {
                var press = pending.get(i);
                if (!press.matches(widget)) continue;
                pending.remove(i);
                if (GuiAnimationController.isEnabled()) WAVES.putIfAbsent(widget, press.wave);
                return;
            }
        }

        /** 首次绘制前结束交接，之后临时插入的控件不会继承旧点击。 */
        public void finish() {
            if (!pending.isEmpty()) pending.clear();
        }
    }

    /** 只在控件真正接受操作时调用；键盘操作从中心扩散。 */
    public static void press(AbstractWidget button, MouseButtonEvent event) {
        if (!button.active || !button.visible) return;
        if (event == null) center(button);
        else press(button, event.x() - button.getX(), event.y() - button.getY(), button.getWidth(), button.getHeight());
    }

    /** 自绘按钮及分页项传入相对于自身左上角的落点。 */
    public static void press(Object key, double x, double y, int width, int height) {
        if (width > 0 && height > 0 && GuiAnimationController.isEnabled())
            WAVES.put(resolveKey(key), new YzuiRipple((float) x / width, (float) y / height, true));
    }

    /** 键盘激活没有鼠标抬起事件，直接使用短按时序。 */
    public static void center(Object key) {
        if (GuiAnimationController.isEnabled())
            WAVES.put(resolveKey(key), new YzuiRipple(0.5f, 0.5f, false));
    }

    /** 横向拖动取消本次按压，缩短淡出且不再等待扩散。 */
    public static void cancel(Object key) {
        var wave = WAVES.get(resolveKey(key));
        if (wave == null) return;
        wave.cancelled = true;
        wave.released = System.nanoTime();
    }

    /** 带前景色涟漪的主题按钮，文字和图标由调用方在其上绘制。 */
    public static void button(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h,
            float hover, boolean focused, boolean enabled, float opacity, YzuiTheme.ButtonStyle style) {
        YzuiTheme.button(g, x, y, w, h, hover, focused, enabled, opacity, style);
        draw(g, key, x, y, w, h, h / 2f, h / 2f, YzuiTheme.buttonText(style, enabled), opacity);
    }

    /** 通过同一圆角几何映射径向渐变，严格裁切于控件及父级滚动视口。 */
    public static void draw(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h,
            float top, float bottom, int foreground, float alpha) {
        draw(g, key, x, y, w, h, top, top, bottom, bottom, foreground, alpha);
    }

    /** 分组按钮使用与背景相同的四角，保留屏幕坐标系中的点击原点。 */
    public static void draw(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h,
            float topLeft, float topRight, float bottomLeft, float bottomRight, int foreground, float alpha) {
        if (WAVES.isEmpty()) return;
        key = resolveKey(key);
        var wave = WAVES.get(key);
        if (wave == null) return;
        if (!GuiAnimationController.isEnabled() || w <= 0 || h <= 0
                || !wave.paint(g, x, y, w, h, topLeft, topRight, bottomLeft, bottomRight, foreground, alpha))
            WAVES.remove(key);
    }

    private boolean paint(GuiGraphicsExtractor g, int x, int y, int w, int h,
            float topLeft, float topRight, float bottomLeft, float bottomRight, int foreground, float alpha) {
        long now = System.nanoTime();
        // 页面切走后可能一直没有绘制；返回时不能重新播放已经松开的长按。
        if (released < 0 && (!pointer || !Minecraft.getInstance().mouseHandler.isLeftPressed())) released = lastPaint;
        lastPaint = now;
        float age = (now - start) / 1_000_000f;
        float cover = (float) Math.hypot(w, h) / 2 + 1;
        float spread = Math.clamp(220 + 10 * (float) Math.sqrt(cover * 2), 240, 380);
        float fade = 0;
        if (released >= 0) {
            float at = (released - start) / 1_000_000f;
            fade = (age - (cancelled ? at : Math.max(at, spread * 0.62f))) / (cancelled ? 140 : 220);
            if (fade >= 1) return false;
        }
        if (ink == 0) ink = foreground;
        float opacity = Math.min(1, age / 75) * (1 - ease(fade, 0.4f, 0, 0.2f));
        float progress = ease(age / spread, 0.2f, 0.8f, 0.4f);
        float initial = Math.clamp(Math.min(w, h) * 0.34f / cover, 0.12f, 0.2f);
        float radius = cover * (initial + (1 - initial) * progress);
        // 纹理中央 76% 为实心，其余均匀羽化。边缘钳制到透明像素，长按钮上不会重复采样。
        float unit = 0.38f / radius;
        if ((Object) g instanceof RoundedRect.Canvas canvas) {
            var texture = new RoundedRect.Texture(WAVE, 0.5f + (0.5f - u) * (1 - progress) * w * unit,
                    0.5f + (0.5f - v) * (1 - progress) * h * unit, unit, 0, 0, unit);
            canvas.youzaiworldcore$shape(x + w / 2f, y + h / 2f, w, h,
                    topLeft, topRight, bottomLeft, bottomRight, 0, 0,
                    YzuiTheme.alpha(ink, alpha * opacity * (YzuiTheme.light() ? 0.14f : 0.18f)), texture);
        }
        return true;
    }

    // 两条曲线的第二个纵坐标均为 1；按时间反求贝塞尔曲线参数。
    private static float ease(float t, float x1, float y1, float x2) {
        if (t <= 0 || t >= 1) return Math.clamp(t, 0f, 1f);
        float lo = 0, hi = 1;
        for (int i = 0; i < 12; i++) {
            float p = (lo + hi) * 0.5f, q = 1 - p;
            if (p * (3 * q * (q * x1 + p * x2) + p * p) < t) lo = p;
            else hi = p;
        }
        return lo * (3 * (1 - lo) * ((1 - lo) * y1 + lo) + lo * lo);
    }
}
