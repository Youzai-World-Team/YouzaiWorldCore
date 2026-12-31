package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiScrollSprites;

/** 保留原模组的滚动范围、输入和 scissor，将原生轨道和手柄合并为浮层滚动条。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ScrollPanel", remap = false)
public abstract class SophisticatedScrollYzuiMixin {
    @Unique private YzuiScrollSprites youzaiworldcore$scrollbar;

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), require = 0)
    private void youzaiworldcore$track(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color,
            Operation<Void> original) {
        if (!YzuiSophisticatedStyle.active()) {
            original.call(g, x1, y1, x2, y2, color);
            return;
        }
        if (youzaiworldcore$scrollbar == null)
            youzaiworldcore$scrollbar = new YzuiScrollSprites();
        youzaiworldcore$scrollbar.track(g, x1, y1, x2 - x1, y2 - y1);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 1), require = 0)
    private void youzaiworldcore$thumb(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color,
            Operation<Void> original) {
        if (YzuiSophisticatedStyle.active() && youzaiworldcore$scrollbar != null)
            youzaiworldcore$scrollbar.handle(g, x1, y1, x2 - x1, y2 - y1);
        else
            original.call(g, x1, y1, x2, y2, color);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;outline(IIIII)V"), require = 0)
    private void youzaiworldcore$outline(GuiGraphicsExtractor g, int x, int y, int width, int height, int color,
            Operation<Void> original) {
        if (!YzuiSophisticatedStyle.active())
            original.call(g, x, y, width, height, color);
    }
}
