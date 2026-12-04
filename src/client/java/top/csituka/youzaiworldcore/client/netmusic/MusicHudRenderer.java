package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.netmusic.MusicHudPresentation.Cover;
import top.csituka.youzaiworldcore.client.netmusic.LyricTimeline.Cue;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 音乐 YZHUD 的实际卡片与位置编辑器预览。 */
@SuppressWarnings("null")
public final class MusicHudRenderer {
    private static final YzHudComponent COMPONENT = YzHudComponent.MUSIC;
    private static final int ART_SIZE = 42;
    private static final int ART_PADDING = 7;
    private static final int TEXT_LEFT = ART_PADDING + ART_SIZE + 9;
    private static final int LYRIC_TOP = 36;
    private static final int LYRIC_STEP = 12;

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
        card(graphics, font, x, y, Component.literal(track.name()), Component.literal(track.artists()),
                presentation == null ? null : presentation.cover(), opacity);
        if (presentation == null || !presentation.lyricsReady()) return;
        LyricTimeline timeline = presentation.lyrics();
        int lyricX = x + TEXT_LEFT;
        int lyricWidth = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT - ART_PADDING;
        int lyricY = y + LYRIC_TOP;
        if (timeline.cues().isEmpty()) {
            label(graphics, font, text("no_lyrics"), lyricX, lyricY, lyricWidth, opacity, false);
            return;
        }
        long position = NetMusicClient.displayPosition();
        int index = timeline.indexAt(position);
        long elapsed = index < 0 ? 0 : position - timeline.cues().get(index).timeMs();
        boolean animated = !GuiAnimationController.prefersStaticVisuals();
        float transition = presentation.motion.transition(timeline, state.target(), state.occurrence(),
                state.seekRevision(), index, elapsed, animated);

        int slide = Math.round(LYRIC_STEP * (1 - transition));
        graphics.enableScissor(lyricX, lyricY - 2, lyricX + lyricWidth, lyricY + 2 * LYRIC_STEP - 1);
        try {
            if (transition < 1 && index > 0) {
                long boundary = timeline.cues().get(index).timeMs();
                drawCue(graphics, font, timeline, index - 1, Math.max(0, boundary - 1), track.durationMs(),
                        lyricX, lyricY + slide - LYRIC_STEP, lyricWidth, opacity * (1 - transition), animated);
            }
            if (index >= 0) {
                drawCue(graphics, font, timeline, index, position, track.durationMs(),
                        lyricX, lyricY + slide, lyricWidth, opacity * (0.65f + 0.35f * transition), animated);
            }
            label(graphics, font, Component.literal(timeline.line(index + 1)), lyricX,
                    lyricY + LYRIC_STEP + slide, lyricWidth, opacity * transition, true);
        } finally {
            graphics.disableScissor();
        }
    }

    /** 没有曲目时，编辑器仍能预览并拖动该组件。 */
    public static void preview(GuiGraphicsExtractor graphics, Font font, float opacity) {
        if (opacity <= 0) return;
        card(graphics, font, 0, 0, text("sample_title"), text("sample_artist"), null, opacity);
        int width = YzHudLayout.componentWidth(COMPONENT) - TEXT_LEFT - ART_PADDING;
        label(graphics, font, text("sample_lyric"), TEXT_LEFT, LYRIC_TOP, width, opacity, false);
        label(graphics, font, text("sample_next"), TEXT_LEFT, LYRIC_TOP + LYRIC_STEP, width, opacity, true);
    }

    private static void card(GuiGraphicsExtractor graphics, Font font, int x, int y, Component title,
                             Component artist, @Nullable Cover cover, float opacity) {
        int width = YzHudLayout.componentWidth(COMPONENT);
        int height = YzHudLayout.componentHeight(COMPONENT);
        int artX = x + ART_PADDING;
        int artY = y + (height - ART_SIZE) / 2;
        YzuiTheme.hudCard(graphics, x, y, width, height, opacity);
        if (cover != null) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, cover.texture(), artX, artY, 0, 0, ART_SIZE, ART_SIZE,
                    cover.width(), cover.height(), cover.width(), cover.height(), YzuiTheme.alpha(0xFFFFFFFF, opacity));
        } else {
            RoundedRect.fillOrSquare(graphics, artX, artY, ART_SIZE, ART_SIZE, 5,
                    YzuiTheme.alpha(YzuiTheme.slot(), opacity));
            graphics.centeredText(font, "♫", artX + ART_SIZE / 2, artY + (ART_SIZE - font.lineHeight) / 2,
                    YzuiTheme.alpha(YzuiTheme.text(), opacity));
        }
        int textX = x + TEXT_LEFT;
        int textWidth = width - TEXT_LEFT - ART_PADDING;
        YzuiTheme.label(graphics, font, title.copy().withStyle(net.minecraft.ChatFormatting.BOLD),
                textX, y + 8, textWidth, YzuiTheme.alpha(YzuiTheme.text(), opacity), false);
        YzuiTheme.label(graphics, font, artist, textX, y + 20, textWidth,
                YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), false);
        graphics.fill(textX, y + 31, textX + textWidth, y + 32,
                YzuiTheme.alpha(YzuiTheme.textMuted(), 0.25f * opacity));
    }

    private static void drawCue(GuiGraphicsExtractor graphics, Font font, LyricTimeline timeline, int index,
                                long position, long trackLength, int x, int y, int width, float opacity,
                                boolean animated) {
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
                filled < 0 ? YzuiTheme.text() : YzuiTheme.textMuted(), opacity), false);
        if (filled <= scroll) return;
        graphics.enableScissor(x, y - 1, x + Math.min(width, filled - scroll), y + font.lineHeight + 1);
        try {
            graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(YzuiTheme.primary(), opacity), false);
        } finally {
            graphics.disableScissor();
        }
    }

    private static void label(GuiGraphicsExtractor graphics, Font font, Component line,
                              int x, int y, int width, float opacity, boolean muted) {
        if (opacity < 0.02f) return;
        YzuiTheme.label(graphics, font, line, x, y, width,
                YzuiTheme.alpha(muted ? YzuiTheme.textMuted() : YzuiTheme.text(), opacity), false);
    }

    private static Component text(String key) {
        return Component.translatable("screen.youzaiworldcore.yzhud.music." + key);
    }
}
