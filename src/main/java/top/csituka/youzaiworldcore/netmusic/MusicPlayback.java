package top.csituka.youzaiworldcore.netmusic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** 播放队列与逻辑时钟。服务端主线程推进时间并持久化可恢复的进度。 */
final class MusicPlayback {
    static final int DISPLAY_LIMIT = 20;

    record Entry(MusicTrack track, UUID addedBy) {
    }

    private final Deque<Entry> queue = new ArrayDeque<>();
    private final Deque<MusicTrack> history = new ArrayDeque<>();
    private MusicTrack current;
    private long occurrence;
    private long positionMs;
    private long seekRevision;
    private boolean playing;
    private transient long lastUpdateMs = Long.MIN_VALUE;

    MusicTrack current() { return current; }
    long occurrence() { return occurrence; }
    long positionMs() { return positionMs; }
    long seekRevision() { return seekRevision; }
    boolean playing() { return playing; }
    boolean hasPending() { return !queue.isEmpty(); }

    List<Entry> queue() { return new ArrayList<>(queue); }
    List<Entry> displayedQueue() { return queue.stream().limit(DISPLAY_LIMIT).toList(); }
    List<MusicTrack> history() { return List.copyOf(history); }

    void add(UUID player, List<MusicTrack> songs, boolean autoStart) {
        for (MusicTrack song : songs) queue.addLast(new Entry(song, player));
        if (autoStart && current == null) next();
    }

    void play() {
        if (current == null) next();
        playing = current != null;
    }

    void pause() {
        playing = false;
    }

    void next() {
        advance(0, true);
    }

    private void advance(long overflow, boolean play) {
        if (current != null) {
            history.addFirst(current);
            if (history.size() > DISPLAY_LIMIT) history.removeLast();
        }
        Entry entry = queue.pollFirst();
        current = entry == null ? null : entry.track();
        positionMs = current == null ? 0 : overflow;
        playing = current != null && play;
        occurrence++;
    }

    void seek(long position) {
        if (current == null) throw new IllegalStateException("当前没有歌曲");
        if (position < 0 || position > current.durationMs()) {
            throw new IllegalArgumentException("指定进度超出歌曲时长");
        }
        seekRevision++;
        positionMs = position;
        if (position == current.durationMs()) advance(0, playing);
    }

    int remove(Predicate<Entry> selection) {
        int size = queue.size();
        queue.removeIf(selection);
        return size - queue.size();
    }

    /** 返回歌曲是否切换。暂停或无人收听个人队列期间不累积进度。 */
    boolean update(long nowMs, boolean active) {
        long elapsed = lastUpdateMs == Long.MIN_VALUE ? 0 : Math.max(0, nowMs - lastUpdateMs);
        lastUpdateMs = nowMs;
        if (!active || !playing || current == null) return false;
        positionMs += elapsed;
        long previous = occurrence;
        while (current != null && positionMs >= current.durationMs()) {
            advance(positionMs - current.durationMs(), true);
        }
        return occurrence != previous;
    }

    /** 进入或离开暂停计时的范围时先重新锚定时钟。 */
    void reanchor(long nowMs) {
        lastUpdateMs = nowMs;
    }
}
