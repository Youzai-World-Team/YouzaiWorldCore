package top.csituka.youzaiworldcore.mixin.client;

import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;

/** 只替换背景纹理，搜索框、分类和物品网格仍由配方书按原顺序绘制。 */
@SuppressWarnings("null")
@Mixin(RecipeBookComponent.class)
public class RecipeBookBackgroundMixin {

    @Redirect(
            method = "extractRenderState",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"),
            require = 1
    )
    private void yzwc$recipeBookBackground(
            GuiGraphicsExtractor g,
            RenderPipeline pipeline,
            Identifier texture,
            int x, int y,
            float u, float v,
            int w, int h,
            int texW, int texH
    ) {
        if (!YzuiRecipeBook.newLayout()) {
            // YZUI 关闭：原版 blit 正常执行
            g.blit(pipeline, texture, x, y, u, v, w, h, texW, texH);
            return;
        }

        YzuiTheme.card(g, x - YzuiRecipeBook.STRIP, y, w + YzuiRecipeBook.STRIP, h);
    }
}
