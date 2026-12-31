package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiToast;

/** 正在播放提示共用静态绘制入口，保留原版动态音符。 */
@Mixin(NowPlayingToast.class)
public abstract class YzuiNowPlayingToastMixin {
    @WrapOperation(method = "extractToast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private static void youzaiworldcore$card(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, Operation<Void> original) {
        if (YzuiTheme.enabled()) YzuiToast.card(g, x, y, width, height);
        else original.call(g, pipeline, sprite, x, y, width, height);
    }

    @WrapOperation(method = "extractToast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
    private static void youzaiworldcore$song(GuiGraphicsExtractor g, Font font, Component song,
            int x, int y, int color, Operation<Void> original) {
        if (YzuiTheme.enabled()) YzuiToast.text(g, font, song.getVisualOrderText(), x, y, color);
        else original.call(g, font, song, x, y, color);
    }
}
