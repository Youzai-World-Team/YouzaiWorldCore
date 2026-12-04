package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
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

    private MusicHudRenderer() {}

    /** 使用音乐作用域的播放时钟显示歌词，切换进度不需要重新请求歌词。 */
    public static void render(GuiGraphicsExtractor graphics) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        if (track == null || !state.listening()) return;
        var presentation = MusicHudPresentation.forTrack(track.id());
        long position = NetMusicClient.displayPosition();
        Component lyric = Component.empty();
        String next = "";
        Cue cue = null;
        if (presentation != null && presentation.lyricsReady()) {
            LyricTimeline timeline = presentation.lyrics();
            if (timeline.cues().isEmpty()) {
                lyric = text("no_lyrics");
            } else {
                int index = timeline.indexAt(position);
                if (index >= 0) {
                    cue = timeline.cues().get(index);
                    lyric = Component.literal(cue.text());
                }
                next = timeline.line(index + 1);
            }
        }
        int x = YzHudLayout.defaultLeft(COMPONENT, graphics.guiWidth(), YzHudLayout.componentWidth(COMPONENT));
        int y = YzHudLayout.defaultTop(COMPONENT, graphics.guiHeight(), YzHudLayout.componentHeight(COMPONENT));
        card(graphics, Minecraft.getInstance().font, x, y, Component.literal(track.name()),
                Component.literal(track.artists()), lyric, Component.literal(next),
                presentation == null ? null : presentation.cover(), cue, position, YzHudSettings.getOpacity(COMPONENT));
    }

    /** 离开音乐模块或歌曲为空时，编辑器仍能预览并拖动该组件。 */
    public static void preview(GuiGraphicsExtractor graphics, Font font, float opacity) {
        card(graphics, font, 0, 0, text("sample_title"), text("sample_artist"),
                text("sample_lyric"), text("sample_next"), null, null, 0, opacity);
    }

    private static void card(GuiGraphicsExtractor graphics, Font font, int x, int y, Component title,
                             Component artist, Component lyric, Component next,
                             @Nullable Cover cover, @Nullable Cue cue, long position, float opacity) {
        if (opacity <= 0) return;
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
        if (cue != null && !cue.segments().isEmpty()) {
            highlight(graphics, font, cue, position, textX, y + 36, textWidth, opacity);
        } else {
            YzuiTheme.label(graphics, font, lyric, textX, y + 36, textWidth,
                    YzuiTheme.alpha(YzuiTheme.text(), opacity), false);
        }
        YzuiTheme.label(graphics, font, next, textX, y + 48, textWidth,
                YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), false);
    }

    private static void highlight(GuiGraphicsExtractor graphics, Font font, Cue cue, long position,
                                  int x, int y, int width, float opacity) {
        var progress = cue.highlightAt(position);
        String line = cue.text();
        int from = font.width(line.substring(0, progress.from()));
        int to = progress.from() == progress.to() ? from : font.width(line.substring(0, progress.to()));
        int filled = Math.round(from + (to - from) * progress.fraction());
        int scroll = Math.clamp(filled - width * 2 / 3, 0, Math.max(0, font.width(line) - width));
        int endY = y + font.lineHeight + 1;
        graphics.enableScissor(x, y - 1, x + width, endY);
        try {
            graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), false);
            if (filled > scroll) {
                graphics.enableScissor(x, y - 1, x + Math.min(width, filled - scroll), endY);
                try {
                    graphics.text(font, line, x - scroll, y, YzuiTheme.alpha(YzuiTheme.primary(), opacity), false);
                } finally {
                    graphics.disableScissor();
                }
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private static Component text(String key) {
        return Component.translatable("screen.youzaiworldcore.yzhud.music." + key);
    }
}
