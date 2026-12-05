package top.csituka.youzaiworldcore.mixin.client.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 对齐选择器的九宫格与原有点击区域一致，使用主题的选择、悬停和边界色。 */
@Pseudo
@Mixin(targets = "mezz.jei.gui.config.AlignmentSelectorPopup", remap = false)
public abstract class JeiAlignmentPopupYzuiMixin {
    @ModifyArg(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4)
    private int youzaiworldcore$cell(int color) {
        return YzuiJeiStyle.popupColor(color);
    }

    @ModifyArg(method = "drawBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4)
    private static int youzaiworldcore$background(int color) {
        return YzuiJeiStyle.popupColor(color);
    }
}
