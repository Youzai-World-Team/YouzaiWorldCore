package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.tpa.TpaToast;

/**
 * 传送请求确认条跟随原版 Toast 层绘制：该层在屏幕内容之后执行，
 * 因此打开任何界面时确认条仍然位于最上方。
 */
@Mixin(ToastManager.class)
public abstract class TpaToastMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("RETURN"))
    private void youzaiworldcore$renderTpaToast(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        graphics.pose().pushMatrix();
        graphics.pose().identity();
        try {
            TpaToast.render(graphics);
        } finally {
            graphics.pose().popMatrix();
        }
    }
}
