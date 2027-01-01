package top.csituka.youzaiworldcore.client.netmusic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;

/** 参考 SPlayer 的 DefaultLyric。按实测行高居中，在上次绘制的位置响应点选和滚轮浏览。 */
@SuppressWarnings("null")
final class LyricViewerLines {
    private static final long RESUME_NS = 4_000_000_000L;
    private final LyricViewerMotion.Glide scroll = new LyricViewerMotion.Glide(0, 430);
    private static final int LEADING = 12;
    private static final int GAP = 12;
    private static final float TRANSLATION_SCALE = 0.8f;
    private final List<Hit> visible = new ArrayList<>();
    private LyricTimeline timeline = LyricTimeline.EMPTY;
    private static final Row[] EMPTY = new Row[0];
    private Row[] measured = EMPTY;
    private int column;
    private boolean hasTranslation;
    private int focus = -2;
    private long resumeAt;

    private record Hit(int index, float top, float bottom) {}
    private record Part(Component text, int start) {}
    private record Row(List<Part> original, List<Part> translation, float mainHeight, float subHeight) {
        float height(float reveal) { return mainHeight + subHeight * reveal; }
    }

    /** 切歌、切换收听范围或收到新的跳转版本后，不复用旧的命中区域。 */
    void clear() {
        visible.clear();
        timeline = LyricTimeline.EMPTY;
        measured = EMPTY;
        hasTranslation = false;
        focus = -2;
        resumeAt = 0;
    }

    void invalidateHits() { visible.clear(); }

    boolean hasTranslation() { return hasTranslation; }

    boolean browsing() { return resumeAt != 0; }

    void follow() { resumeAt = 0; }

    boolean browse(int count, long now, boolean animated) {
        if (timeline.cues().isEmpty()) return false;
        int next = Math.clamp(focus + count, 0, measured.length - 1);
        move(next, now, animated);
        resumeAt = now + RESUME_NS;
        return true;
    }

    long timeAt(double y) {
        for (Hit row : visible) {
            if (y >= row.top && y < row.bottom) return timeline.cues().get(row.index).timeMs();
        }
        return -1;
    }

    private void move(int next, long now, boolean animated) {
        if (focus == next) return;
        if (focus < -1) scroll.snap(next);
        else scroll.to(next, now, animated);
        focus = next;
    }

    private static Component lyric(String text) {
        return Component.literal(text).withStyle(ChatFormatting.BOLD);
    }

    /** 一般长句在单词间断行。超过两行的歌词继续使用播放时钟驱动的横向滚动。 */
    private static List<Part> wrap(Font font, String text, int width) {
        Component line = lyric(text);
        int length = font.width(line);
        if (length > width && length <= 2 * width && text.length() > 1) {
            int low = 0, high = text.length();
            while (low + 1 < high) {
                int middle = (low + high) / 2;
                if (font.width(lyric(text.substring(0, middle))) > width) high = middle;
                else low = middle;
            }
            if (low > 0 && Character.isLowSurrogate(text.charAt(low))) low--;
            // 尽量在句中分词，避免单个短词独占第二行。
            int space = text.lastIndexOf(' ', low);
            int best = low;
            for (; space > 0; space = text.lastIndexOf(' ', space - 1)) {
                if (space < low / 3 || font.width(lyric(text.substring(space + 1))) > width) break;
                best = space;
                if (font.width(lyric(text.substring(0, space))) <= length * 0.56f) break;
            }
            low = best;
            if (low > 0) {
                String rest = text.substring(low).stripLeading();
                if (!rest.isEmpty() && font.width(lyric(rest)) <= width) {
                    return List.of(new Part(lyric(text.substring(0, low).stripTrailing()), 0),
                            new Part(lyric(rest), text.length() - rest.length()));
                }
            }
        }
        return List.of(new Part(line, 0));
    }

    private Row measure(Font font, int i) {
        if (measured[i] == null) {
            var cue = timeline.cues().get(i);
            var main = wrap(font, cue.text(), column);
            List<Part> sub = cue.bilingual()
                    ? wrap(font, cue.translation(), (int) (column / TRANSLATION_SCALE)) : List.of();
            float height = (main.size() - 1) * LEADING + font.lineHeight;
            float additional = sub.isEmpty() ? 0 : 4 + ((sub.size() - 1) * LEADING + font.lineHeight) * TRANSLATION_SCALE;
            measured[i] = new Row(main, sub, height, additional);
        }
        return measured[i];
    }

    void draw(GuiGraphicsExtractor g, Font font, LyricViewerLayout area, LyricTimeline lyrics, long position,
              long duration, float reveal, boolean animated, long now, int mx, int my, boolean canSeek) {
        int h = area.bottom() - area.top();
        float scale = area.scale();
        if (timeline != lyrics || column != area.column()) {
            if (timeline != lyrics) {
                clear();
                hasTranslation = lyrics.cues().stream().anyMatch(LyricTimeline.Cue::bilingual);
                timeline = lyrics;
            }
            column = area.column();
            measured = new Row[lyrics.cues().size()];
        }
        visible.clear();
        if (measured.length == 0) return;
        int index = timeline.indexAt(position);
        if (browsing() && now >= resumeAt) follow();
        if (!browsing()) move(index, now, animated);
        // 前奏占据虚拟的第 -1 行，首句开始时也沿同一条曲线移入焦点。
        float positionInLines = scroll.value(now, animated);
        float intro = Math.clamp(-positionInLines, 0f, 1f);
        float center = Math.clamp(positionInLines, 0f, measured.length - 1f);
        int first = (int) center;
        float y = -measure(font, first).height(reveal) / 2;
        if (first + 1 < measured.length) {
            y -= (center - first) * (GAP + (measure(font, first).height(reveal) + measure(font, first + 1).height(reveal)) / 2);
        }
        if (intro > 0) y += intro * Math.max(GAP - y, GAP * 1.7f);
        float halfHeight = h / (2 * scale);
        while (first > 0 && y > -halfHeight) y -= measure(font, --first).height(reveal) + GAP;

        boolean pointing = area.contains(mx, my);
        g.enableScissor(area.left(), area.top(), area.left() + area.width(), area.bottom());
        try {
            if (intro > 0) intro(g, area, position, timeline.cues().getFirst().timeMs(), scale, intro);
            for (int i = first; i < measured.length && y < halfHeight; i++) {
                Row row = measure(font, i);
                float height = row.height(reveal);
                float middle = y + height * 0.5f;
                float screenY = area.centerY() + middle * scale;
                float radius = (height + GAP - 2) * scale / 2;
                boolean active = i == index;
                float proximity = Math.max(0, 1 - Math.abs(i - positionInLines));
                float fade = Math.clamp((halfHeight - Math.abs(middle)) / (halfHeight * 0.33f), 0, 1);
                if (fade > 0.03f) {
                    Hit hit = new Hit(i, screenY - radius, screenY + radius);
                    visible.add(hit);
                    boolean hover = pointing && my >= hit.top && my < hit.bottom;
                    if (hover) {
                        RoundedRect.fillOrSquare(g, area.left(), Math.round(hit.top), area.width(),
                                Math.round(radius * 2), Math.round(6 * scale), YzuiTheme.alpha(YzuiTheme.text(), 0.085f));
                        String stamp = MusicTrack.formatTime(timeline.cues().get(i).timeMs());
                        g.setTooltipForNextFrame(font, Component.literal(canSeek ? "跳转至 " + stamp : stamp), mx, my);
                    }
                    float emphasis = browsing() ? (active ? 1 : 0) : proximity;
                    float opacity = fade * (hover ? 1 : 0.66f + 0.34f * emphasis);
                    float zoom = scale * (0.9f + 0.1f * proximity);
                    drawRow(g, font, area, row, i, position, duration, active, animated, screenY,
                            zoom, opacity, reveal, emphasis);
                }
                y += height + GAP;
            }
        } finally {
            g.disableScissor();
        }
    }

    private void drawRow(GuiGraphicsExtractor g, Font font, LyricViewerLayout area, Row row, int i,
                         long position, long duration, boolean active, boolean animated, float centerY,
                         float zoom, float opacity, float reveal, float emphasis) {
        float padding = area.scale() * 5;
        float extent = (area.textWidth() - 2 * padding) / zoom;
        int span = (int) extent;
        g.pose().pushMatrix();
        try {
            g.pose().translate(area.textLeft() + padding, centerY - row.height(reveal) * zoom / 2);
            g.pose().scale(zoom, zoom);
            int y = 0;
            for (Part part : row.original) {
                float inset = Math.max(0, extent - font.width(part.text)) * 0.5f * area.alignment();
                g.pose().translate(inset, 0);
                if (active) {
                    MusicHudRenderer.drawCuePart(g, font, timeline, i, part.text, part.start,
                            position, duration, 0, y, span, opacity, animated);
                } else {
                    YzuiTheme.label(g, font, part.text, 0, y, span, YzuiTheme.alpha(YzuiTheme.text(), opacity), false);
                }
                g.pose().translate(-inset, 0);
                y += LEADING;
            }
            // 译文的大小、透明度和留白共用一条曲线，收起双行译文时不侵占下一句。
            if (row.translation.isEmpty() || reveal < 0.01f) return;
            float subScale = TRANSLATION_SCALE * (0.68f + 0.32f * reveal);
            g.pose().translate(0, row.mainHeight + 4 * reveal);
            g.pose().scale(subScale, subScale);
            float subExtent = extent / subScale;
            int width = (int) subExtent;
            int subColor = YzuiTheme.mix(YzuiTheme.textMuted(), YzuiTheme.primary(), emphasis);
            int tint = YzuiTheme.alpha(subColor, opacity * reveal * (0.88f + 0.12f * emphasis));
            long start = timeline.cues().get(i).timeMs();
            long end = i + 1 < measured.length ? timeline.cues().get(i + 1).timeMs() : duration;
            y = 0;
            for (Part part : row.translation) {
                int length = font.width(part.text);
                float inset = Math.max(0, subExtent - length) * 0.5f * area.alignment();
                g.pose().translate(inset, 0);
                if (active) {
                    int offset = LyricMotion.scrollOffset(width, length, -1, position - start, end - start, animated);
                    g.text(font, part.text, -offset, y, tint, false);
                } else {
                    YzuiTheme.label(g, font, part.text, 0, y, width, tint, false);
                }
                g.pose().translate(-inset, 0);
                y += LEADING;
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    /** 第一行尚未开始时，用三个依次亮起的圆点显示前奏进度。 */
    private static void intro(GuiGraphicsExtractor g, LyricViewerLayout area, long position, long start, float scale, float intro) {
        int size = Math.max(3, Math.round(scale * 3)), gap = size * 2;
        int left = Math.round(area.textLeft() + gap + (area.textWidth() - 4 * gap - size) * 0.5f * area.alignment());
        int y = area.centerY() - size / 2 - Math.round((1 - intro) * 22 * scale);
        for (int i = 0; i < 3; i++) {
            float t = Math.clamp(3f * position / Math.max(1, start) - i, 0f, 1f);
            RoundedRect.fillOrSquare(g, left + i * gap, y, size, size, size / 2,
                    YzuiTheme.alpha(YzuiTheme.primary(), (0.3f + t * 0.7f) * intro));
        }
    }
}
