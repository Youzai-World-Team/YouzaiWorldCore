package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 村民交易单独绘制滚动条，保留原版行偏移、光标判断和拖动范围。 */
@Mixin(MerchantScreen.class)
public abstract class MerchantScreenYzuiMixin {
    @Shadow private boolean isDragging;
    @Unique private YzuiScrollbar youzaiworldcore$bar;

    @SuppressWarnings("null")
    @Redirect(method = "extractScroller", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void youzaiworldcore$scroller(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, GuiGraphicsExtractor graphics, int left, int top,
            int mx, int my, MerchantOffers offers) {
        if (!YzuiTheme.enabled()) {
            g.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }
        // 26.3 交易页把凹槽画在底图中，先用同一块平面色覆盖凹槽边缘。
        int start = top + 18, length = 140;
        g.fill(x - 1, start - 1, x + width + 1, start + length + 1, YzuiTheme.palette().surfaceLow());
        if (offers.size() <= 7)
            return;
        if (youzaiworldcore$bar == null)
            youzaiworldcore$bar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
        var geo = new YzuiScrollbar.Geometry(start, length, height, length - height, y);
        youzaiworldcore$bar.draw(g, left, x + width * 0.5f, start, length, geo, mx, my, width, isDragging, 1f);
    }
}
