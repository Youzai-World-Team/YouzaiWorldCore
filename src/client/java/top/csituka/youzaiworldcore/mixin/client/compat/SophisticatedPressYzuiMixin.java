package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 背包控件有独立的输入路径，只在原逻辑接受点击时记录相对坐标。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ButtonBase", remap = false)
public abstract class SophisticatedPressYzuiMixin {
    @Inject(method = "mouseClicked", at = @At("RETURN"), require = 0)
    private void youzaiworldcore$press(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || !YzuiTheme.enabled() || !((Object) this instanceof SophisticatedWidgetAccessor w)
                || !YzuiSophisticatedStyle.isBackpack(Minecraft.getInstance().gui.screen())) return;
        YzuiRipple.press(this, event.x() - w.youzaiworldcore$x(), event.y() - w.youzaiworldcore$y(),
                w.youzaiworldcore$width(), w.youzaiworldcore$height());
    }
}
