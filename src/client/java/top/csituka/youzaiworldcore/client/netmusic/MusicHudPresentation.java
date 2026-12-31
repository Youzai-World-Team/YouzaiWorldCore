package top.csituka.youzaiworldcore.client.netmusic;

import java.io.IOException;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 当前歌曲的本机歌词与滚动状态。切歌时取消旧请求。 */
@SuppressWarnings("null")
final class MusicHudPresentation {
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.CLIENT.module("MusicHud");
    private static @Nullable MusicHudPresentation current;

    private final long trackId;
    final LyricMotion motion = new LyricMotion();
    private @Nullable Future<?> lyricTask;
    private LyricTimeline lyrics = LyricTimeline.EMPTY;
    private boolean lyricsReady;

    private MusicHudPresentation(long trackId) {
        this.trackId = trackId;
    }

    static boolean enabled() {
        return MusicMenuElements.active(Minecraft.getInstance().gui.screen()) != null
                || ClientExternalSettings.isLeftHudEnabled() && YzHudSettings.isEnabled(YzHudComponent.MUSIC)
                && YzHudSettings.getOpacity(YzHudComponent.MUSIC) > 0;
    }

    static void update(Minecraft client) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        if (track == null || !state.listening() || !enabled()) {
            clear();
        } else if (current == null || current.trackId != track.id()) {
            clear();
            current = new MusicHudPresentation(track.id());
            current.load(client, NetMusicClientConfig.cookie());
        }
    }

    static void clear() {
        MusicHudPresentation previous = current;
        if (previous == null) return;
        current = null;
        if (previous.lyricTask != null) previous.lyricTask.cancel(true);
    }

    static @Nullable MusicHudPresentation forTrack(long trackId) {
        return current != null && current.trackId == trackId ? current : null;
    }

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
    }
}
