package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiToast;

/** 只在原版确实要绘制进度时替换末尾的两个矩形。 */
@Mixin(TutorialToast.class)
public abstract class YzuiTutorialToastMixin implements Toast {
    @Shadow private float smoothedProgress;
    @Shadow private float progress;

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), cancellable = true)
    private void youzaiworldcore$progress(GuiGraphicsExtractor g, Font font, long visibleMs, CallbackInfo ci) {
        if (!YzuiTheme.enabled()) return;
        YzuiToast.progress(g, width(), height(), smoothedProgress, progress < smoothedProgress);
        ci.cancel();
    }
}
