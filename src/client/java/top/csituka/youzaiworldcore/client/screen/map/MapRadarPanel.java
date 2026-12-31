package top.csituka.youzaiworldcore.client.screen.map;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.EntityType;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.map.MapMobIcons;
import top.csituka.youzaiworldcore.client.map.MapMobRadar;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiScrollButton;
import top.csituka.youzaiworldcore.util.DebugLogger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 按生物种类选择的图标目录；选择持续作用于小地图及全屏地图，未发现的种类也可选择。 */
@SuppressWarnings("null")
final class MapRadarPanel extends MapOverlayPanel {
    private static final int ROW_STEP = 58, GAP = 4;
    private final YzuiScroll scroll = new YzuiScroll();
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private final Map<Integer, YzuiScrollButton> cells = new HashMap<>();
    private final List<YzuiScrollButton> visible = new ArrayList<>();
    private List<EntityType<?>> matches = List.of();
    private String query = "";
    private int columns, cellWidth, gridTop, gridHeight, contentHeight, footer, ticks, displayedOffset;
    private boolean dirty;
    private EditBox search;
    private TransparentButton clear, view;

    MapRadarPanel(YzWorldMapScreen owner) {
        super(owner, "radar", MdiIcon.RADAR, STANDARD);
        DebugLogger.CLIENT.debug("MapRadar", "打开生物种类图标目录");
    }

    @Override
    protected void init() {
        boolean focused = search != null && getFocused() == search;
        super.init();
        search = field(panelX + 12, panelY + 38, panelWidth - 24, "radar_search", query, 64, value -> {
            query = value;
            dirty = true;
        });
        search.setHint(MapTexts.text("radar_search"));
        gridTop = panelY + 86;
        footer = panelY + panelHeight - 32;
        gridHeight = Math.max(0, footer - 22 - gridTop);
        columns = Math.max(1, (panelWidth - 20) / 60);
        cellWidth = (panelWidth - 24 - (columns - 1) * GAP) / columns;
        int actionWidth = (panelWidth - 28) / 2;
        clear = button(panelX + 12, footer, actionWidth, MapTexts.text("radar_clear"), () -> {
            MapMobRadar.select(null);
            refreshSelection();
        });
        view = button(panelX + 16 + actionWidth, footer, actionWidth, MapTexts.text("radar_view"),
                owner::showMobRadar);
        view.setStyle(YzuiTheme.ButtonStyle.FILLED);
        refreshGrid();
        refreshSelection();
        if (focused)
            setFocused(search);
    }

    private void refreshGrid() {
        if (dirty) scroll.jump(0);
        dirty = false;
        scrollbar.release();
        cells.clear();
        displayedOffset = -1;
        String filter = query.strip().toLowerCase(Locale.ROOT);
        matches = MapMobIcons.types().stream()
                .filter(type -> type.getDescription().getString().toLowerCase(Locale.ROOT).contains(filter)
                        || EntityType.getKey(type).toString().contains(filter))
                .toList();
        contentHeight = Math.max(0, Math.ceilDiv(matches.size(), columns) * ROW_STEP - GAP);
        positionCells();
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - gridHeight);
    }

    /** 只为进入视口的图标创建按钮，命中和键盘焦点使用同一批可见控件。 */
    private int positionCells() {
        int offset = (int) Math.round(scroll.sample(maxScroll()));
        if (offset == displayedOffset) return offset;
        displayedOffset = offset;
        visible.clear();
        int first = (offset + GAP) / ROW_STEP * columns;
        int end = Math.min(matches.size(), Math.ceilDiv(offset + gridHeight, ROW_STEP) * columns);
        for (int i = first; i < end && gridHeight > 0; i++) {
            var cell = cells.computeIfAbsent(i, this::createCell);
            cell.positionRow(gridTop + i / columns * ROW_STEP - offset);
            visible.add(cell);
        }
        if (getFocused() instanceof YzuiScrollButton cell && !visible.contains(cell))
            clearFocus();
        return offset;
    }

    @Override
    public List<? extends GuiEventListener> children() {
        var children = new ArrayList<GuiEventListener>(super.children());
        children.addAll(visible);
        return children;
    }

    private YzuiScrollButton createCell(int index) {
        var type = matches.get(index);
        int x = panelX + 12 + index % columns * (cellWidth + GAP);
        var cell = new YzuiScrollButton(x, gridTop, cellWidth, ROW_STEP - GAP, type.getDescription(), () -> {
            MapMobRadar.select(MapMobRadar.selected() == type ? null : type);
            refreshSelection();
        }, gridTop, gridTop + gridHeight) {
            @Override
            protected void drawRow(GuiGraphicsExtractor g, int mx, int my, float delta) {
                boolean selected = type == MapMobRadar.selected();
                var style = selected ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TONAL;
                YzuiRipple.button(g, this, getX(), getY(), getWidth(), getHeight(), isMouseOver(mx, my) ? 1 : 0,
                        isFocused(), active, 1, style);
                MapMobIcons.draw(g, type, getX() + (getWidth() - 28) / 2, getY() + 5, 28, 1);
                int color = YzuiTheme.buttonText(style, true);
                YzuiTheme.label(g, font, type.getDescription(), getX() + 3, getY() + 40, getWidth() - 6, color,
                        true);
                if (selected)
                    g.outline(getX(), getY(), getWidth(), getHeight(), YzuiTheme.primary());
            }
        };
        cell.setTooltip(Tooltip.create(type.getDescription().copy().append("\n" + EntityType.getKey(type))
                .append("\n").append(MapTexts.text("radar_hint"))));
        return cell;
    }

    private void refreshSelection() {
        clear.active = view.active = MapMobRadar.selected() != null;
        search.setTooltip(
                Tooltip.create(MapTexts.text(MapMobRadar.serverSearch() ? "radar_hint" : "radar_local_only")));
    }

    @Override
    public void tick() {
        if (dirty)
            refreshGrid();
        if (++ticks % 10 == 0)
            refreshSelection();
    }

    @Override
    protected void content(GuiGraphicsExtractor g, int mx, int my, float delta) {
        label(g, MapTexts.text(MapMobRadar.serverSearch() ? "radar_range" : "radar_local_range", MapMobRadar.radius(),
                matches.size()), panelX + 12, panelY + 67, panelWidth - 24);
        var selected = MapMobRadar.selected();
        var status = selected == null ? MapTexts.text("radar_hint")
                : MapMobRadar.waiting() ? MapTexts.text("radar_waiting", selected.getDescription())
                        : MapTexts.text("radar_selected", selected.getDescription());
        label(g, status, panelX + 12, footer - 17, panelWidth - 24);
        if (gridHeight == 0) return;
        int offset = positionCells();
        g.enableScissor(panelX + 12, gridTop, panelX + panelWidth - 12, gridTop + gridHeight);
        try {
            if (matches.isEmpty()) {
                YzuiTheme.wrapped(g, font, MapTexts.text("radar_empty"), panelX + 12, gridTop + 4, panelWidth - 24, 2,
                        YzuiTheme.textMuted());
            } else {
                YzuiPageWindow.drawList(g, 0, gridHeight, offset, maxScroll(), () -> {
                    for (var cell : visible) cell.extractRenderState(g, mx, my, delta);
                });
            }
        } finally {
            g.disableScissor();
        }
        scrollbar.draw(g, panelX, panelX + panelWidth - 5, gridTop, gridHeight, gridHeight, contentHeight,
                offset, mx, my, 1f);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!isMouseOver(x, y))
            return false;
        if (y >= gridTop && y < gridTop + gridHeight && !scrollbar.dragging())
            scroll.by(-vertical * ROW_STEP / 2, maxScroll());
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean actual) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && scrollbar.beginDrag(event.x(), event.y(),
                panelX + panelWidth - 5, gridTop, gridHeight, gridHeight, contentHeight, scroll.position())) {
            scroll.jump(scrollbar.draggedTo(event.y()) * maxScroll());
            return true;
        }
        return super.mouseClicked(event, actual);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrollbar.dragging() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            scroll.jump(scrollbar.draggedTo(event.y()) * maxScroll());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && scrollbar.release()) return true;
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (super.keyPressed(event)) return true;
        if (gridHeight == 0 || maxScroll() == 0) return false;
        switch (event.key()) {
            case InputConstants.KEY_PAGEUP -> scroll.by(-gridHeight, maxScroll());
            case InputConstants.KEY_PAGEDOWN -> scroll.by(gridHeight, maxScroll());
            default -> { return false; }
        }
        return true;
    }
}
