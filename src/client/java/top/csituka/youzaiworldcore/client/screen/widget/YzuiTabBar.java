package top.csituka.youzaiworldcore.client.screen.widget;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 单行文字分页栏。左右键移动焦点，回车或空格确认；滚轮和拖动只移动栏内视口。 */
@SuppressWarnings("null")
public final class YzuiTabBar extends AbstractWidget {
    public static final int HEIGHT = 24;
    private static final int PADDING = 8;
    private static final int EDGE = 16;
    private static final int INDICATOR_HEIGHT = 2;
    private final List<Component> labels;
    private final Component[] disabledHints;
    private final IntConsumer onSelect;
    private final int[] edges;
    private final Object[] rippleKeys;
    private int measuredWidth;
    private int selected = -1;
    private int cursor;
    private final YzuiScroll motion = new YzuiScroll();
    private int offset;
    private int pressed = -1;
    private double pressX;
    private int pressOffset;
    private float indicatorLeft, indicatorRight;
    private long lastFrame;

    /** 标签按显示顺序传入，外部同步选中项不会触发回调。 */
    public YzuiTabBar(int x, int y, int width, Component title, List<Component> labels, int initial,
            IntConsumer onSelect) {
        super(x, y, width, HEIGHT, title);
        if (labels.isEmpty())
            throw new IllegalArgumentException("分页栏至少需要一个标签");
        this.labels = List.copyOf(labels);
        disabledHints = new Component[labels.size()];
        this.onSelect = onSelect;
        edges = new int[labels.size() + 1];
        rippleKeys = new Object[labels.size()];
        java.util.Arrays.setAll(rippleKeys, i -> new Object());
        refreshWidths();
        setSelected(initial);
    }

    // 切换字体或重载资源时游戏会复用 Font。按实际字宽更新边界，尺寸不变时保留手动滚动。
    private void refreshWidths() {
        var font = Minecraft.getInstance().font;
        int width = getWidth();
        boolean changed = measuredWidth != width;
        for (int i = 0; i < labels.size(); i++) {
            int size = Math.min(width, Math.max(HEIGHT, font.width(labels.get(i)) + 2 * PADDING));
            int right = edges[i] + size;
            if (edges[i + 1] != right) {
                edges[i + 1] = right;
                changed = true;
            }
        }
        if (!changed) return;
        measuredWidth = width;
        if (pressed >= 0) YzuiRipple.cancel(rippleKeys[pressed]);
        pressed = -1;
        scroll(offset);
        int target = YzuiControls.keyboardFocus(isFocused()) ? cursor : selected;
        if (target >= 0) reveal(target);
        pressOffset = offset;
        lastFrame = 0;
    }

    /** 当前页序号；没有匹配页时为 -1。 */
    public int selected() {
        return selected;
    }

    /** 无数据的标签仍显示名称和提示。传入空引用即可恢复选择。 */
    public void setDisabledHint(int index, Component hint) {
        disabledHints[index] = hint;
        if (hint != null && cursor == index) cursor = nextEnabled(index, 1);
    }

    /** 方向键与跨页快捷键共用的循环顺序。 */
    public int nextEnabled(int from, int step) {
        int index = from;
        for (int i = 0; i < labels.size(); i++) {
            index = Math.floorMod(index + step, labels.size());
            if (disabledHints[index] == null) return index;
        }
        return from;
    }

    /** 跟随外部页面或搜索结果；同一页不打断用户横向滚动。 */
    public void setSelected(int index) {
        if (index < -1 || index >= labels.size())
            throw new IndexOutOfBoundsException(index);
        if (selected == index)
            return;
        selected = index;
        if (selected < 0) {
            lastFrame = 0;
            return;
        }
        cursor = selected;
        reveal(cursor);
        // 跳页后旧位置已在视口外时直接落到新标签，避免分页柄从屏幕外滑入。
        if (indicatorRight <= offset || indicatorLeft >= offset + getWidth())
            lastFrame = 0;
    }

    private void scroll(int to) {
        offset = Math.clamp(to, 0, Math.max(0, edges[labels.size()] - getWidth()));
        motion.jump(offset);
    }

    private void reveal(int index) {
        int left = edges[index], right = edges[index + 1];
        int room = Math.min(EDGE, (getWidth() - (right - left)) / 2);
        if (left < offset + room)
            scroll(left - room);
        else if (right > offset + getWidth() - room)
            scroll(right - getWidth() + room);
    }

    private int tabAt(double x, double y) {
        if (!isMouseOver(x, y))
            return -1;
        double local = x - getX() + offset;
        for (int i = 0; i < labels.size(); i++)
            if (local < edges[i + 1])
                return i;
        return -1;
    }

    private void activate(int index) {
        if (disabledHints[index] != null) return;
        if (index == selected) {
            cursor = index;
            reveal(index);
        } else {
            setSelected(index);
        }
        onSelect.accept(index);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        refreshWidths();
        pressX = event.x();
        motion.jump(offset);
        pressOffset = offset;
        pressed = tabAt(pressX, event.y());
        if (pressed >= 0 && disabledHints[pressed] != null) pressed = -1;
        if (pressed >= 0)
            YzuiRipple.press(rippleKeys[pressed], pressX - getX() + offset - edges[pressed], event.y() - getY(),
                    edges[pressed + 1] - edges[pressed], HEIGHT);
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        int distance = (int) Math.round(pressX - event.x());
        if (pressed >= 0 && Math.abs(distance) < 3)
            return;
        if (pressed >= 0) YzuiRipple.cancel(rippleKeys[pressed]);
        pressed = -1;
        scroll(pressOffset + distance);
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        refreshWidths();
        int index = pressed;
        pressed = -1;
        if (active && visible && index >= 0 && index == tabAt(event.x(), event.y()))
            activate(index);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!active || !visible || !isMouseOver(x, y))
            return false;
        refreshWidths();
        if (edges[labels.size()] <= getWidth())
            return false;
        if (pressed >= 0) YzuiRipple.cancel(rippleKeys[pressed]);
        pressed = -1;
        motion.by(-(dx != 0 ? dx : dy) * 40, edges[labels.size()] - getWidth());
        offset = motion.pixels(1);
        return true;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) {
            pressed = -1;
            cursor = Math.max(0, selected);
        } else if (pressed < 0 && YzuiControls.keyboardFocus(true)) {
            reveal(cursor);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !visible || !isFocused())
            return false;
        switch (event.key()) {
            case InputConstants.KEY_LEFT -> cursor = nextEnabled(cursor, -1);
            case InputConstants.KEY_RIGHT -> cursor = nextEnabled(cursor, 1);
            case InputConstants.KEY_HOME -> cursor = nextEnabled(labels.size() - 1, 1);
            case InputConstants.KEY_END -> cursor = nextEnabled(0, -1);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> {
                playDownSound(Minecraft.getInstance().getSoundManager());
                YzuiRipple.center(rippleKeys[cursor]);
                activate(cursor);
                return true;
            }
            default -> { return false; }
        }
        reveal(cursor);
        return true;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        refreshWidths();
        offset = (int) Math.round(motion.sample(edges[labels.size()] - getWidth()));
        int x = getX() - offset, y = getY(), bottom = getBottom();
        int hovered = active ? tabAt(mouseX, mouseY) : -1;
        if (hovered >= 0 && disabledHints[hovered] != null) {
            g.setTooltipForNextFrame(disabledHints[hovered], mouseX, mouseY);
            hovered = -1;
        }
        boolean keyboard = active && YzuiControls.keyboardFocus(isFocused());
        float alpha = getAlpha() * (active ? 1 : YzuiControls.DISABLED_OPACITY);
        int accent = YzuiTheme.alpha(YzuiTheme.primary(), alpha);
        var font = Minecraft.getInstance().font;
        // 原版缩放后分别向下取整裁剪框的起点和高度。底部分隔线和分页柄只需横向限宽。
        RoundedRect.panel(g, getX(), bottom - 0.5f, getWidth(), 0.5f, 0, 0, 0,
                YzuiTheme.alpha(YzuiTheme.outlineVariant(), alpha));
        g.enableScissor(getX(), y, getRight(), bottom);
        try {
            for (int i = 0; i < labels.size(); i++) {
                int left = x + edges[i], right = x + edges[i + 1];
                if (right <= getX() || left >= getRight())
                    continue;
                int width = right - left;
                if (i == hovered || i == pressed)
                    RoundedRect.panel(g, left, y, width, HEIGHT, 6, 0, 0,
                            YzuiTheme.alpha(YzuiTheme.primary(), alpha * (i == pressed ? 0.12f : 0.08f)));
                YzuiRipple.draw(g, rippleKeys[i], left, y, width, HEIGHT, 6, 0, YzuiTheme.primary(), alpha);
                if (keyboard && i == cursor)
                    RoundedRect.panel(g, left, y, width, HEIGHT, 6, 0, 1, accent);
                int color = i == selected || i == hovered ? YzuiTheme.text() : YzuiTheme.textMuted();
                // 半透明场景上只淡化被裁切的标签，避免在两端覆盖不透明色块。
                int visible = Math.min(right, getRight()) - Math.max(left, getX());
                float opacity = visible == width ? alpha : alpha * Math.min(0.75f, (float) visible / (2 * EDGE));
                if (active && disabledHints[i] != null) opacity *= YzuiControls.DISABLED_OPACITY;
                YzuiTheme.label(g, font, labels.get(i), left + PADDING, y + (HEIGHT - font.lineHeight) / 2,
                        width - 2 * PADDING, YzuiTheme.alpha(color, opacity), true);
            }
        } finally {
            g.disableScissor();
        }
        if (selected >= 0)
            drawIndicator(g, x, bottom, accent);
        if (hovered >= 0)
            handleCursor(g);
    }

    private void drawIndicator(GuiGraphicsExtractor g, int x, int bottom, int accent) {
        // 在内容坐标中插值，绘制时再截取可见区，保证滚动时分页柄与标签同步。
        long now = System.nanoTime();
        float progress = lastFrame == 0 || !GuiAnimationController.isEnabled() ? 1f
                : (float) (1 - Math.exp((lastFrame - now) / 45_000_000d));
        lastFrame = now;
        indicatorLeft += (edges[selected] - indicatorLeft) * progress;
        indicatorRight += (edges[selected + 1] - indicatorRight) * progress;
        float left = Math.max(getX(), x + indicatorLeft);
        float right = Math.min(getRight(), x + indicatorRight);
        if (right > left)
            RoundedRect.pill(g, left, bottom - INDICATOR_HEIGHT, right - left, INDICATOR_HEIGHT, accent);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.translatable("gui.narrate.tab", labels.get(cursor)));
        String position = cursor == selected ? "narrator.position.tab" : "narrator.position.screen";
        output.add(NarratedElementType.POSITION, Component.translatable(position, cursor + 1, labels.size()));
        output.add(NarratedElementType.HINT, getMessage());
    }
}
