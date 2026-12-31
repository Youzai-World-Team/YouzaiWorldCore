package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride;
import top.csituka.youzaiworldcore.client.screen.widget.PauseButtonStyle;

/** 原版按钮共用 MD3 外观，保留原屏幕布局、输入处理和 YZUI 回退开关。 */
@Mixin(AbstractButton.class)
public class AbstractButtonMixin {
    @Unique
    private GuiGraphicsExtractor yzwc$buttonGraphics;
    @Unique
    private float youzaiworldcore$hoverProgress;
    @Unique
    private final YzuiHover youzaiworldcore$hover = new YzuiHover();

    @Inject(method = "onClick", at = @At("HEAD"))
    private void youzaiworldcore$press(MouseButtonEvent event, boolean doubleClick, CallbackInfo ci) {
        if (youzaiworldcore$useRipple()) YzuiRipple.press((AbstractButton) (Object) this, event);
    }

    @Inject(method = "keyPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/AbstractButton;onPress(Lnet/minecraft/client/input/InputWithModifiers;)V"))
    private void youzaiworldcore$keyPress(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (youzaiworldcore$useRipple()) YzuiRipple.center(this);
    }

    @Unique
    private boolean youzaiworldcore$useRipple() {
        return yzwc$applyTheme() && !((Object) this instanceof CycleButton<?> cycle && cycle.getValue() instanceof Boolean);
    }

    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void yzwc$drawButton(GuiGraphicsExtractor g, CallbackInfo ci) {
        yzwc$buttonGraphics = null;
        if (!yzwc$applyTheme())
            return;
        AbstractButton button = (AbstractButton) (Object) this;
        yzwc$buttonGraphics = g;
        youzaiworldcore$hoverProgress = youzaiworldcore$hover.sample(button.active && button.isHoveredOrFocused());
        if (PauseButtonStyle.background(g, button, youzaiworldcore$hoverProgress)) {
            ci.cancel();
            return;
        }
        YzuiRipple.button(g, button, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                youzaiworldcore$hoverProgress, button.isFocused(), button.active,
                button.getAlpha(), youzaiworldcore$buttonStyle(button));
        ci.cancel();
    }

    @Inject(method = "extractDefaultLabel", at = @At("HEAD"), cancellable = true)
    private void yzwc$drawLabel(ActiveTextCollector collector, CallbackInfo ci) {
        if (!yzwc$applyTheme() || yzwc$buttonGraphics == null)
            return;
        AbstractButton button = (AbstractButton) (Object) this;
        if (PauseButtonStyle.label(yzwc$buttonGraphics, button)) {
            ci.cancel();
            return;
        }
        var font = Minecraft.getInstance().font;
        int padding = Math.min(6, button.getWidth() / 4);
        YzuiTheme.label(yzwc$buttonGraphics, font, button.getMessage(), button.getX() + padding,
                button.getY() + (button.getHeight() - font.lineHeight) / 2,
                button.getWidth() - padding * 2,
                YzuiTheme.alpha(YzuiTheme.buttonText(youzaiworldcore$buttonStyle(button), button.active),
                        button.getAlpha() * (button.active ? 1f : 0.68f)),
                true);
        ci.cancel();
    }

    @Unique
    private static YzuiTheme.ButtonStyle youzaiworldcore$buttonStyle(AbstractButton button) {
        return switch (YzuiStyleOverride.get(button)) {
            case YzuiStyleOverride.STYLE_DIALOG_PRIMARY -> YzuiTheme.ButtonStyle.FILLED;
            case YzuiStyleOverride.STYLE_DIALOG_SECONDARY -> YzuiTheme.ButtonStyle.TEXT;
            default -> YzuiTheme.ButtonStyle.TONAL;
        };
    }

    @Unique
    private boolean yzwc$applyTheme() {
        return YzuiTheme.styleButtons()
                && YzuiStyleOverride.get((AbstractButton) (Object) this) != YzuiStyleOverride.STYLE_VANILLA_PREVIEW;
    }
}
