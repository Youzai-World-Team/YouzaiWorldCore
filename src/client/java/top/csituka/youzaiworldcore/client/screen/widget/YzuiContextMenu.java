package top.csituka.youzaiworldcore.client.screen.widget;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMenuMotion;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import java.util.List;

/** 对应 picpony-front 的 Menu 和 Popover。右键落点同时是定位锚点和开合动画原点。 */
@SuppressWarnings("null")
public final class YzuiContextMenu extends AbstractWidget {
    /** 普通、禁用和危险操作共用同一行布局。 */
    public record Item(Component label, MdiIcon icon, Runnable action, boolean enabled, boolean destructive) { }

    // 两个设计单位对应一个 GUI 单位。
    private static final int EDGE = 6, GAP = 4, INSET = 4, RADIUS = 8;
    private static final int MIN_WIDTH = 80, MAX_HEIGHT = 144;
    private static final int ROW = 20, STEP = ROW + 1, ICON = 12, ICON_GAP = 6;
    private final Runnable onDismiss;
    private final YzuiScroll scroll = new YzuiScroll();
    private YzuiScrollbar scrollbar;
    private List<Item> items = List.of();
    private int anchorX, anchorY, cursor, lastX, lastY;
    private boolean keyboard;
    private long started;
    private YzuiMenuMotion from = YzuiMenuMotion.HIDDEN, frame = from;

    /** 关闭时立即通知宿主移除输入和旁白，宿主继续绘制直到退出帧结束。 */
    public YzuiContextMenu(Runnable onDismiss) {
        super(0, 0, 0, 0, Component.empty());
        this.onDismiss = onDismiss;
        active = visible = false;
    }

    /** 根据最长译名确定宽度，优先向下展开，空间不足时选择空间较大的一侧。 */
    public void open(double x, double y, int screenWidth, int screenHeight, List<Item> commands) {
        if (commands.isEmpty()) throw new IllegalArgumentException("右键菜单至少需要一个操作");
        int ax = (int) x, ay = (int) y;
        boolean reverse = visible && anchorX == ax && anchorY == ay && items.size() == commands.size();
        anchorX = lastX = ax;
        anchorY = lastY = ay;
        items = List.copyOf(commands);
        var font = Minecraft.getInstance().font;
        int w = MIN_WIDTH;
        for (var item : items) w = Math.max(w, font.width(item.label()) + ICON + ICON_GAP + 4 * INSET);
        w = Math.min(w, Math.max(1, screenWidth - EDGE * 2));
        int left = Math.clamp(ax - w / 2, EDGE, Math.max(EDGE, screenWidth - EDGE - w));
        int h = Math.min(MAX_HEIGHT, contentHeight() + 2 * INSET);
        int above = ay - GAP - EDGE, below = screenHeight - ay - GAP - EDGE;
        boolean up = h > below && above > below;
        h = Math.min(h, Math.max(ROW + 2 * INSET, up ? above : below));
        int top = Math.clamp(up ? ay - GAP - h : ay + GAP, EDGE, Math.max(EDGE, screenHeight - EDGE - h));
        setRectangle(w, h, left, top);
        scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.SELECT);
        scroll.jump(0);
        keyboard = false;
        cursor = -1;
        setMessage(Component.empty());
        move(0, 1);
        active = visible = true;
        start(reverse ? frame : YzuiMenuMotion.HIDDEN);
    }

    /** 只有打开时接收操作，淡出时保留原有内容和滚动位置。 */
    public boolean isOpen() { return active; }

    /** 先结束交互，再执行选中的操作，防止新面板的焦点被旧菜单清掉。 */
    public void close() {
        if (!active) return;
        active = false;
        scrollbar.release();
        start(frame);
        onDismiss.run();
        if (frame == YzuiMenuMotion.HIDDEN) discard();
    }

    /** 离开页面或重新布局时丢弃旧坐标和回调。 */
    public void reset() {
        close();
        discard();
    }

    private void discard() {
        visible = false;
        items = List.of();
        setMessage(Component.empty());
    }

    private void start(YzuiMenuMotion initial) {
        started = System.nanoTime();
        from = frame = initial.sample(active, GuiAnimationController.isEnabled(), 0);
    }

    private int contentHeight() { return items.size() * STEP - 1; }
    private int viewport() { return getHeight() - 2 * INSET; }
    private int maxScroll() { return Math.max(0, contentHeight() - viewport()); }
    private int rowTop(int index) { return INSET + index * STEP - scroll.pixels(1); }
    private float trackX() { return getWidth() - INSET / 2f; }

    // 绘制和命中都从上一帧的锚点变换换算，包含边缘限位与回弹超出的部分。
    private float left() { return anchorX + (getX() - anchorX) * frame.scale(); }
    private float top() { return anchorY + (getY() - anchorY) * frame.scale(); }
    private double localX(double x) { return (x - left()) / frame.scale(); }
    private double localY(double y) { return (y - top()) / frame.scale(); }

    /** 底板留白及还未展开的区域拦截点击，只有已显示的行能执行操作。 */
    public boolean covers(double x, double y) {
        return visible && (x >= getX() && x < getRight() && y >= getY() && y < getBottom()
                || x >= left() && x < left() + getWidth() * frame.scale()
                && y >= top() && y < top() + getHeight() * frame.scale());
    }

    private int rowAt(double x, double y) {
        if (x < INSET || x >= getWidth() - INSET || y < INSET || y >= getHeight() - INSET) return -1;
        int offset = (int) y - INSET + scroll.pixels(1);
        int index = offset / STEP;
        return offset % STEP < ROW && index < items.size() && items.get(index).enabled() ? index : -1;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        frame = from.sample(active, GuiAnimationController.isEnabled(), System.nanoTime() - started);
        if (frame == YzuiMenuMotion.SHOWN) from = frame;
        if (frame.scale() <= 0) {
            if (!active) discard();
            return;
        }
        scroll.sample(maxScroll());
        int w = getWidth(), h = getHeight();
        float opacity = frame.opacity();
        g.nextStratum();
        g.pose().pushMatrix();
        try {
            g.pose().translate(left(), top());
            g.pose().scale(frame.scale(), frame.scale());
            // 用向下偏移的半透明圆角轮廓近似前端两层 e2 阴影，深色主题加深外沿。
            boolean light = YzuiTheme.light();
            shadow(g, 3, 1, (light ? 0.02f : 0.05f) * opacity);
            shadow(g, 1.5f, 1, (light ? 0.04f : 0.10f) * opacity);
            shadow(g, 0.5f, 0.5f, (light ? 0.09f : 0.20f) * opacity);
            int surface = YzuiTheme.mix(YzuiTheme.surfaceLow(), YzuiTheme.surfaceHigh(), 0.5f);
            RoundedRect.panel(g, 0, 0, w, h, RADIUS, RADIUS, 0, YzuiTheme.alpha(surface, opacity));
            if (frame.ink() > 0) drawRows(g, mx, my, opacity * frame.ink());
        } finally {
            g.pose().popMatrix();
        }
    }

    private void shadow(GuiGraphicsExtractor g, float spread, float dy, float opacity) {
        RoundedRect.panel(g, -spread, dy - spread, getWidth() + spread * 2, getHeight() + spread * 2,
                RADIUS + spread, RADIUS + spread, 0, YzuiTheme.alpha(0, opacity));
    }

    private void drawRows(GuiGraphicsExtractor g, int mx, int my, float opacity) {
        double x = localX(mx), y = localY(my);
        int hovered = active && !scrollbar.dragging() ? rowAt(x, y) : -1;
        if (mx != lastX || my != lastY) {
            lastX = mx; lastY = my; keyboard = false;
        }
        if (!keyboard && hovered >= 0 && cursor != hovered) select(hovered);
        var font = Minecraft.getInstance().font;
        int w = getWidth() - 2 * INSET;
        g.enableScissor(INSET, INSET, getWidth() - INSET, getHeight() - INSET);
        try {
            for (int i = scroll.pixels(1) / STEP; i < items.size(); i++) {
                int row = rowTop(i);
                if (row >= getHeight() - INSET) break;
                var item = items.get(i);
                int color = item.enabled() && item.destructive() ? YzuiTheme.error() : YzuiTheme.text();
                boolean focus = active && keyboard && cursor == i;
                if (focus || !keyboard && hovered == i) {
                    RoundedRect.panel(g, INSET, row, w, ROW, INSET, INSET, 0,
                            YzuiTheme.alpha(color, opacity * (focus ? 0.10f : 0.08f)));
                    if (focus) RoundedRect.stroke(g, INSET, row, w, ROW, INSET, 1, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
                }
                YzuiRipple.draw(g, item, INSET, row, w, ROW, INSET, INSET, color, opacity);
                int ink = YzuiTheme.alpha(color, opacity * (item.enabled() ? 1 : YzuiControls.DISABLED_OPACITY));
                item.icon().render(g, 2 * INSET, row + (ROW - ICON) / 2, ICON, ink);
                YzuiTheme.label(g, font, item.label(), 2 * INSET + ICON + ICON_GAP, row + (ROW - font.lineHeight) / 2,
                        w - 2 * INSET - ICON - ICON_GAP, ink, false);
            }
        } finally {
            g.disableScissor();
        }
        scrollbar.draw(g, 0, trackX(), INSET, viewport(), viewport(), contentHeight(), scroll.position(),
                (int) x, (int) y, opacity);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!active || !covers(event.x(), event.y())) return false;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || frame.ink() <= 0) return true;
        double x = localX(event.x()), y = localY(event.y());
        if (scrollbar.beginDrag(x, y, trackX(), INSET, viewport(), viewport(), contentHeight(), scroll.position())) {
            scroll.jump(scrollbar.draggedTo(y) * maxScroll());
        } else {
            int index = rowAt(x, y);
            if (index >= 0) {
                YzuiRipple.press(items.get(index), x - INSET, y - rowTop(index), getWidth() - 2 * INSET, ROW);
                run(items.get(index));
            }
        }
        return true;
    }

    @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        if (active && scrollbar.dragging()) scroll.jump(scrollbar.draggedTo(localY(event.y())) * maxScroll());
    }

    @Override public void onRelease(MouseButtonEvent event) { if (active) scrollbar.release(); }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!active || !covers(x, y)) return false;
        keyboard = false;
        scroll.by(-vertical * STEP, maxScroll());
        return true;
    }

    private void run(Item item) {
        playDownSound(Minecraft.getInstance().getSoundManager());
        close();
        item.action().run();
    }

    private void select(int index) {
        cursor = index;
        setMessage(items.get(index).label());
    }

    private void move(int start, int step) {
        for (int i = 0; i < items.size(); i++) {
            int index = Math.floorMod(start + i * step, items.size());
            if (!items.get(index).enabled()) continue;
            select(index);
            int y = index * STEP;
            scroll.jump(Math.clamp(scroll.position(), Math.max(0, y + ROW - viewport()), y));
            return;
        }
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!active) return false;
        switch (event.key()) {
            case InputConstants.KEY_ESCAPE, InputConstants.KEY_TAB -> close();
            case InputConstants.KEY_DOWN -> move(cursor + 1, 1);
            case InputConstants.KEY_UP -> move(cursor - 1, -1);
            case InputConstants.KEY_HOME -> move(0, 1);
            case InputConstants.KEY_END -> move(items.size() - 1, -1);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> {
                if (cursor >= 0) {
                    YzuiRipple.center(items.get(cursor));
                    run(items.get(cursor));
                }
            }
            default -> { return false; }
        }
        keyboard = true;
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
