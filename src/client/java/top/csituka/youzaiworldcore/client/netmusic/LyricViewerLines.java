package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 全屏歌词按句排版，原文和译文同时换行，只测量视口内和相邻的句子。 */
final class LyricViewerLines {
    private static final int STEP = 22;
    private static final int TRANSLATION = 12;

    private LyricViewerLines() {}

    /** 全屏原文和译文使用 YZUI 的 Heavy 字重，测宽和绘制共用带样式的文本。 */
    private static Component lyric(String text) {
        return Component.literal(text).withStyle(ChatFormatting.BOLD);
    }

    private static int extra(LyricTimeline timeline, int index) {
        return index >= 0 && timeline.cues().get(index).bilingual() ? TRANSLATION : 0;
    }

    static void draw(GuiGraphicsExtractor g, Font font, LyricTimeline timeline, int index, long position,
            long duration, float transition, boolean animated, int left, int top, int width, int bottom, boolean centered) {
        float scale = Math.clamp(Math.min(width / 200f, (bottom - top) / 180f), 1f, 2.5f);
        int column = (int) (width / scale);
        float halfHeight = (bottom - top) / (2 * scale);
        // 连续两句的中心距离取决于各自是否有译文，切换时先对齐上一句的实际位置。
        int current = extra(timeline, index);
        int distance = STEP + (current + extra(timeline, index - 1)) / 2;
        int y = Math.round((1 - transition) * distance) - (font.lineHeight + current) / 2;
        int first = index;
        if (first < 0) {
            first = 0;
            y += STEP;
        }
        while (first > 0 && y > -halfHeight) y -= STEP + extra(timeline, --first);

        g.enableScissor(left, top, left + width, bottom);
        g.pose().pushMatrix();
        try {
            g.pose().translate(left, (top + bottom) / 2f);
            g.pose().scale(scale, scale);
            for (int i = first; i < timeline.cues().size() && y < halfHeight; i++) {
                var cue = timeline.cues().get(i);
                Component line = lyric(cue.text());
                boolean active = i == index;
                int second = extra(timeline, i);
                float center = y + (font.lineHeight + second) / 2f;
                float opacity = active ? 1f : 0.78f * Math.clamp((halfHeight - Math.abs(center)) / (halfHeight * 0.7f), 0, 1);
                if (active) {
                    int x = centered ? Math.max(0, (column - font.width(line)) / 2) : 0;
                    MusicHudRenderer.drawCue(g, font, timeline, i, line, position, duration, x, y, column - x, 1f, animated);
                } else {
                    YzuiTheme.label(g, font, line, 0, y, column,
                            YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), centered);
                }
                if (cue.bilingual()) {
                    long end = i + 1 < timeline.cues().size() ? timeline.cues().get(i + 1).timeMs() : duration;
                    translation(g, font, lyric(cue.translation()), column, y + TRANSLATION, Math.max(1f / scale, 0.84f),
                            centered, active, opacity, position - cue.timeMs(), end - cue.timeMs(), animated);
                }
                y += STEP + second;
            }
        } finally {
            g.pose().popMatrix();
            g.disableScissor();
        }
    }

    /** 译文没有逐字时间时按整句时长滚动，与原文共用左右裁剪边界。 */
    private static void translation(GuiGraphicsExtractor g, Font font, Component line, int column, int y, float scale,
            boolean centered, boolean active, float opacity, long elapsed, long duration, boolean animated) {
        int width = (int) (column / scale);
        g.pose().pushMatrix();
        try {
            g.pose().translate(0, y);
            g.pose().scale(scale, scale);
            if (active) {
                int length = font.width(line);
                int x = centered ? Math.max(0, (width - length) / 2) : 0;
                int scroll = LyricMotion.scrollOffset(width, length, -1, elapsed, duration, animated);
                g.text(font, line, x - scroll, 0, YzuiTheme.primary(), false);
            } else {
                YzuiTheme.label(g, font, line, 0, 0, width,
                        YzuiTheme.alpha(YzuiTheme.textMuted(), opacity * 0.85f), centered);
            }
        } finally {
            g.pose().popMatrix();
        }
    }
}
