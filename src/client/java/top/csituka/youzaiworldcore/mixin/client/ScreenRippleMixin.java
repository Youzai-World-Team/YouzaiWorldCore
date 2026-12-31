package top.csituka.youzaiworldcore.mixin.client;

import java.util.List;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;

/** 原版和模组页面共用的控件重建路径。只交接已有的按压，不拦截或重新派发点击。 */
@Mixin(Screen.class)
public abstract class ScreenRippleMixin {
    @Shadow @Final private List<GuiEventListener> children;
    @Unique private final YzuiRipple.Rebuild youzaiworldcore$ripples = new YzuiRipple.Rebuild();

    @Inject(method = "clearWidgets", at = @At("HEAD"))
    private void youzaiworldcore$rememberPress(CallbackInfo ci) {
        youzaiworldcore$ripples.capture(children);
    }

    @Inject(method = "addWidget", at = @At("RETURN"))
    private void youzaiworldcore$restorePress(GuiEventListener widget, CallbackInfoReturnable<GuiEventListener> cir) {
        youzaiworldcore$ripples.restore(widget);
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
    private void youzaiworldcore$finishRebuild(CallbackInfo ci) {
        youzaiworldcore$ripples.finish();
    }
}
