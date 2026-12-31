package top.csituka.youzaiworldcore.client.pickup.display;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 经验球拾取字幕，以绿色正文显示本次累计的经验值。 */
@SuppressWarnings("null")
public final class ExperienceDisplayEntry extends DisplayEntry<Void> {

    private static final Identifier XP_ICON_TEXTURE =
            Identifier.fromNamespaceAndPath("youzaiworldcore", "textures/gui/experience_orb.png");

    /** 创建经验字幕，显示时长以游戏刻为单位。 */
    public ExperienceDisplayEntry(int xpValue, int displayTime) {
        super(null, xpValue, displayTime);
        this.displayComponent = buildDisplayComponent();
    }

    @Override
    public Object getKey() {
        return ExperienceDisplayEntry.class;
    }

    @Override
    public void mergeWith(DisplayEntry<?> other) {
        if (other instanceof ExperienceDisplayEntry xpEntry) {
            this.displayAmount += xpEntry.displayAmount;
            this.displayComponent = buildDisplayComponent();
            refreshDisplay(xpEntry.remainingTicks);
        }
    }

    private Component buildDisplayComponent() {
        return Component.literal("经验 +" + getAmountText()).withStyle(ChatFormatting.GREEN);
    }

    @Override
    protected void renderSprite(GuiGraphicsExtractor graphics, int x, int y, int alpha) {
        int argb = (alpha << 24) | 0xFFFFFF;
        graphics.blit(RenderPipelines.GUI_TEXTURED, XP_ICON_TEXTURE,
                x, y, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE, argb);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof ExperienceDisplayEntry;
    }

    @Override
    public int hashCode() {
        return 31;
    }
}
