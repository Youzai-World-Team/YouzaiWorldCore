package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.client.render.DynamicImageTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 当前歌曲的本机封面与歌词。切歌时取消旧请求并释放封面纹理。 */
@SuppressWarnings("null")
final class MusicHudPresentation {
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.CLIENT.module("MusicHud");
    private static final Identifier COVER_ID = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "netmusic/hud_cover");
    private static final int COVER_REQUEST_SIZE = 128;
    private static final int MAX_IMAGE_EDGE = 512;
    private static final int MAX_IMAGE_BYTES = 1024 * 1024;
    private static @Nullable MusicHudPresentation current;

    record Cover(Identifier texture, int width, int height) {}

    private final long trackId;
    final LyricMotion motion = new LyricMotion();
    private @Nullable Future<?> coverTask;
    private @Nullable Future<?> lyricTask;
    private @Nullable Cover cover;
    private LyricTimeline lyrics = LyricTimeline.EMPTY;
    private boolean lyricsReady;

    private MusicHudPresentation(long trackId) {
        this.trackId = trackId;
    }

    static boolean enabled() {
        return Minecraft.getInstance().gui.screen() instanceof MusicMenuScreen
                || ClientExternalSettings.isLeftHudEnabled() && YzHudSettings.isEnabled(YzHudComponent.MUSIC)
                && YzHudSettings.getOpacity(YzHudComponent.MUSIC) > 0;
    }

    static void update(Minecraft client) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        if (track == null || !state.listening() || !enabled()) {
            clear(client);
        } else if (current == null || current.trackId != track.id()) {
            clear(client);
            current = new MusicHudPresentation(track.id());
            current.load(client, NetMusicClientConfig.cookie());
        }
    }

    static void clear(Minecraft client) {
        MusicHudPresentation previous = current;
        if (previous == null) return;
        current = null;
        if (previous.coverTask != null) previous.coverTask.cancel(true);
        if (previous.lyricTask != null) previous.lyricTask.cancel(true);
        if (previous.cover != null) client.getTextureManager().release(COVER_ID);
    }

    static @Nullable MusicHudPresentation forTrack(long trackId) {
        return current != null && current.trackId == trackId ? current : null;
    }

    @Nullable Cover cover() { return cover; }
    LyricTimeline lyrics() { return lyrics; }
    boolean lyricsReady() { return lyricsReady; }

    private void load(Minecraft client, String cookie) {
        lyricTask = NetMusicClient.IO.submit(() -> {
            LyricTimeline loaded;
            try {
                loaded = NeteaseMusicApi.lyrics(trackId, cookie);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                LOG.debug("歌词不可用：{}", e.getClass().getSimpleName());
                loaded = LyricTimeline.EMPTY;
            }
            LyricTimeline result = loaded;
            client.execute(() -> {
                if (current != this) return;
                lyrics = result;
                lyricsReady = true;
            });
        });
        coverTask = NetMusicClient.IO.submit(() -> {
            try {
                URI uri = coverUri(NeteaseMusicApi.albumCover(trackId, cookie));
                if (uri == null) return;
                var response = MusicHttp.send(MusicHttp.request(uri, 15).GET().build(), MAX_IMAGE_BYTES, "网易云封面");
                if (response.statusCode() != 200) return;
                BufferedImage pixels = decodeCover(response.body());
                if (pixels != null) client.execute(() -> upload(client, pixels));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException e) {
                LOG.debug("歌曲封面不可用：{}", e.getClass().getSimpleName());
            }
        });
    }

    static @Nullable URI coverUri(String address) {
        URI uri = NeteaseMusicApi.mediaUri(address);
        if (uri == null || uri.getPort() != -1 || uri.getRawFragment() != null) return null;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (!host.endsWith(".music.126.net")) return null;
        // 重建查询参数，仅传尺寸。封面 CDN 请求没有 Cookie 或其它凭据。
        return URI.create("https://" + host + uri.getRawPath() + "?param="
                + COVER_REQUEST_SIZE + "y" + COVER_REQUEST_SIZE);
    }

    static @Nullable BufferedImage decodeCover(byte[] bytes) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var formats = ImageIO.getImageReaders(input);
            if (!formats.hasNext()) return null;
            var reader = formats.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_IMAGE_EDGE || height > MAX_IMAGE_EDGE) return null;
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private void upload(Minecraft client, BufferedImage pixels) {
        if (current != this) return;
        int width = pixels.getWidth();
        int height = pixels.getHeight();
        NativeImage image = new NativeImage(width, height, false);
        DynamicImageTexture texture = null;
        try {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) image.setPixel(x, y, pixels.getRGB(x, y));
            }
            texture = new DynamicImageTexture(() -> "YouzaiWorldCore music cover", image);
            client.getTextureManager().registerProvider(COVER_ID, texture);
            cover = new Cover(COVER_ID, width, height);
        } catch (RuntimeException e) {
            if (texture != null) texture.close();
            else image.close();
            LOG.debug("封面纹理未能创建：{}", e.getClass().getSimpleName());
        }
    }
}
