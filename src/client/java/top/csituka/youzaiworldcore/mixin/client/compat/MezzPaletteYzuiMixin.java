package top.csituka.youzaiworldcore.mixin.client.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 只在游戏中应用主题，配置预览色块与透明棋盘保留真实颜色。 */
@Pseudo
@Mixin(targets = "net.mezzdev.config.gui.ConfigGuiColors", remap = false)
public abstract class MezzPaletteYzuiMixin {
    @Inject(method = "getColor", at = @At("HEAD"), cancellable = true)
    private static void youzaiworldcore$color(@Coerce Object color, CallbackInfoReturnable<Integer> cir) {
        if (!YzuiJeiStyle.enabled() || !(color instanceof Enum<?> entry)) return;
        Integer value = YzuiJeiStyle.configColor(entry.name());
        if (value != null) cir.setReturnValue(value);
    }
}
