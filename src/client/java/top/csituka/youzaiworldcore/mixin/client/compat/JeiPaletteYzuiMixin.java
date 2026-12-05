package top.csituka.youzaiworldcore.mixin.client.compat;

import mezz.jei.common.gui.JeiGuiColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 动态读取当前主题，不改写 JEI 的资源包调色板。 */
@Mixin(value = JeiGuiColors.class, remap = false)
public abstract class JeiPaletteYzuiMixin {
    @Inject(method = "getColor", at = @At("HEAD"), cancellable = true)
    private static void youzaiworldcore$color(JeiGuiColors.GuiColor color, CallbackInfoReturnable<Integer> cir) {
        if (!YzuiJeiStyle.enabled() || color == null) return;
        Integer value = YzuiJeiStyle.color(color.name());
        if (value != null) cir.setReturnValue(value);
    }
}
