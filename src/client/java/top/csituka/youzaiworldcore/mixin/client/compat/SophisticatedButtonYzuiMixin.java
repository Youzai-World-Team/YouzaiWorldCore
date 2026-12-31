package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;

/** 保留前景图标及 ToggleButton 状态，只替换底板并更新模组自己的悬停标志。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.Button", remap = false)
public abstract class SophisticatedButtonYzuiMixin {
    @Shadow private boolean hovered;

    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true, require = 0)
    private void youzaiworldcore$button(GuiGraphicsExtractor g, Minecraft client, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || !((Object) this instanceof SophisticatedWidgetAccessor w)) return;
        int x = w.youzaiworldcore$x(), y = w.youzaiworldcore$y();
        int width = w.youzaiworldcore$width(), height = w.youzaiworldcore$height();
        hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        YzuiRipple.button(g, this, x, y, width, height, hovered ? 1f : 0f, w.youzaiworldcore$focused(),
                true, 1f, YzuiTheme.ButtonStyle.TONAL);
        ci.cancel();
    }
}
