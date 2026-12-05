package top.csituka.youzaiworldcore.client.map;

import top.csituka.youzaiworldcore.util.LogValues;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.map.YzWorldMapScreen;
import top.csituka.youzaiworldcore.map.MapLayer;
import top.csituka.youzaiworldcore.map.MapEntityLayer;
import top.csituka.youzaiworldcore.map.MapSampler;
import top.csituka.youzaiworldcore.map.MapScanPattern;
import top.csituka.youzaiworldcore.map.MapTileKey;
import top.csituka.youzaiworldcore.map.MapWaypoint;
import top.csituka.youzaiworldcore.map.MapWaypointGroup;
import top.csituka.youzaiworldcore.map.MapVertex;
import top.csituka.youzaiworldcore.network.MapActionPayload;
import top.csituka.youzaiworldcore.network.MapActionResultPayload;
import top.csituka.youzaiworldcore.network.MapLivePayload;
import top.csituka.youzaiworldcore.network.MapSessionPayload;
import top.csituka.youzaiworldcore.network.MapTilePayload;
import top.csituka.youzaiworldcore.network.MapViewRequestPayload;
import top.csituka.youzaiworldcore.network.MapWaypointsPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import java.util.UUID;

/** 客户端地图装配、采样与连接状态。客户端只接收共享地形，不上传地形或直连 Api。 */
@SuppressWarnings("null")
public final class MapClient {
    /** 世界内标点隐藏与导航到达共用五米三维半径（平方距离）。 */
    static final double WAYPOINT_ARRIVAL_DISTANCE_SQUARED = 5.0 * 5.0;
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category
            .register(Identifier.fromNamespaceAndPath("youzaiworldcore", "map"));
    public static final KeyMapping OPEN = key("open", InputConstants.KEY_M);
    private static final KeyMapping TOGGLE = key("toggle", InputConstants.KEY_H),
            ZOOM_IN = key("zoom_in", InputConstants.KEY_RBRACKET),
            ZOOM_OUT = key("zoom_out", InputConstants.KEY_LBRACKET), LAYER = key("layer", InputConstants.KEY_Y),
            POINTS_KEY = key("waypoints", InputConstants.KEY_U), ADD = key("add", InputConstants.KEY_N),
            TOGGLE_POINTS = key("toggle_points", InputConstants.KEY_J), SETTINGS = key("settings", InputConstants.KEY_COMMA),
            REFRESH = key("refresh", InputConstants.KEY_F9),
            TOGGLE_NAVIGATION = key("toggle_navigation", InputConstants.KEY_F10);
    private static final KeyMapping[] KEYS = { OPEN, TOGGLE, ZOOM_IN, ZOOM_OUT, LAYER, POINTS_KEY, ADD, TOGGLE_POINTS,
            SETTINGS, REFRESH, TOGGLE_NAVIGATION };
    private static final MapTileCache CACHE = new MapTileCache();
    private static final LinkedHashMap<MapTileKey, Integer> SAMPLED = new LinkedHashMap<>();
    private static final Map<String, Seen> TRACKED_HISTORY = new HashMap<>();
    private static ClientLevel level;
    private static MapSampler.Job sampling;
    private static MapLayer sampledLayer, automaticLayer;
    private static int sampledHeight, automaticLayerTick = -1;
    private static MapViewRequestPayload lastViewRequest;
    private static int lastViewRequestTick;
    private static MapSessionPayload session;
    private static List<MapWaypoint> anchors = List.of();
    private static Set<UUID> anchorIds = Set.of();
    private static List<MapLivePayload.Player> remotePlayers = List.of();
    private static Map<Long, Integer> loadLevels = Map.of();
    private static String loadDimension = "";
    private static List<Radar> radar = List.of();
    private static long liveAt;
    private static int ticks, scanCursor, scanX = Integer.MIN_VALUE, scanZ = Integer.MIN_VALUE, refresh;
    private static int shortcutsAfter;
    private static boolean alive;
    private static UUID tracked;
    private static UUID navigation;
    private static top.csituka.youzaiworldcore.network.MapSocialPayload social;

    /** 当前玩家收到的服务端共享规则快照。 */
    public static top.csituka.youzaiworldcore.network.MapSocialPayload social() {
        return social;
    }

    /** 只接收服务端状态，断线时随地图会话清空。 */
    public static void receiveSocial(top.csituka.youzaiworldcore.network.MapSocialPayload value) {
        if (value.action() == top.csituka.youzaiworldcore.network.MapSocialPayload.Action.STATE)
            social = value;
    }

    /** 提交共享动作，名单与授权结果以服务端回传为准。 */
    public static void social(top.csituka.youzaiworldcore.network.MapSocialPayload.Action action, UUID target,
            boolean mode) {
        if (ClientPlayNetworking.canSend(top.csituka.youzaiworldcore.network.MapSocialPayload.ID))
            ClientPlayNetworking
                    .send(top.csituka.youzaiworldcore.network.MapSocialPayload.request(action, target, mode));
    }

    private static net.minecraft.client.gui.screens.Screen nextScreen;
    private static long receivedTiles;

    private record Pending(MapActionPayload.Action action, long deadline,
            java.util.function.BiConsumer<Boolean, String> callback) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private record Seen(Radar marker, long time) {
    }

    public record Radar(UUID id, String name, String dimension, double x, double y, double z,
            float yaw, int color, boolean player, Entity entity, net.minecraft.world.entity.EntityType<?> entityType, int layer) {
        public Radar(UUID id, String name, String dimension, double x, double y, double z, float yaw, int color, boolean player, Entity entity) {
            this(id, name, dimension, x, y, z, yaw, color, player, entity, entity == null ? null : entity.getType(),
                    entity instanceof Mob ? MapEntityLayer.of(entity) : MapEntityLayer.UNKNOWN);
        }
    }

    private MapClient() {
    }

    /** 注册按键、Tick 和连接生命周期，接收器仍由 ClientNetworking 集中注册。 */
    public static void initialize() {
        MapSettings.load();
        MapWaypointBeams.initialize();
        ClientTickEvents.END_CLIENT_TICK.register(MapClient::tick);
        // 断线回调可能来自 Netty 线程，地图状态与 GPU 纹理统一回客户端主线程清理。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(MapClient::reset));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (client.gui.screen() instanceof YzWorldMapScreen map) map.rememberZoom();
            reset();
            CACHE.close();
            MapSettings.database().close();
        });
        MapClientCommands.register();
        DebugLogger.CLIENT.debug("MapClient", "悠哉地图已初始化：M 打开地图，N 新建路径点，U 查看路径点");
    }

    private static KeyMapping key(String key, int code) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.youzaiworldcore.map." + key, code, CATEGORY));
    }

    public static MapTileCache cache() {
        return CACHE;
    }

    public static MapSessionPayload session() {
        return session;
    }

    /** 服务端是否向当前玩家开放地图传送；未开放时界面不显示传送入口。 */
    public static boolean canTeleport() {
        return session != null && session.allows(MapSessionPayload.TELEPORT);
    }

    public static long receivedTiles() {
        return receivedTiles;
    }

    public static List<Radar> radar() {
        return radar.stream().filter(MapMobRadar::visibleMarker).toList();
    }

    /** 管理界面读取服务端实际授权的位置；显示开关不改变共享名单，过期位置不参与定位。 */
    public static List<Radar> visiblePlayers() {
        var player = Minecraft.getInstance().player;
        if (player == null || session == null || !session.allows(MapSessionPayload.RADAR)
                || System.currentTimeMillis() - liveAt > 3000) return List.of();
        return remotePlayers.stream().filter(value -> !value.id().equals(player.getUUID()))
                .map(value -> new Radar(value.id(), value.name(), value.dimension(), value.x(), value.y(), value.z(), value.yaw(), 0xFF79BDEB, true, null)).toList();
    }

    static Radar entityMarker(Entity entity) {
        var category = entity.getType().getCategory();
        boolean player = entity instanceof Player;
        int color = player ? 0xFF79BDEB : category == MobCategory.MONSTER ? 0xFFF08B87
                : category == MobCategory.MISC ? 0xFFE3C17A : 0xFF86CF9E;
        return new Radar(entity.getUUID(), entity.getName().getString(), entity.level().dimension().identifier().toString(),
                entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), color, player, entity);
    }

    public static UUID trackedId() {
        return tracked;
    }

    public static void track(UUID id) {
        tracked = id;
        TRACKED_HISTORY.clear();
    }

    /** 选中路径点用于世界导航；传入 null 可取消。 */
    public static void navigate(UUID id) {
        navigation = id;
        cancelNavigationOnArrival();
    }

    public static UUID navigation() {
        return navigation;
    }

    /** 世界内显示与到达判断共用完整 XYZ 距离；投影坐标只替换 X/Z。 */
    static double waypointDistanceSquared(MapWaypoint point, MapVertex position) {
        var player = Minecraft.getInstance().player;
        if (player == null || position == null) return Double.POSITIVE_INFINITY;
        double dx = position.x() - player.getX(), dy = point.y() - player.getY(), dz = position.z() - player.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    /** 到达真实所在维度的导航地点后取消追踪，不把另一维度的传送门投影误判为到达。 */
    private static void cancelNavigationOnArrival() {
        var client = Minecraft.getInstance();
        if (navigation == null || client.player == null || client.level == null || !client.player.isAlive()) return;
        String currentDimension = client.level.dimension().identifier().toString();
        for (var point : waypoints()) {
            if (!point.id().equals(navigation) || !point.dimension().equals(currentDimension)) continue;
            double distanceSquared = waypointDistanceSquared(point, new MapVertex(point.x(), point.z()));
            if (distanceSquared <= WAYPOINT_ARRIVAL_DISTANCE_SQUARED) {
                navigation = null;
                DebugLogger.CLIENT.debug("MapClient", "已到达路径点，自动取消追踪：{}，三维距离={}m", point.id(), LogValues.decimal(Math.sqrt(distanceSquared), 2));
            }
            return;
        }
    }

    /** 延后一帧打开命令请求的页面，避开聊天界面的关闭流程。 */
    public static void openNext(net.minecraft.client.gui.screens.Screen screen) {
        nextScreen = screen;
    }

    /** 页面通过地图键关闭后清空短时间内的按键计数，避免同一次按键再次打开地图。 */
    public static void suppressShortcuts() {
        shortcutsAfter = ticks + 2;
    }

    /** 只显示本人私人路径点与已激活锚点，忽略旧版公共点和自动结构点。 */
    public static List<MapWaypoint> waypoints() {
        var player = Minecraft.getInstance().player;
        if (player == null) return List.of();
        var points = new LinkedHashMap<UUID, MapWaypoint>();
        MapPersonalData.points().stream().filter(point -> !point.shared())
                .forEach(point -> points.put(point.id(), point));
        anchors.forEach(point -> points.put(point.id(), point));
        return points.values().stream().filter(point -> point.owner().equals(player.getUUID())
                && point.kind() != MapWaypoint.Kind.STRUCTURE).toList();
    }

    /** 服务端单独发送的本人锚点投影，不属于私人路径点。 */
    public static boolean isAnchor(MapWaypoint point) {
        return anchorIds.contains(point.id());
    }

    /** 路径点与已激活锚点分别受本机显示开关控制。 */
    public static boolean visibleWaypoint(MapWaypoint point) {
        return point.enabled()
                && MapSettings.enabled(isAnchor(point) ? MapSettings.Toggle.ANCHORS : MapSettings.Toggle.WAYPOINTS);
    }

    public static List<String> dimensions() {
        var dimensions = new java.util.LinkedHashSet<String>();
        dimensions.add(dimension());
        if (session != null)
            session.dimensions().forEach(value -> dimensions.add(value.id()));
        for (var point : waypoints())
            dimensions.add(point.dimension());
        return List.copyOf(dimensions);
    }

    public static String dimension() {
        return level == null ? "minecraft:overworld" : level.dimension().identifier().toString();
    }

    /** 全屏地图保留浏览时选择的图层。 */
    public static MapLayer layer(String dimension) {
        var selected = MapSettings.layer();
        return selected == MapLayer.AUTO ? automaticLayer(dimension) : selected;
    }

    /** 小地图在地表模式下仍随玩家进出洞穴；显式洞穴、固定高度和顶层沿用设置。 */
    public static MapLayer minimapLayer() {
        var selected = MapSettings.layer();
        return selected == MapLayer.AUTO || selected == MapLayer.SURFACE ? automaticLayer(dimension()) : selected;
    }

    /** 头顶上方累计超过四格有效遮挡时切换洞穴。 */
    private static MapLayer automaticLayer(String dimension) {
        var player = Minecraft.getInstance().player;
        if (level == null || player == null || !dimension().equals(dimension))
            return MapLayer.SURFACE;
        if (automaticLayerTick != ticks) {
            var chunk = level.getChunkSource().getChunk(Math.floorDiv(player.getBlockX(), 16),
                    Math.floorDiv(player.getBlockZ(), 16), ChunkStatus.FULL, false);
            automaticLayer = chunk != null && MapEntityLayer.beneathSurface(level, chunk, player.getBlockX(),
                    player.getBlockZ(), player.getBoundingBox().maxY) ? MapLayer.CAVE : MapLayer.SURFACE;
            automaticLayerTick = ticks;
        }
        return automaticLayer;
    }

    /** 洞穴按八格高度分段，固定高度使用玩家配置。 */
    public static int height(MapLayer layer) {
        return height(dimension(), layer);
    }

    /** 跨维度浏览使用目标维度的高度边界。 */
    public static int height(String dimension, MapLayer layer) {
        if (!layer.hasHeight())
            return 0;
        var player = Minecraft.getInstance().player;
        int height = layer == MapLayer.CAVE && player != null && dimension().equals(dimension)
                ? Math.floorDiv(player.getBlockY(), 8) * 8 + 7
                : MapSettings.fixedHeight();
        if (session != null)
            for (var value : session.dimensions())
                if (value.id().equals(dimension))
                    return Math.clamp(height, value.minY(), value.maxY());
        return level == null || !dimension().equals(dimension) ? height
                : Math.clamp(height, level.getMinY(), level.getMaxY());
    }

    /** 当前世界的光照和主题底色快照。 */
    public static MapRaster.Style rasterStyle(String dimension) {
        var client = Minecraft.getInstance();
        var overlay = MapSettings.overlay();
        var palette = YzuiTheme.palette();
        return new MapRaster.Style(overlay, true,
                level == null ? 0 : level.getSkyDarken(), client.options.gamma().get(),
                palette.surfaceLow(), palette.background(),
                overlay == MapSettings.Overlay.LOAD_STATE && loadDimension.equals(dimension) ? liveLoadLevels() : Map.of());
    }

    public static Map<Long, Integer> liveLoadLevels() {
        return System.currentTimeMillis() - liveAt > 3000 ? Map.of() : loadLevels;
    }

    public static String loadDimension() {
        return loadDimension;
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            if (level != null)
                reset();
            return;
        }
        CACHE.checkFailure();
        ticks++;
        if (nextScreen != null) {
            var screen = nextScreen;
            nextScreen = null;
            client.gui.setScreen(screen);
        }
        var expired = PENDING.entrySet().stream()
                .filter(entry -> System.currentTimeMillis() > entry.getValue().deadline()).toList();
        for (var entry : expired) {
            PENDING.remove(entry.getKey());
            entry.getValue().callback().accept(false, "request_timeout");
        }
        if (client.level != level) {
            level = client.level;
            automaticLayerTick = -1;
            sampling = null;
            scanCursor = 0;
            scanX = Integer.MIN_VALUE;
            alive = client.player.isAlive();
            if (MapPersonalData.worldId().isEmpty()) {
                String identity = client.getSingleplayerServer() != null
                        ? "local:" + client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath()
                                .normalize()
                        : "server:" + (client.getCurrentServer() == null ? "unknown" : client.getCurrentServer().ip);
                MapPersonalData.selectWorld(
                        UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString(),
                        client.getCurrentServer() == null ? "单人世界" : client.getCurrentServer().name);
            }
        }
        if (dimension().equals("youzaiworldcore:login_hall"))
            return;
        boolean living = client.player.isAlive();
        if (alive && !living)
            MapPersonalData.death(client.player.getUUID(), dimension(), client.player.getBlockX(),
                    client.player.getBlockY(), client.player.getBlockZ());
        alive = living;
        if (living) {
            // 到达判断独立于界面、HUD 显隐和地图开关，隐藏标点时也能结束已完成的导航。
            cancelNavigationOnArrival();
            if (ticks % 20 == 0)
                recordExploration(client);
            sample(client);
        }
        if (ticks % 200 == 0)
            MapPersonalData.flushExploration();
        MapMobRadar.tick();
        if (ticks % 5 == 0)
            updateRadar(client);
        if (ClientPlayNetworking.canSend(MapViewRequestPayload.ID)) sendViewport(client);
        if (client.gui.screen() == null && living && ticks > shortcutsAfter)
            keys(client);
        else
            for (var key : KEYS)
                while (key.consumeClick()) {
                }
    }

    /** 视口变化最多每五刻发送一次，静止时每二十刻维持服务端订阅。 */
    private static void sendViewport(Minecraft client) {
        int elapsed = ticks - lastViewRequestTick;
        if (lastViewRequest != null && elapsed < 5) return;
        MapViewRequestPayload request;
        if (client.gui.screen() instanceof YzWorldMapScreen map) {
            request = map.subscription();
        } else {
            double radius = MapRenderer.designSize() / MapSettings.zoom() * 0.75;
            var layer = minimapLayer();
            request = viewRequest(dimension(), layer, height(layer),
                    client.player.getX() - radius, client.player.getZ() - radius,
                    client.player.getX() + radius, client.player.getZ() + radius);
        }
        if (elapsed < 20 && request.equals(lastViewRequest)) return;
        ClientPlayNetworking.send(request);
        lastViewRequest = request;
        lastViewRequestTick = ticks;
    }

    /** 根据真实所在区块和地下高度解锁地图层，不使用当前选中的浏览图层。 */
    private static void recordExploration(Minecraft client) {
        int x = client.player.getBlockX(), z = client.player.getBlockZ();
        int cx = Math.floorDiv(x, 16), cz = Math.floorDiv(z, 16);
        if (Math.abs((long) cx) > MapTileKey.CHUNK_LIMIT || Math.abs((long) cz) > MapTileKey.CHUNK_LIMIT)
            return;
        var chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null)
            return;
        if (MapEntityLayer.beneathSurface(level, chunk, x, z, client.player.getBoundingBox().maxY)) {
            int height = Math.clamp(Math.floorDiv(client.player.getBlockY(), 8) * 8 + 7, level.getMinY(),
                    level.getMaxY());
            if (height >= -4096 && height <= 4095)
                MapPersonalData.explore(dimension(), cx, cz, height);
        }
    }

    private static void sample(Minecraft client) {
        MapLayer layer = minimapLayer();
        int height = height(layer);
        if (client.gui.screen() instanceof YzWorldMapScreen map) {
            var view = map.subscription();
            if (view.dimension().equals(dimension())) {
                layer = view.layer();
                height = view.height();
            }
        }
        int cx = Math.floorDiv(client.player.getBlockX(), 16), cz = Math.floorDiv(client.player.getBlockZ(), 16);
        if (cx != scanX || cz != scanZ || sampledLayer != layer || sampledHeight != height) {
            scanX = cx;
            scanZ = cz;
            sampledLayer = layer;
            sampledHeight = height;
            scanCursor = 0;
        }
        if (sampling != null && (sampling.key().layer() != layer || sampling.key().height() != height
                || level.getChunkSource().getChunk(sampling.key().chunkX(), sampling.key().chunkZ(), ChunkStatus.FULL,
                        false) != sampling.chunk()))
            sampling = null;
        long deadline = System.nanoTime() + 1_500_000L;
        if (sampling == null) {
            var offsets = MapScanPattern.offsets(16);
            for (int attempt = 0; attempt < 32 && System.nanoTime() < deadline; attempt++) {
                var offset = offsets.get(Math.floorMod(scanCursor++, offsets.size()));
                int x = cx + offset.x(), z = cz + offset.z();
                if (Math.abs((long) x) > MapTileKey.CHUNK_LIMIT || Math.abs((long) z) > MapTileKey.CHUNK_LIMIT)
                    continue;
                var key = new MapTileKey(dimension(), layer, height, x, z);
                if (ticks - SAMPLED.getOrDefault(key, -1000) < 100)
                    continue;
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null) {
                    sampling = MapSampler.start(level, chunk, key);
                    break;
                }
            }
        }
        if (sampling != null) {
            sampling.step(MapSettings.columnsPerTick(), deadline);
            if (sampling.complete()) {
                CACHE.put(sampling.finish());
                SAMPLED.put(sampling.key(), ticks);
                sampling = null;
                while (SAMPLED.size() > 8192)
                    SAMPLED.remove(SAMPLED.keySet().iterator().next());
            }
        }
    }

    private static void keys(Minecraft client) {
        if (TOGGLE.consumeClick())
            MapSettings.toggle(MapSettings.Toggle.MINIMAP);
        if (TOGGLE_POINTS.consumeClick())
            MapSettings.toggle(MapSettings.Toggle.WAYPOINTS);
        if (TOGGLE_NAVIGATION.consumeClick()) {
            MapSettings.toggle(MapSettings.Toggle.WAYPOINT_HUD);
            DebugLogger.CLIENT.debug("MapClient", "世界内标点显示：{}", MapSettings.enabled(MapSettings.Toggle.WAYPOINT_HUD));
        }
        if (ZOOM_IN.consumeClick())
            MapSettings.setZoom(MapSettings.zoom() * 1.25);
        if (ZOOM_OUT.consumeClick())
            MapSettings.setZoom(MapSettings.zoom() / 1.25);
        if (LAYER.consumeClick())
            cycleLayer();
        if (REFRESH.consumeClick())
            refresh();
        if (OPEN.consumeClick())
            client.gui.setScreen(new YzWorldMapScreen(null));
        else if (POINTS_KEY.consumeClick())
            client.gui.setScreen(YzWorldMapScreen.withWaypoints(null));
        else if (ADD.consumeClick())
            client.gui.setScreen(YzWorldMapScreen.withPoint(null, newPoint(dimension(), client.player.getBlockX(),
                    client.player.getBlockY(), client.player.getBlockZ()), true));
        else if (SETTINGS.consumeClick())
            client.gui.setScreen(YzWorldMapScreen.withSettings(null));
    }

    public static void cycleLayer() {
        selectLayer(MapLayer.values()[(MapSettings.layer().ordinal() + 1) % MapLayer.values().length]);
    }

    /** 直接选择目标图层，只保存一次，并保留原切层的采样重置。 */
    public static void selectLayer(MapLayer layer) {
        MapSettings.setLayer(layer);
        sampling = null;
        scanCursor = 0;
    }

    /** 刷新只重建本地快照与订阅代号，不删除服务器已经探索的地图。 */
    public static void refresh() {
        CACHE.selectWorld(MapPersonalData.worldId());
        SAMPLED.clear();
        sampling = null;
        scanCursor = 0;
        refresh++;
    }

    public static MapWaypoint newPoint(String dimension, int x, int y, int z) {
        var player = Minecraft.getInstance().player;
        x = Math.clamp(x, -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT);
        y = Math.clamp(y, -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT);
        z = Math.clamp(z, -MapTileKey.WORLD_LIMIT, MapTileKey.WORLD_LIMIT);
        int color = MapWaypointColors.nextColor();
        DebugLogger.CLIENT.debug("MapClient", "已为新路径点分配颜色：#{}", MapWaypointColors.hex(color));
        return new MapWaypoint(UUID.randomUUID(), player == null ? new UUID(0, 0) : player.getUUID(),
                MapTexts.text("new_point").getString(), MapWaypointGroup.UNGROUPED.id(), dimension, x, y, z, color, true, false,
                MapWaypoint.Kind.NORMAL, System.currentTimeMillis());
    }

    /** 从世界矩形生成有界订阅，远距离浏览不会要求服务器生成区块。 */
    public static MapViewRequestPayload viewRequest(String dimension, MapLayer layer, int height, double x1, double z1,
            double x2, double z2) {
        int minX = blockChunk(Math.min(x1, x2)), minZ = blockChunk(Math.min(z1, z2));
        int maxX = blockChunk(Math.max(x1, x2)), maxZ = blockChunk(Math.max(z1, z2));
        if (maxX - minX >= 256) {
            int center = (minX + maxX) / 2;
            minX = center - 127;
            maxX = center + 128;
        }
        if (maxZ - minZ >= 256) {
            int center = (minZ + maxZ) / 2;
            minZ = center - 127;
            maxZ = center + 128;
        }
        return new MapViewRequestPayload(dimension, layer, height, minX, minZ, maxX, maxZ, refresh);
    }

    private static int blockChunk(double coordinate) {
        return Math.clamp(Math.floorDiv((int) Math.floor(coordinate), 16), -MapTileKey.CHUNK_LIMIT,
                MapTileKey.CHUNK_LIMIT);
    }

    public static void refreshRadar() {
        var client = Minecraft.getInstance();
        if (client.level != null && client.player != null) updateRadar(client);
    }

    private static void updateRadar(Minecraft client) {
        var markers = new LinkedHashMap<UUID, Radar>();
        // 生物跟踪仅沿用本次可见快照；跨层或离开查询范围后不能继续追踪历史坐标。
        TRACKED_HISTORY.values().removeIf(value -> value.marker.entity() instanceof Mob
                || !value.marker.player() && value.marker.entity() == null && value.marker.entityType() != null);
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player || !entity.isAlive() || entity.isInvisibleTo(client.player))
                continue;
            if (entity instanceof Mob && !MapMobRadar.visible(entity)) continue;
            boolean selectedMob = entity instanceof Mob && entity.getType() == MapMobRadar.selected();
            // 主动跟踪的生物继续更新位置，即使关闭其类别图标或超出绘制数量上限。
            if (entity instanceof Mob && entity.getUUID().equals(tracked)) {
                var marker = entityMarker(entity);
                TRACKED_HISTORY.put(marker.dimension(), new Seen(marker, System.currentTimeMillis()));
            }
            if (markers.size() >= 256 && !selectedMob) continue;
            boolean player = entity instanceof Player;
            if (player && (session != null || !MapSettings.enabled(MapSettings.Toggle.RADAR_PLAYERS)))
                continue;
            var category = entity.getType().getCategory();
            boolean tame = entity instanceof TamableAnimal animal && animal.isTame()
                    || entity instanceof AbstractHorse horse && horse.isTamed();
            var toggle = player ? MapSettings.Toggle.RADAR_PLAYERS
                    : tame ? MapSettings.Toggle.RADAR_FRIENDLY
                            : category == MobCategory.MONSTER ? MapSettings.Toggle.RADAR_HOSTILE
                                    : category == MobCategory.MISC ? MapSettings.Toggle.RADAR_OTHER
                                            : MapSettings.Toggle.RADAR_FRIENDLY;
            if (!MapSettings.enabled(toggle) && !selectedMob)
                continue;
            markers.put(entity.getUUID(), entityMarker(entity));
        }
        if (MapSettings.enabled(MapSettings.Toggle.RADAR_PLAYERS) && System.currentTimeMillis() - liveAt <= 3000) {
            for (var player : remotePlayers) {
                if (player.id().equals(client.player.getUUID()))
                    continue;
                markers.put(player.id(), new Radar(player.id(), player.name(), player.dimension(), player.x(),
                        player.y(), player.z(), player.yaw(), 0xFF79BDEB, true, null));
            }
        }
        for (var target : MapMobRadar.targets()) { markers.remove(target.id()); markers.put(target.id(), target); }
        radar = List.copyOf(markers.values());
        if (tracked != null)
            for (var marker : radar) {
                if (marker.id().equals(tracked))
                    TRACKED_HISTORY.put(marker.dimension(), new Seen(marker, System.currentTimeMillis()));
            }
        if (tracked != null && !MapSettings.enabled(MapSettings.Toggle.RADAR_PLAYERS))
            for (var marker : visiblePlayers()) if (marker.id().equals(tracked))
                TRACKED_HISTORY.put(marker.dimension(), new Seen(marker, System.currentTimeMillis()));
        TRACKED_HISTORY.values().removeIf(value -> System.currentTimeMillis() - value.time > 10000);
    }

    public static Radar tracked(String dimension) {
        Seen seen = TRACKED_HISTORY.get(dimension);
        return seen == null || System.currentTimeMillis() - seen.time > 10000 || !MapMobRadar.visibleMarker(seen.marker) ? null : seen.marker;
    }

    /** 接收器执行前绑定当前连接，断线后的旧任务不能污染新服务器的数据。 */
    public static void receive(Minecraft client, Runnable action) {
        var connection = client.getConnection();
        client.execute(() -> {
            if (connection != null && client.getConnection() == connection && client.level != null)
                action.run();
        });
    }

    public static void session(MapSessionPayload value) {
        if (session == null || !session.worldId().equals(value.worldId())) {
            CACHE.clear();
            SAMPLED.clear();
            anchors = List.of();
            anchorIds = Set.of();
            remotePlayers = List.of();
            loadLevels = Map.of();
            sampling = null;
            scanCursor = 0;
            MapPersonalData.selectWorld(value.worldId().toString(), "服务器地图");
        }
        session = value;
        if (!value.allows(MapSessionPayload.RADAR)) {
            remotePlayers = List.of();
            radar = radar.stream().filter(marker -> !marker.player()).toList();
            TRACKED_HISTORY.values().removeIf(seen -> seen.marker().player());
        }
        if (!value.allows(MapSessionPayload.ANCHORS)) {
            anchors = List.of();
            anchorIds = Set.of();
        }
        if (!value.allows(MapSessionPayload.LOAD_STATE))
            loadLevels = Map.of();
        DebugLogger.CLIENT.info("MapClient", "地图服务已连接：{}，能力={}", value.worldId(), value.flags());
    }

    public static void tile(MapTilePayload value) {
        if (session == null || !session.worldId().equals(value.worldId()) || !session.allows(MapSessionPayload.TERRAIN))
            return;
        CACHE.put(value.tile());
        receivedTiles++;
    }

    public static void waypoints(MapWaypointsPayload value) {
        if (session != null && session.worldId().equals(value.worldId())
                && session.allows(MapSessionPayload.ANCHORS)) {
            // 旧协议中的公共点列表一律忽略，只保留本人已激活锚点。
            var player = Minecraft.getInstance().player;
            anchors = player == null ? List.of() : value.anchors().stream()
                    .filter(point -> point.owner().equals(player.getUUID()) && point.kind() != MapWaypoint.Kind.STRUCTURE).toList();
            anchorIds = anchors.stream().map(MapWaypoint::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
    }

    public static void live(MapLivePayload value) {
        if (session == null || !session.worldId().equals(value.worldId()))
            return;
        remotePlayers = session.allows(MapSessionPayload.RADAR) ? value.players() : List.of();
        var levels = new HashMap<Long, Integer>();
        if (session.allows(MapSessionPayload.LOAD_STATE))
            for (var chunk : value.chunks())
                levels.put(MapTileCache.position(chunk.x(), chunk.z()), chunk.ticketLevel());
        loadLevels = Map.copyOf(levels);
        loadDimension = value.dimension();
        liveAt = System.currentTimeMillis();
    }

    /** 发出需要服务器核验的操作，离线或能力不足时保留用户编辑内容。 */
    public static boolean send(MapActionPayload.Action action, MapWaypoint point) {
        if (session == null || !ClientPlayNetworking.canSend(MapActionPayload.ID)) {
            message("server_required");
            return false;
        }
        ClientPlayNetworking.send(new MapActionPayload(action, point));
        return true;
    }

    /** 提交需要 UI 确认的请求；超时保留编辑内容，断线自动清理回调。 */
    public static boolean send(MapActionPayload.Action action, MapWaypoint point,
            java.util.function.BiConsumer<Boolean, String> callback) {
        if (PENDING.size() >= 64 || PENDING.containsKey(point.id()))
            return false;
        if (!send(action, point))
            return false;
        PENDING.put(point.id(), new Pending(action, System.currentTimeMillis() + 10000, callback));
        return true;
    }

    /** 服务端确认当前世界的操作结果。 */
    public static void actionResult(MapActionResultPayload value) {
        if (session == null || !session.worldId().equals(value.worldId()))
            return;
        var pending = PENDING.get(value.id());
        if (pending != null && pending.action() == value.action()) {
            PENDING.remove(value.id());
            pending.callback().accept(value.success(), value.message());
        }
    }

    public static void message(String key, Object... args) {
        var player = Minecraft.getInstance().player;
        if (player != null)
            player.sendSystemMessage(MapTexts.text(key, args));
    }

    private static void reset() {
        MapRenderer.reset();
        MapMobRadar.reset();
        SAMPLED.clear();
        TRACKED_HISTORY.clear();
        social = null;
        sampling = null;
        session = null;
        level = null;
        anchors = List.of();
        anchorIds = Set.of();
        remotePlayers = List.of();
        radar = List.of();
        loadLevels = Map.of();
        loadDimension = "";
        liveAt = 0;
        ticks = 0;
        automaticLayerTick = -1;
        lastViewRequest = null;
        receivedTiles = 0;
        tracked = null;
        navigation = null;
        MapPersonalData.disconnect();
        CACHE.selectWorld("");
        PENDING.clear();
        nextScreen = null;
        shortcutsAfter = 0;
    }
}
