package top.csituka.youzaiworldcore.client.screen.options;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.multiplayer.RestrictionsScreen;
import net.minecraft.client.gui.screens.options.InWorldGameRulesScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.client.gui.screens.options.UnsupportedGraphicsWarningScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.stats.StatsCounter;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.stats.YzuiAdvancementsScreen;
import top.csituka.youzaiworldcore.client.screen.stats.YzuiStatsScreen;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 在 Gui 屏幕切换入口为原版设置、统计信息与进度选择对应的 YZUI 页面。 */
public final class YzuiSettingsRouter {
    private record HostLink(WeakReference<Screen> screen, Screen origin, boolean inWorld,
            boolean options, boolean vanillaRoot, String anchor) {
    }

    private static final Map<Screen, HostLink> HOSTS = new WeakHashMap<>();
    private static final Map<Screen, Screen> COMPATIBILITY = new WeakHashMap<>();

    private YzuiSettingsRouter() {
    }

    /** 仅由客户端主线程调用。身份映射使模组回调中的原版父屏幕能返回原来的 MD3 页面。 */
    @SuppressWarnings("null")
    public static Screen resolve(Screen target) {
        if (target == null)
            return null;
        // 模组配置和外观入口始终复用同一套分页，只有内含原版选项的页面随开关退出。
        boolean coreEntry = target instanceof YouzaiWorldCoreSettingsScreen;
        if (!ClientExternalSettings.usesNewLayout() && !coreEntry) {
            if (target instanceof YzuiAdvancementsScreen advancements)
                return advancements.vanillaScreen();
            if (target instanceof YzuiStatsScreen statistics)
                return statistics.vanillaScreen();
            if (target instanceof YzuiOptionsScreen settings)
                return settings.isCoreOnly() ? settings : settings.legacyScreen();
            if (target instanceof YzuiGameRulesScreen rules)
                return rules.settingsParent().legacyScreen();
            if (target.getClass() == OptionsScreen.class
                    && (HOSTS.containsKey(target) || COMPATIBILITY.containsKey(target))) {
                OptionsScreen options = (OptionsScreen) target;
                Screen parent = options.getLastScreen();
                if (parent instanceof YzuiOptionsScreen settings)
                    parent = settings.origin();
                return new OptionsScreen(parent, Minecraft.getInstance().options);
            }
            return target;
        }
        if (target instanceof YzuiOptionsScreen || target instanceof YzuiGameRulesScreen
                || target instanceof YzuiStatsScreen || target instanceof YzuiAdvancementsScreen)
            return target;
        Screen current = Minecraft.getInstance().gui.screen();
        if (COMPATIBILITY.containsKey(target))
            return target;
        if (COMPATIBILITY.containsKey(current) && target != COMPATIBILITY.get(current) && !HOSTS.containsKey(target)
                && !coreEntry
                && !(target instanceof TitleScreen) && !(target instanceof PauseScreen)) {
            COMPATIBILITY.put(target, COMPATIBILITY.get(current));
            return target;
        }
        // 保留调用方传入的父页和数据来源，第三方子类沿用自己的界面。
        if (target.getClass() == AdvancementsScreen.class) {
            return new YzuiAdvancementsScreen(SettingsWidgets.read(target, "lastScreen", Screen.class),
                    SettingsWidgets.read(target, "advancements", ClientAdvancements.class));
        }
        if (target.getClass() == StatsScreen.class) {
            return new YzuiStatsScreen(SettingsWidgets.read(target, "lastScreen", Screen.class),
                    SettingsWidgets.read(target, "stats", StatsCounter.class));
        }
        if (target.getClass() == VideoSettingsScreen.class && SettingsCompatibility.sodiumAvailable()) {
            return SettingsCompatibility.createSodiumScreen(SettingsWidgets.read(target, "lastScreen", Screen.class));
        }
        HostLink link = HOSTS.get(target);
        if (link != null) {
            Screen host = link.screen.get();
            if (host != null)
                return host;
            // 第三方页面可能只保存了原版父屏幕；即便旧外壳已被 GC，也恢复到 MD3 页面。
            if (link.options) {
                @SuppressWarnings("null")
                Screen source = link.vanillaRoot && !(target instanceof OptionsScreen)
                        ? new OptionsScreen(link.origin, Minecraft.getInstance().options)
                        : target;
                YzuiOptionsScreen restored = new YzuiOptionsScreen(source, link.origin, link.inWorld);
                if (link.anchor != null)
                    restored.reveal(link.anchor);
                return restored;
            }
        }

        // 先还原已嵌入的控件模型；独立入口只显示模组分页，并保留各自的返回页面。
        if (target instanceof YouzaiWorldCoreSettingsScreen core)
            return new YzuiOptionsScreen(core, core.parentScreen(), Minecraft.getInstance().level != null);

        // 链接确认也可来自主菜单、聊天或更新页，统一使用弹窗布局并保留原版回调。
        if (target.getClass() == ConfirmLinkScreen.class) {
            YzuiOptionsScreen parent = current instanceof YzuiOptionsScreen settings ? settings : null;
            return new YzuiOptionsScreen(target, parent == null ? current : parent.origin(),
                    Minecraft.getInstance().level != null, parent == null ? null : parent.rootSettings());
        }

        if (target.getClass() == OptionsScreen.class) {
            OptionsScreen original = (OptionsScreen) target;
            boolean inWorld = Minecraft.getInstance().level != null;
            // 已初始化的选项页可能被第三方布局调整过，重新收集原版控件。
            OptionsScreen source = original.children().isEmpty() ? original
                    : new OptionsScreen(original.getLastScreen(), Minecraft.getInstance().options);
            YzuiOptionsScreen host = new YzuiOptionsScreen(source, original.getLastScreen(), inWorld);
            if (source != original)
                remember(original, host);
            return host;
        }
        if (current instanceof YzuiOptionsScreen parent && isVanillaPage(target)) {
            if (UnifiedSettingsPage.contains(target)) {
                YzuiOptionsScreen root = parent.rootSettings();
                if (root == null)
                    root = new YzuiOptionsScreen(
                            new OptionsScreen(parent.origin(), Minecraft.getInstance().options), parent.origin(),
                            parent.inWorld());
                root.reveal(UnifiedSettingsPage.anchor(target));
                remember(target, root);
                return root;
            }
            if (target.getClass() == InWorldGameRulesScreen.class) {
                if (Minecraft.getInstance().getConnection() == null)
                    return target;
                YzuiGameRulesScreen screen = new YzuiGameRulesScreen(parent);
                remember(target, screen);
                return screen;
            }
            return new YzuiOptionsScreen(target, parent.origin(), parent.inWorld(), parent);
        }
        if (UnifiedSettingsPage.contains(target)) {
            Screen origin = SettingsWidgets.read(target, "lastScreen", Screen.class);
            boolean inWorld = Minecraft.getInstance().level != null;
            YzuiOptionsScreen root = origin instanceof YzuiOptionsScreen parent ? parent.rootSettings() : null;
            if (root == null)
                root = new YzuiOptionsScreen(new OptionsScreen(origin, Minecraft.getInstance().options), origin,
                        inWorld);
            root.reveal(UnifiedSettingsPage.anchor(target));
            remember(target, root);
            return root;
        }
        if (target instanceof OptionsSubScreen && isVanillaPage(target)) {
            // 语言选择、按键绑定等具有独立交互流程的页面继续使用专用布局。
            Screen origin = SettingsWidgets.read(target, "lastScreen", Screen.class);
            return new YzuiOptionsScreen(target, origin, Minecraft.getInstance().level != null);
        }
        if (current instanceof YzuiGameRulesScreen rules && target.getClass() == ConfirmScreen.class) {
            return new YzuiOptionsScreen(target, rules.settingsParent().origin(), rules.settingsParent().inWorld(),
                    rules.settingsParent().rootSettings());
        }
        return target;
    }

    private static boolean isVanillaPage(Screen screen) {
        // 第三方的子类可能有自己的交互与画面，使用它们自己的页面。
        if (!screen.getClass().getName().startsWith("net.minecraft.client.gui.screens."))
            return false;
        return screen instanceof OptionsSubScreen || screen instanceof WorldOptionsScreen
                || screen instanceof PackSelectionScreen || screen instanceof TelemetryInfoScreen
                || screen instanceof CreditsAndAttributionScreen || screen instanceof RestrictionsScreen
                || screen instanceof InWorldGameRulesScreen || screen instanceof ConfirmScreen
                || screen instanceof UnsupportedGraphicsWarningScreen
                || screen instanceof WinScreen && !SettingsWidgets.read(screen, "poem", Boolean.class);
    }

    static void remember(Screen source, Screen host) {
        if (host instanceof YzuiOptionsScreen options) {
            HOSTS.put(source, new HostLink(new WeakReference<>(host), options.origin(), options.inWorld(), true,
                    options.isUnified() && !options.isCoreOnly(), options.isUnified() ? UnifiedSettingsPage.anchor(source) : null));
        } else {
            HOSTS.put(source, new HostLink(new WeakReference<>(host), null, false, false, false, null));
        }
    }

    static void openCompatibility(YzuiOptionsScreen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        @SuppressWarnings("null")
        OptionsScreen screen = new OptionsScreen(parent, minecraft.options);
        COMPATIBILITY.put(screen, parent.origin());
        DebugLogger.CLIENT.debug("YzuiSettings", "打开原版选项兼容入口");
        minecraft.gui.setScreen(screen);
    }
}
