package top.csituka.youzaiworldcore.mixin.client.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 位置选项图标与弹层使用相同的主题强调色。 */
@Pseudo
@Mixin(targets = "mezz.jei.gui.config.AlignmentGridRenderer", remap = false)
public abstract class JeiAlignmentIconYzuiMixin {
    @ModifyArg(method = "drawIcon", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4)
    private static int youzaiworldcore$color(int color) {
        return YzuiJeiStyle.popupColor(color);
    }
}
