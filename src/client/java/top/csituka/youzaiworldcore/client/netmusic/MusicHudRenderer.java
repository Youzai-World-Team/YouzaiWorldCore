package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.netmusic.MusicHudPresentation.Cover;
import top.csituka.youzaiworldcore.client.netmusic.LyricTimeline.Cue;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 音乐 YZHUD 的无底板文字卡片与位置编辑器预览。 */
@SuppressWarnings("null")
public final class MusicHudRenderer {
    private static final YzHudComponent COMPONENT = YzHudComponent.MUSIC;
    private static final int ART_SIZE = 40;
    private static final int TEXT_LEFT = ART_SIZE + 6;
    private static final int TITLE_TOP = 1;
    private static final int ARTIST_TOP = 11;
    private static final int DIVIDER_TOP = 22;
    private static final int LYRIC_TOP = 26;
    private static final int LYRIC_STEP = 12;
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
                presentation == null ? null : presentation.cover(), opacity);
        int lyricX = x + TEXT_LEFT;
        int lyricWidth = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT;
        long position = NetMusicClient.displayPosition();
        progressLine(graphics, lyricX, y + DIVIDER_TOP, lyricWidth,
                positionFraction(position, track.durationMs()), opacity);
        if (presentation == null || !presentation.lyricsReady()) return;
        LyricTimeline timeline = presentation.lyrics();
        int lyricY = y + LYRIC_TOP;
        if (timeline.cues().isEmpty()) {
            shadowLabel(graphics, font, text("no_lyrics"), lyricX, lyricY, lyricWidth,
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
                drawCue(graphics, font, timeline, index - 1, Math.max(0, boundary - 1), track.durationMs(),
                        lyricX, lyricY + slide - LYRIC_STEP, lyricWidth, opacity * (1 - transition), animated, true);
            }
            if (current != null) {
                drawCue(graphics, font, timeline, index, position, track.durationMs(),
                        lyricX, lyricY + slide, lyricWidth, opacity * (0.65f + 0.35f * transition), animated, true);
            }
            // 双语歌词的第二行显示当前行译文，颜色略浅；没有译文时仍显示下一句。
            Component second = Component.literal(bilingual ? current.translation() : timeline.line(index + 1));
            shadowLabel(graphics, font, second, lyricX, lyricY + LYRIC_STEP + slide, lyricWidth,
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
        int width = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT;
        progressLine(graphics, TEXT_LEFT, DIVIDER_TOP, width, PREVIEW_PROGRESS, opacity);
        shadowLabel(graphics, font, text("sample_lyric"), TEXT_LEFT, LYRIC_TOP, width,
                YzuiTheme.text(), opacity);
        shadowLabel(graphics, font, text("sample_next"), TEXT_LEFT, LYRIC_TOP + LYRIC_STEP, width,
                YzuiTheme.textMuted(), opacity);
    }

    /** 左上角只有封面与文字，不绘制底板或描边。 */
    private static void song(GuiGraphicsExtractor graphics, Font font, int x, int y, Component title,
                             Component artist, @Nullable Cover cover, float opacity) {
        if (cover != null) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, cover.texture(), x, y, 0, 0, ART_SIZE, ART_SIZE,
                    cover.width(), cover.height(), cover.width(), cover.height(), YzuiTheme.alpha(0xFFFFFFFF, opacity));
        } else {
            String note = "♫";
            YzuiTheme.hudText(graphics, font, note,
                    x + (ART_SIZE - font.width(note)) / 2, y + (ART_SIZE - font.lineHeight) / 2,
                    YzuiTheme.textMuted(), opacity);
        }
        int textX = x + TEXT_LEFT;
        int textWidth = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT;
        shadowLabel(graphics, font, title.copy().withStyle(net.minecraft.ChatFormatting.BOLD),
                textX, y + TITLE_TOP, textWidth, YzuiTheme.text(), opacity);
        shadowLabel(graphics, font, artist, textX, y + ARTIST_TOP, textWidth,
                YzuiTheme.textMuted(), opacity);
    }

    static void drawCue(GuiGraphicsExtractor graphics, Font font, LyricTimeline timeline, int index,
                                long position, long trackLength, int x, int y, int width, float opacity,
                                boolean animated) {
        drawCue(graphics, font, timeline, index, position, trackLength, x, y, width, opacity,
                animated, false);
    }

    static void drawCue(GuiGraphicsExtractor graphics, Font font, LyricTimeline timeline, int index,
                                long position, long trackLength, int x, int y, int width, float opacity,
                                boolean animated, boolean shadow) {
        if (opacity < 0.02f) return;
        Cue cue = timeline.cues().get(index);
        String line = cue.text();
        if (line.isEmpty()) return;
        int filled = -1;
        if (!cue.segments().isEmpty()) {
            var progress = cue.highlightAt(position);
            int from = font.width(line.substring(0, progress.from()));
            int to = progress.from() == progress.to() ? from : font.width(line.substring(0, progress.to()));
            filled = Math.round(from + (to - from) * progress.fraction());
        }
        long next = index + 1 < timeline.cues().size() ? timeline.cues().get(index + 1).timeMs() : trackLength;
        int scroll = LyricMotion.scrollOffset(width, font.width(line), filled, position - cue.timeMs(),
                next - cue.timeMs(), animated);
        graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(
                filled < 0 ? YzuiTheme.text() : YzuiTheme.textMuted(), opacity), shadow);
        if (filled <= scroll) return;
        graphics.enableScissor(x, y - 1, x + Math.min(width, filled - scroll), y + font.lineHeight + 1);
        try {
            graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(YzuiTheme.primary(), opacity), shadow);
        } finally {
            graphics.disableScissor();
        }
    }

    /** 标题与歌词之间的分隔线同时充当播放进度，已播放部分使用主色。 */
    private static void progressLine(GuiGraphicsExtractor graphics, int x, int y, int width,
                                     float fraction, float opacity) {
        if (width <= 0) return;
        graphics.fill(x, y, x + width, y + 1, YzuiTheme.alpha(YzuiTheme.textMuted(), 0.25f * opacity));
        int filled = Math.round(width * Math.clamp(fraction, 0f, 1f));
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + 1, YzuiTheme.alpha(YzuiTheme.primary(), opacity));
        }
    }

    private static float positionFraction(long position, long duration) {
        return duration <= 0 ? 0f : (float) position / duration;
    }

    /** 截断到可用宽度后绘制带阴影的文字，不额外叠加底色。 */
    private static void shadowLabel(GuiGraphicsExtractor graphics, Font font, Component line,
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
