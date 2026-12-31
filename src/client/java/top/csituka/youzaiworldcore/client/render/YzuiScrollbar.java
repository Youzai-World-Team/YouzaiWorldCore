package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

/**
 * picpony-front 浮层滚动条。每个滚动区域独立记录上一次位置与指针离开时间。
 * 坐标跟随所属列表，宽度、间距、最小长度按两个设计单位折算为一个 GUI 单位。
 */
public final class YzuiScrollbar {
    public enum Size {
        LIST(5.5f, 2, 14, 2, 3.5f),
        PAGE(7, 2, 18, 2.5f, 4),
        FIELD(7, 4, 14, 2, 3),
        SELECT(4, 1, 14, 1, 2);

        final float hitWidth, inset, minimum, idleWidth, wideWidth;

        Size(float hitWidth, float inset, float minimum, float idleWidth, float wideWidth) {
            this.hitWidth = hitWidth;
            this.inset = inset;
            this.minimum = minimum;
            this.idleWidth = idleWidth;
            this.wideWidth = wideWidth;
        }
    }

    /** 手柄和拖动共用有效行程，短视口为拖动保留至少四分之一的长度。 */
    public record Geometry(float start, float length, float handle, float travel, float top) {
        public double fractionAt(double y, double grab) {
            return travel <= 0 ? 0 : Math.clamp((y - grab - start) / travel, 0, 1);
        }
    }

    private final Size size;
    private final YzuiHover expansion = new YzuiHover();
    private double previous = Double.NaN;
    private long lastVisible;
    private boolean scrolled;
    private Geometry drag;
    private double grab;

    public YzuiScrollbar(Size size) {
        this.size = size;
    }

    /** offset、visible、total 使用同一单位，既可为行数也可为内容高度。 */
    public Geometry geometry(int y, int height, int visible, int total, double offset) {
        float inset = Math.min(size.inset, height * 0.125f);
        float length = Math.max(0, height - 2 * inset);
        float handle = Math.clamp(length * visible / Math.max(1, total), Math.min(size.minimum, length * 0.75f), length);
        float travel = length - handle;
        float top = y + inset + travel * (float) Math.clamp(offset / Math.max(1, total - visible), 0, 1);
        return new Geometry(y + inset, length, handle, travel, top);
    }

    /** 左键按下时记录手柄内的抓取位置。点击空白轨道则让手柄中心对齐指针。 */
    public boolean beginDrag(double mx, double my, float center, int y, int height,
            int visible, int total, double offset) {
        if (total <= visible || visible <= 0 || height <= 0
                || Math.abs(mx - center) > size.hitWidth * 0.5f || my < y || my >= y + height)
            return false;
        drag = geometry(y, height, visible, total, offset);
        grab = my >= drag.top && my < drag.top + drag.handle ? my - drag.top : drag.handle * 0.5f;
        return true;
    }

    /** 按下后即使指针移出轨道也继续拖动。 */
    public boolean dragging() {
        return drag != null;
    }

    /** 返回滚动范围内的比例，供行列表或连续视口各自换算。 */
    public double draggedTo(double my) {
        return drag == null ? 0 : drag.fractionAt(my, grab);
    }

    /** 返回是否消费了本次松开事件。 */
    public boolean release() {
        boolean handled = dragging();
        drag = null;
        return handled;
    }

    /** 内容不溢出时不绘制。滑块只占用原有的边距，不改变正文宽度。 */
    public void draw(GuiGraphicsExtractor g, int left, float center, int y, int height, int visible, int total,
            double offset, int mx, int my, float opacity) {
        if (total <= visible || visible <= 0 || height <= 0)
            return;
        var geo = geometry(y, height, visible, total, offset);
        draw(g, left, center, y, height, geo, mx, my, size.hitWidth, dragging(), opacity);
    }

    /** 原版列表与第三方容器直接传入自己的手柄几何，保留原有鼠标命中区和拖动比例。 */
    public void draw(GuiGraphicsExtractor g, int left, float center, int y, int height, Geometry geo,
            int mx, int my, float hitWidth, boolean dragging, float opacity) {
        if (geo.handle <= 0 || height <= 0)
            return;
        float reach = hitWidth * 0.5f;
        boolean inside = my >= y && my < y + height && mx >= left && mx < center + reach;
        boolean track = inside && mx >= center - reach;
        boolean over = track && my >= geo.top && my < geo.top + geo.handle;
        opacity *= visibility(geo.top - geo.start, inside || dragging, System.nanoTime());
        float amount = expansion.sample(track || dragging);
        if (opacity <= 0)
            return;
        if (amount > 0) {
            RoundedRect.pill(g, center - size.wideWidth / 2, geo.start, size.wideWidth, geo.length,
                    trackColor(dragging, amount * opacity));
        }
        float width = size.idleWidth + (size.wideWidth - size.idleWidth) * amount;
        RoundedRect.pill(g, center - width / 2, geo.top, width, geo.handle,
                handleColor(track, over, dragging, opacity));
    }

    /** 首次滚动前保持可发现，之后指针离开 650 毫秒再淡出。 */
    float visibility(double position, boolean inside, long now) {
        boolean moved = !Double.isNaN(previous) && previous != position;
        previous = position;
        scrolled |= moved;
        if (inside || moved || !scrolled) {
            lastVisible = now;
            return 1;
        }
        long elapsed = now - lastVisible - 650_000_000L;
        if (elapsed <= 0)
            return 1;
        return GuiAnimationController.isEnabled() ? Math.max(0, 1 - elapsed / 150_000_000f) : 0;
    }

    /** 滑块仅使用 on-surface 色，悬停轨道、悬停滑块与拖动具有不同的不透明度。 */
    public static int handleColor(boolean track, boolean over, boolean dragging, float opacity) {
        boolean light = YzuiTheme.light();
        float alpha = dragging ? (light ? 0.68f : 0.74f)
                : over ? (light ? 0.52f : 0.56f)
                : track ? (light ? 0.42f : 0.44f) : (light ? 0.26f : 0.28f);
        return YzuiTheme.alpha(YzuiTheme.text(), alpha * opacity);
    }

    /** 静止时无需底轨，悬停或按下才使用此颜色。 */
    public static int trackColor(boolean dragging, float opacity) {
        float alpha = YzuiTheme.light() ? (dragging ? 0.10f : 0.06f) : (dragging ? 0.12f : 0.08f);
        return YzuiTheme.alpha(YzuiTheme.text(), alpha * opacity);
    }
}
