package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import top.csituka.youzaiworldcore.client.animation.RecipeBookReveal;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiCloseButton;

/** 只包装知识书开关，不延迟窄屏选配方自动关闭或原版的其他输入。 */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookScreenMixin<T extends RecipeBookMenu> extends AbstractContainerScreen<T>
        implements YzuiRecipeBook.Host {
    @Shadow @Final private RecipeBookComponent<?> recipeBookComponent;
    @Unique private Button youzaiworldcore$toggleButton;

    protected RecipeBookScreenMixin(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @ModifyArg(method = "initButton", index = 5, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ImageButton;<init>(IIIILnet/minecraft/client/gui/components/WidgetSprites;Lnet/minecraft/client/gui/components/Button$OnPress;)V"))
    private Button.OnPress youzaiworldcore$wrapBookButton(Button.OnPress action) {
        return button -> {
            if (!YzuiRecipeBook.styleButtons()) {
                action.onPress(button);
                return;
            }
            RecipeBookReveal motion = ((YzuiRecipeBook.Panel) recipeBookComponent).youzaiworldcore$motion();
            youzaiworldcore$toggleButton = button;
            if (recipeBookComponent.isVisible() && !motion.closing()) {
                motion.close(() -> action.onPress(button));
            } else {
                if (!recipeBookComponent.isVisible()) action.onPress(button);
                motion.open();
                if (motion.active()) youzaiworldcore$movePanel(motion);
            }
        };
    }

    @Override
    public void youzaiworldcore$positionBook() {
        RecipeBookReveal motion = ((YzuiRecipeBook.Panel) recipeBookComponent).youzaiworldcore$motion();
        if (!motion.active()) return;
        motion.sample(System.nanoTime());
        if (recipeBookComponent.isVisible()) youzaiworldcore$movePanel(motion);
    }

    @Unique
    private void youzaiworldcore$movePanel(RecipeBookReveal motion) {
        int expanded = recipeBookComponent.updateScreenPosition(width, imageWidth);
        int next = motion.position((width - imageWidth) / 2, expanded);
        int delta = next - leftPos;
        if (delta == 0) return;
        leftPos = next;
        youzaiworldcore$toggleButton.setX(youzaiworldcore$toggleButton.getX() + delta);
        for (var child : children()) {
            if (child instanceof YzuiCloseButton close) close.setX(close.getX() + delta);
        }
    }
}
