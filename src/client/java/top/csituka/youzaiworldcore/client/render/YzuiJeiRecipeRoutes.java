package top.csituka.youzaiworldcore.client.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.common.input.interaction.IInputInteraction;
import mezz.jei.common.input.interaction.InputAction;

/** 左侧列表只从当前物品已有的配方类别生成，切换时保留 JEI 的原始物品焦点。 */
public final class YzuiJeiRecipeRoutes {
    /** 一个配方类别及其代表工作方块；同组多个方块继续按 JEI 原有方式轮播。 */
    public record Route(IRecipeCategory<?> category, Consumer<IIngredientAcceptor<?>> station) {
    }

    private YzuiJeiRecipeRoutes() {
    }

    /** 没有工作方块图标的类别仍由顶部标签访问，不制造不可点击的占位格。 */
    public static List<Route> routes(IRecipeGuiLogic logic, IRecipeManager manager) {
        List<Route> routes = new ArrayList<>();
        for (IRecipeCategory<?> category : logic.getRecipeCategories()) {
            manager.createCraftingStationLookup(category.getRecipeType()).getGroups().findFirst()
                    .ifPresent(station -> routes.add(new Route(category, station)));
        }
        return List.copyOf(routes);
    }

    /** 只接受当前布局中的真实槽位，避免空白边缘或旧弹层命中造成错误切换。 */
    public static Optional<Route> atSlot(List<Route> routes, List<IRecipeSlotDrawable> slots,
            IRecipeSlotDrawable slot) {
        if (routes == null || slots == null || slot == null)
            return Optional.empty();
        int index = slots.indexOf(slot);
        return index >= 0 && index < routes.size() ? Optional.of(routes.get(index)) : Optional.empty();
    }

    /** 延续 JEI 的按下/释放协议；移出槽位、旧布局或关闭主题后不执行先前的选择。 */
    @SuppressWarnings("null")
    public static Optional<IInputInteraction> action(IRecipeGuiLogic logic, Supplier<List<Route>> routes,
            Supplier<List<IRecipeSlotDrawable>> slots, RecipeSlotUnderMouse slot, BooleanSupplier available) {
        return atSlot(routes.get(), slots.get(), slot.slot())
                .map(route -> InputAction.run(() -> logic.setRecipeCategory(route.category()))
                        .within(slot::isMouseOver)
                        .when(() -> available.getAsBoolean()
                                && atSlot(routes.get(), slots.get(), slot.slot()).filter(route::equals).isPresent()));
    }
}
