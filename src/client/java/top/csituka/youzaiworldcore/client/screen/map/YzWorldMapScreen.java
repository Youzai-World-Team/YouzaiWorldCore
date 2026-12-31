package top.csituka.youzaiworldcore.client.screen.map;

import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.util.LogValues;

import org.lwjgl.sdl.SDLScancode;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.map.MapCanvas;
import top.csituka.youzaiworldcore.client.map.MapClient;
import top.csituka.youzaiworldcore.client.map.MapMobRadar;
import top.csituka.youzaiworldcore.client.map.MapPersonalData;
import top.csituka.youzaiworldcore.client.map.MapRenderer;
import top.csituka.youzaiworldcore.client.map.MapShapes;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.map.MapView;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiSlider;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiCloseButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiContextMenu;
import top.csituka.youzaiworldcore.map.MapLayer;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.map.MapTile;
import top.csituka.youzaiworldcore.map.MapTileKey;
import top.csituka.youzaiworldcore.map.MapVertex;
import top.csituka.youzaiworldcore.network.MapSessionPayload;
import top.csituka.youzaiworldcore.network.MapViewRequestPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 全屏地图：拖动、光标缩放、图层切换、路径点、玩家跟踪。 */
@SuppressWarnings("null")
public final class YzWorldMapScreen extends Screen {
    private static final int ZOOM_PADDING = 5;
    private static final double ZOOM_RANGE = MapSettings.MAX_WORLD_ZOOM / MapSettings.MIN_WORLD_ZOOM;
    private final YzuiSlider zoomSlider = new YzuiSlider();
    private final Screen parent;
    private final MapCanvas canvas = new MapCanvas();
    private String dimension;
    private double centerX, centerZ, scale;
    private boolean follow = true, dragging;
    private int left, top, mapWidth, mapHeight;
    private int unit, inset;
    private int zoomLeft, zoomWidth, zoomTop, zoomBottom;
    private boolean zoomDragging, compactZoom;
    private MapPanel panel;
    private boolean scrimPressed;
    private final YzuiContextMenu contextMenu = new YzuiContextMenu(this::detachContextMenu);
    private AbstractWidget contextAnchor;
    private final MapPanelAnimation panelAnimation = new MapPanelAnimation();
    private final List<TransparentButton> layerControls = new ArrayList<>();
    private List<Integer> exploredLayers = List.of();
    private Integer exploredHeight;
    private MapLayer overviewLayer;
    private int layerPage;
    private final List<AbstractWidget> controls = new ArrayList<>();
    private Component status = Component.empty();

    public YzWorldMapScreen(Screen parent) {
        super(MapTexts.text("title")); this.parent = parent; dimension = MapClient.dimension();
        var player = Minecraft.getInstance().player;
        if (player != null) { centerX = player.getX(); centerZ = player.getZ(); }
        var previous = MapPersonalData.lastView();
        scale = MapSettings.worldZoom(previous == null ? MapSettings.DEFAULT_ZOOM : previous.zoom());
        if (MapSettings.enabled(MapSettings.Toggle.REMEMBER_VIEW) && previous != null && MapClient.dimensions().contains(previous.dimension())) {
            dimension = previous.dimension(); centerX = previous.x(); centerZ = previous.z(); follow = false;
        }
    }
    public YzWorldMapScreen(Screen parent, String dimension, double x, double z) {
        this(parent); this.dimension = dimension; centerX = x; centerZ = z; follow = false;
    }

    // ===== 蓝图布局：全幅底图、两侧悬浮控制与底部入口 =====

    @Override protected void init() {
        contextMenu.reset();
        panelAnimation.layout(width, height);
        clearFocus(); clearWidgets(); controls.clear();
        dragging = zoomDragging = scrimPressed = false; setDragging(false);
        left = 0; top = 0; mapWidth = Math.max(1, width); mapHeight = Math.max(1, height);
        unit = Math.clamp(Math.min(width / 40, height / 25), 18, 36);
        inset = Math.max(6, unit / 2);
        int right = width - inset - unit;
        controls.add(addRenderableWidget(new YzuiCloseButton(
                right, inset, unit, MapTexts.text("done"), this::onClose)));

        String[] entryKeys = { "settings", "waypoints", "players", "radar", "dimension" };
        MdiIcon[] entryIcons = { MdiIcon.SETTINGS, MdiIcon.PIN,
                MdiIcon.PLAYERS, MdiIcon.RADAR, MdiIcon.DIMENSION };
        Runnable[] entryActions = { () -> openPanel(new MapSettingsPanel(this)), () -> openPanel(new MapWaypointPanel(this)),
                () -> openPanel(new MapPlayersPanel(this)), () -> openPanel(new MapRadarPanel(this)),
                () -> openPanel(new MapDetailPanel(this)) };
        // 用当前语言文字宽度决定列数，窄屏换行，避免入口退化为只有图标。
        int minimumEntryWidth = 52, entryHeight = 44;
        int entryGap = YzuiListRow.GAP;
        for (String key : entryKeys) minimumEntryWidth = Math.max(minimumEntryWidth, font.width(MapTexts.text(key)) + 12);
        int availableEntryWidth = width - inset * 2;
        int entryColumns = Math.clamp((availableEntryWidth + entryGap) / (minimumEntryWidth + entryGap), 1, entryKeys.length);
        if (entryColumns == 4) entryColumns = 3;
        int entryRows = (entryKeys.length + entryColumns - 1) / entryColumns;
        int entryWidth = Math.min(Math.max(110, minimumEntryWidth),
                (availableEntryWidth - entryGap * (entryColumns - 1)) / entryColumns);
        int entryY = height - inset - entryRows * entryHeight - (entryRows - 1) * entryGap;
        int recenterY = entryY - unit - 8;

        // 缩放轨道为整个底部图文区域让位，多行时同时上移缩放和回中控件。
        int zoomY = Math.max(inset + unit + 8, Math.min(height / 4, recenterY - unit * 2 - 40));
        // 竖向手柄宽 22，两端留白；面板和鼠标命中共用同一宽度。
        zoomWidth = Math.max(unit, YzuiSlider.TRACK_AREA_HEIGHT + 4);
        zoomLeft = inset - (zoomWidth - unit) / 2;
        zoomTop = zoomY + unit + 10;
        zoomBottom = Math.max(zoomTop + 12, Math.min(height * 2 / 3, recenterY - unit - 18));
        compactZoom = recenterY - unit * 2 - 40 < inset + unit + 8;
        if (compactZoom) {
            // 低矮窗口或长译名占用多行时，三个操作横排，收起无空间的缩放轨道。
            icon(inset, recenterY, MdiIcon.PLUS, "zoom_in", () -> zoom(scale * 1.25));
            icon(inset + unit + 6, recenterY, MdiIcon.MINUS, "zoom_out", () -> zoom(scale / 1.25));
            icon(inset + (unit + 6) * 2, recenterY, MdiIcon.TARGET, "recenter", this::recenter);
        } else {
            icon(inset, zoomY, MdiIcon.PLUS, "zoom_in", () -> zoom(scale * 1.25));
            icon(inset, zoomBottom + 10, MdiIcon.MINUS, "zoom_out", () -> zoom(scale / 1.25));
            icon(inset, recenterY, MdiIcon.TARGET, "recenter", this::recenter);
        }
        for (int i = 0; i < entryKeys.length; i++) {
            int row = i / entryColumns, column = i % entryColumns;
            int rowCount = Math.min(entryColumns, entryKeys.length - row * entryColumns);
            int rowX = (width - rowCount * entryWidth - (rowCount - 1) * entryGap) / 2;
            var entry = addRenderableWidget(new MapIconButton(rowX + column * (entryWidth + entryGap),
                    entryY + row * (entryHeight + entryGap), entryWidth, entryHeight,
                    MapTexts.text(entryKeys[i]), entryIcons[i], column == 0, column == rowCount - 1, entryActions[i]));
            controls.add(entry);
        }
        DebugLogger.CLIENT.debug("WorldMap", "底部图文入口布局：{} 列，{} 行", entryColumns, entryRows);

        layerControls.clear();
        exploredLayers = availableLayers();
        if (exploredHeight != null && !exploredLayers.contains(exploredHeight)) exploredHeight = null;
        rebuildLayerControls();

        if (panel != null) attachPanel(panel);
        DebugLogger.CLIENT.debug("WorldMap", "全屏地图布局：{}x{}", width, height);
    }

    /** 非地图入口也直接打开带设置侧栏的地图。 */
    public static YzWorldMapScreen withSettings(Screen parent) {
        var map = new YzWorldMapScreen(parent);
        map.panel = new MapSettingsPanel(map);
        return map;
    }

    String mapDimension() { return dimension; }

    void switchDimension(String target) {
        dimension = target; follow = false; exploredHeight = null;
        overviewLayer = null; init();
        DebugLogger.CLIENT.debug("WorldMap", "地图切换维度：{}", target);
    }

    void openPoint(top.csituka.youzaiworldcore.map.MapWaypoint point, boolean creating) {
        var detail = new MapDetailPanel(this, point, creating);
        if (panel != null) panel.openChild(detail);
        else openPanel(detail);
    }

    /** 快捷键和命令直接打开地图中的路径点覆盖列表。 */
    public static YzWorldMapScreen withWaypoints(Screen parent) {
        var map = new YzWorldMapScreen(parent); map.panel = new MapWaypointPanel(map); return map;
    }
    /** 独立快捷键也进入地图内的新建或详情面板。 */
    public static YzWorldMapScreen withPoint(Screen parent, top.csituka.youzaiworldcore.map.MapWaypoint point, boolean creating) {
        var map = new YzWorldMapScreen(parent, point.dimension(), point.x(), point.z());
        map.panel = new MapDetailPanel(map, point, creating); return map;
    }

    // ===== 地图侧栏 =====

    private void attachPanel(MapPanel target) {
        clearFocus(); setDragging(false);
        dragging = zoomDragging = scrimPressed = false;
        target.layout(width, height);
        addWidget(target);
        panelAnimation.show(target, System.nanoTime());
        setFocused(target);
    }

    private void openPanel(MapPanel target) {
        contextMenu.close();
        closePanel(panel);
        panel = target;
        attachPanel(target);
    }

    /** 侧栏只注册目标页，原页在过渡完成前仅参与绘制。 */
    void changePanel(MapPanel source, MapPanel target) {
        if (panel != source) return;
        contextMenu.close();
        scrimPressed = false;
        setDragging(false);
        source.setDragging(false);
        source.leave();
        setFocused(null);
        removeWidget(source);
        panel = target;
        target.resume(width, height);
        addWidget(target);
        panelAnimation.show(target, System.nanoTime());
        setFocused(target);
    }

    boolean isCurrentPanel(MapPanel target) { return panel == target; }

    /** 关闭指定层，过期的异步操作不能关闭后来打开的面板。 */
    void closePanel(MapPanel target) {
        if (target == null || target != panel) return;
        contextMenu.close();
        scrimPressed = false;
        setDragging(false);
        setFocused(null);
        target.leave();
        panelAnimation.hide(System.nanoTime());
        removeWidget(target);
        panel = null;
    }

    void locatePoint(top.csituka.youzaiworldcore.map.MapWaypoint point) {
        dimension = point.dimension(); centerX = point.x(); centerZ = point.z(); follow = false; exploredHeight = null; overviewLayer = null;
        closePanel(panel); init();
    }
    /** 展示整片模拟范围；生物种类选择不绑定某个 UUID，也不改变小地图缩放偏好。 */
    void showMobRadar() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        dimension = MapClient.dimension(); centerX = player.getX(); centerZ = player.getZ(); follow = false;
        exploredHeight = null; overviewLayer = null;
        MapClient.track(null);
        double span = (MapMobRadar.radius() * 2 + 1) * 16.0;
        scale = Math.clamp(Math.min(mapWidth, mapHeight) * 0.8 / span, MapSettings.MIN_WORLD_ZOOM, MapSettings.MAX_WORLD_ZOOM);
        status = Component.empty(); closePanel(panel); init();
    }

    void locateRadar(MapClient.Radar target, boolean track) {
        dimension = target.dimension(); centerX = target.x(); centerZ = target.z(); follow = track; exploredHeight = null; overviewLayer = null;
        MapClient.track(track ? target.id() : null);
        status = track ? MapTexts.text("tracking", target.name()) : Component.empty();
        closePanel(panel); init();
    }

    /** 键盘导航只遍历最上层，侧栏退出期间也不允许焦点穿到地图按钮。 */
    @Override public List<? extends GuiEventListener> children() {
        if (contextMenu.isOpen()) return List.of(contextMenu);
        if (panel != null) return List.of(panel);
        return panelAnimation.isClosing() ? List.of() : super.children();
    }

    private void icon(int x, int y, MdiIcon icon, String key, Runnable action) {
        controls.add(addRenderableWidget(new TransparentButton(x, y, unit, unit, MapTexts.text(key), action).setIcon(icon)));
    }

    private TransparentButton button(int x, int y, int w, Component text, Runnable action) {
        var button = addRenderableWidget(new TransparentButton(x, y, Math.max(16, w), 22, text, action));
        button.setTooltip(Tooltip.create(text)); controls.add(button); return button;
    }

    /** 高度列表来自玩家所在区块，平移视口不改变列表或选层。 */
    private List<Integer> availableLayers() {
        var player = Minecraft.getInstance().player;
        if (player == null || !dimension.equals(MapClient.dimension())) return List.of();
        int x = Math.floorDiv(player.getBlockX(), 16), z = Math.floorDiv(player.getBlockZ(), 16);
        return MapPersonalData.exploredHeights(dimension, x, z);
    }

    private MapLayer currentLayer() {
        if (exploredHeight != null) return MapLayer.CAVE;
        if (overviewLayer != null) return overviewLayer;
        var layer = MapClient.layer(dimension);
        if (layer == MapLayer.FIXED || layer == MapLayer.CAVE && !exploredLayers.contains(MapClient.height(dimension, layer))) return MapLayer.SURFACE;
        return layer;
    }

    private int currentHeight(MapLayer layer) {
        return exploredHeight != null && layer == MapLayer.CAVE ? exploredHeight : MapClient.height(dimension, layer);
    }

    private void rebuildLayerControls() {
        for (var control : layerControls) { removeWidget(control); controls.remove(control); }
        layerControls.clear();
        if (exploredLayers.isEmpty() && exploredHeight == null) return;
        int right = width - inset - unit;
        int visible = Math.max(1, Math.min(5, (height - 2 * inset - 4 * unit - 32) / (unit + 3)));
        int pages = Math.max(1, Math.ceilDiv(exploredLayers.size(), visible));
        layerPage = Math.clamp(layerPage, 0, pages - 1);
        int count = Math.min(visible, exploredLayers.size() - layerPage * visible);
        int y = (height - (count + (pages > 1 ? 3 : 1)) * (unit + 3)) / 2;
        addLayerControl(right, y, MdiIcon.DIMENSION, MapTexts.text("layer.surface"), exploredHeight == null && currentLayer() == MapLayer.SURFACE,
                () -> { exploredHeight = null; overviewLayer = MapLayer.SURFACE; rebuildLayerControls(); });
        for (int i = 0; i < count; i++) {
            int index = layerPage * visible + i, elevation = exploredLayers.get(index);
            Component name = MapTexts.text("explored_floor", index + 1, elevation);
            addLayerControl(right, y + (i + 1) * (unit + 3), null, Component.literal(Integer.toString(elevation)), name,
                    currentLayer() == MapLayer.CAVE && currentHeight(MapLayer.CAVE) == elevation, () -> {
                        exploredHeight = elevation; overviewLayer = null; rebuildLayerControls();
                        DebugLogger.CLIENT.debug("WorldMap", "查看已探索地下层：{} Y={}", dimension, elevation);
                    });
        }
        if (pages > 1) {
            addLayerControl(right, y + (count + 1) * (unit + 3), MdiIcon.ARROW_UP, MapTexts.text("previous"), false,
                    () -> { layerPage = Math.floorMod(layerPage - 1, pages); rebuildLayerControls(); });
            addLayerControl(right, y + (count + 2) * (unit + 3), MdiIcon.ARROW_DOWN, MapTexts.text("next"), false,
                    () -> { layerPage = (layerPage + 1) % pages; rebuildLayerControls(); });
        }
    }

    private void addLayerControl(int x, int y, MdiIcon icon, Component tooltip, boolean selected, Runnable action) {
        addLayerControl(x, y, icon, tooltip, tooltip, selected, action);
    }

    private void addLayerControl(int x, int y, MdiIcon icon, Component label, Component tooltip, boolean selected, Runnable action) {
        int buttonWidth = icon == null ? Math.max(unit, font.width(label) + 4) : unit;
        var control = button(x + unit - buttonWidth, y, buttonWidth, label, action);
        if (icon != null) control.setIcon(icon);
        control.setHeight(unit); control.setTextInsets(0, 0); control.setTooltip(Tooltip.create(tooltip));
        if (selected) control.setStyle(YzuiTheme.ButtonStyle.FILLED);
        layerControls.add(control);
    }

    @Override public void tick() {
        if (panel != null) panel.tick();
        var available = availableLayers();
        if (!available.equals(exploredLayers)) {
            exploredLayers = available; layerPage = 0;
            rebuildLayerControls();
        }
    }

    private void recenter() {
        follow = true; MapClient.track(null); exploredHeight = null; overviewLayer = null;
        dimension = MapClient.dimension();
        var player = Minecraft.getInstance().player;
        if (player != null) { centerX = player.getX(); centerZ = player.getZ(); }
        status = Component.empty(); init();
        DebugLogger.CLIENT.debug("WorldMap", "地图返回自身位置");
    }

    private MapView view() { return new MapView(centerX, centerZ, scale, 0, mapWidth, mapHeight); }
    // 输入可能在同一渲染帧内连续到达，始终从最新视口计算，不能沿用上一帧缩放中心。
    private MapView shown() { return view(); }

    /** 主线程 Tick 读取当前可视区域，服务端只返回已记录的区块。 */
    public MapViewRequestPayload subscription() {
        var view = view();
        double padX = mapWidth / 8.0, padZ = mapHeight / 8.0;
        var a = view.world(-padX, -padZ);
        var b = view.world(mapWidth + padX, mapHeight + padZ);
        var layer = currentLayer();
        return MapClient.viewRequest(dimension, layer, currentHeight(layer), a.x(), a.y(), b.x(), b.y());
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int x, int y, float delta) { YzuiTheme.backdrop(g); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        long now = System.nanoTime();
        panelAnimation.update(now);
        var player = Minecraft.getInstance().player;
        if (follow && player != null) {
            // 跟随目标按刻更新，取亚刻插值坐标让整张地图逐帧滑动。
            var tracked = MapClient.tracked(dimension);
            var source = tracked == null ? null : tracked.entity();
            if (source != null) { var position = source.getPosition(delta); centerX = position.x; centerZ = position.z; }
            else if (tracked != null) { centerX = tracked.x(); centerZ = tracked.z(); }
            else if (MapClient.trackedId() == null && dimension.equals(MapClient.dimension())) {
                var position = player.getPosition(delta); centerX = position.x; centerZ = position.z;
            }
        }
        var layer = currentLayer();
        int layerHeight = currentHeight(layer);
        var viewport = view();
        canvas.drawInteractive(g, viewport, dimension, layer, layerHeight, left, top,
                Minecraft.getInstance().getWindow().getGuiScale());
        MapRenderer.overlay(g, viewport, dimension, left, top, 0, 1, true, delta);
        g.nextStratum();
        if (!compactZoom) {
            double progress = Math.log(scale / MapSettings.MIN_WORLD_ZOOM) / Math.log(ZOOM_RANGE);
            zoomSlider.drawVertical(g, zoomLeft + zoomWidth * 0.5f, zoomTop, zoomBottom, progress, zoomDragging);
            if (overZoom(mx, my)) g.setTooltipForNextFrame(MapTexts.text("fullscreen_zoom", String.format(Locale.ROOT, "%.2f", scale)), mx, my);
        }
        if (inside(mx, my)) {
            var world = shown().world(mx - left, my - top); int x = bounded(world.x()), z = bounded(world.y());
            var tile = terrainTile(dimension, layer, layerHeight, x, z);
            int pixel = MapTileKey.pixelIndex(x, z);
            String elevation = tile == null || tile.heights()[pixel] == MapTile.VOID_HEIGHT ? "?" : Short.toString(tile.heights()[pixel]);
            Component detail = Component.literal("X: " + x + "  Y: " + elevation + "  Z: " + z + " · ")
                    .append(tile == null ? MapTexts.text("unknown") : MapTexts.biome(tile.biome(pixel)));
            int available = Math.max(1, width - 2 * (inset + unit + 12));
            int textWidth = Math.min(available, font.width(detail));
            int textX = (width - textWidth) / 2;
            YzuiTheme.card(g, textX - 6, inset, textWidth + 12, 22);
            YzuiTheme.label(g, font, detail, textX, inset + 7, textWidth, YzuiTheme.text(), false);
        }
        Component hint = status;
        if (MapSettings.overlay() == MapSettings.Overlay.LOAD_STATE) hint = MapTexts.text(MapClient.session() != null
                && MapClient.session().allows(MapSessionPayload.LOAD_STATE) ? "load_legend" : "load_unavailable");
        if (!hint.getString().isEmpty()) {
            int hintWidth = Math.min(font.width(hint), width - 2 * (inset + unit + 12));
            YzuiTheme.card(g, (width - hintWidth) / 2 - 6, inset + 28, hintWidth + 12, 22);
            YzuiTheme.label(g, font, hint, (width - hintWidth) / 2, inset + 35, hintWidth, YzuiTheme.text(), false);
        }
        boolean covered = overOverlay(mx, my);
        super.extractRenderState(g, covered ? -100 : mx, covered ? -100 : my, delta);
        boolean hidePanelHover = contextMenu.visible;
        panelAnimation.draw(g, hidePanelHover ? -100 : mx, hidePanelHover ? -100 : my, delta);
        contextMenu.extractRenderState(g, mx, my, delta);
    }

    private static MapTile terrainTile(String dimension, MapLayer layer, int height, int x, int z) {
        int cx = Math.floorDiv(x, 16), cz = Math.floorDiv(z, 16);
        var cache = MapClient.cache();
        var tile = cache.get(new MapTileKey(dimension, layer, height, cx, cz));
        return tile == null && layer == MapLayer.CAVE
                ? cache.get(new MapTileKey(dimension, MapLayer.SURFACE, 0, cx, cz)) : tile;
    }

    private boolean inside(double x, double y) {
        return MapShapes.contains(shown(), x - left, y - top, 0, 0) && !overControls(x, y);
    }
    /** 遮罩和未退出的侧栏均拦截整张地图，右键菜单关闭时只保留菜单区域。 */
    private boolean overOverlay(double x, double y) {
        return panel != null || panelAnimation.isClosing()
                || contextMenu.isOpen() || contextMenu.covers(x, y);
    }
    // 缩放条自行绘制，不经过普通按钮的鼠标屏蔽，所有命中入口在此统一排除覆盖区域。
    private boolean overZoom(double x, double y) {
        return !compactZoom && !overOverlay(x, y) && x >= zoomLeft && x < zoomLeft + zoomWidth
                && y >= zoomTop - ZOOM_PADDING && y < zoomBottom + ZOOM_PADDING;
    }
    private boolean overControls(double x, double y) {
        return overOverlay(x, y) || controls.stream().anyMatch(widget -> widget.visible && widget.isMouseOver(x, y)) || overZoom(x, y);
    }
    private void zoom(double value) {
        double previous = scale; scale = Math.clamp(value, MapSettings.MIN_WORLD_ZOOM, MapSettings.MAX_WORLD_ZOOM);
        if (previous != scale && DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DETAILED))
            DebugLogger.CLIENT.debug("WorldMap", "地图缩放：{} → {}", LogValues.decimal(previous, 3), LogValues.decimal(scale, 3));
    }
    private void slideZoom(double y) {
        double progress = Math.clamp((zoomBottom - y) / (zoomBottom - zoomTop), 0, 1);
        zoom(MapSettings.MIN_WORLD_ZOOM * Math.pow(ZOOM_RANGE, progress));
    }
    private static int bounded(double value) { return (int) Math.clamp(Math.floor(value), -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT); }
    private MapVertex world(double x, double y) { var point = shown().world(x - left, y - top); return new MapVertex(bounded(point.x()), bounded(point.y())); }

    // ===== 地图右键菜单 =====

    /** 保存右键位置，只有点击菜单项后才打开新建路径点面板。 */
    private void openContextMenu(double mouseX, double mouseY, MapVertex hit) {
        String targetDimension = dimension;
        int x = (int) hit.x(), z = (int) hit.z();
        var layer = currentLayer();
        var tile = MapClient.cache().get(new MapTileKey(targetDimension, layer, currentHeight(layer),
                Math.floorDiv(x, 16), Math.floorDiv(z, 16)));
        int pixel = MapTileKey.pixelIndex(x, z);
        int y = Math.clamp(tile != null && tile.heights()[pixel] != MapTile.VOID_HEIGHT
                ? tile.heights()[pixel] + 1 : playerHeight(), -4096, 4095);
        showContextMenu(mouseX, mouseY, null, List.of(new YzuiContextMenu.Item(MapTexts.text("new_point"), MdiIcon.PIN, () -> {
            DebugLogger.CLIENT.debug("WorldMap", "从右键菜单新建路径点：{} X={} Y={} Z={}", targetDimension, x, y, z);
            openPoint(MapClient.newPoint(targetDimension, x, y, z), true);
        }, true, false)));
        DebugLogger.CLIENT.debug("WorldMap", "打开地图右键菜单：{} X={} Y={} Z={}", targetDimension, x, y, z);
    }

    /** 地图和面板共用一个最上层菜单，允许长菜单越过面板边界。 */
    void showContextMenu(double x, double y, AbstractWidget anchor, List<YzuiContextMenu.Item> items) {
        contextMenu.close();
        clearFocus();
        dragging = zoomDragging = scrimPressed = false; setDragging(false);
        contextAnchor = anchor;
        contextMenu.open(x + panelAnimation.offsetX(), y, width, height, items);
        addWidget(contextMenu);
        setFocused(contextMenu);
    }

    /** 列表刷新前撤销旧行的操作，避免使用已经改变的排序或路径点快照。 */
    void dismissRowMenu(MapOverlayPanel source) {
        if (panel == source && contextAnchor != null) contextMenu.close();
    }

    private void detachContextMenu() {
        removeWidget(contextMenu);
        setDragging(false);
        if (contextAnchor != null && panel != null) {
            setFocused(panel);
            if (panel.children().contains(contextAnchor)) panel.setFocused(contextAnchor);
        }
        contextAnchor = null;
        DebugLogger.CLIENT.debug("WorldMap", "关闭地图右键菜单");
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean actual) {
        if (contextMenu.isOpen()) {
            if (contextMenu.mouseClicked(event, actual)) return true;
            contextMenu.close();
            if (event.button() != InputConstants.MOUSE_BUTTON_RIGHT) return true;
        } else if (contextMenu.covers(event.x(), event.y())) {
            if (event.button() != InputConstants.MOUSE_BUTTON_RIGHT) return true;
            contextMenu.reset();
        }
        if (panel != null) {
            var local = panelAnimation.local(event);
            boolean outside = panelAnimation.onScrim(event.x());
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) scrimPressed = outside;
            if (!outside && panel.isMouseOver(local.x(), local.y())) {
                setFocused(panel);
                panel.mouseClicked(local, actual);
            }
            return true;
        }
        if (panelAnimation.isClosing()) return true;
        if (super.mouseClicked(event, actual)) {
            // 原版容器在按钮回调返回后才赋予焦点，须交还给刚打开的侧栏。
            if (panel != null) { setFocused(panel); setDragging(false); }
            return true;
        }
        if (overZoom(event.x(), event.y()) && event.button() == InputConstants.MOUSE_BUTTON_LEFT) { zoomDragging = true; slideZoom(event.y()); return true; }
        if (overControls(event.x(), event.y())) return true;
        if (!inside(event.x(), event.y())) return false;
        var hit = world(event.x(), event.y());
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            openContextMenu(event.x(), event.y(), hit); return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (var point : MapClient.waypoints()) {
            if (!MapClient.visibleWaypoint(point) || !MapSettings.markersVisible()) continue;
            var position = point.projected(dimension, MapSettings.enabled(MapSettings.Toggle.PORTAL_PROJECTION));
            if (position != null && Math.hypot(position.x() - hit.x(), position.z() - hit.z()) * shown().scale() < 10) {
                openPoint(point, false); return true;
            }
        }
        for (var radar : MapClient.radar()) if (MapSettings.markersVisible() && radar.dimension().equals(dimension)
                && Math.hypot(radar.x() - hit.x(), radar.z() - hit.z()) * shown().scale() < 8) {
            MapClient.track(radar.id()); follow = true; status = MapTexts.text("tracking", radar.name()); return true;
        }
        follow = false; dragging = true;
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (contextMenu.isOpen()) { contextMenu.mouseDragged(event, dx, dy); return true; }
        if (panel != null) {
            if (!scrimPressed) panel.mouseDragged(panelAnimation.local(event), dx, dy);
            return true;
        }
        if (panelAnimation.isClosing()) return true;
        if (zoomDragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) { slideZoom(event.y()); return true; }
        if (!dragging || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseDragged(event, dx, dy);
        centerX = Math.clamp(centerX - dx / scale, -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT);
        centerZ = Math.clamp(centerZ - dy / scale, -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (contextMenu.isOpen()) { contextMenu.mouseReleased(event); return true; }
        if (panel != null) {
            var local = panelAnimation.local(event);
            if (scrimPressed && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                scrimPressed = false;
                if (panelAnimation.onScrim(event.x())) closePanel(panel);
            } else panel.mouseReleased(local);
            return true;
        }
        if (panelAnimation.isClosing()) return true;
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && zoomDragging) { zoomDragging = false; return true; }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && dragging) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private int playerHeight() { var player = Minecraft.getInstance().player; return player == null ? 64 : player.getBlockY(); }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (contextMenu.isOpen()) {
            if (!contextMenu.mouseScrolled(x, y, horizontal, vertical)) contextMenu.close();
            return true;
        }
        if (contextMenu.covers(x, y)) return true;
        if (panel != null) {
            double localX = x - panelAnimation.offsetX();
            if (!panelAnimation.onScrim(x) && panel.isMouseOver(localX, y))
                panel.mouseScrolled(localX, y, horizontal, vertical);
            return true;
        }
        if (panelAnimation.isClosing()) return true;
        if (vertical == 0) return false;
        if (overZoom(x, y)) { zoom(scale * Math.pow(1.25, vertical)); return true; }
        if (!inside(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        var zoomed = shown().zoomAt(x - left, y - top, Math.clamp(scale * Math.pow(1.25, vertical), MapSettings.MIN_WORLD_ZOOM, MapSettings.MAX_WORLD_ZOOM));
        scale = zoomed.scale(); centerX = Math.clamp(zoomed.centerX(), -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT);
        centerZ = Math.clamp(zoomed.centerZ(), -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT); follow = false; return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (contextMenu.isOpen()) {
            if (!contextMenu.keyPressed(event) && MapClient.OPEN.matches(event)) onClose();
            if (event.key() == InputConstants.KEY_TAB) super.keyPressed(event);
            return true;
        }
        if (panel != null) { panelKeyPressed(panel, event); return true; }
        if (panelAnimation.isClosing()) return true;
        if (event.key() == InputConstants.KEY_ESCAPE || MapClient.OPEN.matches(event)) { onClose(); return true; }
        if (event.key() == InputConstants.KEY_EQUALS || event.key() == InputConstants.KEY_ADD) { zoom(scale * 1.25); return true; }
        if (event.key() == InputConstants.KEY_MINUS || event.key() == SDLScancode.SDL_SCANCODE_KP_MINUS) { zoom(scale / 1.25); return true; }
        return super.keyPressed(event);
    }

    private void panelKeyPressed(MapPanel target, KeyEvent event) {
        // Screen 默认先处理 Esc，需让下拉列表和侧栏子页有机会先返回一层。
        if (event.key() == InputConstants.KEY_ESCAPE) target.keyPressed(event);
        else {
            setFocused(target);
            super.keyPressed(event);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        rememberZoom();
        if (MapSettings.enabled(MapSettings.Toggle.REMEMBER_VIEW)) MapPersonalData.rememberView(dimension, centerX, centerZ, scale);
        MapClient.suppressShortcuts(); Minecraft.getInstance().gui.setScreen(parent);
    }
    /** 关闭界面或退出游戏时保留当前全屏缩放。 */
    public void rememberZoom() { MapSettings.rememberWorldZoom(scale); }

    @Override public void removed() {
        rememberZoom();
        if (panel != null) panel.leave();
        contextMenu.reset(); panelAnimation.finish(); canvas.close();
        scrimPressed = false;
        zoomDragging = false; dragging = false; super.removed();
    }
}
