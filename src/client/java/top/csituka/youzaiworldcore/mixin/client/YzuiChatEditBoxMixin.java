package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 保留原版聊天输入与输入法，只为格式化命令和补全后缀校正主题对比度。 */
@Mixin(EditBox.class)
public abstract class YzuiChatEditBoxMixin {
    @ModifyExpressionValue(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/EditBox;isBordered()Z"))
    private boolean youzaiworldcore$themeField(boolean bordered) {
        // 只跳过原版精灵；内边距、鼠标命中与输入法继续使用完整输入框尺寸。
        return youzaiworldcore$enabled() ? false : bordered;
    }

    @Inject(method = "applyFormat", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$readableCommand(String text, int offset,
            CallbackInfoReturnable<FormattedCharSequence> cir) {
        if (youzaiworldcore$enabled()) cir.setReturnValue(YzuiChatRenderer.text(cir.getReturnValue()));
    }

    @ModifyArg(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), index = 4)
    private int youzaiworldcore$suffixColor(int color) {
        return youzaiworldcore$enabled() ? YzuiTheme.textMuted() : color;
    }

    private static boolean youzaiworldcore$enabled() {
        return YzuiTheme.enabled() && Minecraft.getInstance().gui.screen() instanceof ChatScreen;
    }
}
