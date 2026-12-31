package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.util.LogValues;

import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.NonNull;

import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * YZUI 潜影盒屏幕（16 色染色 + 未染色）。
 * <p>
 * 26.2 潜影盒使用独立的 {@link ShulkerBoxMenu} 与 {@code ShulkerBoxScreen}
 * （extends {@link AbstractContainerScreen}），布局与箱子一致：容器格 3×9
 * 起点 {@code (8,18)}，玩家背包起点 {@code (8,84)}，面板 {@code 176×167}。
 * 本类以"全量替换屏幕"的方式提供 YZUI 风格渲染，交互逻辑（点击/Shift 快捷移动/
 * 双击收集/拖拽分发/Esc 关闭/悬停提示）全部继承原版实现。
 * <p>
 * <h3>颜色跟随</h3>
 * 服务端 {@code ShulkerBoxBlockEntityNameMixin} 将潜影盒标题修正为方块名称
 * （{@code block.minecraft.<color>_shulker_box}），客户端据此解析 {@link DyeColor}，
 * 使<b>标题图标跟随潜影盒实际颜色，界面使用统一薄荷主题</b>：
 * <ul>
 * <li>图标：{@code Items.DYED_SHULKER_BOX.asList().get(dyeColor.ordinal())}
 *     （16 色物品，ColorCollection 顺序与 DyeColor.values() 一致）；未染色/自定义
 *     命名无法解析 → {@link Items#SHULKER_BOX}（默认紫色）；</li>
 * <li>主题色：即时读取当前浅色或深色 MD3 语义色；</li>
 * <li>布局：标题与关闭按钮垂直居中，首排槽位保持原版坐标
 *     距格子 2px（与 YzuContainerScreen 同一套设计语言）。</li>
 * </ul>
 * 开关机制：{@code YzuContainerScreenSwitchMixin} 在 {@code Gui.setScreen}
 * 拦截原版 {@code ShulkerBoxScreen}，仅当 {@code yzuiEnabled} 时替换为本类。
 * 零新增纹理（纯色矩形 + 原版物品图标），无资源加载与缓存开销。
 */
@SuppressWarnings({ "null", "unused" })
public class YzuShulkerBoxScreen extends AbstractContainerScreen<ShulkerBoxMenu> {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("YzuShulkerBoxScreen");

    // ========== YZUI 统一设计常量（与 YzuContainerScreen 一致） ==========

    private static final int SLOT_SIZE = 16;

    /** 玩家背包标题（深灰，白底可读，无阴影） */
    private static int labelColor() { return YzuiTheme.text(); }

    /** 未染色/无法解析颜色时的默认染料（紫色潜影盒） */
    private static final DyeColor DEFAULT_DYE = DyeColor.PURPLE;

    // ========== 主题色与潜影盒图标 ==========

    /** 标题区图标（跟随潜影盒颜色） */
    private final ItemStack icon;

    public YzuShulkerBoxScreen(ShulkerBoxMenu menu, Inventory playerInventory, Component title) {
        // 沿用原版 ShulkerBoxScreen 的面板尺寸：176 × 167
        super(menu, playerInventory, title, 176, 167);

        DyeColor dye = resolveDyeColor(title);
        int base = (dye != null ? dye : DEFAULT_DYE).getTextColor() & 0xFFFFFF;
        this.icon = dye != null
                ? new ItemStack(Items.DYED_SHULKER_BOX.asList().get(dye.ordinal()))
                : new ItemStack(Items.SHULKER_BOX);

        DebugLogger.CLIENT.debug("YzuShulkerBoxScreen", "创建 YZUI 潜影盒屏幕: title={} dye={} baseColor=#{}", title.getString(), dye != null ? dye.getName() : "undyed", LogValues.hex(base, 6));
    }

    /**
     * 从服务端下发的标题翻译键解析潜影盒颜色：
     * {@code block.minecraft.<color>_shulker_box} → 对应 {@link DyeColor}；
     * 未染色（{@code block.minecraft.shulker_box}）、自定义命名（非翻译键）
     * 或其他异常 → {@code null}（使用默认紫色主题）。
     */
    private static DyeColor resolveDyeColor(Component title) {
        if (title.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            String prefix = "block.minecraft.";
            String suffix = "_shulker_box";
            if (key.startsWith(prefix) && key.endsWith(suffix)) {
                String color = key.substring(prefix.length(), key.length() - suffix.length());
                if (!color.isEmpty()) {
                    return DyeColor.byName(color, null);
                }
            }
        }
        return null;
    }

    @Override
    protected void init() {
        this.leftPos = (this.width - this.imageWidth) / 2;
        this.topPos = (this.height - this.imageHeight) / 2;
        super.init();
        addRenderableWidget(YzuiWorkstationStyle.panelCloseButton(
                leftPos, panelTop(), imageWidth, this::onClose));
        LOGGER.debug("YzuShulkerBoxScreen.init() — leftPos={} topPos={} image={}x{} title={}",
                this.leftPos, this.topPos, this.imageWidth, this.imageHeight, this.title.getString());
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawMainPanel(g);
        YzuiWorkstationStyle.drawTitle(g, font, title, icon, leftPos, panelTop(), imageWidth);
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
        // no-op — 标题由共用容器标题栏绘制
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

    /** 玩家背包区域标签（沿用原版标签坐标 imageHeight-94，无阴影）。 */
    private void drawInventoryLabel(GuiGraphicsExtractor g) {
        g.text(this.font, this.playerInventoryTitle,
                this.leftPos + 8, this.topPos + this.imageHeight - 94, labelColor(), false);
    }

    /** 槽位背景：每个活动槽绘制主题色圆角矩形，悬浮提亮。 */
    private void drawSlotBackgrounds(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (Slot slot : this.menu.slots) {
            if (!slot.isActive())
                continue;
            boolean hovered = mouseX >= this.leftPos + slot.x && mouseX < this.leftPos + slot.x + SLOT_SIZE
                    && mouseY >= this.topPos + slot.y && mouseY < this.topPos + slot.y + SLOT_SIZE;
            YzuiTheme.drawSlot(g, slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, 0, hovered);
        }
    }
}
