package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.common.Internal;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.gui.input.InputCommands;
import mezz.jei.gui.recipes.CraftingStations;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiJeiRecipeRoutes;
import top.csituka.youzaiworldcore.client.render.YzuiJeiRouteRail;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 左侧工作方块改为当前物品的制作途径选择器，沿用原配方焦点与类别切换。 */
@Mixin(value = RecipesGui.class, remap = false)
public abstract class JeiRecipeRoutesYzuiMixin {
    @Shadow
    @Final
    private IRecipeGuiLogic logic;
    @Shadow
    @Final
    private CraftingStations craftingStations;

    @Shadow
    public abstract boolean isOpen();

    @Shadow
    private void updateLayout() {
    }

    @Unique
    private List<YzuiJeiRecipeRoutes.Route> youzaiworldcore$routes = List.of();
    @Unique
    private boolean youzaiworldcore$routeLayout;

    @SuppressWarnings("null")
    @WrapOperation(method = "updateLayout", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/IRecipeGuiLogic;getCraftingStations()Ljava/util/stream/Stream;"))
    private Stream<Consumer<IIngredientAcceptor<?>>> youzaiworldcore$stations(IRecipeGuiLogic logic,
            Operation<Stream<Consumer<IIngredientAcceptor<?>>>> original) {
        youzaiworldcore$routeLayout = YzuiJeiStyle.enabled();
        youzaiworldcore$routes = youzaiworldcore$routeLayout
                ? YzuiJeiRecipeRoutes.routes(logic, Internal.getJeiRuntime().getRecipeManager())
                : List.of();
        return youzaiworldcore$routes.isEmpty() ? original.call(logic)
                : youzaiworldcore$routes.stream().map(YzuiJeiRecipeRoutes.Route::station);
    }

    @Inject(method = "updateLayout", at = @At("TAIL"))
    private void youzaiworldcore$selection(CallbackInfo ci) {
        if (!((Object) craftingStations instanceof YzuiJeiRouteRail rail))
            return;
        int selected = -1;
        for (int index = 0; index < youzaiworldcore$routes.size(); index++) {
            if (youzaiworldcore$routes.get(index).category().getRecipeType()
                    .equals(logic.getSelectedRecipeCategory().getRecipeType())) {
                selected = index;
                break;
            }
        }
        rail.youzaiworldcore$selectRoute(selected);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void youzaiworldcore$themeChanged(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        if (youzaiworldcore$routeLayout != YzuiJeiStyle.enabled())
            updateLayout();
    }

    @Inject(method = "registerInputCommands", at = @At("HEAD"))
    private void youzaiworldcore$routeInput(InputCommands commands, IInternalKeyMappings keys, CallbackInfo ci) {
        commands.add("切换当前物品的制作途径",
                input -> YzuiJeiStyle.enabled() && isOpen() && input.is(keys.getLeftClick()),
                (screen, input) -> {
                    if (!((Object) craftingStations instanceof YzuiJeiRouteRail rail))
                        return Optional.empty();
                    return craftingStations.getSlotUnderMouse(input.getMouseX(), input.getMouseY())
                            .flatMap(slot -> YzuiJeiRecipeRoutes.action(logic, () -> youzaiworldcore$routes,
                                    rail::youzaiworldcore$routeSlots, slot, () -> YzuiJeiStyle.enabled() && isOpen()));
                });
    }
}
