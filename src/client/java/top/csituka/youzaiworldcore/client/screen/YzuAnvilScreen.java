package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundRenameItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.NonNull;

import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * YZUI 铁砧屏幕（替换原版 {@code AnvilScreen}）。
 * <p>
 * 原版铁砧屏继承 {@link ItemCombinerScreen}（含菜单监听器生命周期），
 * 本类沿用同一基类，仅将背景纹理替换为 YZUI 白底圆角面板，并保留全部原版交互：
 * <ul>
 *   <li><b>物品重命名</b>：使用 {@link MultiLineEditBox} 支持<b>多行文本命名</b>
 *       （{@code \\n} 分行，物品 {@code item_name} 组件支持多行显示），
 *       输入经 {@link AnvilMenu#setItemName} + {@code ServerboundRenameItemPacket} 同步；</li>
 *   <li><b>维修/附魔</b>：槽位点击、Shift 快捷移动、双击收集、拖拽分发全继承原版；</li>
 *   <li><b>经验价格显示</b>：右下角经验价格文本（绿/红）与"过于昂贵"提示保留原版语义；</li>
 *   <li><b>错误图标</b>：输入存在但结果为空时，箭头位置显示错误标记；</li>
 *   <li><b>经验条动画</b>：{@code containerTick} 中同步
 *       {@code experienceDisplayStartTick}（与原版一致）。</li>
 *   <li><b>装饰符号</b>：输入槽之间补画 {@code +}，输入2 与结果槽之间补画
 *       {@code →}。</li>
 * </ul>
 * <p>
 * 原版槽位以容器原点为基准，标题和两行命名框所需的额外高度向上扩展。
 * 按完整卡片居中，保持物品、鼠标和槽位背景共用原版坐标。
 * <p>
 * 开关机制：{@code YzuContainerScreenSwitchMixin} 在 {@code Gui.setScreen}
 * 拦截原版 {@code AnvilScreen}，仅当 {@code ClientExternalSettings.usesNewLayout()}
 * 为 {@code true} 时替换为本类。零新增纹理（纯色矩形 + 原版物品图标/错误 sprite）。
 */
@SuppressWarnings({ "null", "unused" })
public class YzuAnvilScreen extends ItemCombinerScreen<AnvilMenu> {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("YzuAnvilScreen");

    // ========== YZUI 统一设计常量（与 YzuContainerScreen 一致） ==========

    private static final int SLOT_SIZE = 16;
    private static final int INSET = 8;
    private static final int NAME_TOP = YzuiWorkstationStyle.CLOSE_INSET + YzuiWorkstationStyle.CLOSE_SIZE + INSET;
    private static final int NAME_HEIGHT = 28;
    private static final int INPUT_Y = 47;
    private static final int HEADER_EXTENSION = NAME_TOP + NAME_HEIGHT + INSET - INPUT_Y;
    private static final int OPERATOR_Y = INPUT_Y + SLOT_SIZE / 2;

    /** 玩家背包标题（深灰，白底可读，无阴影） */
    private static int labelColor() { return YzuiTheme.text(); }

    private static final ItemStack ICON = new ItemStack(Items.ANVIL);

    // ========== 铁砧特有 ==========

    private static final Component TOO_EXPENSIVE_TEXT = Component.translatable("container.repair.expensive");
    private static int costColorOk() { return YzuiTheme.success(); }
    private static int costColorBad() { return YzuiTheme.error(); }
    private static int costBg() { return YzuiTheme.surfaceHigh(); }
    private static final int COST_Y = INPUT_Y + SLOT_SIZE + 6;
    private static final int COST_BG_TOP = COST_Y - 2;
    private static final int COST_BG_BOTTOM = COST_Y + 10;

    /**
     * 重命名输入框（{@link MultiLineEditBox}，支持 {@code \\n} 多行命名；
     * YZUI 样式由项目既有 {@code MultiLineEditBoxYzuiMixin} 接管渲染）。
     */
    private MultiLineEditBox name;
    private final Player player;

    public YzuAnvilScreen(AnvilMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title,
                Identifier.withDefaultNamespace("textures/gui/container/anvil.png"));
        this.player = playerInventory.player;
        this.titleLabelX = 60;
        DebugLogger.CLIENT.debug("YzuAnvilScreen", "创建 YZUI 铁砧屏幕: title={} menuType={}", title.getString(), menu.getType());
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(YzuiWorkstationStyle.panelCloseButton(
                leftPos, panelTop(), imageWidth, this::onClose));
        LOGGER.debug("YzuAnvilScreen.init() — leftPos={} topPos={} image={}x{} title={}",
                this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this.title.getString());
    }

    /** 标题、命名框和维修槽之间各留一档内边距，两侧对齐背包格子。 */
    @Override
    protected void subInit() {
        topPos = (height - imageHeight - HEADER_EXTENSION) / 2 + HEADER_EXTENSION;
        Slot firstSlot = this.menu.getSlot(0);
        String initialValue = firstSlot.hasItem()
                ? firstSlot.getItem().getHoverName().getString() : "";

        this.name = new MultiLineEditBox.Builder()
                .setX(leftPos + INSET)
                .setY(panelTop() + NAME_TOP)
                .setPlaceholder(Component.translatable("container.repair"))
                .setTextColor(YzuiTheme.text())
                .setTextShadow(false)
                .setCursorColor(YzuiTheme.primary())
                .setShowBackground(false)
                .setShowDecorations(false)
                .build(font, imageWidth - 2 * INSET, NAME_HEIGHT, Component.empty());
        this.name.setLineLimit(2);
        this.name.setCharacterLimit(AnvilMenu.MAX_NAME_LENGTH);
        this.name.setValueListener(this::onNameChanged);
        this.name.setValue(initialValue);
        this.addRenderableWidget(this.name);
        LOGGER.debug("命名框位于 ({}, {})，尺寸 {}×{}", name.getX(), name.getY(), name.getWidth(), name.getHeight());
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawMainPanel(g);
        YzuiWorkstationStyle.drawTitle(g, font, title, ICON, leftPos, panelTop(), imageWidth);
        drawInventoryLabel(g);
        boolean hasInput = menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem();
        YzuiWorkstationStyle.plus(g, leftPos + 59, topPos + OPERATOR_Y);
        YzuiWorkstationStyle.output(g, leftPos + 113, topPos + OPERATOR_Y,
                hasInput && !menu.getSlot(menu.getResultSlot()).hasItem());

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
    protected void extractLabels(@NonNull GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int cost = this.menu.getCost();
        if (cost <= 0) {
            return;
        }

        Component text;
        int color;
        if (cost >= 40 && !this.player.hasInfiniteMaterials()) {
            text = TOO_EXPENSIVE_TEXT;
            color = costColorBad();
        } else {
            Slot resultSlot = this.menu.getSlot(2);
            if (!resultSlot.hasItem()) {
                return;
            }
            text = Component.translatable("container.repair.cost", cost);
            color = costColorOk();
            if (!resultSlot.mayPickup(this.player)) {
                color = costColorBad();
            }
        }
        if (text == null) {
            return;
        }

        int x = this.imageWidth - 8 - this.font.width(text) - 2;
        RoundedRect.fill(g, x - 2, COST_BG_TOP, (this.imageWidth - 8) - (x - 2),
                COST_BG_BOTTOM - COST_BG_TOP, 1, costBg());
        g.text(this.font, text, x, COST_Y, color, false);
    }

    @Override
    protected void extractErrorIcon(@NonNull GuiGraphicsExtractor g, int x, int y) {
        // 配方状态由共用输出图标显示。
    }

    // ========== 铁砧交互（复制原版逻辑） ==========

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.experienceDisplayStartTick = this.minecraft.player.tickCount;
        }
    }

    @Override
    protected void setInitialFocus() {
        this.setInitialFocus(this.name);
    }

    @Override
    public void resize(int width, int height) {
        String value = this.name != null ? this.name.getValue() : "";
        this.init(width, height);
        if (this.name != null) {
            this.name.setValue(value);
        }
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent keyEvent) {
        if (keyEvent.isEscape()) {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.closeContainer();
            }
            return true;
        }
        // MultiLineEditBox 无 canConsumeInput()（EditBox 特有）；文本编辑键由其
        // keyPressed 消费，未消费的交给原版 AbstractContainerScreen 处理快捷键。
        return this.name.keyPressed(keyEvent) || super.keyPressed(keyEvent);
    }

    @Override
    public void slotChanged(AbstractContainerMenu menu, int slotIndex, ItemStack stack) {
        if (slotIndex == 0 && this.name != null) {
            this.name.setValue(stack.isEmpty() ? "" : stack.getHoverName().getString());
        }
    }

    private void onNameChanged(String newName) {
        Slot firstSlot = this.menu.getSlot(0);
        if (!firstSlot.hasItem()) {
            return;
        }
        String name = newName;
        if (!firstSlot.getItem().has(DataComponents.CUSTOM_NAME)
                && newName.equals(firstSlot.getItem().getHoverName().getString())) {
            name = "";
        }
        if (this.menu.setItemName(name) && this.minecraft != null
                && this.minecraft.player != null && this.minecraft.player.connection != null) {
            this.minecraft.player.connection.send(new ServerboundRenameItemPacket(name));
        }
    }

    // ========== YZUI 面板绘制 ==========

    private int panelTop() {
        return topPos - HEADER_EXTENSION;
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return YzuiWorkstationStyle.hasClickedOutside(mouseX, mouseY, left, top, imageWidth, imageHeight,
                HEADER_EXTENSION);
    }

    private void drawMainPanel(GuiGraphicsExtractor g) {
        YzuiTheme.card(g, leftPos, panelTop(), imageWidth, imageHeight + HEADER_EXTENSION);
    }

    private void drawInventoryLabel(GuiGraphicsExtractor g) {
        g.text(this.font, this.playerInventoryTitle,
                this.leftPos + 8, this.topPos + COST_Y, labelColor(), false);
    }

    private void drawSlotBackgrounds(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (Slot slot : this.menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            boolean hovered = mouseX >= this.leftPos + slot.x && mouseX < this.leftPos + slot.x + SLOT_SIZE
                    && mouseY >= this.topPos + slot.y && mouseY < this.topPos + slot.y + SLOT_SIZE;
            YzuiTheme.drawSlot(g, slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, 0, hovered);
        }
    }
}
