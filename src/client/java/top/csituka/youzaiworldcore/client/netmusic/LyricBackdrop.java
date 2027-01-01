package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.client.render.YzuiPalette;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 参考 SPlayer 的 PlayerBackground。解码时提取封面色，绘制时只移动同一张柔光蒙版。 */
final class LyricBackdrop {
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID,
            "textures/gui/lyric_glow.png");
    private static final long FADE_NS = 620_000_000L;
    private Colors source, target;
    private long changed, lastFrame;
    private double phase;

    /** 三个区域的饱和色优先参与混合，忽略透明边缘。灰度封面保留少量主题色。 */
    record Colors(int upper, int lower, int right) {
        static Colors sample(byte[] rgba, int width, int height) {
            return new Colors(region(rgba, width, height, 0, 0),
                    region(rgba, width, height, 0, height / 2), region(rgba, width, height, width / 2, height / 4));
        }

        private static int region(byte[] pixels, int w, int h, int x0, int y0) {
            long red = 0, green = 0, blue = 0, weight = 0;
            int step = Math.max(1, Math.max(w, h) / 36);
            for (int y = y0; y < y0 + (h + 1) / 2; y += step) {
                for (int x = x0; x < x0 + (w + 1) / 2; x += step) {
                    int i = (y * w + x) * 4;
                    int r = pixels[i] & 255, g = pixels[i + 1] & 255, b = pixels[i + 2] & 255;
                    int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                    int strength = (pixels[i + 3] & 255) * (16 + chroma);
                    red += r * strength;
                    green += g * strength;
                    blue += b * strength;
                    weight += strength;
                }
            }
            if (weight == 0) return 0xFF76AB9E;
            return 0xFF000000 | (int) (red / weight) << 16 | (int) (green / weight) << 8 | (int) (blue / weight);
        }

        private Colors blend(Colors to, float mix) {
            return new Colors(YzuiTheme.mix(upper, to.upper, mix), YzuiTheme.mix(lower, to.lower, mix),
                    YzuiTheme.mix(right, to.right, mix));
        }
    }

    private Colors current(long now) {
        float t = Math.clamp((now - changed) / (float) FADE_NS, 0f, 1f);
        return t >= 1 ? target : source.blend(target, t * t * (3 - 2 * t));
    }

    /** 主题底色始终不透明。暂停时冻结流动，关闭动效时连切歌也立即落稳。 */
    void draw(GuiGraphicsExtractor g, int width, int height, @Nullable Colors colors,
              boolean playing, boolean animated, long now) {
        var palette = YzuiTheme.palette();
        if (colors == null) colors = new Colors(palette.primaryContainer(), palette.secondaryContainer(), palette.info());
        if (!animated || target == null) {
            source = target = colors;
        } else if (!target.equals(colors)) {
            source = current(now);
            target = colors;
            changed = now;
        }
        if (animated && playing && lastFrame != 0) phase += Math.min(now - lastFrame, 100_000_000L) / 6_000_000_000d;
        lastFrame = now;
        double dx = animated ? 0.065 * Math.sin(phase) : 0;
        double dy = animated ? 0.08 * Math.cos(phase * 0.83) : 0;
        Colors tint = current(now);
        boolean dark = YzuiPalette.luminance(palette.background()) < 0.4;
        glow(g, width, height, 0.19 + dx, 0.23 + dy, 1.26, 1.85, tint.upper, dark, 0.48f);
        glow(g, width, height, 0.33 - dx, 0.95 - dy, 1.05, 1.62, tint.lower, dark, 0.34f);
        glow(g, width, height, 0.94 - dx, 0.43 - dy, 1.25, 2.1, tint.right, dark, 0.25f);
    }

    private static void glow(GuiGraphicsExtractor g, int width, int height, double cx, double cy, double sx,
                             double sy, int color, boolean dark, float opacity) {
        // 限制白封面在暗色主题下的亮度和黑封面在浅色主题下的浓度。
        int base = YzuiTheme.palette().background();
        int toned = YzuiTheme.mix(color, YzuiTheme.primaryContainer(), 0.16f);
        float amount = opacity;
        while (amount > 0.04f && YzuiPalette.contrast(YzuiTheme.textMuted(),
                YzuiPalette.composite(toned, base, amount)) < 5) amount *= 0.8f;
        int w = (int) Math.ceil(width * sx), h = (int) Math.ceil(height * sy);
        int x = (int) Math.round(width * cx - w * 0.5), y = (int) Math.round(height * cy - h * 0.5);
        int left = Math.max(0, x), top = Math.max(0, y);
        g.blit(RenderPipelines.GUI_TEXTURED, GLOW, left, top, left - x, top - y,
                Math.min(width, x + w) - left, Math.min(height, y + h) - top, w, h,
                YzuiTheme.alpha(toned, dark ? amount : amount * 0.86f));
    }
}
