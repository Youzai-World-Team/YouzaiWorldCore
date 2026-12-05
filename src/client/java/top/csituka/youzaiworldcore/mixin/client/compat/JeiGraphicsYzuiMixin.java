package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 为配方插件的旧式黑/白文字补足对比，不影响其它界面或物品的着色。 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class JeiGraphicsYzuiMixin {
    @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int youzaiworldcore$color(int color) {
        return YzuiJeiStyle.content() ? (color & 0xFF000000) | (YzuiTheme.legacyText(color) & 0xFFFFFF) : color;
    }

    @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence youzaiworldcore$text(FormattedCharSequence text) {
        return YzuiJeiStyle.content() && text != null
                ? YzuiTheme.readableText(text, YzuiTheme.text(), YzuiTheme.palette().surface()) : text;
    }
}
