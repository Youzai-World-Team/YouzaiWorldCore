package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 补全弹层沿用 JEI 的滚动和选择，只替换硬编码的文字及底色。 */
@Pseudo
@Mixin(targets = "mezz.jei.gui.search.SearchCompletionOverlay", remap = false)
public abstract class JeiSearchCompletionYzuiMixin {
    @WrapMethod(method = "draw")
    private void youzaiworldcore$content(GuiGraphicsExtractor g, Operation<Void> original) {
        boolean previous = YzuiJeiStyle.beginContent();
        try {
            original.call(g);
        } finally {
            YzuiJeiStyle.restoreContent(previous);
        }
    }

    @ModifyArg(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4)
    private int youzaiworldcore$background(int color) {
        return YzuiJeiStyle.popupColor(color);
    }

    @ModifyArg(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), index = 4)
    private int youzaiworldcore$symbol(int color) {
        if (!YzuiJeiStyle.enabled()) return color;
        return color == -8323200 ? YzuiTheme.success() : color == -256 ? YzuiTheme.primary() : color;
    }
}
