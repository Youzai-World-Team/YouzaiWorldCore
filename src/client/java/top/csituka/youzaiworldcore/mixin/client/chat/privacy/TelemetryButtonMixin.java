package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.TelemetryClientSettings;

/** 禁用遥测时移除原版选项页入口；YZUI 分区另由统一设置页处理。 */
@Mixin(GridLayout.RowHelper.class)
public abstract class TelemetryButtonMixin {
    @Inject(method = "addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;",
            at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hide(LayoutElement element, CallbackInfoReturnable<LayoutElement> cir) {
        if (TelemetryClientSettings.hideButton() && element instanceof Button button
                && button.getMessage().getContents() instanceof TranslatableContents text
                && text.getKey().equals("options.telemetry")) cir.setReturnValue(element);
    }
}
