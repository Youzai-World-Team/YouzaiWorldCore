package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiCloseButton;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.NonNull;

import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * YZUI 工作台屏幕（替换原版 {@code CraftingScreen}）。
 * <p>
 * 26.2 中原版工作台屏继承 {@link AbstractRecipeBookScreen}（3×3 合成 + 配方书），
 * 本类沿用同一基类，将背景纹理替换为 YZUI 白底圆角面板，并保留全部原版交互：
 * <ul>
 *   <li><b>3×3 合成</b>：合成格点击、Shift 快捷移动、双击收集、拖拽分发全继承原版；</li>
 *   <li><b>配方书</b>：{@link CraftingRecipeBookComponent} 完整保留，按钮位于
 *       面板左侧 (leftPos+5, height/2-49)（原版坐标），配方书面板/按钮/标签页
 *       的 YZUI 化由项目既有 RecipeBook 系列 Mixin 处理；</li>
 *   <li><b>合成箭头</b>：合成格与输出槽之间绘制原版交易箭头 sprite
 *       （与 {@link YzuInventoryScreen} 同款做法）；</li>
 *   <li><b>结果槽高亮</b>：输出槽底色提亮（与 {@link YzuInventoryScreen} 一致）。</li>
 * </ul>
 * <p>
 * <h3>槽位布局（沿用原版，相对面板左上角）</h3>
 * <table>
 *   <tr><th>槽位</th><th>坐标</th><th>说明</th></tr>
 *   <tr><td>结果</td><td>(124, 35)</td><td>合成结果（高亮）</td></tr>
 *   <tr><td>3×3 合成格</td><td>起点 (30, 17)</td><td>9 格，间距 18</td></tr>
 *   <tr><td>玩家背包</td><td>起点 (8, 84)</td><td>36 格</td></tr>
 * </table>
 * 面板尺寸 176×166；合成箭头 (93, 35, 20, 16)。
 * <p>
 * 标题、槽位与合成符号共用当前 YZUI 主题。
 * <p>
 * 开关机制：{@code YzuContainerScreenSwitchMixin} 在 {@code Gui.setScreen}
 * 拦截原版 {@code CraftingScreen}，仅当 {@code ClientExternalSettings.usesNewLayout()}
 * 为 {@code true} 时替换为本类。零新增纹理（纯色矩形 + 原版物品图标/sprite）。
 */
@SuppressWarnings({ "null", "unused" })
public class YzuCraftingScreen extends AbstractRecipeBookScreen<CraftingMenu> {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("YzuCraftingScreen");

    // ========== YZUI 统一设计常量（与 YzuContainerScreen 一致） ==========

    private static final int SLOT_SIZE = 16;

    private static int labelColor() { return YzuiTheme.text(); }

    private YzuiCloseButton closeButton;

    private static final ItemStack ICON = new ItemStack(Items.CRAFTING_TABLE);

    public YzuCraftingScreen(CraftingMenu menu, Inventory playerInventory, Component title) {
        super(menu, new CraftingRecipeBookComponent(menu), playerInventory, title);
        DebugLogger.CLIENT.debug("YzuCraftingScreen", "创建 YZUI 工作台屏幕: title={} menuType={}", title.getString(), menu.getType());
    }

    @Override
    protected void init() {
        this.leftPos = (this.width - this.imageWidth) / 2;
        this.topPos = (this.height - this.imageHeight) / 2;
        super.init();
        closeButton = addRenderableWidget(YzuiWorkstationStyle.panelCloseButton(
                leftPos, topPos, imageWidth, this::onClose));
        this.titleLabelX = 29;
        LOGGER.debug("YzuCraftingScreen.init() — leftPos={} topPos={} image={}x{} title={}",
                this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this.title.getString());
    }

    @Override
    protected @NonNull ScreenPosition getRecipeBookButtonPosition() {
        return new ScreenPosition(this.leftPos + 5, this.height / 2 - 49);
    }

    /** 配方书开关会移动主面板，关闭按钮同步跟随。 */
    @Override
    protected void onRecipeBookButtonClick() {
        super.onRecipeBookButtonClick();
        YzuiWorkstationStyle.positionCloseButton(closeButton, leftPos, topPos, imageWidth);
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawMainPanel(g);
        YzuiWorkstationStyle.drawTitle(g, font, title, ICON, leftPos, topPos, imageWidth);
        drawInventoryLabel(g);
        YzuiWorkstationStyle.output(g, leftPos + 103, topPos + 43, false);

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
        // 注意：此处必须调 super（AbstractRecipeBookScreen.extractSlots），
        // 它会在配方书打开时处理槽位右移偏移。
        super.extractSlots(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void extractLabels(@NonNull GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
        // no-op — 标题/背包标签由 YZUI 自绘
    }

    // ========== YZUI 面板绘制 ==========

    private void drawMainPanel(GuiGraphicsExtractor g) {
        YzuiTheme.card(g, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
    }

    /** 玩家背包区域标签（沿用原版标签坐标 imageHeight-94，无阴影）。 */
    private void drawInventoryLabel(GuiGraphicsExtractor g) {
        g.text(this.font, this.playerInventoryTitle,
                this.leftPos + 8, this.topPos + this.imageHeight - 94, labelColor(), false);
    }

    /** 为活动槽绘制背景，合成结果槽使用强调色。 */
    private void drawSlotBackgrounds(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = 0; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            if (!slot.isActive()) {
                continue;
            }
            boolean hovered = mouseX >= this.leftPos + slot.x && mouseX < this.leftPos + slot.x + SLOT_SIZE
                    && mouseY >= this.topPos + slot.y && mouseY < this.topPos + slot.y + SLOT_SIZE;
            YzuiTheme.drawSlot(g, slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, 0, hovered,
                    i == 0 ? YzuiTheme.SlotStyle.RESULT : YzuiTheme.SlotStyle.NORMAL);
        }
    }
}
