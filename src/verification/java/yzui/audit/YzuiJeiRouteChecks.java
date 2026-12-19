package yzui.audit;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.recipe.ICraftingStationLookup;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.common.input.InputPhase;
import mezz.jei.common.input.UserInput;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonInfo;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.client.render.YzuiJeiRecipeRoutes;

/** 使用实际 JEI 输入交互类执行制作途径选择，不启动 Minecraft。 */
public final class YzuiJeiRouteChecks {
    private static int checks;

    private static void check(boolean value, String description) {
        if (!value)
            throw new AssertionError(description);
        checks++;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Function<String, Object> values) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (self, method, args) -> {
            return switch (method.getName()) {
                case "equals" -> self == args[0];
                case "hashCode" -> System.identityHashCode(self);
                case "toString" -> type.getSimpleName();
                default -> values.apply(method.getName());
            };
        });
    }

    private static IRecipeCategory<?> category(String name) {
        @SuppressWarnings("null")
        IRecipeType<?> type = IRecipeType.create("audit", name, String.class);
        return proxy(IRecipeCategory.class, method -> method.equals("getRecipeType") ? type : null);
    }

    @SuppressWarnings("null")
    public static void main(String[] args) {
        IRecipeCategory<?> furnace = category("smelting"), blast = category("blasting"), smoker = category("smoking"),
                info = category("information");
        var available = List.of(furnace, blast, smoker, info);
        var selected = new AtomicReference<IRecipeCategory<?>>(furnace);
        IFocus<?> oreFocus = proxy(IFocus.class, method -> null);
        List<IFocus<?>> focuses = List.of(oreFocus);
        IRecipeGuiLogic logic = (IRecipeGuiLogic) Proxy.newProxyInstance(IRecipeGuiLogic.class.getClassLoader(),
                new Class<?>[] { IRecipeGuiLogic.class }, (self, method, values) -> {
                    return switch (method.getName()) {
                        case "getRecipeCategories" -> available;
                        case "getSelectedRecipeCategory" -> selected.get();
                        case "getFocuses" -> focuses;
                        case "setRecipeCategory" -> {
                            selected.set((IRecipeCategory<?>) values[0]);
                            yield null;
                        }
                        default -> throw new AssertionError("不得替换当前物品焦点：" + method.getName());
                    };
                });
        Consumer<IIngredientAcceptor<?>> icon = acceptor -> {
        };
        IRecipeManager manager = (IRecipeManager) Proxy.newProxyInstance(IRecipeManager.class.getClassLoader(),
                new Class<?>[] { IRecipeManager.class }, (self, method, values) -> {
                    if (!method.getName().equals("createCraftingStationLookup"))
                        throw new AssertionError(method.getName());
                    boolean missing = values[0].equals(info.getRecipeType());
                    return proxy(ICraftingStationLookup.class, name -> name.equals("getGroups")
                            ? (missing ? Stream.empty() : Stream.of(icon, icon))
                            : null);
                });
        var routes = YzuiJeiRecipeRoutes.routes(logic, manager);
        check(routes.size() == 3, "每个可用类别只创建一个途径；没有图标的类别不创建空格");
        check(routes.get(0).category() == furnace && routes.get(1).category() == blast, "途径顺序与当前物品的类别一致");
        IRecipeSlotDrawable furnaceSlot = slot(0), blastSlot = slot(16), smokerSlot = slot(32), oldSlot = slot(48);
        var slots = List.of(furnaceSlot, blastSlot, smokerSlot);
        var currentRoutes = new AtomicReference<>(routes);
        var currentSlots = new AtomicReference<>(slots);
        var active = new AtomicBoolean(true);
        @SuppressWarnings("null")
        var blastUnderMouse = new RecipeSlotUnderMouse(blastSlot, 0, 0);
        check(YzuiJeiRecipeRoutes.atSlot(routes, slots, blastSlot).orElseThrow().category() == blast, "真实槽位映射到高炉途径");
        check(YzuiJeiRecipeRoutes.atSlot(routes, slots, oldSlot).isEmpty(), "旧槽位不能参与当前布局选择");
        check(YzuiJeiRecipeRoutes.atSlot(routes, slots, null).isEmpty(), "空槽位安全返回");
        var action = YzuiJeiRecipeRoutes
                .action(logic, currentRoutes::get, currentSlots::get, blastUnderMouse, active::get).orElseThrow();
        action.complete(new Pointer(18, 4));
        check(selected.get() == blast, "点击高炉只切换到高炉类别");
        check(logic.getFocuses() == focuses, "切换后仍保留原物品焦点");
        selected.set(furnace);
        action.complete(new Pointer(60, 4));
        check(selected.get() == furnace, "鼠标移出槽位后释放不触发途径切换");
        active.set(false);
        action.complete(new Pointer(18, 4));
        check(selected.get() == furnace, "关闭主题或窗口后不执行旧操作");
        active.set(true);
        currentSlots.set(List.of(furnaceSlot, oldSlot, smokerSlot));
        action.complete(new Pointer(18, 4));
        check(selected.get() == furnace, "布局更新后旧槽位操作失效");
        currentSlots.set(slots);
        currentRoutes.set(List.of(routes.get(0), routes.get(2), routes.get(1)));
        action.complete(new Pointer(18, 4));
        check(selected.get() == furnace, "同一位置换成其他类别后不执行旧选择");
        check(YzuiJeiRecipeRoutes.action(logic, currentRoutes::get, currentSlots::get,
                new RecipeSlotUnderMouse(oldSlot, 0, 0), active::get).isEmpty(), "空白或过期位置不吞掉其他操作");
        System.out.println("JEI 制作途径与真实输入交互回归通过：" + checks + " 项。");
    }

    private static IRecipeSlotDrawable slot(int x) {
        return (IRecipeSlotDrawable) Proxy.newProxyInstance(IRecipeSlotDrawable.class.getClassLoader(),
                new Class<?>[] { IRecipeSlotDrawable.class }, (self, method, values) -> {
                    return switch (method.getName()) {
                        case "equals" -> self == values[0];
                        case "hashCode" -> System.identityHashCode(self);
                        case "isMouseOver" -> (double) values[0] >= x && (double) values[0] < x + 16
                                && (double) values[1] >= 0 && (double) values[1] < 16;
                        default -> null;
                    };
                });
    }

    private static final class Pointer extends UserInput {
        private final double x, y;

        private Pointer(double x, double y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public double getMouseX() {
            return x;
        }

        @Override
        public double getMouseY() {
            return y;
        }

        @Override
        public @NonNull UserInput withMousePosition(double x, double y) {
            return new Pointer(x, y);
        }

        @Override
        public @NonNull InputPhase getPhase() {
            return InputPhase.RELEASE;
        }

        @Override
        public boolean isAllowedChatCharacter() {
            return false;
        }

        @Override
        public InputConstants.@NonNull Key getKey() {
            return InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_LEFT);
        }

        @Override
        public int getModifiers() {
            return 0;
        }

        @Override
        public @NonNull InputWithModifiers getInputWithModifiers() {
            return new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, getModifiers());
        }
    }
}
