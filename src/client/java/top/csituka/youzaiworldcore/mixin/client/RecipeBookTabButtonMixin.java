package top.csituka.youzaiworldcore.mixin.client;

import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;

/** YZUI 配方书分类用底色表示选中，悬停与键盘焦点只提亮底色。 */
@Mixin(RecipeBookTabButton.class)
public class RecipeBookTabButtonMixin implements YzuiRecipeBook.Tab {

    @Unique private YzuiListRow youzaiworldcore$row;

    @Override
    public void youzaiworldcore$setRow(YzuiListRow row) {
        youzaiworldcore$row = row;
    }

    @Shadow
    private boolean selected;

    @Shadow
    private RecipeBookComponent.TabInfo tabInfo;

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void yzwc$tabContents(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if (!YzuiRecipeBook.styleButtons())
            return;
        RecipeBookTabButton self = (RecipeBookTabButton) (Object) this;
        int x = self.getX(), y = self.getY(), w = self.getWidth(), h = self.getHeight();
        boolean highlight = self.isHovered() || YzuiControls.keyboardFocus(self.isFocused());
        YzuiListRow row = youzaiworldcore$row;
        if (row != null && YzuiRecipeBook.newLayout()) {
            row.draw(g, x, y, w, h, highlight ? 1f : 0f, false, selected, self.getAlpha());
            YzuiRipple.draw(g, self, x, y, w, h, row.topLeft(), row.topRight(), row.bottomLeft(), row.bottomRight(),
                    YzuiTheme.text(), self.getAlpha());
        } else {
            YzuiRipple.button(g, self, x, y, w, h, highlight ? 1f : 0f, false, self.active, self.getAlpha(),
                    selected ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT);
        }
        ItemStack icon = tabInfo.primaryIcon();
        if (icon != null && !icon.isEmpty())
            g.fakeItem(icon, x + (w - 16) / 2, y + (h - 16) / 2);
        ci.cancel();
    }
}
