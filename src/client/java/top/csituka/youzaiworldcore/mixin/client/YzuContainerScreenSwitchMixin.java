package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.SmithingMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.YzuAnvilScreen;
import top.csituka.youzaiworldcore.client.screen.YzuBeaconScreen;
import top.csituka.youzaiworldcore.client.screen.YzuBrewingStandScreen;
import top.csituka.youzaiworldcore.client.screen.YzuCartographyTableScreen;
import top.csituka.youzaiworldcore.client.screen.YzuContainerScreen;
import top.csituka.youzaiworldcore.client.screen.YzuCrafterScreen;
import top.csituka.youzaiworldcore.client.screen.YzuCraftingScreen;
import top.csituka.youzaiworldcore.client.screen.YzuEnchantmentScreen;
import top.csituka.youzaiworldcore.client.screen.YzuFurnaceScreen;
import top.csituka.youzaiworldcore.client.screen.YzuGrindstoneScreen;
import top.csituka.youzaiworldcore.client.screen.YzuLoomScreen;
import top.csituka.youzaiworldcore.client.screen.YzuShulkerBoxScreen;
import top.csituka.youzaiworldcore.client.screen.YzuSmithingScreen;
import top.csituka.youzaiworldcore.client.screen.YzuStorageScreen;
import top.csituka.youzaiworldcore.client.screen.YzuStonecutterScreen;
import top.csituka.youzaiworldcore.client.screen.YzuiWorkstationScreen;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 拦截 {@link Gui#setScreen(Screen)}，将原版容器/潜影盒/铁砧/锻造台/工作台/酿造台
 * /熔炉/高炉/烟熏炉/附魔台/织布机/制图台/切石机/砂轮/信标/漏斗/发射器/投掷器/合成器屏幕替换为 YZUI 版本。
 * <p>
 * 26.2 中普通箱子、陷阱箱、末影箱、木桶、双格大箱子统一由
 * {@link ContainerScreen}（原 ChestScreen 重命名）承载；潜影盒（含 16 种染色
 * 变体）使用独立的 {@link ShulkerBoxScreen}；铁砧/锻造台继承
 * {@code ItemCombinerScreen}；工作台为配方书屏；酿造台为普通容器屏；
 * 熔炉、高炉、烟熏炉统一继承
 * {@code AbstractFurnaceScreen}（{@code extends AbstractRecipeBookScreen}），
 * 三者共用 {@code FurnaceRecipeBookComponent}。各分支：
 * <ul>
 * <li>{@code yzuiEnabled == false} → 直接返回，原版屏幕原样通过（回退原版）；</li>
 * <li>{@code yzuiEnabled == true} → 按下表替换，原版屏幕的菜单与标题分别经
 * {@link net.minecraft.client.gui.screens.inventory.MenuAccess#getMenu()} 与
 * {@link Screen#getTitle()} 取出：</li>
 * </ul>
 * <table>
 * <tr>
 * <th>原版屏幕</th>
 * <th>YZUI 替换</th>
 * </tr>
 * <tr>
 * <td>{@link ContainerScreen}</td>
 * <td>{@link YzuContainerScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link ShulkerBoxScreen}</td>
 * <td>{@link YzuShulkerBoxScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link HopperScreen} / {@link DispenserScreen}（含投掷器）</td>
 * <td>{@link YzuStorageScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link CrafterScreen}</td>
 * <td>{@link YzuCrafterScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link AnvilScreen}</td>
 * <td>{@link YzuAnvilScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link SmithingScreen}</td>
 * <td>{@link YzuSmithingScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link CraftingScreen}</td>
 * <td>{@link YzuCraftingScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link BrewingStandScreen}</td>
 * <td>{@link YzuBrewingStandScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link FurnaceScreen} / {@link BlastFurnaceScreen} /
 * {@link SmokerScreen}</td>
 * <td>{@link YzuFurnaceScreen}（单一屏幕类，按 {@code menu.getType()} 自动识别）</td>
 * </tr>
 * <tr>
 * <td>{@link EnchantmentScreen}</td>
 * <td>{@link YzuEnchantmentScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link LoomScreen}</td>
 * <td>{@link YzuLoomScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link CartographyTableScreen}</td>
 * <td>{@link YzuCartographyTableScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link StonecutterScreen}</td>
 * <td>{@link YzuStonecutterScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link GrindstoneScreen}</td>
 * <td>{@link YzuGrindstoneScreen}</td>
 * </tr>
 * <tr>
 * <td>{@link BeaconScreen}</td>
 * <td>{@link YzuBeaconScreen}</td>
 * </tr>
 * </table>
 * 替换过程通过静态标志 {@code yzwc$containerSwitchingScreen} 防止递归（嵌套 setScreen 调用
 * 仍会触发本方法与 InventoryScreenSwitchMixin；继承原版的新增屏幕通过 YzuiWorkstationScreen 标记排除）。
 */
@Mixin(Gui.class)
public abstract class YzuContainerScreenSwitchMixin {

    @Unique
    private static final DebugLogger.ModuleLogger youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER = DebugLogger.CLIENT
            .module("YzuContainerScreenSwitch");

    @Unique
    private static boolean yzwc$containerSwitchingScreen = false;

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void yzwc$onSetScreen(Screen newScreen, CallbackInfo ci) {
        if (yzwc$containerSwitchingScreen)
            return;
        if (newScreen instanceof YzuiWorkstationScreen)
            return;
        if (newScreen == null)
            return;
        // 关闭 YZUI 时不接管容器与功能方块屏幕，交还原版（含资源包）绘制。
        if (!ClientExternalSettings.isYzuiEnabled())
            return;
        if (!(newScreen instanceof ContainerScreen || newScreen instanceof ShulkerBoxScreen
                || newScreen instanceof HopperScreen || newScreen instanceof DispenserScreen
                || newScreen instanceof CrafterScreen
                || newScreen instanceof AnvilScreen || newScreen instanceof SmithingScreen
                || newScreen instanceof CraftingScreen || newScreen instanceof BrewingStandScreen
                || newScreen instanceof FurnaceScreen || newScreen instanceof BlastFurnaceScreen
                || newScreen instanceof SmokerScreen
                || newScreen instanceof EnchantmentScreen
                || newScreen instanceof LoomScreen
                || newScreen instanceof CartographyTableScreen
                || newScreen instanceof StonecutterScreen
                || newScreen instanceof GrindstoneScreen || newScreen instanceof BeaconScreen))
            return;

        yzwc$containerSwitchingScreen = true;
        try {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null)
                return;

            if (newScreen instanceof ContainerScreen vanilla) {
                ChestMenu menu = vanilla.getMenu();
                Component title = vanilla.getTitle();
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug(
                        "→ YzuContainerScreen (rows={}, menuType={}, title={})",
                        menu.getRowCount(), menu.getType(), title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuContainerScreen(menu, player.getInventory(), title));
                ci.cancel();
            } else if (newScreen instanceof ShulkerBoxScreen shulker) {
                ShulkerBoxMenu menu = shulker.getMenu();
                Component title = shulker.getTitle();
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug("→ YzuShulkerBoxScreen (title={})",
                        title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuShulkerBoxScreen(menu, player.getInventory(), title));
                ci.cancel();
            } else if (newScreen instanceof HopperScreen hopper) {
                Minecraft.getInstance().gui.setScreen(
                        new YzuStorageScreen(hopper.getMenu(), player.getInventory(), hopper.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof DispenserScreen dispenser) {
                Minecraft.getInstance().gui.setScreen(
                        new YzuStorageScreen(dispenser.getMenu(), player.getInventory(), dispenser.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof CrafterScreen crafter) {
                Minecraft.getInstance().gui.setScreen(
                        new YzuCrafterScreen(crafter.getMenu(), player.getInventory(), crafter.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof AnvilScreen anvil) {
                AnvilMenu menu = anvil.getMenu();
                Component title = anvil.getTitle();
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug("→ YzuAnvilScreen (menuType={}, title={})",
                        menu.getType(), title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuAnvilScreen(menu, player.getInventory(), title));
                ci.cancel();
            } else if (newScreen instanceof SmithingScreen smithing) {
                SmithingMenu menu = smithing.getMenu();
                Component title = smithing.getTitle();
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug("→ YzuSmithingScreen (menuType={}, title={})",
                        menu.getType(), title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuSmithingScreen(menu, player.getInventory(), title));
                ci.cancel();
            } else if (newScreen instanceof CraftingScreen crafting) {
                CraftingMenu menu = crafting.getMenu();
                Component title = crafting.getTitle();
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug("→ YzuCraftingScreen (menuType={}, title={})",
                        menu.getType(), title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuCraftingScreen(menu, player.getInventory(), title));
                ci.cancel();
            } else if (newScreen instanceof BrewingStandScreen brewing) {
                BrewingStandMenu menu = brewing.getMenu();
                Component title = brewing.getTitle();
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug("→ YzuBrewingStandScreen (menuType={}, title={})",
                        menu.getType(), title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuBrewingStandScreen(menu, player.getInventory(), title));
                ci.cancel();
            } else if (newScreen instanceof EnchantmentScreen workstation) {
                DebugLogger.CLIENT.debug("YzuContainerScreen", "替换为 YzuEnchantmentScreen：{}",
                        workstation.getTitle().getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuEnchantmentScreen(workstation.getMenu(), player.getInventory(), workstation.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof LoomScreen workstation) {
                DebugLogger.CLIENT.debug("YzuContainerScreen", "替换为 YzuLoomScreen：{}",
                        workstation.getTitle().getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuLoomScreen(workstation.getMenu(), player.getInventory(), workstation.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof CartographyTableScreen workstation) {
                DebugLogger.CLIENT.debug("YzuContainerScreen", "替换为 YzuCartographyTableScreen：{}",
                        workstation.getTitle().getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuCartographyTableScreen(workstation.getMenu(), player.getInventory(),
                                workstation.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof StonecutterScreen workstation) {
                DebugLogger.CLIENT.debug("YzuContainerScreen", "替换为 YzuStonecutterScreen：{}",
                        workstation.getTitle().getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuStonecutterScreen(workstation.getMenu(), player.getInventory(), workstation.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof GrindstoneScreen workstation) {
                DebugLogger.CLIENT.debug("YzuContainerScreen", "替换为 YzuGrindstoneScreen：{}",
                        workstation.getTitle().getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuGrindstoneScreen(workstation.getMenu(), player.getInventory(), workstation.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof BeaconScreen workstation) {
                DebugLogger.CLIENT.debug("YzuContainerScreen", "替换为 YzuBeaconScreen：{}",
                        workstation.getTitle().getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuBeaconScreen(workstation.getMenu(), player.getInventory(), workstation.getTitle()));
                ci.cancel();
            } else if (newScreen instanceof FurnaceScreen || newScreen instanceof BlastFurnaceScreen
                    || newScreen instanceof SmokerScreen) {
                // 三种 furnace 屏幕统一替换为 YzuFurnaceScreen（通过 menu.getType() 自动识别类型）
                AbstractFurnaceMenu menu;
                Component title;
                String sourceKind;
                if (newScreen instanceof FurnaceScreen furnace) {
                    menu = furnace.getMenu();
                    title = furnace.getTitle();
                    sourceKind = "FurnaceScreen";
                } else if (newScreen instanceof BlastFurnaceScreen blast) {
                    menu = blast.getMenu();
                    title = blast.getTitle();
                    sourceKind = "BlastFurnaceScreen";
                } else {
                    SmokerScreen smoker = (SmokerScreen) newScreen;
                    menu = smoker.getMenu();
                    title = smoker.getTitle();
                    sourceKind = "SmokerScreen";
                }
                youzaiworldcore$YZWC_CONTAINER_SWITCH_LOGGER.debug(
                        "→ YzuFurnaceScreen (source={}, menuType={}, title={})",
                        sourceKind, menu.getType(), title.getString());
                Minecraft.getInstance().gui.setScreen(
                        new YzuFurnaceScreen(menu, player.getInventory(), title));
                ci.cancel();
            }
        } catch (Exception e) {
            // 替换失败时保持原版屏幕，不阻断玩家操作
            DebugLogger.CLIENT.exception("YzuContainerScreen", "替换工作方块或容器屏幕失败，回退原版", e);
        } finally {
            yzwc$containerSwitchingScreen = false;
        }
    }
}
