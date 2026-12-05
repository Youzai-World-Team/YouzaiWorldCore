package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 仅在背包的 try/finally 提取范围内适配共享绘制入口，覆盖 GUI 插件的文字。 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class SophisticatedGraphicsYzuiMixin {
    @Inject(method = "blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$texture(RenderPipeline pipeline, Identifier texture, int x, int y,
            float u, float v, int width, int height, int textureWidth, int textureHeight, CallbackInfo ci) {
        if (pipeline != RenderPipelines.GUI_TEXTURED || textureWidth != 256 || textureHeight != 256) return;
        if (YzuiSophisticatedStyle.texture((GuiGraphicsExtractor) (Object) this, texture, x, y,
                u, v, width, height)) ci.cancel();
    }

    // String、Component 及居中文字最终都委托到这一重载，避免重复调色。
    @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int youzaiworldcore$textColor(int color) {
        return YzuiSophisticatedStyle.active()
                ? (color & 0xFF000000) | (YzuiTheme.legacyText(color) & 0xFFFFFF) : color;
    }

    @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence youzaiworldcore$styledText(FormattedCharSequence text) {
        return YzuiSophisticatedStyle.active() && text != null
                ? YzuiTheme.readableText(text, YzuiTheme.text(), YzuiTheme.palette().surface()) : text;
    }
}
