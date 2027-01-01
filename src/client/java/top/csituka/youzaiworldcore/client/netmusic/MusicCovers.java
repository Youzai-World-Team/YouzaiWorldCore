package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.netmusic.LyricBackdrop.Colors;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 音乐菜单与 HUD 共用的本机封面。绘制只登记需求，客户端 tick 合并查询并接收后台解码结果。 */
@SuppressWarnings("null")
final class MusicCovers {
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.CLIENT.module("MusicCovers");
    private static final int THUMBNAIL = 128;
    private static final int LARGE = 1024;
    private static final int CACHE_LIMIT = 48;
    private static final int PARALLEL_THUMBNAILS = 4;
    private static final long RETRY_NS = 30_000_000_000L;
    private static final long FADE_NS = 220_000_000L;
    private static final LinkedHashMap<Long, Album> CACHE = new LinkedHashMap<>(64, .75f, true);
    private static @Nullable Lookup lookup;

    private MusicCovers() {}

    private record Lookup(List<Album> albums, Future<Map<Long, String>> task) {
        boolean includes(long id) {
            for (Album album : albums) if (album.id == id) return true;
            return false;
        }

        void finish() {
            var addresses = result(task);
            for (var album : albums) {
                album.source = addresses == null ? null : sourceUri(addresses.getOrDefault(album.id, ""));
                if (album.source == null) {
                    album.thumbnail.retryAt = album.large.retryAt = System.nanoTime() + RETRY_NS;
                }
            }
        }
    }

    private record Pixels(int width, int height, byte[] rgba, Colors colors) {}

    private static final class Album {
        final long id;
        final Cover thumbnail = new Cover(THUMBNAIL);
        final Cover large = new Cover(LARGE);
        @Nullable URI source;

        Album(long id) { this.id = id; }

        void release(Minecraft client) {
            thumbnail.release(client);
            large.release(client);
        }
    }

    /** 两种分辨率独立下载、上传和淡入，同曲的所有缩略图共享一张纹理。 */
    static final class Cover {
        private final int edge;
        private boolean requested;
        private long retryAt, uploadedAt;
        private @Nullable Future<Pixels> download;
        private @Nullable Identifier texture;
        private int width, height;
        private @Nullable Colors colors;

        private Cover(int edge) { this.edge = edge; }

        private Cover request() {
            requested = true;
            if (retryAt != 0 && System.nanoTime() - retryAt >= 0) retryAt = 0;
            return this;
        }

        boolean loading() { return texture == null && retryAt == 0; }
        boolean failed() { return retryAt != 0; }

        float opacity() {
            if (texture == null) return 0;
            if (!GuiAnimationController.isEnabled()) return 1;
            float t = Math.clamp((System.nanoTime() - uploadedAt) / (float) FADE_NS, 0f, 1f);
            return t * t * (3 - 2 * t);
        }

        void draw(GuiGraphicsExtractor g, int x, int y, int size, int radius, float alpha) {
            if (texture != null && alpha > 0) {
                RoundedRect.texture(g, texture, x, y, size, size, radius, width, height,
                        YzuiTheme.alpha(0xFFFFFFFF, alpha));
            }
        }

        private boolean needed() { return requested && loading() && download == null; }

        private void start(URI source) {
            download = NetMusicClient.IO.submit(() -> fetch(source, edge));
        }

        private void poll(Minecraft client, long id) {
            if (download == null || !download.isDone()) return;
            Pixels pixels = result(download);
            download = null;
            if (pixels == null || !upload(client, id, pixels)) retryAt = System.nanoTime() + RETRY_NS;
        }

        private boolean upload(Minecraft client, long id, Pixels pixels) {
            NativeImage image = new NativeImage(pixels.width, pixels.height, false);
            DynamicTexture dynamic = null;
            try {
                image.getPixelBytes().put(pixels.rgba);
                dynamic = new DynamicTexture(() -> "悠哉音乐封面", image) {
                    @Override public GpuSampler getSampler() {
                        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                    }
                };
                var key = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "netmusic/cover/" + edge + "/" + id);
                client.getTextureManager().register(key, dynamic);
                texture = key;
                width = pixels.width;
                height = pixels.height;
                colors = pixels.colors;
                uploadedAt = System.nanoTime();
                return true;
            } catch (RuntimeException e) {
                if (dynamic != null) dynamic.close();
                else image.close();
                LOG.debug("封面纹理未能创建：{}", e.getClass().getSimpleName());
                return false;
            }
        }

        private void release(Minecraft client) {
            if (download != null) download.cancel(true);
            if (texture != null) client.getTextureManager().release(texture);
            download = null;
            texture = null;
            colors = null;
            requested = false;
            retryAt = 0;
        }
    }

    /** 只读已经解码的同曲颜色，不为背景单独发起封面请求。 */
    static @Nullable Colors colors(long id) {
        var album = CACHE.get(id);
        if (album == null) return null;
        return album.thumbnail.colors != null ? album.thumbnail.colors : album.large.colors;
    }

    static Cover thumbnail(long id) { return CACHE.computeIfAbsent(id, Album::new).thumbnail.request(); }
    static Cover large(long id) { return CACHE.computeIfAbsent(id, Album::new).large.request(); }

    /** 歌手头像复用缩略图的传输限额、淡入及释放。负数键与正数歌曲 ID 分离。 */
    static @Nullable Cover portrait(MusicArtist artist) {
        if (artist.id() <= 0 || artist.portrait().isBlank()) return null;
        Album entry = CACHE.computeIfAbsent(-artist.id(), Album::new);
        if (entry.source == null) entry.source = sourceUri(artist.portrait());
        return entry.source == null ? null : entry.thumbnail.request();
    }

    /** 只取已经完成的任务。移出缓存的任务没有回调，迟到结果不能覆盖新歌曲。 */
    private static <T> @Nullable T result(Future<T> task) {
        if (task.state() == Future.State.SUCCESS) return task.resultNow();
        if (task.state() == Future.State.FAILED) {
            LOG.debug("歌曲封面不可用：{}", task.exceptionNow().getClass().getSimpleName());
        }
        return null;
    }

    /** 菜单关闭后只保留 HUD 当前曲目的缩略图，旧请求不阻塞下一首的地址查询。 */
    static void tick(Minecraft client) {
        if (CACHE.isEmpty()) return;
        var state = NetMusicClient.state();
        boolean menu = MusicMenuElements.active(client.gui.screen()) != null;
        if (state == null || !state.listening() || !MusicHudPresentation.enabled() || !menu && state.track() == null) {
            clear(client);
            return;
        }
        long current = state.track() == null ? 0 : state.track().id();
        if (lookup != null && !menu && !lookup.includes(current)) {
            lookup.task.cancel(true);
            lookup = null;
        }
        while (CACHE.size() > CACHE_LIMIT) CACHE.pollFirstEntry().getValue().release(client);
        int slots = PARALLEL_THUMBNAILS;
        var iterator = CACHE.values().iterator();
        while (iterator.hasNext()) {
            Album album = iterator.next();
            if (!menu && album.id != current) {
                album.release(client);
                iterator.remove();
                continue;
            }
            if (menu && album.id == current) album.large.poll(client, album.id);
            else album.large.release(client);
            album.thumbnail.poll(client, album.id);
            if (album.thumbnail.download != null) slots--;
        }

        // 地址查询与图片传输分开。快速滚过的行即使拿到了地址，也不再排队下载。
        if (lookup != null && lookup.task.isDone()) {
            lookup.finish();
            lookup = null;
        }
        List<Album> missing = null;
        for (Album album : CACHE.reversed().values()) {
            if (album.source == null) {
                if (album.id > 0 && lookup == null && (album.thumbnail.needed() || album.large.needed())) {
                    if (missing == null) missing = new ArrayList<>();
                    missing.add(album);
                }
            } else {
                if (album.large.needed()) album.large.start(album.source);
                if (slots > 0 && album.thumbnail.needed()) {
                    album.thumbnail.start(album.source);
                    slots--;
                }
            }
            album.thumbnail.requested = album.large.requested = false;
        }
        if (missing != null) {
            var ids = missing.stream().map(album -> album.id).toList();
            String cookie = NetMusicClientConfig.cookie();
            lookup = new Lookup(missing, NetMusicClient.IO.submit(() -> NeteaseMusicApi.albumCovers(ids, cookie)));
        }
    }

    static void clear(Minecraft client) {
        if (lookup != null) lookup.task.cancel(true);
        lookup = null;
        for (Album album : CACHE.values()) album.release(client);
        CACHE.clear();
    }

    private static @Nullable URI sourceUri(String address) {
        URI uri = NeteaseMusicApi.mediaUri(address);
        if (uri == null || uri.getPort() != -1 || uri.getRawFragment() != null) return null;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (!host.endsWith(".music.126.net")) return null;
        // 只保留封面路径，CDN 请求不带原查询串和登录凭据。
        return URI.create("https://" + host + uri.getRawPath());
    }

    private static @Nullable Pixels fetch(URI source, int edge) throws IOException, InterruptedException {
        var uri = URI.create(source + "?param=" + edge + "y" + edge);
        int limit = (edge == LARGE ? 4 : 1) * 1024 * 1024;
        var response = MusicHttp.send(MusicHttp.request(uri, 15).GET().build(), limit, "网易云封面");
        if (response.statusCode() != 200) return null;
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(response.body()))) {
            var formats = ImageIO.getImageReaders(input);
            if (!formats.hasNext()) return null;
            var reader = formats.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                int max = Math.max(width, height);
                if (width < 1 || height < 1 || max > (edge == LARGE ? 2048 : 512)) return null;
                // CDN 偶尔忽略尺寸参数。限制实际驻留的像素数，后台完成解码与 RGBA 转换。
                var options = reader.getDefaultReadParam();
                int step = Math.ceilDiv(max, edge);
                options.setSourceSubsampling(step, step, 0, 0);
                var image = reader.read(0, options);
                width = image.getWidth();
                height = image.getHeight();
                byte[] rgba = new byte[width * height * 4];
                int[] row = new int[width];
                int offset = 0;
                for (int y = 0; y < height; y++) {
                    image.getRGB(0, y, width, 1, row, 0, width);
                    for (int color : row) {
                        rgba[offset++] = (byte) (color >>> 16);
                        rgba[offset++] = (byte) (color >>> 8);
                        rgba[offset++] = (byte) color;
                        rgba[offset++] = (byte) (color >>> 24);
                    }
                }
                return new Pixels(width, height, rgba, Colors.sample(rgba, width, height));
            } finally {
                reader.dispose();
            }
        }
    }
}
