package top.csituka.youzaiworldcore.client.screen.widget;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.MdiFont;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.render.YzuiPalette;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.animation.YzuiOptionListMotion;

/** MD3 下拉选择：逻辑视口边界、向上展开、滚动长列表和键盘操作共用同一命中区域。 */
public class DropdownButton extends AbstractWidget {
    private List<String> options;
    private static final int INSET = 3;
    private static final int GAP = 1;
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.SELECT);
    private final YzuiOptionListMotion reveal = new YzuiOptionListMotion();
    private boolean sampled;
    private int clipTop, clipBottom, rowOffset;
    private boolean upward, keyboardNavigation;
    private int optionHeight;
    private final int requestedPopupWidth;
    private final IntConsumer onSelectionChanged;
    private final Runnable onToggleOpen;
    private int selectedIndex;
    private final Object optionPress = new Object();
    private int pressedIndex = -1;
    private String currentValueLabel;
    private int keyboardIndex;
    private final YzuiScroll optionScroll = new YzuiScroll();
    private int firstVisible;
    private int visibleRows = 1;
    private int popupLeft, popupTop, popupRenderWidth, popupRenderHeight;
    private boolean open;
    private boolean labelVisible = true;
    private float externalAlpha = 1f;
    private final YzuiHover hoverState = new YzuiHover();
    private int canvasWidth, canvasHeight;

    public DropdownButton(int x, int y, int width, int popupWidth, int height, Component message,
            List<String> options, int selectedIndex, boolean open,
            IntConsumer onSelectionChanged, Runnable onToggleOpen) {
        super(x, y, width, height, message);
        this.options = List.copyOf(options);
        this.optionHeight = height > 20 ? 22 : 20;
        this.requestedPopupWidth = popupWidth;
        this.selectedIndex = selectedIndex;
        this.keyboardIndex = Math.max(0, selectedIndex);
        this.open = open;
        this.onSelectionChanged = onSelectionChanged;
        this.onToggleOpen = onToggleOpen;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    /** 同步外部选项，不触发选择回调；当前自定义值可以不在可选列表中。 */
    public void updateOptions(List<String> options, int selectedIndex, String currentValueLabel) {
        List<String> replacement = List.copyOf(options);
        int index = selectedIndex >= 0 && selectedIndex < replacement.size() ? selectedIndex : -1;
        if (!this.options.equals(replacement) || this.selectedIndex != index) {
            pressedIndex = -1;
            closePopup();
            this.options = replacement;
            this.selectedIndex = index;
            keyboardIndex = Math.max(0, index);
            keepVisible();
        }
        this.currentValueLabel = currentValueLabel;
    }

    public boolean isOpen() {
        return open;
    }

    /** 设置行单独绘制名称时只展示当前值，保留原消息供旁白使用。 */
    public DropdownButton setLabelVisible(boolean value) {
        labelVisible = value;
        return this;
    }

    public void setExternalAlpha(float value) {
        externalAlpha = Math.clamp(value, 0f, 1f);
    }

    /** 邮件等独立设计视口显式提供边界，避免把物理宽高误用为设计坐标。 */
    public void setCanvasSize(int width, int height) {
        canvasWidth = Math.max(0, width);
        canvasHeight = Math.max(0, height);
    }

    public void closePopup() {
        scrollbar.release();
        if (open) {
            open = false;
            sampled = false;
            if (onToggleOpen != null)
                onToggleOpen.run();
        }
    }

    private void openPopup(boolean keyboard) {
        pressedIndex = -1;
        if (!active || options.isEmpty())
            return;
        open = true;
        sampled = false;
        clipBottom = clipTop;
        keyboardNavigation = keyboard;
        keyboardIndex = Math.clamp(selectedIndex, 0, options.size() - 1);
        keepVisible();
        optionScroll.jump(firstVisible);
        if (onToggleOpen != null)
            onToggleOpen.run();
    }

    private void sampleMotion() {
        reveal.sample(open, GuiAnimationController.isEnabled(),
                Math.max(1, popupRenderHeight), System.nanoTime());
    }

    private void choose(int index) {
        if (index < 0 || index >= options.size())
            return;
        selectedIndex = index;
        currentValueLabel = null;
        closePopup();
        if (onSelectionChanged != null)
            onSelectionChanged.accept(index);
    }

    @SuppressWarnings("null")
    @Override
    protected void extractWidgetRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g, int mouseX, int mouseY,
            float tick) {
        if (!visible)
            return;
        var font = Minecraft.getInstance().font;
        int x = getX(), y = getY();
        int height = getHeight();
        boolean hover = active && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        boolean focus = active && YzuiControls.keyboardFocus(isFocused());
        float opacity = externalAlpha * getAlpha() * (active ? 1f : YzuiControls.DISABLED_OPACITY);
        float state = hoverState.sample(hover);
        sampleMotion();
        sampled = true;
        float joint = 4 - 2 * reveal.contact();
        float top = upward ? joint : 4, bottom = upward ? 4 : joint;
        int base = YzuiTheme.mix(YzuiTheme.surfaceHigh(), YzuiTheme.text(), focus ? 0.1f : state * 0.08f);
        RoundedRect.panel(g, x, y, width, height, top, bottom, 0, YzuiTheme.alpha(base, opacity));
        if (focus)
            RoundedRect.panel(g, x, y, width, height, top, bottom, 1, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
        YzuiRipple.draw(g, this, x, y, width, height, top, bottom, YzuiTheme.text(), opacity);
        boolean iconOnly = width < 36;
        boolean caption = !iconOnly && labelVisible && !getMessage().getString().isEmpty();
        int labelWidth = Math.max(0, width - 30);
        int textY = y + (height - font.lineHeight) / 2;
        if (caption) {
            int first = y + Math.max(1, (height - 17) / 2);
            g.pose().pushMatrix();
            try {
                g.pose().translate(x + 8, first);
                g.pose().scale(0.75f, 0.75f);
                YzuiTheme.label(g, font, getMessage(), 0, 0, (int) (labelWidth / 0.75f),
                        YzuiTheme.alpha(open || focus ? YzuiTheme.primary() : YzuiTheme.textMuted(), opacity), false);
            } finally {
                g.pose().popMatrix();
            }
            textY = first + 8;
        }
        String value = currentValueLabel != null ? currentValueLabel
                : selectedIndex >= 0 && selectedIndex < options.size() ? options.get(selectedIndex) : "";
        if (!iconOnly)
            YzuiTheme.label(g, font, Component.literal(value), x + 8, textY, labelWidth,
                    YzuiTheme.alpha(YzuiTheme.text(), opacity), false);
        MdiIcon.CHEVRON_DOWN.renderAt(g, iconOnly ? x + width * 0.5f : x + width - 13, y + height * 0.5f,
                MdiFont.sizeFor(width, height), (float) Math.PI * reveal.turn(), YzuiTheme.alpha(YzuiTheme.textMuted(), opacity));
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        extractWidgetRenderState(g, mouseX, mouseY, tick);
    }

    public void renderPopup(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        renderPopup(g, mouseX, mouseY, tick, 4, (canvasHeight > 0 ? canvasHeight : g.guiHeight()) - 4, 0);
    }

    /** 坐标与调用方的滚动内容一致，边界则使用页面坐标。 */
    @SuppressWarnings("null")
    public void renderPopup(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick,
            int viewportTop, int viewportBottom, double scrollOffset) {
        if (!sampled) sampleMotion();
        sampled = false;
        if ((!open && reveal.turn() <= 0) || options.isEmpty() || !visible)
            return;

        int viewportWidth = canvasWidth > 0 ? canvasWidth : g.guiWidth();
        // 图标触发器的锚点是整个输入行；普通选择框始终与面板等宽。
        int desired = width < 36 ? Math.max(width, requestedPopupWidth) : width;
        int pw = Math.min(desired, Math.max(1, viewportWidth - 8));
        int px = Math.clamp(getX() + width - pw, 4, Math.max(4, viewportWidth - pw - 4));
        int offset = (int) Math.round(scrollOffset);
        int above = getY() - offset - viewportTop;
        int below = viewportBottom - (getY() + getHeight() - offset);
        boolean compact = getHeight() <= 20;
        int count = compact && (!labelVisible || getMessage().getString().isEmpty())
                ? Math.min(6, options.size()) : options.size();
        int normal = compact ? 20 : 22;
        upward = below < 2 * INSET + count * (normal + GAP) - GAP && above > below;
        int space = Math.max(0, upward ? above : below);
        optionHeight = Math.clamp(space - 2 * INSET, 11, normal);
        visibleRows = Math.clamp((space - 2 * INSET + GAP) / (optionHeight + GAP), 1, count);
        // 覆盖层可能在宿主列表的点击处理阶段截获鼠标，松开时不依赖焦点转交。
        if (scrollbar.dragging()) {
            if (Minecraft.getInstance().mouseHandler.isLeftPressed())
                scrollTo((int) Math.round(scrollbar.draggedTo(mouseY) * (options.size() - visibleRows)));
            else
                scrollbar.release();
        }
        keepVisible();
        optionScroll.sample(options.size() - visibleRows);
        int ph = visibleRows * (optionHeight + GAP) - GAP + 2 * INSET;
        int py = upward ? getY() - ph : getY() + getHeight();
        py = Math.clamp(py, viewportTop + offset, Math.max(viewportTop, viewportBottom - ph) + offset);
        popupLeft = px;
        popupTop = py;
        popupRenderWidth = pw;
        popupRenderHeight = ph;

        float extent = Math.min(space, reveal.extent(ph));
        int shown = Math.round(extent);
        clipTop = upward ? py + ph - shown : py;
        clipBottom = clipTop + shown;
        rowOffset = reveal.rowOffset(upward);
        if (shown <= 0) return;
        g.nextStratum();
        float opacity = Math.min(1f, extent / 16f) * externalAlpha * getAlpha();
        int surface = YzuiTheme.alpha(YzuiTheme.surfaceLow(), opacity);
        float radius = Math.min(6f, extent * 0.5f);
        RoundedRect.panel(g, px, upward ? py + ph - extent : py, pw, extent,
                upward ? radius : 0, upward ? 0 : radius, 0, surface);
        // 字号和行高恒定，仅裁剪尚未展开的区域；命中检测沿用本帧的裁剪和文字位移。
        g.enableScissor(px, clipTop, px + pw, clipBottom);
        try {
            drawRows(g, mouseX, mouseY, px, py + rowOffset, pw, ph, opacity * reveal.ink());
        } finally {
            g.disableScissor();
        }
    }

    private void drawRows(GuiGraphicsExtractor g, int mouseX, int mouseY, int px, int py, int pw, int ph, float opacity) {
        int hovered = open ? optionAt(mouseX, mouseY) : -1;
        var font = Minecraft.getInstance().font;
        int selectedText = YzuiPalette.readable(YzuiTheme.text(), YzuiTheme.secondaryContainer());
        int step = optionHeight + GAP;
        int offset = optionScroll.pixels(step);
        int first = offset / step;
        g.enableScissor(px, py + INSET, px + pw, py + ph - INSET);
        for (int row = 0; row <= visibleRows && first + row < options.size(); row++) {
            int index = first + row;
            int rowY = py + INSET + index * step - offset;
            if (rowY >= clipBottom || rowY + optionHeight <= clipTop) continue;
            boolean selected = index == selectedIndex;
            boolean cursor = keyboardNavigation && index == keyboardIndex;
            int color = selected ? selectedText : YzuiTheme.text();
            if (selected || index == hovered || cursor) {
                int base = selected ? YzuiTheme.secondaryContainer() : YzuiTheme.surfaceLow();
                int fill = YzuiTheme.mix(base, color, cursor ? 0.1f : index == hovered ? 0.08f : 0);
                RoundedRect.panel(g, px + INSET, rowY, pw - INSET * 2, optionHeight,
                        upward && row == 0 ? 4 : 2, !upward && row == visibleRows - 1 ? 4 : 2,
                        0, YzuiTheme.alpha(fill, opacity));
            }
            if (index == pressedIndex)
                YzuiRipple.draw(g, optionPress, px + INSET, rowY, pw - INSET * 2, optionHeight,
                        upward && row == 0 ? 4 : 2, !upward && row == visibleRows - 1 ? 4 : 2, color, opacity);
            YzuiTheme.label(g, font, Component.literal(options.get(index)), px + 8,
                    rowY + (optionHeight - font.lineHeight) / 2, pw - 30, YzuiTheme.alpha(color, opacity), false);
            if (selected)
                YzuiControls.check(g, px + pw - 13, rowY + optionHeight * 0.5f, Math.min(10, optionHeight - 4),
                        YzuiTheme.alpha(color, opacity));
        }
        g.disableScissor();
        scrollbar.draw(g, px, px + pw - 1.5f, py + INSET, ph - 2 * INSET,
                visibleRows, options.size(), optionScroll.position(), mouseX, mouseY, opacity);
    }

    private int optionAt(double x, double y) {
        if (y < clipTop || y >= clipBottom) return -1;
        y -= rowOffset;
        if (x < popupLeft + INSET || x >= popupLeft + popupRenderWidth - INSET
                || y < popupTop + INSET || y >= popupTop + popupRenderHeight - INSET)
            return -1;
        int local = (int) (y - popupTop - INSET) + optionScroll.pixels(optionHeight + GAP);
        int index = local / (optionHeight + GAP);
        return local % (optionHeight + GAP) < optionHeight && index < options.size() ? index : -1;
    }

    private void keepVisible() {
        int previous = firstVisible;
        firstVisible = Math.clamp(firstVisible, 0, Math.max(0, options.size() - visibleRows));
        if (keyboardIndex < firstVisible)
            firstVisible = keyboardIndex;
        if (keyboardIndex >= firstVisible + visibleRows)
            firstVisible = keyboardIndex - visibleRows + 1;
        if (previous != firstVisible || keyboardNavigation) optionScroll.jump(firstVisible);
    }

    public boolean isPositionInsidePopup(double x, double y) {
        return open && isMouseOver(x, y);
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        if (!active || !visible)
            return false;
        return x >= getX() && x < getX() + width && y >= getY() && y < getY() + getHeight()
                || open && x >= popupLeft && x < popupLeft + popupRenderWidth
                        && y >= clipTop && y < clipBottom;
    }

    @Override
    public boolean mouseClicked(@SuppressWarnings("null") MouseButtonEvent event, boolean doubleClick) {
        if (!isMouseOver(event.x(), event.y()) || event.button() != InputConstants.MOUSE_BUTTON_LEFT)
            return false;
        setFocused(true);
        playDownSound(Minecraft.getInstance().getSoundManager());
        onClick(event, doubleClick);
        return true;
    }

    @Override
    public void onClick(@SuppressWarnings("null") MouseButtonEvent event, boolean doubleClick) {
        if (!active || !visible)
            return;
        if (event.y() >= getY() && event.y() < getBottom()) YzuiRipple.press(this, event);
        if (!open)
            openPopup(false);
        else {
            int index = optionAt(event.x(), event.y());
            if (index >= 0) {
                pressedIndex = index;
                int step = optionHeight + GAP;
                int y = popupTop + rowOffset + INSET + index * step - optionScroll.pixels(step);
                YzuiRipple.press(optionPress, event.x() - popupLeft - INSET, event.y() - y,
                        popupRenderWidth - 2 * INSET, optionHeight);
                choose(index);
            } else if (event.y() >= getY() && event.y() < getY() + getHeight())
                closePopup();
            else if (scrollbar.beginDrag(event.x(), event.y(), popupLeft + popupRenderWidth - 1.5f,
                    popupTop + rowOffset + INSET, popupRenderHeight - 2 * INSET, visibleRows, options.size(), optionScroll.position()))
                scrollTo((int) Math.round(scrollbar.draggedTo(event.y()) * (options.size() - visibleRows)));
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!open || !isMouseOver(x, y))
            return false;
        setFirstVisible(optionScroll.rows(vertical, options.size() - visibleRows));
        return true;
    }

    private void scrollTo(int row) {
        setFirstVisible(row);
        optionScroll.jump(firstVisible);
    }

    private void setFirstVisible(int row) {
        keyboardNavigation = false;
        firstVisible = Math.clamp(row, 0, Math.max(0, options.size() - visibleRows));
        keyboardIndex = Math.clamp(keyboardIndex, firstVisible,
                Math.min(options.size() - 1, firstVisible + visibleRows - 1));
    }

    @Override
    public boolean keyPressed(@SuppressWarnings("null") KeyEvent event) {
        if (!active || !visible || (!isFocused() && !open))
            return false;
        if (event.key() == InputConstants.KEY_ESCAPE && open) {
            closePopup();
            return true;
        }
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER
                || event.key() == InputConstants.KEY_SPACE) {
            if (open) {
                pressedIndex = keyboardIndex;
                YzuiRipple.center(optionPress);
                choose(keyboardIndex);
            } else {
                YzuiRipple.center(this);
                openPopup(true);
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_DOWN || event.key() == InputConstants.KEY_UP) {
            keyboardNavigation = true;
            if (!open)
                openPopup(true);
            else
                keyboardIndex = Math.clamp(keyboardIndex + (event.key() == InputConstants.KEY_DOWN ? 1 : -1), 0,
                        options.size() - 1);
            keepVisible();
            return true;
        }
        return false;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused)
            closePopup();
    }

    @SuppressWarnings("null")
    @Override
    protected void updateWidgetNarration(@SuppressWarnings("null") NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
