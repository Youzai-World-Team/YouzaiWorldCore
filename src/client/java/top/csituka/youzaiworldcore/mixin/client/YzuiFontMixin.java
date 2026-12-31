package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;

/** 原版测宽器和界面文字绘制共用同一份字形度量，显式字体与混淆文字仍由原版处理。 */
@Mixin(Font.class)
public abstract class YzuiFontMixin {
    @Shadow
    private GlyphSource getGlyphSource(FontDescription description) {
        throw new AssertionError();
    }

    // 26.3 的 StringSplitter 不经过 Font.getGlyph。普通拉丁文字直接查主题字体，避免逐字切换图集缓存。
    @ModifyExpressionValue(method = "lambda$new$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Style;getFont()Lnet/minecraft/network/chat/FontDescription;"))
    private FontDescription youzaiworldcore$measurementFont(FontDescription font, int codepoint, Style style) {
        return !style.isBold() && youzaiworldcore$useLatin(codepoint, style) ? YzuiTypography.FACE : font;
    }

    @Unique
    private static boolean youzaiworldcore$useLatin(int codepoint, Style style) {
        return YzuiTypography.proportional(codepoint) && !style.isObfuscated()
                && FontDescription.DEFAULT.equals(style.getFont()) && YzuiTypography.useGuiMetrics();
    }

    @ModifyExpressionValue(method = "lambda$new$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GlyphSource;getGlyph(I)Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;"))
    private BakedGlyph youzaiworldcore$measure(BakedGlyph original, int codepoint, Style style) {
        var font = style.getFont();
        if (font == YzuiTypography.FACE || font == YzuiTypography.BOLD_FACE
                || font == YzuiTypography.OUTLINE_FACE || font == YzuiTypography.EMOJI)
            return youzaiworldcore$resolve(original, codepoint, font);
        if (!style.isBold() || !youzaiworldcore$useLatin(codepoint, style)) return original;
        return youzaiworldcore$latinBold(getGlyphSource(YzuiTypography.BOLD_FACE).getGlyph(codepoint), original, codepoint);
    }

    @ModifyReturnValue(method = "getGlyph", at = @At("RETURN"))
    private BakedGlyph youzaiworldcore$display(BakedGlyph glyph, int codepoint, Style style) {
        var font = style.getFont();
        if (font != YzuiTypography.OUTLINE_FACE && font != YzuiTypography.EMOJI
                && font != YzuiTypography.FACE && font != YzuiTypography.BOLD_FACE) return glyph;
        return youzaiworldcore$resolve(glyph, codepoint, font);
    }

    @Unique
    private BakedGlyph youzaiworldcore$resolve(BakedGlyph glyph, int codepoint, FontDescription font) {
        boolean outline = font == YzuiTypography.OUTLINE_FACE;
        if (font != YzuiTypography.EMOJI && YzuiTypography.proportional(codepoint)) {
            if (font == YzuiTypography.FACE) return glyph;
            if (!outline) return youzaiworldcore$latinBold(glyph,
                    getGlyphSource(FontDescription.DEFAULT).getGlyph(codepoint), codepoint);
            if (glyph instanceof YzuiTypography.FittedGlyph fitted && fitted.youzaiworldcore$isOutline())
                return glyph;
            // 空格和没有轮廓的回退字形只占正文对应的宽度。
            return new YzuiTypography.Spacer(getGlyphSource(YzuiTypography.FACE).getGlyph(codepoint).info());
        }
        var original = getGlyphSource(FontDescription.DEFAULT).getGlyph(codepoint);
        if (glyph != original && glyph.info() != original.info() && glyph instanceof YzuiTypography.FittedGlyph fitted
                && (!outline || fitted.youzaiworldcore$isOutline() && YzuiTypography.canOutline(codepoint)))
            return fitted.youzaiworldcore$fit(original.info(), font);
        return outline ? new YzuiTypography.Spacer(original.info()) : original;
    }

    @Unique
    private static BakedGlyph youzaiworldcore$latinBold(BakedGlyph glyph, BakedGlyph original, int codepoint) {
        // 默认字库在不同图集里可能有不同的烘焙副本，缺字时仍使用原版的粗体和间距。
        if (glyph == original || glyph.info() == original.info()) return original;
        if (glyph instanceof YzuiTypography.FittedGlyph fitted)
            return fitted.youzaiworldcore$naturalBold();
        if (Character.isSpaceChar(codepoint))
            return new YzuiTypography.Spacer(new YzuiTypography.IntrinsicAdvance(glyph.info().getAdvance()));
        return glyph;
    }
}
