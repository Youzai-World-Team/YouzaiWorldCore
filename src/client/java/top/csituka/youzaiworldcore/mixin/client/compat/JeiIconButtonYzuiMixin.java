package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiViewport;

/** JEI 在确认命中后用 setPressed 标记按压，常驻选中态使用的 setForcePressed 不触发涟漪。 */
@Mixin(targets = "mezz.jei.gui.elements.InternalIconButton", remap = false)
public abstract class JeiIconButtonYzuiMixin {
    @Inject(method = "setPressed", at = @At("HEAD"))
    private void youzaiworldcore$press(boolean pressed, CallbackInfo ci) {
        var button = (Button) (Object) this;
        if (!pressed || !button.active || !button.visible || !YzuiJeiStyle.enabled()) return;
        var client = Minecraft.getInstance();
        var screen = client.gui.screen();
        if (screen == null || client.getLastInputType().isKeyboard()) {
            YzuiRipple.center(button);
            return;
        }
        var frame = GuiAnimationController.inputFrame(screen);
        double x = YzuiViewport.toLogical(screen, client.mouseHandler.getScaledXPos(client.getWindow()));
        double y = YzuiViewport.toLogical(screen, client.mouseHandler.getScaledYPos(client.getWindow()));
        YzuiRipple.press(button, frame.toLocalX(x, screen.width) - button.getX(),
                frame.toLocalY(y, screen.height) - button.getY(), button.getWidth(), button.getHeight());
    }

    @Inject(method = "extractContents", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lmezz/jei/gui/elements/ButtonSprites;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ZZZIIII)V"))
    private void youzaiworldcore$wave(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!YzuiJeiStyle.enabled()) return;
        var button = (Button) (Object) this;
        float radius = button.getHeight() / 2f;
        YzuiRipple.draw(g, this, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                radius, radius, YzuiTheme.text(), button.getAlpha());
    }
}
