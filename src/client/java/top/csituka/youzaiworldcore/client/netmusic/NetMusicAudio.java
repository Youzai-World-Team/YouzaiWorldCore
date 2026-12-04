package top.csituka.youzaiworldcore.client.netmusic;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.State;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 客户端取歌与播放。下载只进行一次，暂停和跳转复用歌曲音频。 */
final class NetMusicAudio {
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.CLIENT.module("NetMusic");
    private static final long MAX_DRIFT_MS = 1_100;
    private static final long MIN_DRIFT_CORRECTION_MS = 5_000;
    private static final long LINE_BUFFER_MS = 120;

    private record Clock(State state, long receivedAt) {
        long expectedPosition() {
            long elapsed = state.playing() ? TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - receivedAt) : 0L;
            return state.positionMs() + elapsed;
        }
    }

    private static final class Episode {
        final String target;
        final long occurrence;
        final long trackId;
        Future<?> fetch;
        byte[] audio;
        boolean failed;

        Episode(State state, long trackId) {
            target = state.target();
            occurrence = state.occurrence();
            this.trackId = trackId;
        }

        boolean matches(State state, long trackId) {
            return target.equals(state.target()) && occurrence == state.occurrence() && this.trackId == trackId;
        }
    }

    private volatile Clock clock;
    private Episode episode;
    private Output output;

    void accept(Minecraft minecraft, State state) {
        Clock previous = clock;
        clock = new Clock(state, System.nanoTime());
        var track = state.track();
        if (!state.listening() || track == null) {
            clearEpisode();
            return;
        }
        if (episode == null || !episode.matches(state, track.id())) {
            clearEpisode();
            episode = new Episode(state, track.id());
        }
        boolean seek = previous != null && previous.state.seekRevision() != state.seekRevision();
        if (!state.playing() || seek) stopOutput();
        if (output != null && !output.finished
                && TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - output.created) > MIN_DRIFT_CORRECTION_MS) {
            long actual = output.position();
            if (actual >= 0 && Math.abs(actual - clock.expectedPosition()) > MAX_DRIFT_MS) stopOutput();
        }
        if (state.playing() && !episode.failed) {
            if (episode.audio != null) startOutput(minecraft);
            else if (episode.fetch == null) startFetch(minecraft, episode);
        }
    }

    void clear() {
        clock = null;
        clearEpisode();
    }

    private void clearEpisode() {
        stopOutput();
        if (episode != null && episode.fetch != null) episode.fetch.cancel(true);
        episode = null;
    }

    private void startFetch(Minecraft minecraft, Episode request) {
        String cookie = NetMusicClientConfig.cookie();
        String key = NetMusicClientConfig.key();
        request.fetch = NetMusicClient.IO.submit(() -> {
            try {
                byte[] audio = fetch(request.trackId, cookie, key);
                minecraft.execute(() -> {
                    if (episode != request) return;
                    request.audio = audio;
                    if (clock != null && clock.state.playing()) startOutput(minecraft);
                });
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (MusicHttp.Failure e) {
                minecraft.execute(() -> fail(minecraft, request, e.getMessage()));
            } catch (Exception e) {
                minecraft.execute(() -> fail(minecraft, request, "音频无法读取"));
            }
        });
    }

    private static byte[] fetch(long id, String cookie, String key) throws IOException, InterruptedException {
        try {
            URI address = NeteaseMusicApi.audioUrl(id, cookie);
            if (address != null) return MusicHttp.audio(address);
        } catch (MusicHttp.Failure e) {
            if (key.isEmpty()) throw e;
        }
        if (key.isEmpty()) throw new MusicHttp.Failure("网易云未提供完整音频");
        return MusicHttp.audio(ChkszMusicApi.audioUrl(id, key));
    }

    private void startOutput(Minecraft minecraft) {
        if (output != null) return;
        Episode selected = episode;
        Output worker = new Output(selected.audio);
        output = worker;
        worker.task = NetMusicClient.IO.submit(() -> {
            try {
                worker.play();
            } catch (Exception e) {
                if (!worker.stopped) {
                    LOG.debug("音频解码或输出失败：{}", e.getClass().getSimpleName());
                    minecraft.execute(() -> {
                        if (output == worker) fail(minecraft, selected, "无法解码音频或打开音频设备");
                    });
                }
            } finally {
                worker.finished = true;
            }
        });
    }

    private void stopOutput() {
        if (output != null) {
            output.stop();
            output = null;
        }
    }

    private void fail(Minecraft minecraft, Episode failed, String reason) {
        if (episode != failed || failed.failed) return;
        failed.failed = true;
        NetMusicClient.message(minecraft, reason + "，本曲将保持静音并继续同步，下一首会自动尝试播放。");
    }

    private final class Output {
        private final byte[] audio;
        private final long created = System.nanoTime();
        private volatile SourceDataLine device;
        private volatile long startFrame = -1;
        private volatile int sampleRate;
        private volatile boolean stopped;
        private volatile boolean finished;
        private Future<?> task;

        Output(byte[] audio) { this.audio = audio; }

        long position() {
            SourceDataLine current = device;
            return current == null || startFrame < 0 ? -1 : (startFrame + current.getLongFramePosition()) * 1000 / sampleRate;
        }

        void stop() {
            stopped = true;
            task.cancel(true);
            SourceDataLine current = device;
            if (current != null) {
                NetMusicClient.IO.submit(() -> {
                    current.stop();
                    current.flush();
                    current.close();
                });
            }
        }

        void play() throws Exception {
            try (MusicDecoder decoder = MusicDecoder.open(audio)) {
                MusicDecoder.Pcm pcm = decoder.read();
                if (pcm == null) throw new IOException("音频没有可解码的帧");
                if (stopped) return;
                sampleRate = pcm.rate();
                int channels = pcm.channels();
                AudioFormatCheck.require(sampleRate, channels);
                try (SourceDataLine line = AudioSystem.getSourceDataLine(pcm.format())) {
                    int bufferSize = (int) (sampleRate * LINE_BUFFER_MS / 1000) * channels * 2;
                    line.open(pcm.format(), bufferSize);
                    device = line;
                    if (stopped) return;
                    long decoded = 0;
                    byte[] bytes = new byte[0];
                    while (pcm != null && !stopped) {
                        if (pcm.rate() != sampleRate || pcm.channels() != channels) {
                            throw new IOException("歌曲的采样格式发生变化");
                        }
                        int skip = 0;
                        if (startFrame < 0) {
                            Clock latest = clock;
                            if (latest == null || !latest.state.playing()) return;
                            long desired = latest.expectedPosition() * sampleRate / 1000;
                            skip = (int) Math.clamp(desired - decoded, 0, pcm.frames());
                            if (skip < pcm.frames()) {
                                startFrame = decoded + skip;
                                line.start();
                            }
                        }
                        if (skip < pcm.frames()) {
                            int first = skip * channels;
                            int size = (pcm.count() - first) * 2;
                            if (bytes.length < size) bytes = new byte[size];
                            int gain = NetMusicClientConfig.volume();
                            for (int i = first, j = 0; i < pcm.count(); i++) {
                                int sample = pcm.samples()[i] * gain / 100;
                                bytes[j++] = (byte) sample;
                                bytes[j++] = (byte) (sample >> 8);
                            }
                            line.write(bytes, 0, size);
                        }
                        decoded += pcm.frames();
                        pcm = decoder.read();
                    }
                    if (!stopped && startFrame >= 0) line.drain();
                } finally {
                    device = null;
                }
            }
        }
    }

    private static final class AudioFormatCheck {
        static void require(int sampleRate, int channels) throws IOException {
            if (sampleRate < 8_000 || sampleRate > 192_000 || channels < 1 || channels > 2) {
                throw new IOException("音频采样格式超出支持范围");
            }
        }
    }
}
