package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSlider;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride;

/** 用 YZUI 分段轨道替换原版滑块外观，保留原版输入与指针反馈。 */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    @Shadow protected double value;
    @Shadow private boolean dragging;
    @Shadow protected abstract void handleCursor(GuiGraphicsExtractor g);
    @Unique private final YzuiSlider youzaiworldcore$slider = new YzuiSlider();

    @Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$renderSlider(GuiGraphicsExtractor g, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        AbstractSliderButton self = (AbstractSliderButton) (Object) this;
        int override = YzuiStyleOverride.get(self);
        if (!YzuiTheme.styleButtons() || override == YzuiStyleOverride.STYLE_VANILLA_PREVIEW) return;
        if (!self.visible) return;

        youzaiworldcore$slider.draw(g, self, value, dragging, override == YzuiStyleOverride.STYLE_SETTINGS_SLIDER);
        handleCursor(g);
        ci.cancel();
    }
}
