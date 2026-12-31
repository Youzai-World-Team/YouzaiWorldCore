package top.csituka.youzaiworldcore.client.screen.map;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.animation.YzuiSpring;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 地图侧栏沿右边缘滑动，遮罩独立渐变。 */
@SuppressWarnings("null")
final class MapPanelAnimation {
    private Entry current, exiting;
    private int width, height;

    void layout(int width, int height) {
        if (this.width != width || this.height != height) {
            exiting = null;
            if (current != null) current.finishTurn();
        }
        this.width = width;
        this.height = height;
    }

    /** 同一面板重新布局时保留进度，两个侧栏交接时共用一层遮罩。 */
    void show(MapPanel panel, long now) {
        if (current != null && current.panel == panel) return;
        if (current != null) {
            current.turn(panel, now);
            DebugLogger.CLIENT.debug("WorldMap", "切换侧栏子页：{}", panel.getClass().getSimpleName());
            return;
        }
        if (exiting != null && exiting.panel == panel) {
            current = exiting;
            exiting = null;
        } else {
            current = new Entry(panel);
            if (exiting != null) current.veil = exiting.veil;
        }
        current.start(true, now);
        DebugLogger.CLIENT.debug("WorldMap", "打开地图面板：{}", panel.getClass().getSimpleName());
    }

    void hide(long now) {
        if (current == null) return;
        current.panel.setFocused(null);
        current.panel.setDragging(false);
        current.start(false, now);
        if (current.visible()) exiting = current;
        DebugLogger.CLIENT.debug("WorldMap", "关闭地图面板：{}", current.panel.getClass().getSimpleName());
        current = null;
    }

    /** 每帧只采样一次，绘制、悬停和此后到达的鼠标事件使用同一位移。 */
    void update(long now) {
        if (current != null) current.update(now);
        if (exiting != null) {
            exiting.update(now);
            if (!exiting.visible()) exiting = null;
        }
    }

    boolean isClosing() { return exiting != null && GuiAnimationController.isEnabled(); }

    int offsetX() { return current == null ? 0 : current.offsetX(); }

    /** 翻页时旧内容虽然不接受输入，仍属于同一块侧栏表面。 */
    boolean onScrim(double x) {
        return current != null && x < width - current.surfaceWidth() + current.slide();
    }

    MouseButtonEvent local(MouseButtonEvent event) {
        int dx = offsetX();
        return dx == 0 ? event : new MouseButtonEvent(event.x() - dx, event.y(), event.buttonInfo());
    }

    void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
        float veil = Math.max(current == null ? 0 : current.veil, exiting == null ? 0 : exiting.veil);
        if (veil > 0) {
            g.nextStratum();
            g.fill(0, 0, width, height, YzuiTheme.alpha(0, 0.32f * veil));
        }
        if (exiting != null) exiting.draw(g, -10000, -10000, delta);
        if (current != null) current.draw(g, mx, my, delta);
    }

    /** 地图作为子页面背景保留时仍绘制已展开的面板。 */
    void finish() {
        exiting = null;
        if (current != null) {
            current.finishTurn();
            current.settle();
        }
    }

    private static final class Entry {
        final YzuiPageMotion<MapPanel> pages = new YzuiPageMotion<>();
        MapPanel panel, leaving;
        long started;
        boolean opening, moving;
        float position, veil, from, fromVeil;

        Entry(MapPanel panel) { this.panel = panel; }

        // 用统一的翻页进度同时计算两页交界线与左边缘，右边缘始终贴住窗口。
        void turn(MapPanel next, long now) {
            boolean back = panel.returningTo(next);
            if (next != leaving) pages.finish();
            pages.start(back ? 1 : 0, back ? 0 : 1, 1, 1, panel, now);
            leaving = pages.sample(now);
            panel = next;
        }

        void finishTurn() {
            pages.finish();
            leaving = null;
        }

        void start(boolean open, long now) {
            opening = open;
            started = now;
            from = position;
            fromVeil = veil;
            moving = true;
            if (!GuiAnimationController.isEnabled()) settle();
        }

        void settle() {
            moving = false;
            position = opening ? 1 : 0;
            veil = position;
        }

        boolean visible() { return position > 0 || veil > 0; }

        void update(long now) {
            leaving = pages.sample(now);
            if (!moving) return;
            if (!GuiAnimationController.isEnabled()) { settle(); return; }
            double seconds = (now - started) / 1e9;
            var slide = opening ? YzuiSpring.DEFAULT_SPATIAL : YzuiSpring.FAST_EFFECTS;
            var fade = YzuiSpring.DEFAULT_EFFECTS;
            float target = opening ? 1 : 0;
            position = from + (target - from) * slide.progress(seconds);
            veil = fromVeil + (target - fromVeil) * fade.progress(seconds);
            if (seconds >= Math.max(slide.duration(), fade.duration())) settle();
        }

        int surfaceWidth() {
            int width = panel.getRectangle().width();
            if (leaving == null) return width;
            float remaining = Math.abs(pages.offset(false, 0));
            return Math.round(width + (leaving.getRectangle().width() - width) * remaining);
        }

        int slide() {
            return position == 1 ? 0 : Math.round(surfaceWidth() * (1 - position));
        }

        int offsetX() {
            float remaining = pages.offset(false, 0);
            int distance = remaining < 0 && leaving != null ? leaving.getRectangle().width() : panel.getRectangle().width();
            return slide() + Math.round(remaining * distance);
        }

        void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
            if (position <= 0) return;
            // 容器在按钮回调之后才更新焦点，退出帧不保留关闭按钮的焦点提示。
            if (!opening) panel.setFocused(null);
            int dx = slide();
            var bounds = panel.getRectangle();
            int right = bounds.left() + bounds.width(), w = surfaceWidth();
            g.nextStratum();
            g.pose().pushMatrix();
            try {
                g.pose().translate(dx, 0);
                panel.sheetSurface(g, w);
                if (leaving == null) {
                    panel.extractRenderState(g, mx - dx, my, delta);
                    return;
                }
                // 两页在交界线处首尾相接，裁剪使用平移前的侧栏区域，避免内容溢出到地图。
                int incoming = offsetX() - dx;
                int outgoing = incoming + (leaving.returningTo(panel) ? leaving.getRectangle().width() : -bounds.width());
                g.enableScissor(right - w, 0, right, bounds.height());
                try {
                    drawPage(g, leaving, outgoing, -10000, -10000, delta);
                    drawPage(g, panel, incoming, mx - dx, my, delta);
                } finally {
                    g.disableScissor();
                }
            } finally {
                g.pose().popMatrix();
            }
        }

        private static void drawPage(GuiGraphicsExtractor g, MapPanel page, int dx, int mx, int my, float delta) {
            g.pose().pushMatrix();
            try {
                g.pose().translate(dx, 0);
                page.extractRenderState(g, mx - dx, my, delta);
            } finally {
                g.pose().popMatrix();
            }
        }
    }
}
