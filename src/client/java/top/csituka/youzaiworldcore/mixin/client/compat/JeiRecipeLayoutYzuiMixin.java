package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mezz.jei.library.gui.recipes.RecipeLayout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 书签预览也会单独绘制配方布局，不能仅在 RecipesGui 中建立主题上下文。 */
@Mixin(value = RecipeLayout.class, remap = false)
public abstract class JeiRecipeLayoutYzuiMixin {
    @WrapMethod(method = "drawRecipe")
    private void youzaiworldcore$content(GuiGraphicsExtractor g, int mouseX, int mouseY, Operation<Void> original) {
        boolean previous = YzuiJeiStyle.beginContent();
        try {
            original.call(g, mouseX, mouseY);
        } finally {
            YzuiJeiStyle.restoreContent(previous);
        }
    }
}
