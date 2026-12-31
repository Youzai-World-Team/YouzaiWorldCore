package top.csituka.youzaiworldcore.client.screen.stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 物品页固定六列表头，按原始计数排序，展示值保留原版格式。 */
@SuppressWarnings("null")
final class ItemStatsList extends StatsList {
    private static final List<StatType<Item>> ITEM_TYPES = List.of(Stats.ITEM_BROKEN, Stats.ITEM_CRAFTED,
            Stats.ITEM_USED, Stats.ITEM_PICKED_UP, Stats.ITEM_DROPPED);
    private static final List<MdiIcon> ICONS = List.of(MdiIcon.of("pickaxe"), MdiIcon.of("cube-off-outline"),
            MdiIcon.of("hammer-screwdriver"), MdiIcon.of("gesture-tap"), MdiIcon.of("tray-arrow-down"), MdiIcon.of("tray-arrow-up"));
    private static final Component NONE = Component.translatable("stats.none");
    private static final Component ZERO = Component.literal("0");
    private static final int HEADER = 28;
    private final List<TransparentButton> headers = new ArrayList<>();
    private final List<ItemRow> rows = new ArrayList<>();
    private int column = -1;
    private boolean descending;

    ItemStatsList() {
        super("stat.itemsButton", 30);
        for (int i = 0; i <= ITEM_TYPES.size(); i++) {
            int index = i;
            Component label = i == 0 ? Stats.BLOCK_MINED.getDisplayName() : ITEM_TYPES.get(i - 1).getDisplayName();
            headers.add(new TransparentButton(0, 0, 1, 24, label, () -> sortColumn(index))
                    .setIcon(ICONS.get(i)).setStyle(YzuiTheme.ButtonStyle.TEXT));
        }
    }

    @Override List<TransparentButton> headers() { return headers; }
    @Override List<ItemRow> rows() { return rows; }

    @Override
    void read(StatsCounter counter) {
        var items = new HashSet<Item>();
        for (var item : BuiltInRegistries.ITEM) {
            for (var type : ITEM_TYPES) {
                if (counter.getValue(type, item) > 0) {
                    items.add(item);
                    break;
                }
            }
        }
        for (var block : BuiltInRegistries.BLOCK) {
            if (counter.getValue(Stats.BLOCK_MINED, block) > 0) items.add(block.asItem());
        }
        items.remove(Items.AIR);
        rows.clear();
        for (var item : items) rows.add(new ItemRow(item, counter));
        sortRows();
    }

    private void sortColumn(int index) {
        if (column != index) {
            column = index;
            descending = true;
        } else if (descending) {
            descending = false;
        } else {
            column = -1;
        }
        for (int i = 0; i < headers.size(); i++)
            headers.get(i).setStyle(i == column ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT);
        sortRows();
        rebuild(0);
    }

    private void sortRows() {
        Comparator<ItemRow> order = Comparator.comparingInt(row -> row.itemId);
        if (column >= 0) {
            order = Comparator.<ItemRow>comparingInt(row -> row.counts[column]).thenComparing(order);
            if (descending) order = order.reversed();
        }
        rows.sort(order);
    }

    // 左侧三分之一放图标和名称，其余区域按边界均分，避免非整除宽度下表头与数值错位。
    private int edge(int index) {
        int nameWidth = getRowWidth() / 3;
        return getRowLeft() + nameWidth + (getRowWidth() - nameWidth) * index / headers.size();
    }

    @Override
    void layout(int x, int y, int width, int height, YzuiPageWindow window) {
        super.layout(x, y + HEADER, width, height - HEADER, window);
        for (int i = 0; i < headers.size(); i++)
            headers.get(i).setRectangle(edge(i + 1) - edge(i) - 2, 24, edge(i) + 1, y);
    }

    @Override
    void drawHeader(GuiGraphicsExtractor g, int mx, int my, float tick) {
        YzuiTheme.label(g, minecraft.font, title(), getRowLeft() + 10, getY() - HEADER + 8,
                getRowWidth() / 3 - 20, YzuiTheme.textMuted(), false);
        for (var header : headers) header.extractRenderState(g, mx, my, tick);
        if (column >= 0) {
            var button = headers.get(column);
            var arrow = descending ? MdiIcon.ARROW_DOWN : MdiIcon.ARROW_UP;
            arrow.render(g, button.getRight() - 15, button.getY() + 7, 10, YzuiTheme.onPrimaryContainer());
        }
    }

    /** 非方块物品的挖掘数不可用，按原版规则排在零值之前。 */
    private final class ItemRow extends Row {
        private final int itemId;
        private final ItemStack stack;
        private final int[] counts = new int[headers.size()];
        private final Component[] values = new Component[headers.size()];

        ItemRow(Item item, StatsCounter counter) {
            ItemStack stack = item.getDefaultInstance();
            super(stack.getHoverName());
            this.stack = stack;
            itemId = Item.getId(item);
            if (item instanceof BlockItem blockItem) {
                readValue(0, Stats.BLOCK_MINED, blockItem.getBlock(), counter);
            } else {
                counts[0] = -1;
                values[0] = NONE;
            }
            for (int i = 0; i < ITEM_TYPES.size(); i++) readValue(i + 1, ITEM_TYPES.get(i), item, counter);
        }

        private <T> void readValue(int index, StatType<T> type, T key, StatsCounter counter) {
            // StatType.get 会向全局表登记新统计，浏览列表时跳过从未出现的物品与列组合。
            if (!type.contains(key)) {
                values[index] = ZERO;
                return;
            }
            var stat = type.get(key);
            counts[index] = counter.getValue(stat);
            values[index] = Component.literal(stat.format(counts[index]));
        }

        @Override
        public Component getNarration() {
            var lines = new Component[1 + values.length];
            lines[0] = name;
            for (int i = 0; i < values.length; i++)
                lines[i + 1] = CommonComponents.joinForNarration(headers.get(i).getMessage(), values[i]);
            return CommonComponents.joinForNarration(lines);
        }

        @Override
        void drawRow(GuiGraphicsExtractor g, int mx, int my, boolean hovered) {
            var font = minecraft.font;
            int y = getY() + (getHeight() - font.lineHeight) / 2;
            g.item(stack, getX() + 8, getY() + (getHeight() - 16) / 2);
            YzuiTheme.label(g, font, name, getX() + 30, y, edge(0) - getX() - 34, YzuiTheme.text(), false);
            if (hovered && mx < edge(0)) g.setTooltipForNextFrame(font, stack, mx, my);
            for (int i = 0; i < values.length; i++) {
                int left = edge(i), right = edge(i + 1);
                int color = counts[i] <= 0 ? YzuiTheme.textMuted() : i == column ? YzuiTheme.pageAccent() : YzuiTheme.text();
                YzuiTheme.label(g, font, values[i], left + 2, y, right - left - 4, color, true);
                if (hovered && mx >= left && mx < right)
                    g.setComponentTooltipForNextFrame(font, List.of(headers.get(i).getMessage(), values[i]), mx, my);
            }
        }
    }
}
