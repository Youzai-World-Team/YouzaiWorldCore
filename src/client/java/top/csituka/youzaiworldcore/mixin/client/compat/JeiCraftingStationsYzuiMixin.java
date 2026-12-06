package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.common.gui.elements.ScalableDrawable;
import mezz.jei.gui.recipes.CraftingStations;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiJeiRouteRail;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 工作方块原有间距为 16 像素，按实际槽位绘制底板和当前途径标记。 */
@Mixin(value = CraftingStations.class, remap = false)
public abstract class JeiCraftingStationsYzuiMixin implements YzuiJeiRouteRail {
    @Shadow @Final private List<IRecipeSlotDrawable> recipeSlots;
    @Unique private int youzaiworldcore$selectedRoute = -1;

    @Override
    public List<IRecipeSlotDrawable> youzaiworldcore$routeSlots() { return List.copyOf(recipeSlots); }

    @Override
    public void youzaiworldcore$selectRoute(int index) { youzaiworldcore$selectedRoute = index; }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lmezz/jei/common/gui/elements/ScalableDrawable;draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V"))
    private void youzaiworldcore$slots(ScalableDrawable background, GuiGraphicsExtractor g,
            int x, int y, int width, int height, Operation<Void> original) {
        if (!YzuiJeiStyle.enabled()) {
            original.call(background, g, x, y, width, height);
            return;
        }
        for (IRecipeSlotDrawable slot : recipeSlots) {
            var area = slot.getAreaIncludingBackground();
            YzuiTheme.drawSlot(g, area.getX(), area.getY(), area.getWidth(), area.getHeight(), 3, false);
        }
    }

    @Inject(method = "draw", at = @At("TAIL"))
    private void youzaiworldcore$selected(GuiGraphicsExtractor g, int mouseX, int mouseY,
            CallbackInfoReturnable<Optional<IRecipeSlotDrawable>> cir) {
        if (!YzuiJeiStyle.enabled() || youzaiworldcore$selectedRoute < 0 || youzaiworldcore$selectedRoute >= recipeSlots.size()) return;
        var area = recipeSlots.get(youzaiworldcore$selectedRoute).getAreaIncludingBackground();
        YzuiTheme.border(g, area.getX(), area.getY(), area.getWidth(), area.getHeight(), 3, YzuiTheme.primary());
    }
}
