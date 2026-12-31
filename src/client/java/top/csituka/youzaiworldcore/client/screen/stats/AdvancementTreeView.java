package top.csituka.youzaiworldcore.client.screen.stats;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.stats.AdvancementList.AdvancementRow;

/** 原版进度树的可拖动画布。每个分类独立保存视口中心，缩放窗口时仍能看到原来浏览的分支。 */
@SuppressWarnings("null")
final class AdvancementTreeView extends AbstractWidget {
    private static final int SIZE = 26;
    private static final int HALF = SIZE / 2;
    private static final int INSET = 6;
    private final List<AdvancementRow> nodes;
    private int minX, maxX, minY, maxY;
    private double centerX, centerY;
    private boolean positioned, dragging;
    private AdvancementRow hovered, selected;

    AdvancementTreeView(Component title, List<AdvancementRow> nodes) {
        super(0, 0, 1, 1, title);
        this.nodes = nodes;
    }

    /** 只用已揭示节点决定边界。刷新进度时以标识找回键盘选中项，丢弃旧树中的引用。 */
    void updateBounds() {
        var root = nodes.getFirst();
        minX = maxX = root.treeX;
        minY = maxY = root.treeY;
        var previous = selected;
        selected = hovered = null;
        for (var node : nodes) {
            minX = Math.min(minX, node.treeX);
            maxX = Math.max(maxX, node.treeX);
            minY = Math.min(minY, node.treeY);
            maxY = Math.max(maxY, node.treeY);
            if (previous != null && node.holder.equals(previous.holder)) selected = node;
        }
        if (!positioned) {
            centerX = (minX + maxX) / 2.0;
            centerY = (minY + maxY) / 2.0;
            positioned = true;
        } else if (selected != null) {
            reveal(selected);
        } else {
            pan(0, 0);
        }
    }

    void reveal(AdvancementRow node) {
        selected = node;
        hovered = null;
        centerX = node.treeX;
        centerY = node.treeY;
    }

    private void pan(double dx, double dy) {
        // 允许把最外侧的节点移到中央，但不能继续拖向树外的空白。
        centerX = Math.clamp(centerX - dx, minX, maxX);
        centerY = Math.clamp(centerY - dy, minY, maxY);
        selected = hovered = null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !isMouseOver(event.x(), event.y())) return false;
        dragging = true;
        selected = hovered = null;
        return true;
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        if (dragging) pan(dx, dy);
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        dragging = false;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) dragging = false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!isMouseOver(x, y)) return false;
        pan(dx * 16, dy * 16);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_HOME -> reveal(nodes.getFirst());
            case InputConstants.KEY_END -> reveal(nodes.getLast());
            case InputConstants.KEY_LEFT -> move(-1, 0);
            case InputConstants.KEY_RIGHT -> move(1, 0);
            case InputConstants.KEY_UP -> move(0, -1);
            case InputConstants.KEY_DOWN -> move(0, 1);
            default -> { return false; }
        }
        return true;
    }

    private void move(int dx, int dy) {
        var current = selected != null ? selected : hovered;
        if (current == null) {
            reveal(nodes.getFirst());
            return;
        }
        var best = current;
        double distance = Double.POSITIVE_INFINITY;
        for (var node : nodes) {
            double x = node.treeX - current.treeX, y = node.treeY - current.treeY;
            double forward = dx * x + dy * y, side = dy * x - dx * y;
            if (forward <= 0) continue;
            double score = forward * forward + 2 * side * side;
            if (score < distance) {
                best = node;
                distance = score;
            }
        }
        reveal(best);
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        drawTree(g, mx, my, true);
    }

    void drawTree(GuiGraphicsExtractor g, int mx, int my, boolean interactive) {
        int left = getX() + INSET, right = getRight() - INSET;
        int top = getY() + INSET, bottom = getBottom() - INSET;
        int originX = getX() + getWidth() / 2 - (int) Math.round(centerX);
        int originY = getY() + getHeight() / 2 - (int) Math.round(centerY);
        boolean inside = interactive && mx >= left && mx < right && my >= top && my < bottom;
        hovered = null;
        YzuiTheme.card(g, getX(), getY(), getWidth(), getHeight());
        g.enableScissor(left, top, right, bottom);
        try {
            for (var node : nodes) {
                if (node.parent != null) drawBranch(g, node, originX, originY);
            }
            for (var node : nodes) {
                int x = originX + node.treeX - HALF, y = originY + node.treeY - HALF;
                if (x + SIZE <= left || x >= right || y + SIZE <= top || y >= bottom) continue;
                if (inside && !dragging && mx >= x && mx < x + SIZE && my >= y && my < y + SIZE)
                    hovered = node;
                g.blitSprite(RenderPipelines.GUI_TEXTURED, node.frame, x, y, SIZE, SIZE);
                g.fakeItem(node.icon, x + 5, y + 5);
                if (node.multiple && !node.done)
                    YzuiTheme.hudProgress(g, x + 4, y + 22, 18, 2, 18 * node.fraction,
                            YzuiTheme.outlineVariant(), YzuiTheme.pageAccent());
                if (node == hovered || node == selected)
                    YzuiTheme.border(g, x - 1, y - 1, SIZE + 2, SIZE + 2, 6, YzuiTheme.pageAccent());
            }
        } finally {
            g.disableScissor();
        }
        if (!interactive) return;
        if ((inside || dragging) && (minX != maxX || minY != maxY))
            g.requestCursor(minX == maxX ? CursorTypes.RESIZE_NS
                    : minY == maxY ? CursorTypes.RESIZE_EW : CursorTypes.RESIZE_ALL);
        if (hovered != null) hovered.showTooltip(g, mx, my);
        else if (isFocused() && selected != null)
            selected.showTooltip(g, originX + selected.treeX, originY + selected.treeY);
    }

    /** 先画父子折线，再覆盖节点边框。相邻列之间留出的间隙用于纵向分叉。 */
    private void drawBranch(GuiGraphicsExtractor g, AdvancementRow node, int ox, int oy) {
        int x1 = ox + node.parent.treeX, y1 = oy + node.parent.treeY;
        int x2 = ox + node.treeX, y2 = oy + node.treeY;
        if (Math.max(x1, x2) < getX() || Math.min(x1, x2) >= getRight()
                || Math.max(y1, y2) < getY() || Math.min(y1, y2) >= getBottom()) return;
        int fork = x1 + Math.clamp(x2 - x1, -14, 14);
        int color = node.done ? YzuiTheme.pageAccent() : YzuiTheme.outline();
        g.fill(Math.min(x1, fork), y1, Math.max(x1, fork) + 1, y1 + 1, color);
        g.fill(fork, Math.min(y1, y2), fork + 1, Math.max(y1, y2) + 1, color);
        g.fill(Math.min(fork, x2), y2, Math.max(fork, x2) + 1, y2 + 1, color);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        var node = hovered != null ? hovered : selected;
        output.add(NarratedElementType.TITLE, node == null ? getMessage() : node.getNarration());
    }
}
