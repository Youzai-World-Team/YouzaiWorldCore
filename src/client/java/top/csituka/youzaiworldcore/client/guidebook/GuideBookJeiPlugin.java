package top.csituka.youzaiworldcore.client.guidebook;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** 描述中的配方引用使用 JEI 的公开焦点接口，包含模组配方及对应工作方块。 */
@JeiPlugin
public final class GuideBookJeiPlugin implements IModPlugin {
    private static IJeiRuntime runtime;

    @SuppressWarnings("null")
    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("youzaiworldcore", "guide_book");
    }

    @Override
    public void onRuntimeAvailable(@SuppressWarnings("null") IJeiRuntime value) {
        runtime = value;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    public static boolean show(ItemStack stack) {
        if (runtime == null || stack.isEmpty())
            return false;
        runtime.getGuiRuntime().getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory()
                .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack));
        return true;
    }
}
