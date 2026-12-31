package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiCloseButton;

/** 工作方块共用的主题外壳；原版菜单、预览及点击坐标保持一致。 */
@SuppressWarnings("null")
public enum YzuiWorkstationStyle {
    ENCHANTMENT(Items.ENCHANTING_TABLE, -1),
    LOOM(Items.LOOM, 3),
    CARTOGRAPHY(Items.CARTOGRAPHY_TABLE, 2),
    STONECUTTER(Items.STONECUTTER, 1),
    GRINDSTONE(Items.GRINDSTONE, 2),
    BEACON(Items.BEACON, 0),
    HOPPER(Items.HOPPER, -1, 0),
    DISPENSER(Items.DISPENSER, -1, 0),
    DROPPER(Items.DROPPER, -1, 0),
    CRAFTER(Items.CRAFTER, 45, 0);

    /** 标题栏向原版内容区上方延伸，避免遮住附魔选项、图案及地图预览。 */
    public static final int HEADER_HEIGHT = 20;
    /** 关闭按钮的圆心与卡片右上角圆心重合。 */
    public static final int CLOSE_SIZE = 14;
    public static final int CLOSE_INSET = YzuiTheme.CARD_RADIUS - CLOSE_SIZE / 2;
    /** 箱子首排和铁砧输入框从第 18 行开始，标题栏上扩，按钮下方留 2 个单位。 */
    public static final int COMPACT_EXTENSION = CLOSE_INSET + CLOSE_SIZE + 2 - 18;
    private final YzuiScrollSprites scrollbar = new YzuiScrollSprites();
    private final ItemStack icon;
    private final int accentSlot;
    private final int headerExtension;

    YzuiWorkstationStyle(Item item, int accentSlot) {
        this(item, accentSlot, HEADER_HEIGHT);
    }

    YzuiWorkstationStyle(Item item, int accentSlot, int headerExtension) {
        this.icon = new ItemStack(item);
        this.accentSlot = accentSlot;
        this.headerExtension = headerExtension;
    }

    /** 为使用外置标题栏的工作方块创建关闭控件。 */
    public static YzuiCloseButton closeButton(int left, int top, int width, Runnable close) {
        return panelCloseButton(left, top - HEADER_HEIGHT, width, close);
    }

    /** 以卡片顶边为基准放置关闭控件。 */
    public static YzuiCloseButton panelCloseButton(int left, int panelTop, int width, Runnable close) {
        return new YzuiCloseButton(left + width - CLOSE_INSET - CLOSE_SIZE,
                panelTop + CLOSE_INSET, CLOSE_SIZE, close);
    }

    /** 配方书或酿造指南改变面板位置时，关闭按钮跟随卡片右上角。 */
    public static void positionCloseButton(YzuiCloseButton button, int left, int panelTop, int width) {
        button.setPosition(left + width - CLOSE_INSET - CLOSE_SIZE, panelTop + CLOSE_INSET);
    }

    /** 扩展可点击的面板范围，点击标题空白处时不会把光标物品丢到界面外。 */
    public static boolean hasClickedOutside(double mouseX, double mouseY, int left, int top,
            int width, int height) {
        return hasClickedOutside(mouseX, mouseY, left, top, width, height, HEADER_HEIGHT);
    }

    /** 标题栏只向上扩展，保留菜单底边和所有槽位的原版坐标。 */
    public static boolean hasClickedOutside(double mouseX, double mouseY, int left, int top,
            int width, int height, int extension) {
        return mouseX < left || mouseY < top - extension
                || mouseX >= left + width || mouseY >= top + height;
    }

    /** 绘制卡片、标题、槽位和操作图示，随后由原版绘制动态内容。 */
    public void drawBackground(GuiGraphicsExtractor g, Font font, Component title, AbstractContainerMenu menu,
            int left, int top, int width, int height, int mouseX, int mouseY) {
        int panelTop = top - headerExtension;
        YzuiTheme.card(g, left, panelTop, width, height + headerExtension);
        drawTitle(g, font, title, icon, left, panelTop, width);
        drawAreas(g, left, top, menu);
        if (this == LOOM || this == STONECUTTER)
            scrollbar.track(left + (this == LOOM ? 60 : 52), left + 119, top + (this == LOOM ? 13 : 15),
                    12, 56, mouseX, mouseY);
        for (int index = 0; index < menu.slots.size(); index++) {
            Slot slot = menu.slots.get(index);
            if (!slot.isActive()) continue;
            int x = left + slot.x, y = top + slot.y;
            boolean hovered = mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
            YzuiTheme.drawSlot(g, x, y, 16, 16, YzuiTheme.SLOT_RADIUS, hovered,
                    index == accentSlot ? YzuiTheme.SlotStyle.ACCENT : YzuiTheme.SlotStyle.NORMAL);
        }
    }

    /** 背包标签按内容留出空间：制图台避开地图，信标避开付款确认按钮。 */
    public void drawInventoryLabel(GuiGraphicsExtractor g, Font font, Component title, int x, int y, int width) {
        int available = this == CARTOGRAPHY ? 55 : this == BEACON ? 120 : width - x - 8;
        YzuiTheme.label(g, font, title, x, y, available, YzuiTheme.text(), false);
    }

    /** 统一容器标题，保留物品图标与右侧的关闭区域。 */
    public static void drawTitle(GuiGraphicsExtractor g, Font font, Component title, ItemStack icon,
            int left, int panelTop, int width) {
        int x = left + 8, y = panelTop + YzuiTheme.CARD_RADIUS - 6;
        RoundedRect.fill(g, x, y, 12, 12, 3, YzuiTheme.slot());
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, y);
            g.pose().scale(0.75f, 0.75f);
            g.item(icon, 0, 0, 0);
        } finally {
            g.pose().popMatrix();
        }
        int textX = x + 16;
        int available = width - 24 - CLOSE_INSET - CLOSE_SIZE - 4;
        YzuiTheme.label(g, font, title, textX, y + 1, available, YzuiTheme.primary(), false);
    }

    private void drawAreas(GuiGraphicsExtractor g, int left, int top, AbstractContainerMenu menu) {
        switch (this) {
            case ENCHANTMENT -> area(g, left + 12, top + 12, 42, 35);
            case LOOM -> {
                area(g, left + 8, top + 20, 44, 45);
                area(g, left + 60, top + 13, 56, 56);
                area(g, left + 139, top + 6, 24, 44);
            }
            case CARTOGRAPHY -> {
                plus(g, left + 21, top + 41);
                arrow(g, left + 38, top + 35, 22);
            }
            case STONECUTTER -> {
                area(g, left + 52, top + 14, 64, 54);
            }
            case GRINDSTONE -> {
                area(g, left + 45, top + 15, 34, 56);
                arrow(g, left + 95, top + 35, 22);
            }
            case BEACON -> {
                area(g, left + 8, top + 5, 106, 94);
                area(g, left + 122, top + 5, 100, 94);
                int levels = menu instanceof BeaconMenu beacon ? beacon.getLevels() : 0;
                for (int tier = 1; tier <= 3; tier++) {
                    beaconPyramid(g, left + 27, top + 39 + (tier - 1) * 25, tier, levels >= tier);
                }
                beaconPyramid(g, left + 167, top + 43, 4, levels >= 4);
            }
            case HOPPER, DISPENSER, DROPPER, CRAFTER -> {
                // 容器槽位及合成器红石指示由各自的渲染流程绘制。
            }
        }
    }

    private static void area(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        RoundedRect.fill(g, x, y, w, h, 4, YzuiTheme.surfaceLow());
    }

    /** 金字塔随信标层级增大；是否解锁仍取自原版菜单。 */
    private static void beaconPyramid(GuiGraphicsExtractor g, int centerX, int bottom, int tier, boolean unlocked) {
        int size = 8 + tier * 2;
        MdiIcon.BEACON.render(g, centerX - size / 2, bottom - size, size,
                unlocked ? YzuiTheme.primary() : YzuiTheme.outlineVariant());
    }

    /** 输入槽之间的加号。 */
    public static void plus(GuiGraphicsExtractor g, int x, int y) {
        MdiIcon.PLUS.renderAt(g, x, y, 12, 0, YzuiTheme.textMuted());
    }

    /** 同一位置显示合成方向或无效配方标记。 */
    public static void output(GuiGraphicsExtractor g, int cx, int cy, boolean error) {
        (error ? MdiIcon.CLOSE : MdiIcon.ARROW_RIGHT).renderAt(g, cx, cy, 12, 0,
                error ? YzuiTheme.error() : YzuiTheme.textMuted());
    }

    private static void arrow(GuiGraphicsExtractor g, int x, int y, int width) {
        MdiIcon.ARROW_RIGHT.renderCentered(g, x, y - 4, width, 20, YzuiTheme.textMuted());
    }

    /** 绘制有主题样式的控件，其他图标继续使用原版资源。 */
    public static boolean drawSprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        if (!sprite.getNamespace().equals("minecraft")) return false;
        String path = sprite.getPath();
        switch (path) {
            case "container/loom/scroller", "container/stonecutter/scroller",
                    "container/loom/scroller_disabled", "container/stonecutter/scroller_disabled" -> {
                if (!path.endsWith("_disabled"))
                    (path.equals("container/loom/scroller") ? LOOM : STONECUTTER).scrollbar.handle(g, x, y, w, h);
            }
            case "container/loom/pattern", "container/loom/pattern_selected", "container/loom/pattern_highlighted",
                    "container/stonecutter/recipe", "container/stonecutter/recipe_selected",
                    "container/stonecutter/recipe_highlighted", "container/enchanting_table/enchantment_slot",
                    "container/enchanting_table/enchantment_slot_highlighted",
                    "container/enchanting_table/enchantment_slot_disabled" -> {
                boolean selected = path.endsWith("_selected"), hovered = path.endsWith("_highlighted");
                boolean disabled = path.endsWith("_disabled");
                if (YzuiTheme.light() && !disabled) {
                    YzuiTheme.drawSlot(g, x + 1, y + 1, w - 2, h - 2, 3, hovered,
                            selected ? YzuiTheme.SlotStyle.ACCENT : YzuiTheme.SlotStyle.NORMAL);
                    break;
                }
                int color = selected ? YzuiTheme.primaryContainer() : hovered ? YzuiTheme.slotHover()
                        : disabled ? YzuiTheme.surfaceLow() : YzuiTheme.slot();
                RoundedRect.fill(g, x + 1, y + 1, w - 2, h - 2, 3, color);
                YzuiTheme.border(g, x + 1, y + 1, w - 2, h - 2, 3,
                        selected || hovered ? YzuiTheme.primary() : YzuiTheme.outlineVariant());
            }
            case "container/cartography_table/map", "container/cartography_table/scaled_map" -> {
                mapFrame(g, x, y, w, h);
                if (path.endsWith("/scaled_map")) {
                    YzuiTheme.border(g, x + 17, y + 17, 32, 32, 2, YzuiTheme.outline());
                }
            }
            case "container/cartography_table/duplicated_map" -> {
                // 原版的 50×66 sprite 在上、下两处绘制；实际地图框只有 50×50。
                mapFrame(g, x, y, w, w);
            }
            case "container/crafter/disabled_slot" -> MdiIcon.CLOSE.renderCentered(g, x, y, w, h, YzuiTheme.textMuted());
            case "container/crafter/unpowered_redstone", "container/crafter/powered_redstone" ->
                MdiIcon.ARROW_RIGHT.renderCentered(g, x, y, w, h,
                        path.endsWith("/powered_redstone") ? YzuiTheme.error() : YzuiTheme.textMuted());
            default -> { return false; }
        }
        return true;
    }

    private static void mapFrame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        RoundedRect.fill(g, x, y, w, h, 4, YzuiTheme.surfaceHigh());
        YzuiTheme.border(g, x, y, w, h, 4, YzuiTheme.outlineVariant());
    }
}
