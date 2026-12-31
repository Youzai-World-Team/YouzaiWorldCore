package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.FriendToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiToast;

/** 只替换原版通知自身的背景精灵，物品、头像和教程图标继续由原版绘制。 */
@Mixin({SystemToast.class, AdvancementToast.class, FriendToast.class, RecipeToast.class, TutorialToast.class})
public abstract class YzuiToastMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void youzaiworldcore$card(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, Operation<Void> original) {
        if (YzuiTheme.enabled()) YzuiToast.card(g, x, y, width, height);
        else original.call(g, pipeline, sprite, x, y, width, height);
    }
}
