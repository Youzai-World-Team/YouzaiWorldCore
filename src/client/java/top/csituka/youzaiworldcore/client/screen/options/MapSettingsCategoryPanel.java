package top.csituka.youzaiworldcore.client.screen.options;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.map.MapOverlayPanel;
import top.csituka.youzaiworldcore.client.screen.map.YzWorldMapScreen;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;

/** 地图侧栏内的分类页。与设置中心共用设置项、搜索、滚动、数值校验和下拉控件。 */
@SuppressWarnings("null")
public final class MapSettingsCategoryPanel extends MapOverlayPanel {
    public enum Category { APPEARANCE, INFORMATION, MOBS, TERRAIN, NAVIGATION }

    private final SettingsDetails.MapGroup group;
    private SettingsList list;
    private YzuiSearchBox search;
    private List<AbstractWidget> controls = List.of();

    /** 分类在当前地图上打开，地图仍是 HUD 布局编辑器的返回目标。 */
    public MapSettingsCategoryPanel(YzWorldMapScreen owner, Category category) {
        super(owner, "map_" + category.name().toLowerCase(Locale.ROOT), MdiIcon.SETTINGS, 360);
        group = SettingsDetails.MapGroup.valueOf(category.name());
    }

    @Override protected void init() {
        String query = search == null ? "" : search.getValue();
        double scroll = list == null ? 0 : list.scrollAmount();
        leave();
        super.init();
        var rows = new ArrayList<SettingsList.Row>();
        SettingsDetails.map(rows, owner, group);
        rows.removeIf(row -> row.heading);
        controls = rows.stream().flatMap(row -> row.widgets.stream()).toList();
        var label = YzuiOptionsScreen.text("search");
        search = addRenderableWidget(new YzuiSearchBox(font, panelX + 12, 38, panelWidth - 24, 22, label));
        search.setHint(label);
        search.setMaxLength(128);
        search.setValue(query);
        list = addRenderableWidget(new SettingsList(panelX + 10, 68, panelWidth - 12, Math.max(32, panelHeight - 110)));
        list.setRows(rows, query);
        list.setScrollAmount(scroll);
        search.setResponder(list::filter);
        button(panelX + panelWidth - 112, panelHeight - 32, 100, Component.translatable("gui.done"), this::onClose)
                .setStyle(YzuiTheme.ButtonStyle.FILLED);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        super.extractRenderState(g, mx, my, tick);
        if (list.children().isEmpty()) {
            YzuiTheme.label(g, font, YzuiOptionsScreen.text("empty"), panelX + 12, 86,
                    panelWidth - 24, YzuiTheme.textMuted(), true);
        }
        list.renderPopups(g, mx, my, tick);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean actual) {
        return list.popupClicked(event, actual) || super.mouseClicked(event, actual);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (list.popupKeyPressed(event)) return true;
        if (event.isEscape() && !search.getValue().isEmpty()) {
            search.setValue("");
            return true;
        }
        return super.keyPressed(event);
    }

    @Override protected void leave() {
        if (list != null) list.closePopups();
        SettingsDetails.commitNumbers(controls);
    }
}
