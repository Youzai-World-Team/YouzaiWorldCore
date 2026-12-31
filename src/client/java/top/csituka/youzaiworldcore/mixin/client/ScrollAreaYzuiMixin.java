package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 原版列表和多行输入框共用滚轮缓动；拖动和光标定位沿用原版行为。 */
@Mixin(AbstractScrollArea.class)
public abstract class ScrollAreaYzuiMixin implements YzuiScroll.Area {
    @Shadow @Final private AbstractScrollArea.ScrollbarSettings scrollbarSettings;
    @Shadow private boolean scrolling;
    @Unique private YzuiScrollbar youzaiworldcore$bar;
    @Unique private YzuiScroll youzaiworldcore$motion;
    @Unique private boolean youzaiworldcore$applying;

    @Redirect(method = "mouseScrolled", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/AbstractScrollArea;setScrollAmount(D)V"))
    private void youzaiworldcore$wheel(AbstractScrollArea area, double value) {
        if (scrolling || !YzuiTheme.styleWidgets()) {
            area.setScrollAmount(value);
            return;
        }
        if (youzaiworldcore$motion == null) {
            youzaiworldcore$motion = new YzuiScroll();
            youzaiworldcore$motion.jump(area.scrollAmount());
        }
        youzaiworldcore$motion.by(value - area.scrollAmount(), area.maxScrollAmount());
        if (!youzaiworldcore$motion.moving()) area.setScrollAmount(youzaiworldcore$motion.position());
    }

    /** 按下滚动条或行内控件后固定当前位置，避免拖动时列表继续滑动。 */
    @Inject(method = "updateScrolling", at = @At("HEAD"))
    private void youzaiworldcore$press(CallbackInfoReturnable<Boolean> cir) {
        youzaiworldcore$motion = null;
    }

    @Inject(method = "setScrollAmount", at = @At("HEAD"))
    private void youzaiworldcore$stop(double value, CallbackInfo ci) {
        if (!youzaiworldcore$applying) youzaiworldcore$motion = null;
    }

    @Override
    public void youzaiworldcore$advanceScroll() {
        if (youzaiworldcore$motion == null) return;
        var area = (AbstractScrollArea) (Object) this;
        youzaiworldcore$applying = true;
        try {
            // 走子类覆写的定位方法，使选项行和其内部控件一起移动。
            area.setScrollAmount(youzaiworldcore$motion.sample(area.maxScrollAmount()));
            if (!youzaiworldcore$motion.moving()) youzaiworldcore$motion = null;
        } finally {
            youzaiworldcore$applying = false;
        }
    }

    @Unique
    private YzuiScrollbar youzaiworldcore$scrollbar() {
        if (youzaiworldcore$bar == null) {
            var size = (Object) this instanceof MultiLineEditBox ? YzuiScrollbar.Size.FIELD : YzuiScrollbar.Size.LIST;
            youzaiworldcore$bar = new YzuiScrollbar(size);
        }
        return youzaiworldcore$bar;
    }

    /** 原版用视口高减去手柄高计算拖动行程，计入两端留白后仍可精确抵达首尾。 */
    @Inject(method = "scrollerHeight", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$height(CallbackInfoReturnable<Integer> cir) {
        if (!YzuiTheme.styleWidgets())
            return;
        var area = (AbstractScrollArea) (Object) this;
        int h = area.getHeight(), max = area.maxScrollAmount();
        if (h > 1 && max > 0) {
            var geo = youzaiworldcore$scrollbar().geometry(0, h, h, h + max, 0);
            cir.setReturnValue(h - Math.max(1, Math.round(geo.travel())));
        }
    }

    @SuppressWarnings("null")
    @Redirect(method = "extractScrollbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void youzaiworldcore$draw(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, GuiGraphicsExtractor graphics, int mx, int my) {
        if (!YzuiTheme.styleWidgets()) {
            g.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }
        if (!sprite.equals(scrollbarSettings.scrollerSprite()) || width <= 0)
            return;
        var area = (AbstractScrollArea) (Object) this;
        int h = area.getHeight(), max = area.maxScrollAmount();
        if (h <= 1 || max <= 0)
            return;
        var bar = youzaiworldcore$scrollbar();
        var geo = bar.geometry(area.getY(), h, h, h + max, area.scrollAmount());
        bar.draw(g, area.getX(), x + width * 0.5f, area.getY(), h, geo, mx, my, width, scrolling, area.getAlpha());
    }
}
