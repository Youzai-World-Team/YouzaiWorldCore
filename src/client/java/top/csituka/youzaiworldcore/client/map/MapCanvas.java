package top.csituka.youzaiworldcore.client.map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.map.MapLayer;
import top.csituka.youzaiworldcore.map.MapTile;
import top.csituka.youzaiworldcore.map.MapTileKey;
import top.csituka.youzaiworldcore.util.DebugLogger;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 后台合成地图像素，主线程只上传完成的纹理；每张画布至多一项待处理任务。
 * 每帧按当前视口投影旧纹理，保持地形、标记和命中对齐，不让后台纹理更新带动玩家标记回跳。
 */
public final class MapCanvas implements AutoCloseable {
    private static final int MAX_CAVE_OUTLINE = 4;
    private static final ExecutorService RASTER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("yzwc-map-raster").factory());
    private static int sequence;
    private final Identifier id = Identifier.fromNamespaceAndPath("youzaiworldcore", "map/canvas_" + sequence++);
    private DynamicTexture texture;
    private int textureWidth, textureHeight;
    private long lastRequest;
    private Frame displayed;
    private volatile Ready ready;
    private volatile boolean pending;
    private volatile long epoch;

    private record Frame(MapView view, String dimension, MapLayer layer, int height, long worldEpoch, long revision,
            MapRaster.Style style, int viewportWidth, int viewportHeight, float pixelScale) {
        boolean matches(MapView viewport, String dimension, MapLayer layer, int height, long worldEpoch, float pixelScale) {
            return this.dimension.equals(dimension) && this.layer == layer && this.height == height
                    && this.worldEpoch == worldEpoch && viewportWidth == viewport.width()
                    && viewportHeight == viewport.height() && Float.compare(this.pixelScale, pixelScale) == 0;
        }
    }

    private record Ready(long epoch, Frame frame, int width, int height, byte[] pixels) {
    }

    /**
     * 绘制圆形或圆角地图，边框与标记由地图渲染器统一处理。
     *
     * @param pixelScale 视口设计单位到物理像素的比例，纹理按此提高分辨率避免缩放后发虚
     */
    public MapView draw(GuiGraphicsExtractor graphics, MapView view, String dimension, MapLayer layer, int height,
            int left, int top, int radius, float opacity, float pixelScale) {
        return drawFrame(graphics, view, dimension, layer, height, left, top, radius, opacity, pixelScale, false);
    }

    /** 全屏地图每帧变换已有纹理，交互不等待后台地形重绘；命中和标记使用当前视口。 */
    public MapView drawInteractive(GuiGraphicsExtractor graphics, MapView view, String dimension, MapLayer layer,
            int height,
            int left, int top, float pixelScale) {
        return drawFrame(graphics, view, dimension, layer, height, left, top, 0, 1, pixelScale, true);
    }

    @SuppressWarnings("null")
    private MapView drawFrame(GuiGraphicsExtractor graphics, MapView view, String dimension, MapLayer layer, int height,
            int left, int top, int radius, float opacity, float pixelScale, boolean interactive) {
        var cache = MapClient.cache();
        long worldEpoch = cache.epoch();
        if (displayed != null && !displayed.matches(view, dimension, layer, height, worldEpoch, pixelScale))
            close();
        var style = MapClient.rasterStyle(dimension);
        boolean cave = interactive && layer == MapLayer.CAVE;
        boolean terrain = style.overlay() != MapSettings.Overlay.LOAD_STATE;
        Ready result = ready;
        if (result != null) {
            ready = null;
            if (result.epoch == epoch && result.frame.matches(view, dimension, layer, height, worldEpoch, pixelScale)
                    && result.frame.style.overlay() == style.overlay()
                    && (!interactive || overlaps(result.frame.view, view)))
                upload(result);
        }
        var source = interactive ? padded(view) : view;
        if (interactive && displayed != null && covers(displayed.view, view))
            source = displayed.view;
        // 描边需要知道纹理边缘之外是否还有相邻的地下瓦片。
        var region = MapTileCache.Region.of(source, cave ? MAX_CAVE_OUTLINE : 1);
        cache.load(dimension, layer, height, region, cave && terrain);
        long revision = terrain ? cache.revision(dimension, layer, height, region) : 0;
        if (cave && terrain) revision = Math.max(revision, cache.revision(dimension, MapLayer.SURFACE, 0, region));
        var frame = new Frame(source, dimension, layer, height, worldEpoch, revision,
                style, view.width(), view.height(), pixelScale);
        long now = System.nanoTime();
        if (ready == null && !pending && !frame.equals(displayed)
                && (!terrain || revision != 0 || displayed != null)
                && (displayed == null || now - lastRequest >= 100_000_000L)) {
            double resolution = Math.min(pixelScale, (interactive ? 960.0 : 768.0) / Math.max(source.width(), source.height()));
            int tw = Math.max(1, (int) Math.ceil(source.width() * resolution));
            int th = Math.max(1, (int) Math.ceil(source.height() * resolution));
            var tiles = terrain ? cache.snapshot(dimension, layer, height, region) : Long2ObjectMaps.<MapTile>emptyMap();
            var surface = cave && terrain ? cache.snapshot(dimension, MapLayer.SURFACE, 0, region) : null;
            long ticket = epoch;
            pending = true;
            lastRequest = now;
            RASTER.execute(() -> {
                try {
                    var raster = new MapRaster(tiles, surface, frame.style);
                    byte[] pixels = new byte[tw * th * 4];
                    MapView sample = frame.view;
                    double cos = Math.cos(sample.angle()), sin = Math.sin(sample.angle());
                    double stepX = sample.width() / (tw * sample.scale());
                    double stepZ = sample.height() / (th * sample.scale());
                    double outline = Math.clamp(Math.max(stepX, stepZ), 0.5, MAX_CAVE_OUTLINE);
                    int offset = 0;
                    for (int py = 0; py < th && epoch == ticket; py++) {
                        double dz = (py + 0.5 - th / 2.0) * stepZ;
                        for (int px = 0; px < tw; px++) {
                            double dx = (px + 0.5 - tw / 2.0) * stepX;
                            double wx = sample.centerX() + dx * cos - dz * sin;
                            double wz = sample.centerZ() + dx * sin + dz * cos;
                            int color = Math.abs(wx) > MapTileKey.WORLD_LIMIT || Math.abs(wz) > MapTileKey.WORLD_LIMIT
                                    ? frame.style.empty() : raster.color(wx, wz, outline);
                            pixels[offset++] = (byte) (color >>> 16);
                            pixels[offset++] = (byte) (color >>> 8);
                            pixels[offset++] = (byte) color;
                            pixels[offset++] = (byte) (color >>> 24);
                        }
                    }
                    if (epoch == ticket)
                        ready = new Ready(ticket, frame, tw, th, pixels);
                } catch (Exception error) {
                    DebugLogger.CLIENT.exception("MapCanvas", "合成地图纹理", error);
                } finally {
                    pending = false;
                }
            });
        }
        if (texture != null && displayed != null && (!interactive || overlaps(displayed.view, view))) {
            drawTransformed(graphics, view, left, top, radius, opacity);
            return view;
        }
        RoundedRect.fillRound(graphics, left, top, view.width(), view.height(), radius,
                YzuiTheme.multiplyAlpha(style.unknown(), opacity));
        return view;
    }

    private static MapView padded(MapView view) {
        return new MapView(view.centerX(), view.centerZ(), view.scale(), view.angle(),
                view.width() + 2 * Math.max(1, view.width() / 8),
                view.height() + 2 * Math.max(1, view.height() / 8));
    }

    private static boolean covers(MapView source, MapView view) {
        return source.scale() == view.scale()
                && Math.abs(source.centerX() - view.centerX()) * view.scale() <= (source.width() - view.width()) / 4.0
                && Math.abs(source.centerZ() - view.centerZ()) * view.scale() <= (source.height() - view.height()) / 4.0;
    }

    private static boolean overlaps(MapView source, MapView view) {
        return Math.abs(source.centerX() - view.centerX()) < source.width() / (2 * source.scale()) + view.width() / (2 * view.scale())
                && Math.abs(source.centerZ() - view.centerZ()) < source.height() / (2 * source.scale()) + view.height() / (2 * view.scale());
    }

    @SuppressWarnings("null")
    private void upload(Ready result) {
        if (texture == null) {
            textureWidth = result.width;
            textureHeight = result.height;
            // 线性采样让重投影时的位移落在纹素之间，避免整格跳动。
            texture = new DynamicTexture("悠哉地图", textureWidth, textureHeight, false) {
                @Override
                public GpuSampler getSampler() {
                    return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                }
            };
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
        var pixels = texture.getPixels();
        if (pixels != null) {
            pixels.getPixelBytes().put(result.pixels);
            texture.upload();
            displayed = result.frame;
        }
    }

    @SuppressWarnings("null")
    private void drawTransformed(GuiGraphicsExtractor graphics, MapView view, int left, int top, int radius, float opacity) {
        // 新露出的区域先铺底色；后台纹理到达后仍按当前视口投影，避免回跳到旧位置。
        RoundedRect.fillRound(graphics, left, top, view.width(), view.height(), radius,
                YzuiTheme.multiplyAlpha(displayed.style.unknown(), opacity));
        // 单独一层绘制地形，避免 GUI 批处理将不透明底色盖在纹理上。
        graphics.nextStratum();
        MapView source = displayed.view;
        MapView.Point center = view.screen(source.centerX(), source.centerZ());
        float zoom = (float) (view.scale() / source.scale());
        RoundedRect.clippedRound(graphics, left, top, view.width(), view.height(), radius, () -> {
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate((float) (left + center.x()), (float) (top + center.y()));
                graphics.pose().rotate((float) (source.angle() - view.angle()));
                graphics.pose().scale(zoom, zoom);
                graphics.pose().translate(-source.width() / 2f, -source.height() / 2f);
                graphics.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0,
                        source.width(), source.height(), textureWidth, textureHeight,
                        textureWidth, textureHeight, YzuiTheme.alpha(0xFFFFFFFF, opacity));
            } finally {
                graphics.pose().popMatrix();
            }
        });
    }

    /** 页面关闭、切服或尺寸变化时释放旧 GPU 纹理与 NativeImage。 */
    @SuppressWarnings("null")
    @Override
    public void close() {
        epoch++;
        ready = null;
        if (texture != null)
            Minecraft.getInstance().getTextureManager().release(id);
        texture = null;
        displayed = null;
    }
}
