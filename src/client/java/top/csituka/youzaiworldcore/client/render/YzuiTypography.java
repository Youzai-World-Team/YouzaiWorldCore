package top.csituka.youzaiworldcore.client.render;

import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;

/** 界面排版和绘制共用拉丁字形的实际步进，世界渲染保留原版字体。 */
public final class YzuiTypography {
    private static final ScopedValue<Boolean> GUI_FRAME = ScopedValue.newInstance();
    private static final ScopedValue<Boolean> FONT_PREVIEW = ScopedValue.newInstance();
    public static final FontDescription.Resource FACE = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "yzui"));

    public static final FontDescription.Resource BOLD_FACE = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "yzui_bold"));

    public static final FontDescription.Resource OUTLINE_FACE = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "yzui_outline"));
    private static final Style OUTLINE = Style.EMPTY.withFont(OUTLINE_FACE);

    public static final FontDescription.Resource EMOJI = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "emoji"));

    public static final FontDescription.Resource MDI = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "mdi"));

    private YzuiTypography() {}

    /** 同一帧先提取世界再提取界面。限制作用域，防止实体名牌随界面字体偏移。 */
    public static void inFrame(boolean gui, Runnable action) {
        ScopedValue.where(GUI_FRAME, gui).run(action);
    }

    /** 首次导览只在绘制自身时预览字体，不改动全局配置或同帧的其他界面。 */
    public static void previewFont(boolean oppo, Runnable draw) {
        ScopedValue.where(FONT_PREVIEW, oppo).run(draw);
    }

    /** 文本快照与测宽共用当前界面选择的字体。 */
    public static boolean useOppoSans() {
        return FONT_PREVIEW.orElse(ClientExternalSettings.isOppoSansEnabled());
    }

    /** 输入、重排和所有 GUI 共用字体选择，世界渲染仍保留游戏字体。 */
    public static boolean useGuiMetrics() {
        return useOppoSans() && (!GUI_FRAME.isBound() || GUI_FRAME.get());
    }

    /** 英文、数字、常用西文标点与带重音的拉丁字母使用字体原始比例。 */
    public static boolean proportional(int codepoint) {
        if (codepoint < 128) return codepoint >= 32 && codepoint != 127;
        return (codepoint >= 0xA0 && codepoint <= 0x024F && !emoji(codepoint))
                || codepoint >= 0x1E00 && codepoint <= 0x1EFF
                || codepoint >= 0x2010 && codepoint <= 0x201F;
    }

    /** 真粗体的字宽已经包含字重，保留样式标记但不再追加原版模拟粗体的间距。 */
    public record IntrinsicAdvance(float advance) implements GlyphInfo {
        @Override public float getAdvance() { return advance; }
        @Override public float getBoldOffset() { return 0; }
    }

    /** 由字体图集中的字形实现，复用本次资源重载的纹理。 */
    public interface FittedGlyph {
        /** 仅描边图集中实际烘焙过灰度轮廓的字形能参与外轮廓绘制。 */
        void youzaiworldcore$markOutline();
        boolean youzaiworldcore$isOutline();

        /** 保留字体原有左右边距和字宽，不再合成第二次粗体。 */
        BakedGlyph youzaiworldcore$naturalBold();

        /** 将高清字形排入原始字宽，保留原版粗体步进，表情按图块等比缩放。 */
        BakedGlyph youzaiworldcore$fit(GlyphInfo metrics, FontDescription font);
    }

    /** 与原版空格采用相同的占位方式，缺字时描边层也始终保持正文的原始步进。 */
    public record Spacer(@NonNull GlyphInfo info) implements BakedGlyph {
        @Override
        public TextRenderable.@Nullable Styled createGlyph(float x, float y, int color, int shadow, @NonNull Style style,
                float boldOffset, float shadowOffset) {
            return null;
        }
    }

    /** 全景上的普通文字共用原版双向排版，先绘制缓存的外轮廓，再原位绘制一次正文。 */
    public static void outlined(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, int outline) {
        if (text.isEmpty() || (color >>> 24) == 0) return;
        if (!useOppoSans()) {
            g.text(font, text, x, y, color, false);
            return;
        }
        var line = Language.getInstance().getVisualOrder(FormattedText.of(text));
        g.text(font, sink -> line.accept((index, style, codepoint) -> sink.accept(index, OUTLINE, codepoint)),
                x, y, outline, false);
        g.text(font, line, x, y, color, false);
    }

    /** 原版私用符号和等比表情不进入文字描边层。 */
    public static boolean canOutline(int codepoint) {
        return Character.getType(codepoint) != Character.PRIVATE_USE && !emoji(codepoint);
    }

    private static boolean emoji(int codepoint) {
        return codepoint > 0x7F && Character.isEmoji(codepoint);
    }

    /** 默认文字和表情各自使用内置字形，显式字体、玩家头像、私用区和混淆文字保留原提供者。 */
    public static FormattedCharSequence display(FormattedCharSequence text) {
        return display(text, true);
    }

    /** 主题控制阴影和表情；字体替换独立于主题，原版页面保留自己的阴影。 */
    public static FormattedCharSequence display(FormattedCharSequence text, boolean themed) {
        return display(text, themed, useOppoSans());
    }

    /** 延迟准备字形时沿用创建快照时的字体，避免预览结束后测宽与绘制不一致。 */
    public static FormattedCharSequence display(FormattedCharSequence text, boolean themed, boolean oppo) {
        if (!themed && !oppo) return text;
        return sink -> text.accept(new DisplaySink(sink, themed, oppo));
    }

    private static final class DisplaySink implements FormattedCharSink {
        private final FormattedCharSink sink;
        private final boolean themed, oppo;
        private Style previous;
        private Style plain;
        private Style face;
        private Style emoji;

        private DisplaySink(FormattedCharSink sink, boolean themed, boolean oppo) {
            this.sink = sink;
            this.themed = themed;
            this.oppo = oppo;
        }

        @Override
        public boolean accept(int index, @NonNull Style style, int codepoint) {
            if (style != previous) {
                previous = style;
                plain = !themed || style.getShadowColor() == null ? style : style.withoutShadow();
                boolean useFace = !style.isObfuscated() && FontDescription.DEFAULT.equals(style.getFont());
                // 保留粗体标记供选区和装饰线使用，绘制时由实际字形决定是否需要合成粗体。
                face = oppo && useFace ? plain.withFont(plain.isBold() ? BOLD_FACE : FACE) : plain;
                emoji = themed && useFace ? plain.withFont(EMOJI) : plain;
            }
            if (Character.getType(codepoint) == Character.PRIVATE_USE)
                return sink.accept(index, plain, codepoint);
            // 数字、井号和星号也可作为组合表情的开头，单独出现时仍用界面字体。
            return sink.accept(index, emoji(codepoint) ? emoji : face, codepoint);
        }
    }
}
