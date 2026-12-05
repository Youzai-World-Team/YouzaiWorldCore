package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 主背包和设置页只替换底板，页签与插件保持原有的调用顺序。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.StorageGuiHelper", remap = false)
public abstract class SophisticatedStorageBackgroundYzuiMixin {
    @Inject(method = "renderStorageBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private static void youzaiworldcore$panel(@Coerce Object position, GuiGraphicsExtractor g,
            Identifier texture, int width, int slotsHeight, CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || !(position instanceof SophisticatedPositionAccessor p)
                || width <= 0 || slotsHeight < 0 || slotsHeight > 16384) return;
        YzuiTheme.card(g, p.youzaiworldcore$x(), p.youzaiworldcore$y(), width, slotsHeight + 114);
        ci.cancel();
    }
}
