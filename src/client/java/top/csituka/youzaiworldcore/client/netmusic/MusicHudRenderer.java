package top.csituka.youzaiworldcore.client.netmusic;

import top.csituka.youzaiworldcore.client.render.MdiIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.netmusic.MusicCovers.Cover;
import top.csituka.youzaiworldcore.client.netmusic.LyricTimeline.Cue;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 音乐 YZHUD 与位置编辑器预览。 */
@SuppressWarnings("null")
public final class MusicHudRenderer {
    private static final YzHudComponent COMPONENT = YzHudComponent.MUSIC;
    private static final int ART_SIZE = 40;
    private static final int PADDING = YzHudLayout.PADDING;
    private static final int ART_TOP = (YzHudLayout.componentHeight(COMPONENT) - ART_SIZE) / 2;
    private static final int TEXT_LEFT = PADDING + ART_SIZE + 8;
    private static final int TITLE_TOP = PADDING;
    private static final int ARTIST_TOP = TITLE_TOP + 11;
    private static final int DIVIDER_TOP = ARTIST_TOP + 11;
    private static final int LYRIC_TOP = DIVIDER_TOP + 4;
    private static final int LYRIC_STEP = 11;
    /** 预览时进度线的示意位置。 */
    private static final float PREVIEW_PROGRESS = 0.35f;

    private MusicHudRenderer() {}

    /** 使用音乐作用域的播放时钟显示歌词，切换进度不需要重新请求歌词。 */
    public static void render(GuiGraphicsExtractor graphics) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        if (track == null || !state.listening()) return;
        float opacity = YzHudSettings.getOpacity(COMPONENT);
        if (opacity <= 0) return;
        var presentation = MusicHudPresentation.forTrack(track.id());
        Font font = Minecraft.getInstance().font;
        int x = YzHudLayout.defaultLeft(COMPONENT, graphics.guiWidth(), YzHudLayout.componentWidth(COMPONENT));
        int y = YzHudLayout.defaultTop(COMPONENT, graphics.guiHeight(), YzHudLayout.componentHeight(COMPONENT));
        song(graphics, font, x, y, Component.literal(track.name()), Component.literal(track.artists()),
                MusicCovers.thumbnail(track.id()), opacity);
        int lyricX = x + TEXT_LEFT;
        int lyricWidth = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT - PADDING;
        long position = NetMusicClient.displayPosition();
        progressLine(graphics, lyricX, y + DIVIDER_TOP, lyricWidth,
                positionFraction(position, track.durationMs()), opacity);
        if (presentation == null || !presentation.lyricsReady()) return;
        LyricTimeline timeline = presentation.lyrics();
        int lyricY = y + LYRIC_TOP;
        if (timeline.cues().isEmpty()) {
            label(graphics, font, text("no_lyrics"), lyricX, lyricY, lyricWidth,
                    YzuiTheme.textMuted(), opacity);
            return;
        }
        int index = timeline.indexAt(position);
        long elapsed = index < 0 ? 0 : position - timeline.cues().get(index).timeMs();
        boolean animated = !GuiAnimationController.prefersStaticVisuals();
        float transition = presentation.motion.transition(timeline, state.target(), state.occurrence(),
                state.seekRevision(), index, elapsed, animated);

        int slide = Math.round(LYRIC_STEP * (1 - transition));
        Cue current = index >= 0 ? timeline.cues().get(index) : null;
        boolean bilingual = current != null && current.bilingual();
        graphics.enableScissor(lyricX, lyricY - 2, lyricX + lyricWidth, lyricY + 2 * LYRIC_STEP - 1);
        try {
            if (transition < 1 && index > 0) {
                long boundary = timeline.cues().get(index).timeMs();
                drawCue(graphics, font, timeline, index - 1, Component.literal(timeline.line(index - 1)),
                        Math.max(0, boundary - 1), track.durationMs(),
                        lyricX, lyricY + slide - LYRIC_STEP, lyricWidth, opacity * (1 - transition), animated);
            }
            if (current != null) {
                drawCue(graphics, font, timeline, index, Component.literal(current.text()), position, track.durationMs(),
                        lyricX, lyricY + slide, lyricWidth, opacity * (0.65f + 0.35f * transition), animated);
            }
            // 双语歌词的第二行显示当前行译文，颜色略浅；没有译文时仍显示下一句。
            Component second = Component.literal(bilingual ? current.translation() : timeline.line(index + 1));
            label(graphics, font, second, lyricX, lyricY + LYRIC_STEP + slide, lyricWidth,
                    YzuiTheme.textMuted(),
                    opacity * (bilingual ? 0.65f + 0.35f * transition : transition));
        } finally {
            graphics.disableScissor();
        }
    }

    /** 没有曲目时，编辑器仍能预览并拖动该组件。 */
    public static void preview(GuiGraphicsExtractor graphics, Font font, float opacity) {
        if (opacity <= 0) return;
        song(graphics, font, 0, 0, text("sample_title"), text("sample_artist"), null, opacity);
        int width = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT - PADDING;
        progressLine(graphics, TEXT_LEFT, DIVIDER_TOP, width, PREVIEW_PROGRESS, opacity);
        label(graphics, font, text("sample_lyric"), TEXT_LEFT, LYRIC_TOP, width,
                YzuiTheme.text(), opacity);
        label(graphics, font, text("sample_next"), TEXT_LEFT, LYRIC_TOP + LYRIC_STEP, width,
                YzuiTheme.textMuted(), opacity);
    }

    /** 左上角封面与曲目信息共用主题底色。 */
    private static void song(GuiGraphicsExtractor graphics, Font font, int x, int y, Component title,
                             Component artist, @Nullable Cover cover, float opacity) {
        YzuiTheme.hudTextCard(graphics, x, y, YzHudLayout.componentWidth(COMPONENT),
                YzHudLayout.componentHeight(COMPONENT), opacity);
        float fade = cover == null ? 0 : cover.opacity();
        if (fade < 1) {
            float remaining = opacity * (1 - fade);
            YzuiTheme.hudCell(graphics, x + PADDING, y + ART_TOP, ART_SIZE, remaining);
            MdiIcon.NOTE.renderCentered(graphics, x + PADDING, y + ART_TOP, ART_SIZE, ART_SIZE,
                    YzuiTheme.alpha(YzuiTheme.textMuted(), remaining));
        }
        if (cover != null) cover.draw(graphics, x + PADDING, y + ART_TOP, ART_SIZE, 7, opacity * fade);
        int textX = x + TEXT_LEFT;
        int textWidth = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT - PADDING;
        label(graphics, font, title.copy().withStyle(net.minecraft.ChatFormatting.BOLD),
                textX, y + TITLE_TOP, textWidth, YzuiTheme.text(), opacity);
        label(graphics, font, artist, textX, y + ARTIST_TOP, textWidth,
                YzuiTheme.textMuted(), opacity);
    }

    /** HUD 和全屏歌词共享逐字高亮，前缀按当前行的实际字重测量。 */
    static void drawCue(GuiGraphicsExtractor graphics, Font font, LyricTimeline timeline, int index, Component line,
            long position, long trackLength, int x, int y, int width, float opacity, boolean animated) {
        drawCuePart(graphics, font, timeline, index, line, 0, position, trackLength, x, y, width, opacity, animated);
    }

    /** 折行后仍使用原句的逐字时间，裁剪宽度只计入当前分行内的字符。 */
    static void drawCuePart(GuiGraphicsExtractor graphics, Font font, LyricTimeline timeline, int index, Component line,
            int offset, long position, long trackLength, int x, int y, int width, float opacity, boolean animated) {
        if (opacity < 0.02f) return;
        Cue cue = timeline.cues().get(index);
        if (cue.text().isEmpty()) return;
        int filled = -1;
        if (!cue.segments().isEmpty()) {
            var progress = cue.highlightAt(position);
            // 同一个计时段可能跨两行。先求整句的像素进度，再扣掉这一行之前的宽度。
            int from = font.width(FormattedText.of(cue.text().substring(0, progress.from()), line.getStyle()));
            int to = progress.from() == progress.to() ? from
                    : font.width(FormattedText.of(cue.text().substring(0, progress.to()), line.getStyle()));
            int before = offset == 0 ? 0 : font.width(FormattedText.of(cue.text().substring(0, offset), line.getStyle()));
            filled = Math.clamp(Math.round(from + (to - from) * progress.fraction()) - before, 0, font.width(line));
        }
        long next = index + 1 < timeline.cues().size() ? timeline.cues().get(index + 1).timeMs() : trackLength;
        int scroll = LyricMotion.scrollOffset(width, font.width(line), filled, position - cue.timeMs(),
                next - cue.timeMs(), animated);
        graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(
                filled < 0 ? YzuiTheme.text() : YzuiTheme.textMuted(), opacity), false);
        if (filled <= scroll) return;
        graphics.enableScissor(x, y - 1, x + Math.min(width, filled - scroll), y + font.lineHeight + 1);
        try {
            graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(YzuiTheme.primary(), opacity), false);
        } finally {
            graphics.disableScissor();
        }
    }

    /** 标题与歌词之间的分隔线同时充当播放进度，已播放部分使用主色。 */
    private static void progressLine(GuiGraphicsExtractor graphics, int x, int y, int width,
                                     float fraction, float opacity) {
        if (width <= 0) return;
        YzuiTheme.hudProgress(graphics, x, y, width, 2, fraction * width,
                YzuiTheme.alpha(YzuiTheme.textMuted(), .25f * opacity), YzuiTheme.alpha(YzuiTheme.primary(), opacity));
    }

    private static float positionFraction(long position, long duration) {
        return duration <= 0 ? 0f : (float) position / duration;
    }

    /** 截断到可用宽度后绘制文字，不额外叠加底色。 */
    private static void label(GuiGraphicsExtractor graphics, Font font, Component line,
                                    int x, int y, int width, int color, float opacity) {
        if (opacity < 0.02f || width <= 0) return;
        FormattedCharSequence text = Language.getInstance().getVisualOrder(
                font.substrByWidth(line, Math.max(0, width)));
        YzuiTheme.hudText(graphics, font, text, x, y, color, opacity);
    }

    private static Component text(String key) {
        return Component.translatable("screen.youzaiworldcore.yzhud.music." + key);
    }
}
