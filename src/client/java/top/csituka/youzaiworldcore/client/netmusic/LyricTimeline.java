package top.csituka.youzaiworldcore.client.netmusic;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** 解析网易云 YRC 与 LRC 及其译文，按播放位置查找当前行和下一行。 */
record LyricTimeline(List<Cue> cues) {
    static final LyricTimeline EMPTY = new LyricTimeline(List.of());
    private static final Pattern TIMESTAMP = Pattern.compile("\\[(\\d{1,5}):([0-5]?\\d)(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d{1,9})\\s*\\]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern YRC_LINE = Pattern.compile("^\\[(\\d{1,10}),(\\d{1,9})\\]");
    private static final Pattern YRC_SEGMENT = Pattern.compile("\\((\\d{1,10}),(\\d{1,9}),-?\\d+\\)");
    private static final int MAX_LYRIC_LENGTH = 256 * 1024;
    /** 原文与译文时间戳允许的偏差，超出即视为没有对应译文。 */
    private static final long TRANSLATION_TOLERANCE_MS = 500;

    record Cue(long timeMs, String text, String translation, List<Segment> segments) {
        /** @return 是否存在与原文不同的译文 */
        boolean bilingual() {
            return !translation.isBlank() && !translation.equals(text);
        }

        /** 字符区间决定绘制宽度，百分比使用该词的真实起止时间。 */
        Highlight highlightAt(long positionMs) {
            Segment active = null;
            for (Segment segment : segments) {
                if (positionMs < segment.timeMs())
                    break;
                active = segment;
            }
            if (active == null)
                return new Highlight(0, 0, 0);
            if (active.durationMs() == 0)
                return new Highlight(active.to(), active.to(), 0);
            float progress = (float) Math.clamp((double) (positionMs - active.timeMs()) / active.durationMs(), 0, 1);
            return new Highlight(active.from(), active.to(), progress);
        }
    }

    record Segment(long timeMs, long durationMs, int from, int to) {
    }

    record Highlight(int from, int to, float fraction) {
    }

    static LyricTimeline preferTimed(String yrc, String lrc, String ytlrc, String tlyric) {
        LyricTimeline timed = parseYrc(yrc);
        LyricTimeline original = timed.cues().isEmpty() ? parse(lrc) : timed;
        return original.withTranslation(ytlrc, tlyric);
    }

    /** 按行开始时间为每行配上译文，时间对不上的行保留原文。 */
    LyricTimeline withTranslation(String ytlrc, String tlyric) {
        if (cues.isEmpty())
            return this;
        LyricTimeline translated = parseYrc(ytlrc);
        if (translated.cues().isEmpty())
            translated = parse(ytlrc);
        if (translated.cues().isEmpty())
            translated = parse(tlyric);
        if (translated.cues().isEmpty())
            return this;
        var byTime = new TreeMap<Long, String>();
        for (Cue cue : translated.cues())
            byTime.putIfAbsent(cue.timeMs(), cue.text());
        List<Cue> merged = new ArrayList<>(cues.size());
        for (Cue cue : cues()) {
            String line = byTime.get(cue.timeMs());
            if (line == null)
                line = nearestLine(byTime, cue.timeMs());
            merged.add(line == null || line.isBlank() || line.equals(cue.text())
                    ? cue
                    : new Cue(cue.timeMs(), cue.text(), line, cue.segments()));
        }
        return new LyricTimeline(List.copyOf(merged));
    }

    @SuppressWarnings("null")
    private static @Nullable String nearestLine(TreeMap<Long, String> lines, long timeMs) {
        var floor = lines.floorEntry(timeMs);
        var ceil = lines.ceilingEntry(timeMs);
        long floorDistance = floor == null ? Long.MAX_VALUE : timeMs - floor.getKey();
        long ceilDistance = ceil == null ? Long.MAX_VALUE : ceil.getKey() - timeMs;
        if (Math.min(floorDistance, ceilDistance) > TRANSLATION_TOLERANCE_MS)
            return null;
        return floorDistance <= ceilDistance ? floor.getValue() : ceil.getValue();
    }

    private static LyricTimeline parseYrc(String yrc) {
        if (yrc.isBlank() || yrc.length() > MAX_LYRIC_LENGTH)
            return EMPTY;
        var ordered = new TreeMap<Long, Cue>();
        for (String raw : yrc.split("\\R")) {
            String line = raw.replace("\uFEFF", "").strip();
            var header = YRC_LINE.matcher(line);
            if (!header.find())
                continue;
            long lineStart = Long.parseLong(header.group(1));
            var markers = YRC_SEGMENT.matcher(line).region(header.end(), line.length());
            if (!markers.find() || !line.substring(header.end(), markers.start()).isBlank())
                continue;
            List<Segment> segments = new ArrayList<>();
            var words = new StringBuilder();
            long previousStart = -1;
            boolean valid = true;
            while (true) {
                long start = Long.parseLong(markers.group(1));
                long duration = Long.parseLong(markers.group(2));
                int textStart = markers.end();
                boolean hasNext = markers.find();
                int textEnd = hasNext ? markers.start() : line.length();
                if (start < previousStart) {
                    valid = false;
                    break;
                }
                if (textStart < textEnd) {
                    int from = words.length();
                    words.append(line, textStart, textEnd);
                    segments.add(new Segment(start, duration, from, words.length()));
                    previousStart = start;
                }
                if (!hasNext)
                    break;
            }
            if (valid && !segments.isEmpty() && !words.toString().isBlank()) {
                ordered.put(lineStart, new Cue(lineStart, words.toString(), "", List.copyOf(segments)));
            }
        }
        return ordered.isEmpty() ? EMPTY : new LyricTimeline(List.copyOf(ordered.values()));
    }

    @SuppressWarnings("null") // 时间轴中的字符串均来自已验证的歌词行，TreeMap 与 Stream 未声明注解。
    static LyricTimeline parse(String lrc) {
        if (lrc.isBlank() || lrc.length() > MAX_LYRIC_LENGTH)
            return EMPTY;
        var offsetTag = OFFSET.matcher(lrc);
        long offset = offsetTag.find() ? Integer.parseInt(offsetTag.group(1)) : 0;
        var ordered = new TreeMap<Long, String>();
        for (String raw : lrc.split("\\R")) {
            String line = raw.replace("\uFEFF", "").strip();
            var tags = TIMESTAMP.matcher(line);
            int end = 0;
            while (tags.find() && tags.start() == end)
                end = tags.end();
            if (end == 0)
                continue;
            String words = line.substring(end).strip();
            tags.region(0, end);
            while (tags.find()) {
                long time = (Long.parseLong(tags.group(1)) * 60 + Integer.parseInt(tags.group(2))) * 1000;
                String fraction = tags.group(3);
                if (fraction != null)
                    time += Integer.parseInt(fraction + "0".repeat(3 - fraction.length()));
                // 正 offset 让歌词提前出现，负 offset 让歌词延后出现。
                ordered.merge(Math.max(0, time - offset), words, (existing, next) -> next.isBlank() ? existing : next);
            }
        }
        if (ordered.values().stream().allMatch(String::isBlank))
            return EMPTY;
        return new LyricTimeline(ordered.entrySet().stream()
                .map(entry -> new Cue(entry.getKey(), entry.getValue(), "", List.of())).toList());
    }

    /** 返回当前行序号，尚未到第一行时返回 -1。 */
    int indexAt(long positionMs) {
        int low = 0;
        int high = cues.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (cues.get(middle).timeMs() <= positionMs)
                low = middle + 1;
            else
                high = middle;
        }
        return low - 1;
    }

    String line(int index) {
        return index >= 0 && index < cues.size() ? cues.get(index).text() : "";
    }
}
