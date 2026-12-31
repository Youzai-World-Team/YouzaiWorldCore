package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.NonNull;

import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * YZUI 箱类容器：普通箱子、大箱子、末影箱、木桶及铜箱子。
 * 使用官网薄荷色 MD3 卡片、统一槽位状态与容器物品图标。
 * 槽位坐标、点击分发、快捷移动和容器类型判定沿用既有实现。
 */
@SuppressWarnings({ "null", "unused" })
public class YzuContainerScreen extends AbstractContainerScreen<ChestMenu> {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("YzuContainerScreen");

    // ========== YZUI 统一设计常量 ==========

    private static final int SLOT_SIZE = 16;

    private static int labelColor() { return YzuiTheme.text(); }

    private final int containerRows;
    private final Kind kind;

    public YzuContainerScreen(ChestMenu menu, Inventory playerInventory, Component title) {
        // 沿用原版 ContainerScreen 的面板尺寸：176 × (114 + rows*18)
        super(menu, playerInventory, title, 176, 114 + menu.getRowCount() * 18);
        this.containerRows = menu.getRowCount();
        this.kind = Kind.resolve(menu, title);
        DebugLogger.CLIENT.debug("YzuContainerScreen", "创建 YZUI 容器屏幕: kind={} rows={} title={} menuType={}", kind, containerRows, title.getString(), menu.getType());
    }

    @Override
    protected void init() {
        this.leftPos = (this.width - this.imageWidth) / 2;
        this.topPos = (this.height - this.imageHeight) / 2;
        super.init();
        addRenderableWidget(YzuiWorkstationStyle.panelCloseButton(
                leftPos, panelTop(), imageWidth, this::onClose));
        LOGGER.debug("YzuContainerScreen.init() — kind={} rows={} leftPos={} topPos={} image={}x{} title={}",
                kind, containerRows, this.leftPos, this.topPos, this.imageWidth, this.imageHeight,
                this.title.getString());
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // 面板、标题、背包标签在 super 之前绘制；关闭按钮由控件系统处理
        drawMainPanel(g);
        YzuiWorkstationStyle.drawTitle(g, font, title, kind.icon, leftPos, panelTop(), imageWidth);
        drawInventoryLabel(g);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractBackground(@NonNull GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY,
            float partialTick) {
        // 背景由共用屏幕入口在内容变换之前绘制，避免重复模糊与叠加遮罩。
    }

    @Override
    protected void extractSlots(@NonNull GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
        drawSlotBackgrounds(guiGraphics, mouseX, mouseY);
        super.extractSlots(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void extractLabels(@NonNull GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
        // no-op — 标题由共用容器标题栏绘制（替换原版深灰文字）
    }

    // ========== YZUI 面板绘制 ==========

    private int panelTop() {
        return topPos - YzuiWorkstationStyle.COMPACT_EXTENSION;
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return YzuiWorkstationStyle.hasClickedOutside(mouseX, mouseY, left, top, imageWidth, imageHeight,
                YzuiWorkstationStyle.COMPACT_EXTENSION);
    }

    private void drawMainPanel(GuiGraphicsExtractor g) {
        YzuiTheme.card(g, leftPos, panelTop(), imageWidth, imageHeight + YzuiWorkstationStyle.COMPACT_EXTENSION);
    }

    /** 玩家背包区域标签（沿用原版标签坐标 imageHeight-94，仅改 YZUI 配色，无阴影）。 */
    private void drawInventoryLabel(GuiGraphicsExtractor g) {
        g.text(this.font, this.playerInventoryTitle,
                this.leftPos + 8, this.topPos + this.imageHeight - 94, labelColor(), false);
    }

    /** 槽位背景：每个活动槽绘制类型色圆角矩形，悬浮提亮（与 YzuInventoryScreen 同款）。 */
    private void drawSlotBackgrounds(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (Slot slot : this.menu.slots) {
            if (!slot.isActive())
                continue;
            boolean hovered = mouseX >= this.leftPos + slot.x && mouseX < this.leftPos + slot.x + SLOT_SIZE
                    && mouseY >= this.topPos + slot.y && mouseY < this.topPos + slot.y + SLOT_SIZE;
            YzuiTheme.drawSlot(g, slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, 0, hovered);
        }
    }

    // ========== 容器类型 ==========

    /**
     * YZUI 容器类型。各容器共享统一的 YZUI 设计语言，仅通过
     * 容器图标与类型区分，所有颜色即时读取当前 MD3 主题。
     */
    public enum Kind {
        /** 普通箱子（含陷阱箱）：3×9，中性灰强调 */
        CHEST("container.chest", Items.CHEST),
        /** 大箱子（双格）：6×9，暗金强调 */
        DOUBLE_CHEST("container.chestDouble", Items.CHEST),
        /** 末影箱：3×9，暗紫强调 */
        ENDER_CHEST("container.enderchest", Items.ENDER_CHEST),
        /** 木桶：3×9，深木强调 */
        BARREL("container.barrel", Items.BARREL),
        /** 铜箱子（含锈蚀/涂蜡变体，26.2 新增）：3×9，铜橙强调 */
        COPPER_CHEST("block.minecraft.copper_chest", copperChestIcon());

        /** 原版翻译键（仅用于日志/定位） */
        private final String langKey;
        private final ItemStack icon;

        Kind(String langKey, Item icon) {
            this.langKey = langKey;
            this.icon = new ItemStack(icon);
        }

        public String getLangKey() {
            return langKey;
        }

        /** 铜箱子图标：取 WeatheringCopperCollection 中未氧化（UNAFFECTED）形态的物品。 */
        private static Item copperChestIcon() {
            return Items.COPPER_CHEST.asList().getFirst();
        }

        /**
         * 依据菜单与标题解析容器类型。
         * <p>
         * <b>不能</b>使用 {@code menu.getContainer()} 区分方块：客户端创建菜单时
         * （{@code MenuType.create}）走无容器工厂，容器恒为客户端新建的
         * {@code SimpleContainer}，方块实体信息不可达。类型识别改为服务端下发的
         * <b>标题翻译键</b>：
         * <ol>
         * <li>行数 ≥ 6（GENERIC_9x6）→ 大箱子（双格）；</li>
         * <li>{@code container.enderchest} → 末影箱；</li>
         * <li>{@code container.barrel} → 木桶；</li>
         * <li>{@code block.minecraft.*copper_chest} → 铜箱子（服务端
         *     {@code ChestBlockEntityCopperTitleMixin} 已将标题修正为方块名称）；</li>
         * <li>其余（{@code container.chest} / 自定义命名）→ 普通箱子。</li>
         * </ol>
         */
        static Kind resolve(ChestMenu menu, Component title) {
            if (menu.getRowCount() >= 6)
                return DOUBLE_CHEST;
            if (title.getContents() instanceof TranslatableContents tc) {
                String key = tc.getKey();
                if ("container.enderchest".equals(key))
                    return ENDER_CHEST;
                if ("container.barrel".equals(key))
                    return BARREL;
                if (key.startsWith("block.minecraft.") && key.endsWith("copper_chest"))
                    return COPPER_CHEST;
            }
            return CHEST;
        }

        @Override
        public String toString() {
            return name();
        }
    }
}
