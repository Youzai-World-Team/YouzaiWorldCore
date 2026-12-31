package top.csituka.youzaiworldcore.client.screen.stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 统计页从原版玩家计数器读取数据，收包后保留各页的筛选和滚动位置。 */
@SuppressWarnings("null")
abstract class StatsList extends MenuListPage {
    static final Component EMPTY = Component.translatable("gui.stats.none_found");

    StatsList(String titleKey, int rowHeight) {
        super(Component.translatable(titleKey), EMPTY, rowHeight);
    }

    abstract void read(StatsCounter counter);

    void reload(StatsCounter counter) {
        read(counter);
        rebuild(scrollAmount());
    }

    /** 常规统计保留零值，单位与精度由各项原版 StatFormatter 决定。 */
    static final class General extends StatsList {
        private final List<Row> rows = new ArrayList<>();

        General() { super("stat.generalButton", 28); }
        @Override boolean available() { return true; }
        @Override List<Row> rows() { return rows; }

        @Override
        void read(StatsCounter counter) {
            rows.clear();
            for (var stat : Stats.CUSTOM) {
                var name = Component.translatable("stat." + stat.getValue().toString().replace(':', '.'));
                rows.add(new GeneralRow(name, Component.literal(stat.format(counter.getValue(stat)))));
            }
            rows.sort(Comparator.comparing(row -> row.name.getString()));
        }

        private final class GeneralRow extends Row {
            private final Component value;

            GeneralRow(Component name, Component value) {
                super(name);
                this.value = value;
            }

            @Override public Component getNarration() { return CommonComponents.joinForNarration(name, value); }

            @Override
            void drawRow(GuiGraphicsExtractor g, int mx, int my, boolean hovered) {
                var font = minecraft.font;
                int y = getY() + (getHeight() - font.lineHeight) / 2;
                int valueWidth = Math.min(getWidth() / 2, font.width(value));
                int nameWidth = getWidth() - valueWidth - 32;
                YzuiTheme.label(g, font, name, getX() + 10, y, nameWidth, YzuiTheme.text(), false);
                YzuiTheme.label(g, font, value, getX() + getWidth() - 10 - valueWidth, y, valueWidth, YzuiTheme.pageAccent(), false);
                if (hovered && (font.width(name) > nameWidth || font.width(value) > valueWidth))
                    g.setComponentTooltipForNextFrame(font, List.of(name, value), mx, my);
            }
        }
    }

    /** 只列出击杀或被杀至少一次的生物，两种情况各自采用原版对应的句式。 */
    static final class Mobs extends StatsList {
        private final List<Row> rows = new ArrayList<>();

        Mobs() { super("stat.mobsButton", 48); }
        @Override List<Row> rows() { return rows; }

        @Override
        void read(StatsCounter counter) {
            rows.clear();
            for (var type : BuiltInRegistries.ENTITY_TYPE) {
                int kills = counter.getValue(Stats.ENTITY_KILLED, type);
                int deaths = counter.getValue(Stats.ENTITY_KILLED_BY, type);
                if (kills > 0 || deaths > 0) rows.add(new MobRow(type.getDescription(), kills, deaths));
            }
        }

        private final class MobRow extends Row {
            private final Component killed, killedBy;

            MobRow(Component name, int kills, int deaths) {
                super(name);
                killed = kills == 0 ? Component.translatable("stat_type.minecraft.killed.none", name)
                        : Component.translatable("stat_type.minecraft.killed", kills, name);
                killedBy = deaths == 0 ? Component.translatable("stat_type.minecraft.killed_by.none", name)
                        : Component.translatable("stat_type.minecraft.killed_by", name, deaths);
            }

            @Override public Component getNarration() { return CommonComponents.joinForNarration(killed, killedBy); }

            @Override
            void drawRow(GuiGraphicsExtractor g, int mx, int my, boolean hovered) {
                var font = minecraft.font;
                int x = getX() + 10, w = getWidth() - 20;
                YzuiTheme.label(g, font, name, x, getY() + 6, w, YzuiTheme.text(), false);
                YzuiTheme.label(g, font, killed, x, getY() + 20, w, YzuiTheme.textMuted(), false);
                YzuiTheme.label(g, font, killedBy, x, getY() + 32, w, YzuiTheme.textMuted(), false);
                if (hovered && (font.width(name) > w || font.width(killed) > w || font.width(killedBy) > w))
                    g.setComponentTooltipForNextFrame(font, List.of(name, killed, killedBy), mx, my);
            }
        }
    }
}
