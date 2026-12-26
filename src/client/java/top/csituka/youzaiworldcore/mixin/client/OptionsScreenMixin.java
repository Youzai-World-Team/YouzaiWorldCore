package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 修改「选项」页面：
 * - 删除「在线选项...」（{@code options.online}）和「视场角选项」（{@code options.fov}）
 * - 在标题文本下方独占一行添加「YouzaiWorldCore 设置...」（由
 * {@link top.csituka.youzaiworldcore.client.screen.options.OptionsSettingsButtonPlacer}
 * 摆放）
 * - 将「遥测数据...」按钮替换为「已安装的模组...」，打开 ModMenu 主界面
 * <p>
 * 注意：替换按钮时也会将其注册到 {@link GridLayout} 的 children 列表中，
 * 确保窗口最大化/缩放时按钮能跟随 GridLayout 重新布局，避免位置偏移。
 */
@Mixin(OptionsScreen.class)
public class OptionsScreenMixin {

    @Unique
    private static final DebugLogger.ModuleLogger youzaiworldcore$LOGGER = DebugLogger.CLIENT
            .module("OptionsScreenMixin");
    private static final String MODS_SCREEN_CLASS = "com.terraformersmc.modmenu.gui.ModsScreen";
    private static boolean modMenuChecked = false;
    private static Class<?> modsScreenClass = null;

    /**
     * 缓存反射 Field，避免每次 init() 都重复查找
     */
    private static Field optionsScreenLayoutField;
    private static Field headerFooterContentsField;
    private static Field frameLayoutChildrenField;
    private static Field gridLayoutChildrenField;
    private static Field childWrapperChildField;
    private static Field gridChildRowField;
    private static Field gridChildColField;
    private static Field gridChildOccupiedRowsField;
    private static Field gridChildOccupiedColsField;
    private static Field gridChildSettingsField;
    private static Constructor<?> gridChildConstructor;
    private static boolean reflectionReady = false;

    /** 允许保留的选项页面按钮翻译键白名单 */
    private static final java.util.Set<String> ALLOWED_OPTION_KEYS = java.util.Set.of(
            "options.skinCustomisation",
            "options.sounds",
            "options.video",
            "options.controls",
            "options.language",
            "options.chat",
            "options.resourcepack",
            "options.accessibility",
            "options.credits_and_attribution",
            "options.worldOptions.button",
            "options.youzaiworldcore.installed_mods",
            "options.youzaiworldcore.settings");

    // ============ 反射初始化（layout 结构遍历） ============

    /**
     * 初始化所有需要用到的反射 Field 和 Constructor，只执行一次。
     */
    private static void initReflection() {
        if (reflectionReady)
            return;
        try {
            // 1. OptionsScreen.layout → HeaderAndFooterLayout
            optionsScreenLayoutField = OptionsScreen.class.getDeclaredField("layout");
            optionsScreenLayoutField.setAccessible(true);

            // 2. HeaderAndFooterLayout.headerFrame / contentsFrame → FrameLayout
            headerFooterContentsField = HeaderAndFooterLayout.class.getDeclaredField("contentsFrame");
            headerFooterContentsField.setAccessible(true);

            // 3. FrameLayout.children → List<FrameLayout.ChildContainer>
            frameLayoutChildrenField = FrameLayout.class.getDeclaredField("children");
            frameLayoutChildrenField.setAccessible(true);

            // 4. GridLayout.children → List<GridLayout.ChildContainer>
            gridLayoutChildrenField = GridLayout.class.getDeclaredField("children");
            gridLayoutChildrenField.setAccessible(true);

            // 5. AbstractLayout.AbstractChildWrapper → 内部类是包级可见，通过 Class.forName 访问
            Class<?> childWrapperClass = Class
                    .forName("net.minecraft.client.gui.layouts.AbstractLayout$AbstractChildWrapper");
            childWrapperChildField = childWrapperClass.getField("child");

            // 6. GridLayout.ChildContainer 的私有字段
            Class<?> childContainerClass = Class.forName("net.minecraft.client.gui.layouts.GridLayout$ChildContainer");
            gridChildRowField = childContainerClass.getDeclaredField("row");
            gridChildRowField.setAccessible(true);
            gridChildColField = childContainerClass.getDeclaredField("column");
            gridChildColField.setAccessible(true);
            gridChildOccupiedRowsField = childContainerClass.getDeclaredField("occupiedRows");
            gridChildOccupiedRowsField.setAccessible(true);
            gridChildOccupiedColsField = childContainerClass.getDeclaredField("occupiedColumns");
            gridChildOccupiedColsField.setAccessible(true);

            // 7. AbstractChildWrapper.layoutSettings → 复制到新 ChildContainer
            gridChildSettingsField = childWrapperClass.getField("layoutSettings");

            // 8. 构造函数：GridLayout.ChildContainer(LayoutElement, int row, int col, int
            // occupiedRows, int occupiedColumns, LayoutSettings)
            gridChildConstructor = childContainerClass.getDeclaredConstructor(
                    LayoutElement.class, int.class, int.class, int.class, int.class,
                    net.minecraft.client.gui.layouts.LayoutSettings.class);
            gridChildConstructor.setAccessible(true);

            reflectionReady = true;
            if (ClientExternalSettings.getLogLevel() > 0) {
                youzaiworldcore$LOGGER.debug("Reflection fields initialized for GridLayout manipulation");
            }
        } catch (ReflectiveOperationException e) {
            youzaiworldcore$LOGGER.error("Failed to initialize reflection for GridLayout manipulation", e);
        }
    }

    /**
     * 从 {@link OptionsScreen} 的 layout 层级中遍历找到 {@link GridLayout} 实例。
     * 路径：OptionsScreen.layout → HeaderAndFooterLayout.contentsFrame →
     * FrameLayout.children → GridLayout
     */
    private static GridLayout findGridLayout(OptionsScreen screen) {
        try {
            initReflection();
            if (!reflectionReady)
                return null;

            HeaderAndFooterLayout headerFooter = (HeaderAndFooterLayout) optionsScreenLayoutField.get(screen);
            FrameLayout contentsFrame = (FrameLayout) headerFooterContentsField.get(headerFooter);
            List<?> frameChildren = (List<?>) frameLayoutChildrenField.get(contentsFrame);

            for (Object container : frameChildren) {
                LayoutElement child = (LayoutElement) childWrapperChildField.get(container);
                if (child instanceof GridLayout grid) {
                    return grid;
                }
            }
            youzaiworldcore$LOGGER.warn("GridLayout not found in layout hierarchy");
        } catch (ReflectiveOperationException e) {
            youzaiworldcore$LOGGER.error("Failed to find GridLayout", e);
        }
        return null;
    }

    /**
     * 在 {@link GridLayout} 的 children 列表中寻找包裹 {@code targetWidget} 的
     * ChildContainer，
     * 将其替换为包裹 {@code newWidget} 的新容器，使新按钮参与 GridLayout 布局。
     *
     * @return 替换成功返回 true
     */
    private static boolean replaceInGridLayout(GridLayout grid, AbstractWidget targetWidget, AbstractWidget newWidget) {
        try {
            initReflection();
            if (!reflectionReady)
                return false;

            List<?> gridChildren = (List<?>) gridLayoutChildrenField.get(grid);
            if (gridChildren == null)
                return false;

            for (int i = 0; i < gridChildren.size(); i++) {
                Object container = gridChildren.get(i);
                LayoutElement child = (LayoutElement) childWrapperChildField.get(container);
                if (child == targetWidget) {
                    // 读取原始 ChildContainer 的 grid 位置信息
                    int row = gridChildRowField.getInt(container);
                    int col = gridChildColField.getInt(container);
                    int occupiedRows = gridChildOccupiedRowsField.getInt(container);
                    int occupiedCols = gridChildOccupiedColsField.getInt(container);
                    Object layoutSettings = gridChildSettingsField.get(container);

                    Object newContainer = gridChildConstructor.newInstance(
                            newWidget, row, col, occupiedRows, occupiedCols, layoutSettings);

                    // 替换列表中的条目（强制转型以突破通配符限制）
                    @SuppressWarnings("unchecked")
                    List<Object> gridList = (List<Object>) gridChildren;
                    gridList.set(i, newContainer);

                    if (ClientExternalSettings.getLogLevel() > 0) {
                        youzaiworldcore$LOGGER.debug(
                                "Replaced telemetry button with mods button in GridLayout at (col={}, row={})", col,
                                row);
                    }
                    return true;
                }
            }
            youzaiworldcore$LOGGER.warn("Telemetry button not found in GridLayout children");
        } catch (ReflectiveOperationException e) {
            youzaiworldcore$LOGGER.error("Failed to replace button in GridLayout", e);
        }
        return false;
    }

    // ============ Mixin 注入 ============

    @Inject(method = "init", at = @At("TAIL"))
    private void youzaiworldcore$reworkOptionsScreen(CallbackInfo ci) {
        // YZUI 使用独立屏幕；原版实例仅提供原生操作与第三方入口，保留其完整内容。
        // 关闭 YZUI 时继续使用以下既有布局规则。
        if (ClientExternalSettings.isYzuiEnabled())
            return;
        OptionsScreen screen = (OptionsScreen) (Object) this;
        ScreenAccessor accessor = (ScreenAccessor) screen;

        // 遥测按钮替换与其他模组按钮清理
        youzaiworldcore$replaceTelemetryAndCleanup(screen, accessor);

        // 兜底：首次 init 后立即摆放一次设置按钮（幂等；后续由渲染钩子每帧重新摆位）
        top.csituka.youzaiworldcore.client.screen.options.OptionsSettingsButtonPlacer.place(screen);
    }

    // ============ 「YouzaiWorldCore 设置」按钮（内容网格首行） ============

    /**
     * 把「遥测数据...」替换为「已安装的模组...」，移除其他模组追加的选项按钮，
     * 并在修改了 GridLayout 时触发重新布局。
     */
    @SuppressWarnings("unlikely-arg-type")
    @Unique
    private void youzaiworldcore$replaceTelemetryAndCleanup(OptionsScreen screen, ScreenAccessor accessor) {
        List<Renderable> renderables = accessor.youzaiworldcore$getRenderables();
        List<NarratableEntry> narratables = accessor.youzaiworldcore$getNarratables();
        List<GuiEventListener> childrenList = accessor.youzaiworldcore$getChildren();

        // ============ 4. 替换遥测按钮为已安装的模组 ============
        AbstractWidget telemetryBtn = null;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget) {
                String key = extractTranslationKey(widget.getMessage());
                if ("options.telemetry".equals(key)) {
                    telemetryBtn = widget;
                    break;
                }
            }
        }
        if (telemetryBtn == null)
            return;

        if (!ensureModMenuLoaded()) {
            youzaiworldcore$LOGGER.warn("ModMenu not found, cannot replace telemetry button with mods button");
            return;
        }

        Minecraft minecraft = accessor.youzaiworldcore$getMinecraft();
        Button modsButton = Button.builder(
                Component.translatable("options.youzaiworldcore.installed_mods"),
                _ -> openModsScreen(minecraft, screen)).build();

        // ============ 5. 将新按钮注册到 GridLayout（使其参与布局） ============
        GridLayout grid = findGridLayout(screen);
        boolean gridReplaced = false;
        if (grid != null) {
            gridReplaced = replaceInGridLayout(grid, telemetryBtn, modsButton);
        }

        // ============ 6. 更新 Screen 的 children / renderables / narratables ============
        int oldIndex = childrenList.indexOf(telemetryBtn);
        childrenList.remove(telemetryBtn);
        renderables.remove(telemetryBtn);
        narratables.remove(telemetryBtn);

        if (oldIndex >= 0 && oldIndex <= childrenList.size()) {
            childrenList.add(oldIndex, modsButton);
        } else {
            childrenList.add(modsButton);
        }
        renderables.add(modsButton);
        narratables.add(modsButton);

        // ============ 7. 移除其他模组添加的选项按钮 ============
        List<GuiEventListener> modAddedToRemove = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget) {
                String key = extractTranslationKey(widget.getMessage());
                if (key != null && key.startsWith("options.") && !ALLOWED_OPTION_KEYS.contains(key)) {
                    modAddedToRemove.add(child);
                }
            }
        }
        for (GuiEventListener child : modAddedToRemove) {
            childrenList.remove(child);
            renderables.remove(child);
            narratables.remove(child);
        }
        if (!modAddedToRemove.isEmpty() && ClientExternalSettings.getLogLevel() > 0) {
            youzaiworldcore$LOGGER.debug("Removed {} mod-added option buttons from OptionsScreen",
                    modAddedToRemove.size());
        }

        // ============ 8. 如果修改了布局，触发重新布局 ============
        if (gridReplaced) {
            accessor.youzaiworldcore$repositionElements();
        }
    }

    private static boolean ensureModMenuLoaded() {
        if (modMenuChecked)
            return modsScreenClass != null;
        modMenuChecked = true;
        try {
            modsScreenClass = Class.forName(MODS_SCREEN_CLASS);
            modsScreenClass.getConstructor(Screen.class);
            return true;
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            youzaiworldcore$LOGGER.warn("ModMenu not found: {}", e.getMessage());
            modsScreenClass = null;
            return false;
        }
    }

    private static void openModsScreen(Minecraft minecraft, Screen parent) {
        if (modsScreenClass == null)
            return;
        try {
            Screen modsScreen = (Screen) modsScreenClass.getConstructor(Screen.class)
                    .newInstance(parent);
            minecraft.gui.setScreen(modsScreen);
        } catch (ReflectiveOperationException e) {
            youzaiworldcore$LOGGER.error("Failed to open ModMenu ModsScreen", e);
        }
    }

    private static String extractTranslationKey(Component component) {
        if (component == null)
            return null;
        ComponentContents contents = component.getContents();
        if (contents instanceof TranslatableContents translatable) {
            return translatable.getKey();
        }
        return null;
    }
}
