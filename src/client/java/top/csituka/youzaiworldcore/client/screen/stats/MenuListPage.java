package top.csituka.youzaiworldcore.client.screen.stats;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 统计与进度分页共享原版滚动、焦点与旁白机制。每页独立保留未筛选的数据、搜索词和滚动位置。 */
@SuppressWarnings("null")
abstract class MenuListPage extends ObjectSelectionList<MenuListPage.Row> {
    private final Component title, empty;
    private String query = "";
    private double unfilteredScroll;
    private YzuiPageWindow window;

    MenuListPage(Component title, Component empty, int rowHeight) {
        super(Minecraft.getInstance(), 1, 1, 0, rowHeight);
        this.title = title;
        this.empty = empty;
    }

    Component title() { return title; }
    Component emptyHint() { return empty; }
    String query() { return query; }
    /** 默认显示列表，进度页仅在输入搜索词后使用列表。 */
    AbstractWidget body() { return this; }
    List<TransparentButton> headers() { return List.of(); }
    boolean available() { return !rows().isEmpty(); }
    abstract List<? extends Row> rows();
    void drawFooter(GuiGraphicsExtractor g, int x, int y, int width) { }

    void layout(int x, int y, int width, int height, YzuiPageWindow window) {
        this.window = window;
        // 行外为焦点框和滚动条留出空间，表头与正文共用行边界。
        updateSizeAndPosition(width + 12, height, x - 2, y);
    }

    void filter(String value) {
        if (query.isBlank()) unfilteredScroll = scrollAmount();
        query = value;
        rebuild(query.isBlank() ? unfilteredScroll : 0);
    }

    void rebuild(double offset) {
        setFocused(null);
        clearEntries();
        String needle = query.strip().toLowerCase(Locale.ROOT);
        for (var row : rows()) {
            if (needle.isEmpty() || row.matches(needle))
                addEntry(row);
        }
        setScrollAmount(offset);
    }

    void draw(GuiGraphicsExtractor g, int mx, int my, float tick) {
        drawHeader(g, mx, my, tick);
        // 空列表也让原版刷新悬停状态，避免旁白继续读出已被过滤的行。
        extractRenderState(g, mx, my, tick);
        if (children().isEmpty()) drawEmpty(g);
    }

    void drawHeader(GuiGraphicsExtractor g, int mx, int my, float tick) { }

    private void drawEmpty(GuiGraphicsExtractor g) {
        YzuiTheme.label(g, minecraft.font, empty, getRowLeft(),
                getY() + (getHeight() - minecraft.font.lineHeight) / 2, getRowWidth(), YzuiTheme.textMuted(), true);
    }

    // 统计和进度分类使用分行翻页动效。固定表头下单独裁剪滚动内容，旧页不参与悬停和点击。
    void drawSliding(GuiGraphicsExtractor g, YzuiPageMotion<MenuListPage> motion, boolean leaving, int top, float tick) {
        motion.draw(g, leaving, 0, () -> drawHeader(g, -1, -1, tick));
        window.clip(g, getY(), getBottom());
        try {
            if (children().isEmpty()) motion.draw(g, leaving, getHeight() / 2, () -> drawEmpty(g));
            for (var row : children()) {
                if (row.getY() + row.getHeight() <= getY()) continue;
                if (row.getY() >= getBottom()) break;
                motion.draw(g, leaving, row.getY() - top, () -> row.extractContent(g, -1, -1, false, tick));
            }
        } finally {
            g.disableScissor();
        }
    }

    @Override
    protected void extractListItems(GuiGraphicsExtractor g, int mx, int my, float tick) {
        YzuiPageWindow.drawList(g, 0, getHeight(), scrollAmount(), maxScrollAmount(),
                () -> super.extractListItems(g, mx, my, tick));
    }

    // 同页行高相同，重建长物品列表时无需逐次遍历已加入的行。
    @Override public int getNextY() { return getY() + 2 - (int) scrollAmount() + getItemCount() * defaultEntryHeight; }
    @Override public int getRowWidth() { return getWidth() - 12; }
    @Override public int getRowLeft() { return getX() + 2; }
    @Override protected int scrollBarX() { return getRight() - 6; }
    @Override protected boolean entriesCanBeSelected() { return false; }
    @Override protected void extractListBackground(GuiGraphicsExtractor g) { }
    @Override protected void extractListSeparators(GuiGraphicsExtractor g) { }

    @Override
    protected void enableScissor(GuiGraphicsExtractor g) {
        // 自适应视口可能大于物理 GUI，交给提取器按当前变换裁剪。
        g.enableScissor(getX(), getY(), getRight(), getBottom());
    }

    /** 分组圆角以筛选后的首尾为准，避免滚动时轮廓跳变。 */
    abstract class Row extends ObjectSelectionList.Entry<Row> {
        final Component name;
        private final YzuiHover hover = new YzuiHover();

        Row(Component name) { this.name = name; }

        boolean matches(String needle) {
            return name.getString().toLowerCase(Locale.ROOT).contains(needle);
        }

        @Override
        public final void extractContent(GuiGraphicsExtractor g, int mx, int my, boolean hovered, float tick) {
            var visible = children();
            YzuiListRow.draw(g, getX(), getY(), getWidth(), getHeight() - YzuiListRow.GAP,
                    this == visible.getFirst(), this == visible.getLast(), hover.sample(hovered), isFocused(), 1f);
            drawRow(g, mx, my, hovered);
        }

        abstract void drawRow(GuiGraphicsExtractor g, int mx, int my, boolean hovered);
    }
}
