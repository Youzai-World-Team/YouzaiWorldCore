package yzui.audit;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.awt.font.FontRenderContext;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.UiPreference;

/** 在实际变换后的字形上检查图块比例与排版，不创建 GPU 纹理。 */
public final class YzuiGlyphChecks {
    private YzuiGlyphChecks() {}

    private static float edge(BakedGlyph glyph, String name) throws ReflectiveOperationException {
        var field = BakedSheetGlyph.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getFloat(glyph);
    }

    private static void close(float actual, float expected) {
        if (Math.abs(actual - expected) > 0.0001f) throw new AssertionError(actual + " != " + expected);
    }

    private static int vertices(TextRenderable glyph) {
        int[] count = {0};
        var out = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addVertex")) count[0]++;
                    return proxy;
                });
        glyph.render(new Matrix4f(), out, 0, true);
        return count[0];
    }

    /** 离线测宽不访问纹理和拼接器，测试替身只传递字形度量与图块边界。 */
    @SuppressWarnings("null")
    private static BakedSheetGlyph sheet(GlyphInfo info, float left, float right, float top, float bottom) {
        return new BakedSheetGlyph(info, null, null, 0, 1, 0, 1, left, right, top, bottom);
    }

    @SuppressWarnings("null")
    private static BakedGlyph space(float advance) {
        return new net.minecraft.client.gui.font.glyphs.EmptyGlyph(advance).bake(null);
    }

    /** 经过真实 Font 排版和顶点提交，核对真粗体只绘制一次，原版回退仍有合成粗体。 */
    private static void weights() {
        var vanilla = sheet(GlyphInfo.simple(6), 0, 6, 0, 9);
        var regular = sheet(GlyphInfo.simple(8), 0, 8, 0, 9);
        var bold = sheet(GlyphInfo.simple(9), 0, 9, 0, 9);
        var outline = sheet(regular.info(), -1, 9, -1, 10);
        ((YzuiTypography.FittedGlyph) outline).youzaiworldcore$markOutline();
        var font = new Font(new Font.Provider() {
            public @NonNull BakedSheetGlyph effect() { return vanilla; }
            public @NonNull GlyphSource glyphs(@NonNull FontDescription face) {
                return new GlyphSource() {
                    public @NonNull BakedGlyph getGlyph(int code) {
                        if (code == '缺') return vanilla;
                        if (face == YzuiTypography.BOLD_FACE) return bold;
                        if (face == YzuiTypography.OUTLINE_FACE) return code == '图' ? regular : outline;
                        return face == YzuiTypography.FACE ? regular : vanilla;
                    }
                    public @NonNull BakedGlyph getRandomGlyph(@NonNull RandomSource random, int width) { return vanilla; }
                };
            }
        });
        var strong = Style.EMPTY.withBold(true);
        var text = FormattedCharSequence.composite(FormattedCharSequence.codepoint('A', Style.EMPTY),
                FormattedCharSequence.forward("A中缺", strong),
                FormattedCharSequence.codepoint('B', strong.withFont(YzuiTypography.MDI)));
        var chars = new ArrayList<TextRenderable.Styled>();
        font.prepareText(YzuiTypography.display(text), 0, 0, -1, false, false, 0).visit(new Font.GlyphVisitor() {
            @Override public void acceptGlyph(TextRenderable.@NonNull Styled glyph) { chars.add(glyph); }
        });
        if (chars.size() != 5 || chars.getFirst().style().getFont() != YzuiTypography.FACE
                || chars.get(1).style().getFont() != YzuiTypography.BOLD_FACE
                || chars.getLast().style().getFont() != YzuiTypography.MDI) throw new AssertionError("字重或显式字体错误");
        for (int i = 0; i < chars.size(); i++) {
            var glyph = chars.get(i);
            close(glyph.activeRight(), i == 0 ? 8 : 17 + 7 * (i - 1));
            if (vertices(glyph) != (i < 3 ? 4 : 8)) throw new AssertionError("字形绘制次数错误：" + i);
        }
        close(chars.get(1).left(), 8);
        close(chars.get(1).right(), 17);
        close(chars.getLast().activeRight(), font.width(text));

        // 同一行里缺字、未烘焙轮廓的位图、表情和私用符号都只占位，末字必须与正文对齐。
        var labels = FormattedCharSequence.forward("A缺图🙂\uE012中", Style.EMPTY.withFont(YzuiTypography.OUTLINE_FACE));
        chars.clear();
        font.prepareText(YzuiTypography.display(labels), 0, 0, -1, false, false, 0).visit(new Font.GlyphVisitor() {
            @Override public void acceptGlyph(TextRenderable.@NonNull Styled glyph) { chars.add(glyph); }
        });
        if (chars.size() != 2 || chars.getLast().style().getFont() != YzuiTypography.OUTLINE_FACE)
            throw new AssertionError("描边层重复绘制了缺字、表情或位图");
        close(chars.getFirst().left(), -1f);
        close(chars.getLast().activeRight(), 38);
    }

    /** 用打包的 OPPO Sans 文件提供小数字宽，由实际 Minecraft 排版、裁剪并计算点击区域。 */
    private static void proportional(String weight, boolean bold) throws Exception {
        var context = new FontRenderContext(null, true, true);
        java.awt.Font typeface;
        try (var stream = YzuiGlyphChecks.class.getResourceAsStream("/assets/youzaiworldcore/font/opposans_" + weight + ".ttf")) {
            typeface = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, stream).deriveFont(34f);
        }
        String sample = "Wi iiW.12é中";
        var glyphs = new java.util.HashMap<Integer, BakedGlyph>();
        var vanilla = sheet(GlyphInfo.simple(6), 0, 6, 0, 9);
        for (int code : sample.codePoints().toArray()) {
            var vector = typeface.createGlyphVector(context, Character.toString(code));
            float advance = vector.getGlyphMetrics(0).getAdvance() / 4;
            glyphs.put(code, code == ' ' ? space(advance)
                    : sheet(GlyphInfo.simple(advance), 0, advance, 0, 9));
        }
        var face = bold ? YzuiTypography.BOLD_FACE : YzuiTypography.FACE;
        var font = new Font(new Font.Provider() {
            public @NonNull BakedSheetGlyph effect() { return vanilla; }
            public @NonNull GlyphSource glyphs(@NonNull FontDescription description) {
                return new GlyphSource() {
                    public @NonNull BakedGlyph getGlyph(int code) {
                        return description == face ? glyphs.getOrDefault(code, vanilla) : vanilla;
                    }
                    public @NonNull BakedGlyph getRandomGlyph(@NonNull RandomSource random, int width) { return vanilla; }
                };
            }
        });
        var style = Style.EMPTY.withBold(bold);
        var text = FormattedCharSequence.forward(sample, style);
        // 隔离环境中只切换运行时值，不创建用户配置或启动游戏。
        var enabled = ClientExternalSettings.class.getDeclaredField("oppoSansEnabled");
        enabled.setAccessible(true);
        var layout = ClientExternalSettings.class.getDeclaredField("uiPreference");
        layout.setAccessible(true);
        for (var preference : UiPreference.values()) {
            layout.set(null, preference);
            for (boolean useFont : new boolean[]{false, true}) {
                enabled.setBoolean(null, useFont);
                if (!useFont) close(font.width(text), sample.length() * (bold ? 7 : 6));
                YzuiTypography.display(text, preference == UiPreference.NEW_LAYOUT).accept((i, actual, code) -> {
                    if (!actual.getFont().equals(useFont ? face : FontDescription.DEFAULT))
                        throw new AssertionError("字体受布局影响：" + preference + " / " + useFont);
                    return true;
                });
            }
        }
        var chars = new ArrayList<TextRenderable.Styled>();
        font.prepareText(YzuiTypography.display(text), 0, 0, -1, false, false, 0).visit(new Font.GlyphVisitor() {
            @Override public void acceptGlyph(TextRenderable.@NonNull Styled glyph) { chars.add(glyph); }
        });
        float width = 0;
        int index = 0;
        for (int code : sample.codePoints().toArray()) {
            width += code == '中' ? vanilla.info().getAdvance(bold) : glyphs.get(code).info().getAdvance();
            if (code != ' ') close(chars.get(index++).activeRight(), width);
        }
        float expected = width;
        YzuiTypography.previewFont(false, () -> {
            close(font.getSplitter().stringWidth(text), sample.length() * (bold ? 7 : 6));
            if (!ClientExternalSettings.isOppoSansEnabled()) throw new AssertionError("导览预览修改了全局字体");
            YzuiTypography.previewFont(true, () -> close(font.getSplitter().stringWidth(text), expected));
            YzuiTypography.display(text).accept((i, actual, code) -> {
                if (!actual.getFont().equals(FontDescription.DEFAULT)) throw new AssertionError("预览字体与测宽不一致");
                return true;
            });
        });
        close(font.getSplitter().stringWidth(text), expected);
        close(font.width(text), (float) Math.ceil(expected));
        close(font.getSplitter().stringWidth(FormattedCharSequence.forward("Wi", style.withObfuscated(true))), bold ? 14 : 12);
        close(font.getSplitter().stringWidth(FormattedCharSequence.forward("Wi", style.withFont(YzuiTypography.MDI))), bold ? 14 : 12);
        if (!bold) {
            var limit = (int) Math.ceil(glyphs.get((int) 'W').info().getAdvance());
            if (!"W".equals(font.plainSubstrByWidth("Wii", limit)) || font.width("iii") >= font.width("W"))
                throw new AssertionError("窄字母、宽字母或按宽度截断异常");
            close(font.getSplitter().stringWidth(sample), expected);
        }
        YzuiTypography.inFrame(false, () -> {
            close(font.width(text), sample.length() * (bold ? 7 : 6));
            YzuiTypography.inFrame(true, () -> close(font.getSplitter().stringWidth(text), expected));
            close(font.width(text), sample.length() * (bold ? 7 : 6));
        });
        close(font.getSplitter().stringWidth(text), expected);
    }

    /** 内置表情每格为 48 像素，按 4 倍采样绘制。窄图案的实际步进小于图块宽度。 */
    public static void main(String[] args) throws Exception {
        proportional("bold", false);
        proportional("heavy", true);
        weights();
        for (float advance : new float[]{8, 12, 13}) {
            var source = sheet(GlyphInfo.simple(advance), 0, 12, -3, 9);
            var fitted = (YzuiTypography.FittedGlyph) source;
            for (float width : new float[]{6, 8, 9, 14}) {
                var metrics = GlyphInfo.simple(width);
                var emoji = fitted.youzaiworldcore$fit(metrics, YzuiTypography.EMOJI);
                if (emoji.info() != metrics || fitted.youzaiworldcore$fit(metrics, YzuiTypography.EMOJI) != emoji)
                    throw new AssertionError("原版步进或字形缓存失效");
                float left = edge(emoji, "left"), right = edge(emoji, "right");
                float up = edge(emoji, "up"), down = edge(emoji, "down");
                close(right - left, Math.min(12, width));
                close(right - left, down - up);
                close(left + right, width);
                close(up + down, 6);
                var text = fitted.youzaiworldcore$fit(metrics, YzuiTypography.FACE);
                close(edge(text, "up"), -3);
                close(edge(text, "down"), 9);
                close(edge(text, "right") - edge(text, "left"), 12 * Math.min(1f, width / advance));
            }
        }
        System.out.println("真实字形回归通过，覆盖 OPPO Sans 宽窄混排、空格与截断、世界与界面隔离、粗体单次绘制、轮廓占位与对齐、原版回退、点击宽度、12 组表情等比与居中及字形缓存。");
    }
}
