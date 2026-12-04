package top.csituka.youzaiworldcore.client.netmusic;

import org.jspecify.annotations.Nullable;

/** 把歌词过渡和长句滚动绑定到播放时间。 */
final class LyricMotion {
    private static final long LINE_TRANSITION_MS = 220;
    private static final int PIXELS_PER_SECOND = 30;
    private @Nullable LyricTimeline previous;
    private String target = "";
    private long occurrence;
    private long revision;
    private int previousIndex = -1;
    private int slidingIndex = -1;

    float transition(LyricTimeline timeline, String scope, long play, long seek,
                     int index, long elapsed, boolean animated) {
        if (!animated || timeline != previous || !target.equals(scope)
                || occurrence != play || revision != seek) {
            slidingIndex = -1;
        } else if (index != previousIndex) {
            slidingIndex = index >= 0 && index == previousIndex + 1 && elapsed < LINE_TRANSITION_MS ? index : -1;
        }
        previous = timeline;
        target = scope;
        occurrence = play;
        revision = seek;
        previousIndex = index;
        if (index < 0 || slidingIndex != index || elapsed >= LINE_TRANSITION_MS) {
            slidingIndex = -1;
            return 1;
        }
        return ease(Math.clamp((float) elapsed / LINE_TRANSITION_MS, 0, 1));
    }

    /** highlight 为 -1 时按整句的时长滚动，逐字歌词通常让当前演唱位置留在窗口里。 */
    static int scrollOffset(int width, int textWidth, int highlight, long elapsed, long available, boolean animated) {
        int overflow = textWidth - width;
        if (width < 1 || overflow <= 0) return 0;
        long interval = Math.max(1, available);
        long lead = Math.min(450, interval / 5);
        long hold = Math.min(300, interval / 6);
        long duration = Math.max(1, Math.min(interval - lead - hold, (long) overflow * 1000 / PIXELS_PER_SECOND));
        float ratio = Math.clamp((float) (elapsed - lead) / duration, 0, 1);
        int automatic = Math.round(overflow * (animated ? ease(ratio) : ratio));
        if (highlight >= 0 && ratio < 1) automatic = Math.min(automatic, highlight);
        int follow = Math.max(0, highlight - width * 2 / 3);
        int offset = Math.clamp(Math.max(automatic, follow), 0, overflow);
        if (animated || offset == overflow) return offset;
        int page = Math.max(1, width * 2 / 3);
        return offset / page * page;
    }

    private static float ease(float progress) {
        return progress * progress * (3 - 2 * progress);
    }
}
