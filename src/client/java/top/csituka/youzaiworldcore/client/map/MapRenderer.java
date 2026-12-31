package top.csituka.youzaiworldcore.client.map;

import top.csituka.youzaiworldcore.client.render.MdiIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.map.MapTileKey;
import top.csituka.youzaiworldcore.map.MapVertex;
import top.csituka.youzaiworldcore.map.MapWaypoint;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;

/** 悠哉地图的 HUD、覆盖标记与世界导航。参考 Conflux 的功能说明独立设计，不使用其代码或资源。 */
@SuppressWarnings("null")
public final class MapRenderer {
    /** 小地图设计基准（GUI 单位）：960×540 时 {@link MapSettings#size()} 即为实际显示边长。 */
    private static final float DESIGN_WIDTH = 960f, DESIGN_HEIGHT = 540f;

    private static final int PADDING = YzHudLayout.PADDING;
    private static final int INFO_STEP = 13;
    private static final int INFO_GAP = 4;
    private static final int INFO_INSET = 3;

    private static final MapCanvas MINIMAP = new MapCanvas();
    private MapRenderer() { }

    // ===== 设计基准缩放 =====

    /** @return 设计→GUI 单位比例；不设下限，小窗口由 {@link #designSize()} 钳制以保证占屏比例恒定 */
    public static float hudScale() {
        var window = Minecraft.getInstance().getWindow();
        return Math.min(window.getGuiScaledWidth() / DESIGN_WIDTH, window.getGuiScaledHeight() / DESIGN_HEIGHT);
    }

    /** @return 设计空间里的信息栏与地图之间的留白及行高，仅 pose 内部绘制使用 */
    private static int designInformationHeight() {
        int rows = 0;
        for (var option : new MapSettings.Toggle[] {MapSettings.Toggle.COORDINATES, MapSettings.Toggle.BIOME_LABEL, MapSettings.Toggle.LAYER_LABEL}) if (MapSettings.enabled(option)) rows++;
        return rows == 0 ? 0 : INFO_GAP + rows * INFO_STEP + 2 * INFO_INSET;
    }

    /** @return 适配屏幕后的设计边长（设计单位），地图视口与服务端同步半径共用 */
    public static int designSize() {
        var window = Minecraft.getInstance().getWindow();
        float scale = hudScale();
        int size = Math.min(MapSettings.size(),
                (int) Math.floor((window.getGuiScaledWidth() - 12) / scale) - 2 * PADDING);
        size = Math.min(size,
                (int) Math.floor((window.getGuiScaledHeight() - 12) / scale) - 2 * PADDING - designInformationHeight());
        return Math.max(1, size);
    }

    /** @return 地图在屏幕上实际占用的边长（GUI 单位） */
    public static int layoutSize() {
        return Math.max(1, Math.round(designSize() * hudScale()));
    }

    /** @return 小地图卡片在屏幕上实际占用的宽度（GUI 单位） */
    public static int cardWidth() {
        return Math.round((designSize() + 2 * PADDING) * hudScale());
    }

    /** @return 小地图卡片在屏幕上实际占用的高度（GUI 单位） */
    public static int cardHeight() {
        return Math.round((designSize() + 2 * PADDING + designInformationHeight()) * hudScale());
    }

    /** 预览采用与实际地图相同的设计比例、形状和信息行，避免小窗口的边框超出占位。 */
    public static void preview(GuiGraphicsExtractor g, float opacity) {
        int size = designSize(), information = designInformationHeight();
        g.pose().pushMatrix();
        g.pose().scale(hudScale(), hudScale());
        int radius = frame(g, size, information, opacity);
        RoundedRect.fill(g, PADDING, PADDING, size, size, radius, YzuiTheme.multiplyAlpha(YzuiTheme.hudSlot(), opacity));
        outline(g, size, radius, opacity);
        RoundedRect.fill(g, PADDING + size / 2 - 4, PADDING + size / 2 - 4, 8, 8, 4, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
        for (int dy = 0; dy + INFO_STEP <= information - INFO_GAP - 2 * INFO_INSET; dy += INFO_STEP)
            RoundedRect.pill(g, 2 * PADDING, infoY(size) + dy + 3, size * .62f, 3,
                    YzuiTheme.alpha(YzuiTheme.textMuted(), .4f * opacity));
        g.pose().popMatrix();
    }

    private static int infoY(int size) {
        return PADDING + size + INFO_GAP + INFO_INSET + 2;
    }

    private static int frame(GuiGraphicsExtractor g, int size, int information, float opacity) {
        int width = size + 2 * PADDING;
        YzuiTheme.hudCard(g, 0, 0, width, width + information, opacity);
        if (information > 0)
            YzuiTheme.hudListRow(g, PADDING, PADDING + size + INFO_GAP, size, information - INFO_GAP,
                    true, true, opacity);
        return switch (MapSettings.shape()) { case CIRCLE -> size / 2; case SQUARE -> 0; case ROUNDED -> 8; };
    }

    private static void outline(GuiGraphicsExtractor g, int size, int radius, float opacity) {
        YzuiTheme.borderRound(g, PADDING - 1, PADDING - 1, size + 2, size + 2, radius == 0 ? 0 : radius + 1,
                YzuiTheme.alpha(YzuiTheme.primary(), 0.75f * opacity));
    }

    /** 由 HUD 提取尾部调用，尊重 F1、死亡界面、服务器地图开关和 YZHUD 透明度。 */
    public static void hud(GuiGraphicsExtractor g, float partial) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !client.player.isAlive() || client.gui.hud.isHidden()
                || client.gui.screen() != null || MapClient.dimension().equals("youzaiworldcore:login_hall")) return;
        float globalOpacity = YzHudSettings.getGlobalOpacity();
        if (MapSettings.enabled(MapSettings.Toggle.WAYPOINT_HUD)
                && globalOpacity > 0.0F) navigation(g, globalOpacity);
        if (!YzHudSettings.isEnabled(YzHudComponent.MINIMAP)) return;
        float opacity = YzHudSettings.getOpacity(YzHudComponent.MINIMAP);
        if (opacity <= 0) return;
        if (!MapSettings.enabled(MapSettings.Toggle.MINIMAP)) return;
        // 整块小地图在 960×540 设计空间排版，再按界面尺寸等比缩放到屏幕，占屏比例恒定。
        float scale = hudScale() * YzHudSettings.getScale(YzHudComponent.MINIMAP);
        int size = designSize();
        if (size < 40) return;
        int cardW = cardWidth(), cardH = cardHeight();
        // 定位使用真实 GUI 单位；拖拽编辑器共用同一套卡片尺寸。
        float componentScale = YzHudSettings.getScale(YzHudComponent.MINIMAP);
        int scaledCardW = Math.max(1, Math.round(cardW * componentScale));
        int scaledCardH = Math.max(1, Math.round(cardH * componentScale));
        int left = Math.clamp(YzHudLayout.componentLeft(YzHudComponent.MINIMAP, g.guiWidth(), scaledCardW),
                2, Math.max(2, g.guiWidth() - scaledCardW - 2));
        int top = Math.clamp(YzHudLayout.componentTop(YzHudComponent.MINIMAP, g.guiHeight(), scaledCardH),
                2, Math.max(2, g.guiHeight() - scaledCardH - 2));
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        // ===== 以下坐标均为设计单位，由上面的 pose 统一缩放 =====
        int information = designInformationHeight();
        int radius = frame(g, size, information, opacity);
        double angle = MapSettings.enabled(MapSettings.Toggle.ROTATE) ? Math.toRadians(client.player.getYRot()) + Math.PI : 0;
        // 玩家坐标每刻才更新一次，取亚刻插值坐标，地形才能逐帧滑动而不是每刻跳一格。
        var position = client.player.getPosition(partial);
        MapView view = new MapView(position.x, position.z, MapSettings.zoom(), angle, size, size);
        String dimension = MapClient.dimension();
        var layer = MapClient.minimapLayer();
        int terrainHeight = MapClient.height(layer);
        MapView displayed = MINIMAP.draw(g, view, dimension, layer, terrainHeight, PADDING, PADDING, radius, opacity,
                scale * client.getWindow().getGuiScale());
        overlay(g, displayed, dimension, PADDING, PADDING, radius, opacity, false, partial);
        outline(g, size, radius, opacity);
        int y = infoY(size);
        if (MapSettings.enabled(MapSettings.Toggle.COORDINATES)) {
            info(g, client.player.getBlockX() + "  /  " + client.player.getBlockY() + "  /  " + client.player.getBlockZ(), 2 * PADDING, y, size - 2 * PADDING, opacity); y += INFO_STEP;
        }
        if (MapSettings.enabled(MapSettings.Toggle.BIOME_LABEL)) {
            int cx = Math.floorDiv(client.player.getBlockX(), 16), cz = Math.floorDiv(client.player.getBlockZ(), 16);
            var tile = Math.abs((long) cx) > MapTileKey.CHUNK_LIMIT || Math.abs((long) cz) > MapTileKey.CHUNK_LIMIT ? null
                    : MapClient.cache().get(new MapTileKey(dimension, layer, terrainHeight, cx, cz));
            String name = tile == null ? MapTexts.text("unknown").getString() : MapTexts.biome(tile.biome(MapTileKey.pixelIndex(client.player.getBlockX(), client.player.getBlockZ()))).getString();
            info(g, name, 2 * PADDING, y, size - 2 * PADDING, opacity); y += INFO_STEP;
        }
        if (MapSettings.enabled(MapSettings.Toggle.LAYER_LABEL)) info(g, MapTexts.text("layer." + layer.name().toLowerCase(java.util.Locale.ROOT)).getString()
                + (layer.hasHeight() ? " Y " + terrainHeight : "") + "  ×" + String.format(java.util.Locale.ROOT, "%.2g", MapSettings.zoom()), 2 * PADDING, y, size - 2 * PADDING, opacity);
        g.pose().popMatrix();
    }

    private static void info(GuiGraphicsExtractor g, String value, int x, int y, int width, float opacity) {
        if (width <= 0) return;
        var font = Minecraft.getInstance().font;
        YzuiTheme.hudText(g, font, font.plainSubstrByWidth(value, width), x, y, YzuiTheme.text(), opacity);
    }

    /** 绘制地形之上的网格、路径点、雷达和自己的方向。 */
    public static void overlay(GuiGraphicsExtractor g, MapView view, String dimension, int left, int top, int radius,
            float opacity, boolean labels, float partial) {
        g.enableScissor(left, top, left + view.width(), top + view.height());
        if (MapSettings.enabled(MapSettings.Toggle.GRID) && view.scale() >= 0.5) {
            double reach = Math.hypot(view.width(), view.height()) / view.scale();
            int minX = (int) Math.floor((view.centerX() - reach) / 16), maxX = (int) Math.ceil((view.centerX() + reach) / 16);
            int minZ = (int) Math.floor((view.centerZ() - reach) / 16), maxZ = (int) Math.ceil((view.centerZ() + reach) / 16);
            int color = YzuiTheme.alpha(YzuiTheme.text(), opacity * 0.25f);
            if (maxX - minX < 256 && maxZ - minZ < 256) {
                for (int x = minX; x <= maxX; x++) worldLine(g, view, left, top, radius, x * 16.0, minZ * 16.0, x * 16.0, maxZ * 16.0, color, 1);
                for (int z = minZ; z <= maxZ; z++) worldLine(g, view, left, top, radius, minX * 16.0, z * 16.0, maxX * 16.0, z * 16.0, color, 1);
            }
        }
        if (MapSettings.enabled(MapSettings.Toggle.EXACT_LOAD_LEVEL) && MapSettings.overlay() == MapSettings.Overlay.LOAD_STATE
                && view.scale() >= 2 && MapClient.loadDimension().equals(dimension)) {
            MapClient.liveLoadLevels().forEach((key, level) -> {
                var p = view.screen((int) (long) key * 16.0 + 8, (int) (key >> 32) * 16.0 + 8);
                if (MapShapes.contains(view, p.x(), p.y(), radius, 12)) info(g, Integer.toString(level), left + (int) p.x() - 6, top + (int) p.y() - 4, 30, opacity);
            });
        }
        for (var point : MapClient.waypoints()) {
            if (!MapClient.visibleWaypoint(point)) continue;
            var projected = point.projected(dimension, MapSettings.enabled(MapSettings.Toggle.PORTAL_PROJECTION));
            if (projected == null) continue;
            var p = view.screen(projected.x(), projected.z());
            if (!MapShapes.contains(view, p.x(), p.y(), radius, 10)) continue;
            if (MapSettings.markersVisible()) marker(g, left + p.x(), top + p.y(), (graphics, x, y) -> {
                if (point.id().equals(MapClient.navigation()))
                    RoundedRect.fill(graphics, x - 9, y - 9, 18, 18, 9, YzuiTheme.alpha(point.color(), opacity * 0.35F));
                waypointIcon(graphics, point, x, y, opacity);
            });
            if (labels) markerLabel(g, view, left, top, p.x(), p.y(), MapTexts.waypoint(point).getString(),
                    !point.dimension().equals(dimension), opacity);
        }
        for (var radar : MapClient.radar()) {
            if (!radar.dimension().equals(dimension)) continue;
            boolean selected = MapMobRadar.selected(radar);
            boolean mob = radar.entity() instanceof net.minecraft.world.entity.Mob || !radar.player() && selected;
            if (mob && !MapMobRadar.withinRange(radar.x(), radar.z())) continue;
            // 雷达快照按刻采集，能取到实体时用亚刻插值坐标，标记才跟着地形一起平滑滑动。
            var source = radar.entity();
            var position = source == null ? null : source.getPosition(partial);
            double radarX = position == null ? radar.x() : position.x;
            double radarZ = position == null ? radar.z() : position.z;
            double radarYaw = position == null ? radar.yaw() : source.getYRot(partial);
            var projected = view.screen(radarX, radarZ);
            boolean edge = !MapShapes.contains(view, projected.x(), projected.y(), radius, radar.player() ? 16 : selected ? 10 : 8);
            if (edge && !selected) continue;
            var p = edge ? radarEdge(view, projected, radius) : projected;
            if (MapSettings.markersVisible()) marker(g, left + p.x(), top + p.y(), (graphics, x, y) -> {
                if (radar.player()) playerDirection(graphics, x, y, Math.toRadians(radarYaw) + Math.PI - view.angle(),
                        YzuiTheme.alpha(radar.color(), opacity), opacity);
                if (selected) {
                    float pulse = 0.7f + 0.3f * (float) Math.sin(System.currentTimeMillis() / 220.0);
                    RoundedRect.fill(graphics, x - 9, y - 9, 18, 18, 5, YzuiTheme.alpha(YzuiTheme.primary(), opacity * pulse));
                    RoundedRect.fill(graphics, x - 7, y - 7, 14, 14, 4, YzuiTheme.alpha(YzuiTheme.background(), opacity));
                    if (edge) {
                        double angle = Math.atan2(p.x() - view.width() / 2.0, -(p.y() - view.height() / 2.0));
                        arrow(graphics, x + Math.sin(angle) * 7, y - Math.cos(angle) * 7, angle, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
                    }
                }
                boolean head = false;
                if (mob) {
                    int size = selected ? 12 : 10;
                    MapMobIcons.draw(graphics, radar.entityType(), x - size / 2, y - size / 2, size, opacity); head = true;
                }
                if (radar.player()) {
                    var client = Minecraft.getInstance();
                    var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(radar.id());
                    var skin = radar.entity() instanceof AbstractClientPlayer player ? player.getSkin() : info == null ? null : info.getSkin();
                    if (skin != null) {
                        var texture = skin.body().texturePath();
                        int tint = YzuiTheme.alpha(0xFFFFFFFF, opacity);
                        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x - 4, y - 4, 8, 8, 8, 8, 64, 64, tint);
                        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x - 4, y - 4, 40, 8, 8, 8, 64, 64, tint); head = true;
                    }
                }
                if (!head) RoundedRect.fill(graphics, x - 2, y - 2, 5, 5, radar.player() ? 1 : 2, YzuiTheme.alpha(radar.color(), opacity));
                if (radar.id().equals(MapClient.trackedId())) graphics.outline(x - 6, y - 6, 13, 13, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
            });
            if (labels && !edge) markerLabel(g, view, left, top, p.x(), p.y(), radar.name(), false, opacity);
        }
        var player = Minecraft.getInstance().player;
        if (player != null && dimension.equals(MapClient.dimension())) {
            var position = player.getPosition(partial);
            var p = view.screen(position.x, position.z);
            if (MapShapes.contains(view, p.x(), p.y(), radius, 16)) marker(g, left + p.x(), top + p.y(), (graphics, x, y) -> {
                double angle = Math.toRadians(player.getYRot()) + Math.PI - view.angle();
                playerDirection(graphics, x, y, angle, YzuiTheme.alpha(YzuiTheme.primary(), opacity), opacity);
                var texture = player.getSkin().body().texturePath();
                int tint = YzuiTheme.alpha(0xFFFFFFFF, opacity);
                graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x - 4, y - 4, 8, 8, 8, 8, 64, 64, tint);
                graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x - 4, y - 4, 40, 8, 8, 8, 64, 64, tint);
            });
        }
        // 方位字母位于地图轮廓内部，旋转模式下同步旋转方位。
        String[] directions = {"N", "E", "S", "W"};
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 - view.angle();
            double x = view.width() / 2.0 + Math.sin(a) * ((labels ? view.width() : Math.min(view.width(), view.height())) / 2.0 - 12);
            double y = view.height() / 2.0 - Math.cos(a) * ((labels ? view.height() : Math.min(view.width(), view.height())) / 2.0 - 12);
            info(g, directions[i], left + (int) x - 3, top + (int) y - 4, 10, opacity);
        }
        g.disableScissor();
    }

    /** 在圆形、圆角及方形小地图上沿目标方向求边界，远处的匹配生物仍有方向提示。 */
    private static MapView.Point radarEdge(MapView view, MapView.Point target, int radius) {
        double cx = view.width() / 2.0, cy = view.height() / 2.0, low = 0, high = 1;
        for (int i = 0; i < 24; i++) {
            double mid = (low + high) / 2;
            if (MapShapes.contains(view, cx + (target.x() - cx) * mid, cy + (target.y() - cy) * mid, radius, 18)) low = mid;
            else high = mid;
        }
        return new MapView.Point(cx + (target.x() - cx) * low, cy + (target.y() - cy) * low);
    }

    /** 名称固定在图标下方，并裁切到当前地图边界。 */
    private static void markerLabel(GuiGraphicsExtractor g, MapView view, int left, int top, double x, double y,
            String name, boolean projected, float opacity) {
        if (!MapSettings.markerLabels()) return;
        int ty = (int) Math.round(y) + 10;
        if (ty < 2 || ty + Minecraft.getInstance().font.lineHeight > view.height() - 2) return;
        waypointLabel(g, name, left + (int) Math.round(x), top + ty, left + 4, left + view.width() - 4,
                180, projected, YzuiTheme.text(), opacity);
    }

    /** 地图和世界导航的跨维度标记共用文本布局，截断长名称时仍保留标记。 */
    private static void waypointLabel(GuiGraphicsExtractor g, String name, int cx, int y, int left, int right,
            int maxWidth, boolean projected, int color, float opacity) {
        var font = Minecraft.getInstance().font;
        int slot = projected ? 11 : 0;
        int room = Math.min(maxWidth, right - left) - slot;
        if (room < 8) return;
        String text = font.plainSubstrByWidth(name, room);
        int width = font.width(text) + slot;
        int x = Math.clamp(cx - width / 2, left, right - width);
        YzuiTheme.hudLabelBackground(g, font, width, x, y, opacity);
        YzuiTheme.hudText(g, font, text, x, y, color, opacity);
        if (projected) MdiIcon.SWAP.render(g, x + width - 8, y, 8, YzuiTheme.alpha(color, opacity));
    }

    /** 标记按亚像素落位：地形已经逐帧滑动，图标只按整数 GUI 像素会明显跳格；文字仍按整格绘制避免发虚。 */
    private static void marker(GuiGraphicsExtractor g, double screenX, double screenY, MarkerBody body) {
        int x = (int) Math.round(screenX), y = (int) Math.round(screenY);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float) (screenX - x), (float) (screenY - y));
            body.draw(g, x, y);
        } finally {
            g.pose().popMatrix();
        }
    }

    @FunctionalInterface
    private interface MarkerBody {
        void draw(GuiGraphicsExtractor g, int x, int y);
    }

    /** 地图与世界内共用路径点自身颜色的圆点，黑白轮廓在不同地形底色上保持可辨识。 */
    private static void waypointIcon(GuiGraphicsExtractor g, MapWaypoint point, int x, int y, float opacity) {
        MapWaypointColors.render(g, point.color(), x, y, opacity);
    }

    private static void worldLine(GuiGraphicsExtractor g, MapView view, int left, int top, int radius, double x1, double z1, double x2, double z2, int color, int width) {
        var a = view.screen(x1, z1); var b = view.screen(x2, z2);
        MapShapes.line(g, view, left, top, radius, a.x(), a.y(), b.x(), b.y(), color, width);
    }

    private static void arrow(GuiGraphicsExtractor g, double x, double y, double angle, int color) {
        MdiIcon.NAV_ARROW.renderAt(g, (float) x, (float) y, 12, (float) angle, color);
    }

    /** 小地图与全屏地图共用的头像圆框与朝向箭头，随 HUD 透明度显示。 */
    private static void playerDirection(GuiGraphicsExtractor g, int x, int y, double angle, int color, float opacity) {
        double fx = Math.sin(angle), fy = -Math.cos(angle);
        arrow(g, x + fx * 10, y + fy * 10, angle, color);
        RoundedRect.fill(g, x - 7, y - 7, 15, 15, 7, color);
        RoundedRect.fill(g, x - 5, y - 5, 11, 11, 5, YzuiTheme.alpha(YzuiTheme.background(), opacity));
    }

    /** 世界标点与光柱共用显示门槛，F10、F1、界面和 HUD 总透明度同时生效。 */
    static boolean worldNavigationVisible() {
        var client = Minecraft.getInstance();
        return client.player != null && client.level != null && client.player.isAlive()
                && !client.gui.hud.isHidden() && client.gui.screen() == null
                && !MapClient.dimension().equals("youzaiworldcore:login_hall")
                && MapSettings.enabled(MapSettings.Toggle.WAYPOINT_HUD) && YzHudSettings.getGlobalOpacity() > 0.0F;
    }

    /** 同一份三维筛选规则供世界内标点及光柱使用，最多显示最近八个地点。 */
    record NavigationTarget(MapWaypoint point, MapVertex position, double distance) { }

    static List<NavigationTarget> navigationTargets() {
        var client = Minecraft.getInstance(); var player = client.player;
        if (player == null) return List.of();
        var targets = new ArrayList<NavigationTarget>();
        for (var point : MapClient.waypoints()) {
            if (!MapClient.visibleWaypoint(point) || MapClient.navigation() != null && !point.id().equals(MapClient.navigation())) continue;
            var target = point.projected(MapClient.dimension(), MapSettings.enabled(MapSettings.Toggle.PORTAL_PROJECTION));
            if (target == null) continue;
            // 世界导航使用完整三维距离，垂直高差同样参与排序、显示及距离限制。
            double distanceSquared = MapClient.waypointDistanceSquared(point, target);
            // 五米内只隐藏世界悬浮标点及光柱，离开后恢复；地图和列表仍保留这个地点。
            if (distanceSquared <= MapClient.WAYPOINT_ARRIVAL_DISTANCE_SQUARED) continue;
            double distance = Math.sqrt(distanceSquared);
            if (distance > MapSettings.waypointDistance()) continue;
            targets.add(new NavigationTarget(point, target, distance));
        }
        // 先换算维度并排除不可显示的点，再选择最近八个，避免其他维度挤占名额。
        targets.sort(Comparator.comparingDouble(NavigationTarget::distance));
        return List.copyOf(targets.subList(0, Math.min(8, targets.size())));
    }

    private static void navigation(GuiGraphicsExtractor g, float opacity) {
        if (!worldNavigationVisible()) return;
        var client = Minecraft.getInstance();
        var camera = client.gameRenderer.mainCamera(); var origin = camera.position();
        var matrix = camera.getViewRotationProjectionMatrix(new Matrix4f());
        int edgeIndex = 0;
        for (var candidate : navigationTargets()) {
            var point = candidate.point(); var target = candidate.position(); double distance = candidate.distance();
            // 标点精确投影到保存的 XYZ；跨维度只换算 X/Z，不跟随玩家高度。
            var clip = matrix.transform(new Vector4f((float) (target.x() - origin.x), (float) (point.y() - origin.y), (float) (target.z() - origin.z), 1));
            boolean visible = clip.w > 0.01f && Math.abs(clip.x) < clip.w * 0.9f && Math.abs(clip.y) < clip.w * 0.8f;
            if (!visible && MapClient.navigation() == null) continue;
            int x, y;
            if (visible) {
                x = (int) ((clip.x / clip.w * 0.5 + 0.5) * g.guiWidth());
                y = (int) ((0.5 - clip.y / clip.w * 0.5) * g.guiHeight());
            } else {
                x = clip.x < 0 ? 20 : g.guiWidth() - 20; y = g.guiHeight() / 2 + edgeIndex++ * 24;
                arrow(g, x, y, clip.x < 0 ? -Math.PI / 2 : Math.PI / 2, YzuiTheme.alpha(point.color(), opacity));
            }
            String text = MapTexts.waypoint(point).getString() + " · " + (int) distance + "m";
            waypointLabel(g, text, x, y + 9, 6, g.guiWidth() - 6, Math.max(50, g.guiWidth() / 3),
                    !point.dimension().equals(MapClient.dimension()), point.color(), opacity);
            if (visible) waypointIcon(g, point, x, y, opacity);
        }
    }

    /** 切服时释放小地图纹理。 */
    public static void reset() { MINIMAP.close(); }
}
