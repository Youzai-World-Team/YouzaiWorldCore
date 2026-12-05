package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.SearchBox", remap = false)
public abstract class SophisticatedSearchYzuiMixin {
    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true, require = 0)
    private void youzaiworldcore$search(GuiGraphicsExtractor g, Minecraft client, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || !((Object) this instanceof SophisticatedWidgetAccessor w)) return;
        YzuiSophisticatedStyle.area(g, w.youzaiworldcore$x(), w.youzaiworldcore$y(),
                w.youzaiworldcore$width(), w.youzaiworldcore$height());
        if (w.youzaiworldcore$focused()) {
            YzuiTheme.border(g, w.youzaiworldcore$x(), w.youzaiworldcore$y(),
                    w.youzaiworldcore$width(), w.youzaiworldcore$height(), 4, YzuiTheme.primary());
        }
        ci.cancel();
    }
}
