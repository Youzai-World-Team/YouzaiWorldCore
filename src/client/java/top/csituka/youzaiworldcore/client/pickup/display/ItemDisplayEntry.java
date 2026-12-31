package top.csituka.youzaiworldcore.client.pickup.display;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import top.csituka.youzaiworldcore.client.hud.CachedItemRenderer;

/**
 * 物品拾取通知的显示条目。
 * <p>
 * 显示物品图标、名称（按稀有度着色）和数量。
 * 同类物品合并时更新数量并延长显示时间。
 * 图标复用 YZHUD 物品栏的物品模型渲染器，完整保留资源包模型、
 * 方块物品、附魔光效与透明度淡出。
 * </p>
 */
@SuppressWarnings("null")
public final class ItemDisplayEntry extends DisplayEntry<ItemStack> {

    private static final float MODEL_SCALE = ICON_SIZE / 16f;

    /** 与 YZHUD 物品栏一致的缓存物品模型渲染器。 */
    private final CachedItemRenderer itemRenderer = new CachedItemRenderer();

    private final ChatFormatting rarityFormat;

    /**
     * 构造物品通知条目。
     *
     * @param stack       物品堆
     * @param amount      拾取数量
     * @param displayTime 显示持续 tick 数
     */
    public ItemDisplayEntry(ItemStack stack, int amount, int displayTime) {
        super(stack, amount, displayTime);
        this.rarityFormat = getRarityFormat(stack);
        this.displayComponent = buildDisplayComponent();
    }

    @Override
    public Object getKey() {
        return this;
    }

    @Override
    public void mergeWith(DisplayEntry<?> other) {
        if (other instanceof ItemDisplayEntry itemEntry) {
            this.displayAmount += itemEntry.displayAmount;
            this.displayComponent = buildDisplayComponent();
            refreshDisplay(itemEntry.remainingTicks);
        }
    }

    private Component buildDisplayComponent() {
        MutableComponent text = Component.literal("")
                .append(data.getHoverName().copy().withStyle(rarityFormat));

        if (displayAmount > 1) {
            text.append(Component.literal(" \u00d7" + getAmountText()).withStyle(ChatFormatting.WHITE));
        }
        return text;
    }

    @Override
    protected void renderSprite(GuiGraphicsExtractor graphics, int x, int y, int alpha) {
        if (data.isEmpty()) return;
        // 原版物品模型以 16×16 提交，只缩放模型，避免图标影响正文和相邻行。
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y);
            pose.scale(MODEL_SCALE, MODEL_SCALE);
            itemRenderer.render(graphics, data, 0, 0, alpha / 255f);
        } finally {
            pose.popMatrix();
        }
    }

    private static ChatFormatting getRarityFormat(ItemStack stack) {
        return switch (stack.getRarity()) {
            case COMMON -> ChatFormatting.WHITE;
            case UNCOMMON -> ChatFormatting.YELLOW;
            case RARE -> ChatFormatting.AQUA;
            case EPIC -> ChatFormatting.LIGHT_PURPLE;
        };
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ItemDisplayEntry other)) return false;
        return ItemStack.isSameItem(data, other.data)
                && data.getRarity() == other.data.getRarity()
                && data.isEnchanted() == other.data.isEnchanted();
    }

    @Override
    public int hashCode() {
        int result = data.getItem().hashCode();
        result = 31 * result + data.getRarity().hashCode();
        result = 31 * result + (data.isEnchanted() ? 1 : 0);
        return result;
    }
}
