package top.csituka.youzaiworldcore.client.screen.map;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.screen.options.MapSettingsCategoryPanel;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
import top.csituka.youzaiworldcore.util.DebugLogger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 日常地图设置只保留十个入口；外观、信息和生物分类分别在小菜单调整。 */
@SuppressWarnings("null")
final class MapSettingsPanel extends MapPanel {
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private enum Entry {
        MINIMAP(MapSettings.Toggle.MINIMAP), APPEARANCE("map_appearance"), INFORMATION("map_information"),
        MARKERS("marker_display"), WAYPOINTS(MapSettings.Toggle.WAYPOINTS), ANCHORS(MapSettings.Toggle.ANCHORS),
        PLAYERS(MapSettings.Toggle.RADAR_PLAYERS), MOBS("map_mobs"), NAVIGATION(MapSettings.Toggle.WAYPOINT_HUD),
        REMEMBER(MapSettings.Toggle.REMEMBER_VIEW);
        final MapSettings.Toggle toggle;
        final String key;
        Entry(MapSettings.Toggle toggle) { this.toggle = toggle; key = "option." + toggle.key(); }
        Entry(String key) { this.key = key; toggle = null; }
    }
    private final YzuiScroll listScroll = new YzuiScroll();
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private final List<AbstractWidget> rows = new ArrayList<>();
    private int panelX, panelWidth, panelHeight, visibleRows, listTop, listBottom;
    MapSettingsPanel(YzWorldMapScreen owner) { super(owner, STANDARD); }


    @Override protected void init() {
        panelX = getRectangle().left(); panelWidth = getRectangle().width(); panelHeight = getRectangle().height();
        setFocused(null); setDragging(false); widgets.clear();
        listTop = 42; listBottom = panelHeight - 74;
        visibleRows = Math.max(1, (listBottom - listTop) / 23);
        rows.clear();
        widgets.add(sheetCloseButton());
        for (var entry : Entry.values()) {
            if (entry == Entry.MARKERS) {
                var values = MapSettings.MarkerDisplay.values();
                var labels = java.util.Arrays.stream(values).map(value -> MapTexts.text("marker_display."
                        + value.name().toLowerCase(java.util.Locale.ROOT)).getString()).toList();
                rows.add(new DropdownButton(panelX + 12, listTop, panelWidth - 28, panelWidth - 28, 22,
                        MapTexts.text(entry.key), labels, MapSettings.markerDisplay().ordinal(), false,
                        selected -> MapSettings.setMarkerDisplay(values[selected]), null) {
                    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int x, int y, float tick) {
                        updateOptions(labels, MapSettings.markerDisplay().ordinal(), labels.get(MapSettings.markerDisplay().ordinal()));
                        super.extractWidgetRenderState(g, x, y, tick);
                    }
                });
                continue;
            }
            // 每行持有独立的滑块进度；开关本身不重建控件，动画可持续播完。
            var switchState = new YzuiHover();
            var control = new TransparentButton(panelX + 12, listTop, panelWidth - 28, 22,
                    MapTexts.text(entry.key), () -> activate(entry)) {
                @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
                    boolean toggle = entry.toggle != null, on = toggle && MapSettings.enabled(entry.toggle);
                    Component value = toggle ? MapTexts.text(on ? "on" : "off") : Component.empty();
                    setMessage(toggle ? MapTexts.text("setting_value", MapTexts.text(entry.key), value) : MapTexts.text(entry.key));
                    drawBackground(g, isMouseOver(mx, my) ? 1 : 0, getAlpha(), YzuiTheme.ButtonStyle.TEXT);
                    int valueWidth = toggle ? 38 : 14;
                    YzuiTheme.label(g, Minecraft.getInstance().font, MapTexts.text(entry.key), getX(), getY() + 7,
                            getWidth() - valueWidth - 6, YzuiTheme.text(), false);
                    if (toggle) {
                        YzuiControls.toggle(g, getX() + getWidth() - 19, getY() + getHeight() * 0.5f,
                                26, 16, switchState.sample(on), isMouseOver(mx, my), isFocused(), getAlpha());
                    } else MdiIcon.CHEVRON_RIGHT.renderCentered(g, getX() + getWidth() - valueWidth,
                            getY(), valueWidth, getHeight(), YzuiTheme.textMuted());
                }
            };
            if (entry.toggle != null) control.withoutRipple();
            control.setTooltip(Tooltip.create(MapTexts.text(entry.key))); rows.add(control);
        }
        widgets.addAll(rows);
        positionRows();
        button(panelX + 12, panelHeight - 34, panelWidth - 24, MapTexts.text("more_settings"),
                () -> openChild(new MapAdvancedSettingsPanel(owner)));
        DebugLogger.CLIENT.debug("MapSettings", "显示十项地图日常设置，滚动位置={}", listScroll.position());
    }
    private void positionRows() {
        listScroll.sample(rows.size() - visibleRows);
        int y = listTop - listScroll.pixels(23);
        for (var row : rows) {
            row.setY(y);
            row.visible = y + 22 > listTop && y < listTop + visibleRows * 23;
            y += 23;
        }
    }
    private void activate(Entry entry) {
        if (entry.toggle != null) { MapSettings.toggle(entry.toggle); return; }
        var category = switch (entry) {
            case APPEARANCE -> MapSettingsCategoryPanel.Category.APPEARANCE;
            case INFORMATION -> MapSettingsCategoryPanel.Category.INFORMATION;
            case MOBS -> MapSettingsCategoryPanel.Category.MOBS;
            default -> throw new IllegalStateException("地图设置入口无效");
        };
        openChild(new MapSettingsCategoryPanel(owner, category));
    }
    @Override protected void leave() {
        for (var widget : rows) if (widget instanceof DropdownButton dropdown) dropdown.closePopup();
    }
    private TransparentButton button(int x, int y, int width, Component label, Runnable action) {
        var widget = new TransparentButton(x, y, width, 22, label, action); widgets.add(widget); return widget;
    }
    @Override public List<? extends GuiEventListener> children() { return widgets; }
    @Override public NarrationPriority narrationPriority() { return getFocused() == null ? NarrationPriority.NONE : NarrationPriority.FOCUSED; }
    @Override public void updateNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, MapTexts.text("settings"));
        if (getFocused() instanceof NarratableEntry entry) entry.updateNarration(output.nest());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.nextStratum();
        if (listScroll.moving()) positionRows();
        sheetHeader(g, MdiIcon.SETTINGS, MapTexts.text("settings"), 0, listScroll.position() > 0);
        var font = Minecraft.getInstance().font;
        YzuiTheme.wrapped(g, font, MapTexts.text("quick_settings_hint"), panelX + 12, panelHeight - 63, panelWidth - 24, 2, YzuiTheme.textMuted());
        if (rows.size() > visibleRows) {
            scrollbar.draw(g, panelX, panelX + panelWidth - 5, listTop, listBottom - listTop,
                    visibleRows, rows.size(), listScroll.position(), mx, my, 1f);
        }
        for (var widget : widgets) if (!rows.contains(widget)) widget.extractRenderState(g, mx, my, delta);
        int end = Math.min(listBottom, listTop + visibleRows * 23);
        g.enableScissor(panelX, listTop, panelX + panelWidth, end);
        for (var row : rows) if (row.visible) row.extractRenderState(g, mx, my >= listTop && my < end ? my : -10000, delta);
        g.disableScissor();
        for (var widget : widgets) if (widget instanceof DropdownButton dropdown) {
            dropdown.renderPopup(g, mx, my, delta, listTop, listBottom, 0);
        }
    }
    /** 裁剪外只命中固定控件，滚出正文的半行不能抢走标题栏和页脚点击。 */
    @Override public Optional<GuiEventListener> getChildAt(double mx, double my) {
        if (my >= listTop && my < Math.min(listBottom, listTop + visibleRows * 23)) return super.getChildAt(mx, my);
        for (var widget : widgets) {
            if (widget.visible && !rows.contains(widget) && widget.isMouseOver(mx, my)) return Optional.of(widget);
        }
        return Optional.empty();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean actual) {
        for (var widget : widgets) if (widget instanceof DropdownButton dropdown && dropdown.isOpen()) {
            if (dropdown.isMouseOver(event.x(), event.y())) return dropdown.mouseClicked(event, actual);
            dropdown.closePopup();
        }
        if (!isMouseOver(event.x(), event.y())) return false;
        listScroll.jump(listScroll.position());
        super.mouseClicked(event, actual); return true;
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        for (var widget : widgets) if (widget instanceof DropdownButton dropdown && dropdown.isOpen()) {
            if (dropdown.mouseScrolled(x, y, horizontal, vertical)) return true;
            dropdown.closePopup();
        }
        if (vertical == 0 || x < panelX || x >= panelX + panelWidth || y < listTop || y >= listBottom) return false;
        listScroll.rows(vertical, rows.size() - visibleRows);
        positionRows();
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        for (var widget : widgets) if (widget instanceof DropdownButton dropdown && dropdown.isOpen() && dropdown.keyPressed(event)) return true;
        if (event.key() == InputConstants.KEY_ESCAPE) { owner.closePanel(this); return true; }
        return super.keyPressed(event);
    }
}
