package top.csituka.youzaiworldcore.client.screen.map;

import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.screen.options.MapSettingsCategoryPanel;
import top.csituka.youzaiworldcore.client.screen.options.MapSettingsCategoryPanel.Category;

/** 地图高级设置的二级目录。返回设置首页时保留其滚动位置。 */
@SuppressWarnings("null")
final class MapAdvancedSettingsPanel extends MapOverlayPanel {
    MapAdvancedSettingsPanel(YzWorldMapScreen owner) {
        super(owner, "more_settings", MdiIcon.SETTINGS, WIDE);
    }

    @Override protected void init() {
        super.init();
        int x = panelX + 12, w = panelWidth - 24, footer = panelHeight - 34;
        button(x, 42, w, MapTexts.text("map_terrain"), () -> openChild(new MapSettingsCategoryPanel(owner, Category.TERRAIN)))
                .setTrailingIcon(MdiIcon.CHEVRON_RIGHT);
        button(x, 70, w, MapTexts.text("map_navigation"), () -> openChild(new MapSettingsCategoryPanel(owner, Category.NAVIGATION)))
                .setTrailingIcon(MdiIcon.CHEVRON_RIGHT);
        int half = (w - 6) / 2;
        button(x, footer, half, MapTexts.text("reset_display"), MapSettings::writeDefaults);
        button(x + half + 6, footer, half, Component.translatable("gui.done"), this::onClose);
    }
}
