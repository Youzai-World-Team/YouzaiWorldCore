package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CyclingSlotBackground;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.equipment.Equippable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Optional;

import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * YZUI 锻造台屏幕（替换原版 {@code SmithingScreen}）。
 * <p>
 * 26.2 中原版锻造台屏继承 {@link ItemCombinerScreen}（含菜单监听器生命周期），
 * 本类沿用同一基类，将背景纹理替换为 YZUI 白底圆角面板，并保留全部原版交互与视觉：
 * <ul>
 *   <li><b>装甲架预览</b>：右侧 40×60 区域实时渲染结果槽装备（含装甲分层与
 *       非装甲物品左手持有逻辑，复制原版 {@code updateArmorStandPreview}）；</li>
 *   <li><b>空槽位图标循环</b>：三个 {@link CyclingSlotBackground} 展示模板/基底/附加
 *       的空槽位提示图标（模板图标随模板类型切换）；</li>
 *   <li><b>错误图标</b>：配方不可用时，箭头位置显示错误标记；</li>
 *   <li><b>槽位交互</b>：点击、Shift 快捷移动、双击收集、拖拽分发全继承原版。</li>
 * </ul>
 * <p>
 * <h3>槽位布局（沿用原版，相对面板左上角）</h3>
 * <table>
 *   <tr><th>槽位</th><th>坐标</th><th>说明</th></tr>
 *   <tr><td>模板</td><td>(8, 48)</td><td>锻造模板</td></tr>
 *   <tr><td>基底</td><td>(26, 48)</td><td>装备</td></tr>
 *   <tr><td>附加</td><td>(44, 48)</td><td>升级材料</td></tr>
 *   <tr><td>结果</td><td>(98, 48)</td><td>合成结果</td></tr>
 *   <tr><td>玩家背包</td><td>起点 (8, 84)</td><td>36 格</td></tr>
 * </table>
 * 面板尺寸 176×166；装甲架预览区 (121, 20)-(161, 80)。
 * <p>
 * 标题、槽位与合成符号共用当前 YZUI 主题。
 * <p>
 * 开关机制：{@code YzuContainerScreenSwitchMixin} 在 {@code Gui.setScreen}
 * 拦截原版 {@code SmithingScreen}，仅当 {@code ClientExternalSettings.usesNewLayout()}
 * 为 {@code true} 时替换为本类。零新增纹理（纯色矩形 + 原版物品图标/sprite）。
 */
@SuppressWarnings({ "null", "unused" })
public class YzuSmithingScreen extends ItemCombinerScreen<SmithingMenu> {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("YzuSmithingScreen");

    // ========== YZUI 统一设计常量（与 YzuContainerScreen 一致） ==========

    private static final int SLOT_SIZE = 16;

    private static int labelColor() { return YzuiTheme.text(); }

    private static final ItemStack ICON = new ItemStack(Items.SMITHING_TABLE);

    // ========== 原版资源（复用，零新增纹理） ==========

    private static final Identifier EMPTY_SLOT_SMITHING_TEMPLATE_ARMOR_TRIM =
            Identifier.withDefaultNamespace("container/slot/smithing_template_armor_trim");
    private static final Identifier EMPTY_SLOT_SMITHING_TEMPLATE_NETHERITE_UPGRADE =
            Identifier.withDefaultNamespace("container/slot/smithing_template_netherite_upgrade");
    private static final List<Identifier> EMPTY_SLOT_SMITHING_TEMPLATES =
            List.of(EMPTY_SLOT_SMITHING_TEMPLATE_ARMOR_TRIM, EMPTY_SLOT_SMITHING_TEMPLATE_NETHERITE_UPGRADE);

    // ========== 装甲架预览常量（复制原版数值） ==========

    private static final Vector3f ARMOR_STAND_TRANSLATION = new Vector3f(0.0F, 1.0F, 0.0F);
    private static final Quaternionf ARMOR_STAND_ANGLE = new Quaternionf().rotationXYZ(0.43633232F, 0.0F, 3.1415927F);
    /** 预览区（相对面板）：(121,20)-(161,80)，即结果槽右侧 40×60 */
    private static final int ARMOR_STAND_LEFT = 121;
    private static final int ARMOR_STAND_TOP = 20;
    private static final int ARMOR_STAND_RIGHT = 161;
    private static final int ARMOR_STAND_BOTTOM = 80;
    // ========== 锻造台特有 ==========

    private final CyclingSlotBackground templateIcon;
    private final CyclingSlotBackground baseIcon;
    private final CyclingSlotBackground additionalIcon;
    private final ArmorStandRenderState armorStandPreview;

    public YzuSmithingScreen(SmithingMenu menu, Inventory playerInventory, Component title) {
        // 沿用原版 ItemCombinerScreen 构造（menuResource 仅作占位，背景由 YZUI 面板取代）
        super(menu, playerInventory, title,
                Identifier.withDefaultNamespace("textures/gui/container/smithing.png"));
        this.templateIcon = new CyclingSlotBackground(0);
        this.baseIcon = new CyclingSlotBackground(1);
        this.additionalIcon = new CyclingSlotBackground(2);
        this.armorStandPreview = new ArmorStandRenderState();
        this.titleLabelX = 44;
        this.titleLabelY = 15;

        this.armorStandPreview.entityType = EntityTypes.ARMOR_STAND;
        this.armorStandPreview.showBasePlate = false;
        this.armorStandPreview.showArms = true;
        this.armorStandPreview.xRot = 25.0F;
        this.armorStandPreview.bodyRot = 210.0F;

        DebugLogger.CLIENT.debug("YzuSmithingScreen", "创建 YZUI 锻造台屏幕: title={} menuType={}", title.getString(), menu.getType());
    }

    @Override
    protected void init() {
        this.leftPos = (this.width - this.imageWidth) / 2;
        this.topPos = (this.height - this.imageHeight) / 2;
        super.init();
        addRenderableWidget(YzuiWorkstationStyle.panelCloseButton(
                leftPos, topPos, imageWidth, this::onClose));
        LOGGER.debug("YzuSmithingScreen.init() — leftPos={} topPos={} image={}x{} title={}",
                this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this.title.getString());
    }

    @Override
    protected void subInit() {
        this.updateArmorStandPreview(this.menu.getSlot(3).getItem());
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawMainPanel(g);
        YzuiWorkstationStyle.drawTitle(g, font, title, ICON, leftPos, topPos, imageWidth);
        drawInventoryLabel(g);

        // 空槽位图标循环（原版在 extractBackground 绘制，此处移到面板之上、槽位之下）
        this.templateIcon.extractRenderState(this.menu, g, partialTick, this.leftPos, this.topPos);
        this.baseIcon.extractRenderState(this.menu, g, partialTick, this.leftPos, this.topPos);
        this.additionalIcon.extractRenderState(this.menu, g, partialTick, this.leftPos, this.topPos);

        drawArmorStandPreview(g);
        YzuiWorkstationStyle.output(g, leftPos + 79, topPos + 56, menu.hasRecipeError());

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
        // no-op — 标题/背包标签由 YZUI 自绘
    }

    @Override
    protected void extractErrorIcon(@NonNull GuiGraphicsExtractor g, int x, int y) {
        // 配方状态由共用输出图标显示。
    }

    // ========== 锻造台特有渲染 ==========

    /** 装甲架预览：结果槽装备实时渲染在右侧 40×60 区域。 */
    private void drawArmorStandPreview(GuiGraphicsExtractor g) {
        g.entity(this.armorStandPreview, 25.0F, ARMOR_STAND_TRANSLATION, ARMOR_STAND_ANGLE, null,
                this.leftPos + ARMOR_STAND_LEFT, this.topPos + ARMOR_STAND_TOP,
                this.leftPos + ARMOR_STAND_RIGHT, this.topPos + ARMOR_STAND_BOTTOM);
    }

    // ========== 锻造台交互（复制原版逻辑，保证行为一致） ==========

    @Override
    public void containerTick() {
        super.containerTick();
        Optional<SmithingTemplateItem> template = this.getTemplateItem();
        this.templateIcon.tick(EMPTY_SLOT_SMITHING_TEMPLATES);
        this.baseIcon.tick(template.map(SmithingTemplateItem::getBaseSlotEmptyIcons).orElse(List.of()));
        this.additionalIcon.tick(template.map(SmithingTemplateItem::getAdditionalSlotEmptyIcons).orElse(List.of()));
    }

    private Optional<SmithingTemplateItem> getTemplateItem() {
        ItemStack stack = this.menu.getSlot(0).getItem();
        if (!stack.isEmpty() && stack.getItem() instanceof SmithingTemplateItem item) {
            return Optional.of(item);
        }
        return Optional.empty();
    }

    @Override
    public void slotChanged(AbstractContainerMenu menu, int slotIndex, ItemStack stack) {
        if (slotIndex == 3) {
            this.updateArmorStandPreview(stack);
        }
    }

    /**
     * 更新装甲架预览（复制原版逻辑）：
     * 结果槽物品按装备槽位分层——可渲染装甲放入对应部位；头盔类非装甲物品走
     * {@code HEAD} 物品模型；其余非装备物品显示在左手。
     */
    private void updateArmorStandPreview(ItemStack stack) {
        this.armorStandPreview.leftHandItemStack = ItemStack.EMPTY;
        this.armorStandPreview.leftHandItemState.clear();
        this.armorStandPreview.headEquipment = ItemStack.EMPTY;
        this.armorStandPreview.headItem.clear();
        this.armorStandPreview.chestEquipment = ItemStack.EMPTY;
        this.armorStandPreview.legsEquipment = ItemStack.EMPTY;
        this.armorStandPreview.feetEquipment = ItemStack.EMPTY;

        if (stack.isEmpty()) {
            return;
        }

        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        EquipmentSlot equipmentSlot = equippable != null ? equippable.slot() : null;
        ItemModelResolver resolver = this.minecraft != null ? this.minecraft.getItemModelResolver() : null;
        if (resolver == null) {
            return;
        }

        if (equipmentSlot == null) {
            // 非装备物品 → 左手持有
            this.armorStandPreview.leftHandItemStack = stack.copy();
            resolver.updateForTopItem(this.armorStandPreview.leftHandItemState, stack,
                    ItemDisplayContext.THIRD_PERSON_LEFT_HAND, null, null, 0);
            return;
        }

        switch (equipmentSlot) {
            case HEAD -> {
                if (HumanoidArmorLayer.shouldRender(stack, EquipmentSlot.HEAD)) {
                    this.armorStandPreview.headEquipment = stack.copy();
                } else {
                    resolver.updateForTopItem(this.armorStandPreview.headItem, stack,
                            ItemDisplayContext.HEAD, null, null, 0);
                }
            }
            case CHEST -> this.armorStandPreview.chestEquipment = stack.copy();
            case LEGS -> this.armorStandPreview.legsEquipment = stack.copy();
            case FEET -> this.armorStandPreview.feetEquipment = stack.copy();
            default -> {
                this.armorStandPreview.leftHandItemStack = stack.copy();
                resolver.updateForTopItem(this.armorStandPreview.leftHandItemState, stack,
                        ItemDisplayContext.THIRD_PERSON_LEFT_HAND, null, null, 0);
            }
        }
    }

    // ========== YZUI 面板绘制 ==========

    private void drawMainPanel(GuiGraphicsExtractor g) {
        YzuiTheme.card(g, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
    }

    private void drawInventoryLabel(GuiGraphicsExtractor g) {
        g.text(this.font, this.playerInventoryTitle,
                this.leftPos + 8, this.topPos + this.imageHeight - 94, labelColor(), false);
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
