package top.csituka.youzaiworldcore.client.screen.stats;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementWidgetType;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 同一分类的原版进度树和搜索结果共用可见节点、进度状态与悬停说明。 */
@SuppressWarnings("null")
final class AdvancementList extends MenuListPage {
    private static final String PREFIX = "screen.youzaiworldcore.advancements.";
    private static final Component EMPTY = Component.translatable(PREFIX + "none_found");
    private static final Component COMPLETE = Component.translatable(PREFIX + "complete");
    private static final Component INCOMPLETE = Component.translatable(PREFIX + "incomplete");

    private final AdvancementHolder root;
    private final List<AdvancementRow> rows = new ArrayList<>();
    private final AdvancementTreeView tree;
    private Component summary;
    private int completed;

    private AdvancementList(AdvancementHolder root, Component title) {
        super(title, EMPTY, 40);
        this.root = root;
        tree = new AdvancementTreeView(title, rows);
    }

    AdvancementHolder root() { return root; }
    @Override List<AdvancementRow> rows() { return rows; }
    @Override AbstractWidget body() { return query().isBlank() ? tree : this; }

    @Override
    void layout(int x, int y, int width, int height, YzuiPageWindow window) {
        super.layout(x, y, width, height, window);
        tree.setRectangle(width, height, x, y);
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my, float tick) {
        if (body() == tree) tree.extractRenderState(g, mx, my, tick);
        else super.draw(g, mx, my, tick);
    }

    @Override
    void drawSliding(GuiGraphicsExtractor g, YzuiPageMotion<MenuListPage> motion, boolean leaving, int top, float tick) {
        // 树和连线整体平移，避免分行延迟拉断上下级之间的连接。
        if (body() == tree) motion.draw(g, leaving, 0, () -> tree.drawTree(g, -1, -1, false));
        else super.drawSliding(g, motion, leaving, top, tick);
    }

    @Override
    void rebuild(double offset) {
        if (body() == tree) {
            setFocused(null);
            clearEntries();
        } else super.rebuild(offset);
    }

    boolean revealAt(double x, double y) {
        return body() == this && isMouseOver(x, y) && reveal(getEntryAtPosition(x, y));
    }

    boolean revealFocused(boolean first) {
        return body() == this && !children().isEmpty() && reveal(first ? children().getFirst() : getFocused());
    }

    private boolean reveal(Row row) {
        if (!(row instanceof AdvancementRow result)) return false;
        tree.reveal(result);
        return true;
    }

    /** 只按当前进度树中的节点建索引，撤销进度后父节点上残留的旧引用不会重新出现。 */
    static List<AdvancementList> read(ClientAdvancements source, List<AdvancementList> previous) {
        var tree = source.tree();
        var progress = source.progress();
        var known = new HashMap<AdvancementHolder, AdvancementList>();
        for (var page : previous) known.put(page.root, page);
        var children = new HashMap<AdvancementNode, List<AdvancementNode>>();
        for (var task : tree.tasks())
            children.computeIfAbsent(task.parent(), key -> new ArrayList<>()).add(task);

        var pages = new ArrayList<AdvancementList>();
        for (var root : tree.roots()) {
            var display = root.advancement().display().orElse(null);
            if (!visible(display, progress.get(root.holder()))) continue;
            var page = known.get(root.holder());
            if (page == null || page.root != root.holder())
                page = new AdvancementList(root.holder(), display.title());
            page.rows.clear();
            page.completed = 0;
            page.append(root, null, 0, children, progress);
            page.tree.updateBounds();
            page.summary = Component.translatable(PREFIX + "summary", page.completed, page.rows.size());
            page.rebuild(page.scrollAmount());
            pages.add(page);
        }
        return pages;
    }

    private static boolean visible(DisplayInfo display, AdvancementProgress progress) {
        return display != null && (!display.hidden() || progress != null && progress.isDone());
    }

    private void append(AdvancementNode node, AdvancementRow parent, int depth,
            Map<AdvancementNode, List<AdvancementNode>> children,
            Map<AdvancementHolder, AdvancementProgress> progress) {
        var display = node.advancement().display().orElse(null);
        var state = progress.get(node.holder());
        // 无展示信息或尚未揭示的节点不参与计数、搜索及提示，子节点连接到最近的可见上级。
        if (visible(display, state)) {
            var row = new AdvancementRow(node, display, state, parent, depth);
            rows.add(row);
            if (row.done) completed++;
            parent = row;
            depth++;
        }
        for (var child : children.getOrDefault(node, List.of()))
            append(child, parent, depth, children, progress);
    }

    @Override
    void drawFooter(GuiGraphicsExtractor g, int x, int y, int width) {
        MdiIcon.CHECK_CIRCLE.render(g, x, y + 5, 14, YzuiTheme.pageAccent());
        YzuiTheme.label(g, minecraft.font, summary, x + 20, y + 8, width - 20, YzuiTheme.textMuted(), false);
    }

    /** 进度条按原版条件组计数。说明在窄窗口内省略，悬停和旁白始终给出完整内容。 */
    final class AdvancementRow extends Row {
        final AdvancementHolder holder;
        final AdvancementRow parent;
        final int treeX, treeY;
        final Identifier frame;
        final ItemStack icon;
        private final Component description, status;
        private final Component[] details;
        private final int depth;
        final boolean done, multiple;
        final float fraction;
        private final List<FormattedCharSequence> tooltip = new ArrayList<>();
        private int tooltipWidth;

        AdvancementRow(AdvancementNode node, DisplayInfo display, AdvancementProgress progress,
                AdvancementRow parent, int depth) {
            super(display.title());
            holder = node.holder();
            this.parent = parent;
            this.depth = depth;
            // 26.3 的原版 AdvancementWidget 使用这两个间距，纵坐标可以是半格。
            treeX = (int) Math.floor(node.x() * 28f);
            treeY = (int) Math.floor(node.y() * 27f);
            icon = display.icon().create();
            description = display.description();
            done = progress != null && progress.isDone();
            frame = (done ? AdvancementWidgetType.OBTAINED : AdvancementWidgetType.UNOBTAINED).frameSprite(display.type());
            int total = node.advancement().requirements().size();
            multiple = total > 1;
            fraction = progress == null ? 0 : progress.getPercent();
            Component count = progress == null ? null : progress.getProgressText();
            if (multiple && count == null) count = Component.translatable("advancements.progress", done ? total : 0, total);
            status = multiple ? count : done ? COMPLETE : INCOMPLETE;
            Component title = Component.translatable(PREFIX + display.type().getSerializedName(), name);
            details = parent == null ? new Component[] { title, description, status }
                    : new Component[] { title, description, status, Component.translatable(PREFIX + "parent", parent.name) };
        }

        @Override
        boolean matches(String needle) {
            return super.matches(needle) || description.getString().toLowerCase(Locale.ROOT).contains(needle);
        }

        @Override public Component getNarration() { return CommonComponents.joinForNarration(details); }

        @Override
        void drawRow(GuiGraphicsExtractor g, int mx, int my, boolean hovered) {
            var font = minecraft.font;
            int x = getX() + 10 + Math.min(depth, 4) * 10;
            int center = getY() + (getHeight() - 1) / 2;
            if (depth > 0) {
                int branch = YzuiTheme.outlineVariant();
                g.fill(x - 9, center - 7, x - 8, center, branch);
                g.fill(x - 9, center, x - 3, center + 1, branch);
            }
            g.item(icon, x, center - 8);
            int width = Math.min(getWidth() / 3, Math.max(56, font.width(status) + (multiple ? 0 : 16)));
            int right = getX() + getWidth() - 10;
            int textX = x + 24, textWidth = right - width - textX - 10;
            YzuiTheme.label(g, font, name, textX, center - 11, textWidth, YzuiTheme.text(), false);
            YzuiTheme.label(g, font, description, textX, center + 3, textWidth, YzuiTheme.textMuted(), false);
            int accent = YzuiTheme.pageAccent();
            int color = done ? accent : YzuiTheme.textMuted();
            if (multiple) {
                YzuiTheme.label(g, font, status, right - width, center - 9, width, color, true);
                YzuiTheme.hudProgress(g, right - width, center + 5, width, 3, width * fraction,
                        YzuiTheme.outlineVariant(), accent);
            } else {
                int labelWidth = Math.min(width - 16, font.width(status));
                var mark = done ? MdiIcon.CHECK_CIRCLE : MdiIcon.CIRCLE;
                mark.render(g, right - labelWidth - 16, center - 6, 12, color);
                YzuiTheme.label(g, font, status, right - labelWidth, center - font.lineHeight / 2, labelWidth, color, false);
            }
            if (hovered) showTooltip(g, mx, my);
        }

        void showTooltip(GuiGraphicsExtractor g, int mx, int my) {
            int wrap = Math.min(260, getRowWidth() - 24);
            if (wrap != tooltipWidth) {
                tooltipWidth = wrap;
                tooltip.clear();
                for (var line : details) tooltip.addAll(minecraft.font.split(line, wrap));
            }
            g.setTooltipForNextFrame(minecraft.font, tooltip, mx, my);
        }
    }
}
