package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper", remap = false)
public abstract class SophisticatedGuiHelperYzuiMixin {
    @Inject(method = "renderSlotsBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void youzaiworldcore$slots(GuiGraphicsExtractor g, int x, int y, int columns, int rows,
            CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active()) return;
        YzuiSophisticatedStyle.slots(g, x, y, columns, rows);
        ci.cancel();
    }

    // 两种重载都进入此底层方法，覆盖颜色弹层、经验泵、配方区域等。
    @Inject(method = "renderControlBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIIII)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void youzaiworldcore$control(GuiGraphicsExtractor g, int x, int y, int width, int height,
            int u, int v, int textureWidth, int textureHeight, CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active()) return;
        YzuiSophisticatedStyle.area(g, x, y, width, height);
        ci.cancel();
    }

    @Inject(method = "renderTooltipBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private static void youzaiworldcore$errorCard(GuiGraphicsExtractor g, int width, int x, int y, int height,
            int background, int borderStart, int borderEnd, CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active()) return;
        YzuiTheme.card(g, x - 4, y - 4, width + 8, height + 8);
        YzuiTheme.border(g, x - 4, y - 4, width + 8, height + 8, 4, YzuiTheme.error());
        ci.cancel();
    }
}
