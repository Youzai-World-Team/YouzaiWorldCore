package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 保留原模组的滚动范围、输入和 scissor，仅调整轨道与滑块颜色。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ScrollPanel", remap = false)
public abstract class SophisticatedScrollYzuiMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), require = 0)
    private void youzaiworldcore$track(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color,
            Operation<Void> original) {
        original.call(g, x1, y1, x2, y2, YzuiSophisticatedStyle.active() ? YzuiTheme.surfaceLow() : color);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 1), require = 0)
    private void youzaiworldcore$thumb(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color,
            Operation<Void> original) {
        original.call(g, x1, y1, x2, y2, YzuiSophisticatedStyle.active() ? YzuiTheme.primary() : color);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;outline(IIIII)V"), require = 0)
    private void youzaiworldcore$outline(GuiGraphicsExtractor g, int x, int y, int width, int height, int color,
            Operation<Void> original) {
        original.call(g, x, y, width, height, YzuiSophisticatedStyle.active() ? YzuiTheme.outline() : color);
    }
}
