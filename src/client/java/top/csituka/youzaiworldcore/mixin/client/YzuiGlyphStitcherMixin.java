package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiGlyphOutline;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;

/** 仅给描边字体的独立图集分配额外留白，正文和资源包共享的字形提供者保持原样。 */
@Mixin(GlyphStitcher.class)
public abstract class YzuiGlyphStitcherMixin {
    @Shadow @Final private Identifier texturePrefix;

    @Inject(method = "stitch", at = @At("HEAD"))
    private void youzaiworldcore$reserveOutline(GlyphInfo info, GlyphBitmap bitmap,
            CallbackInfoReturnable<BakedSheetGlyph> cir) {
        if (texturePrefix.equals(YzuiTypography.OUTLINE_FACE.id()) && bitmap instanceof YzuiGlyphOutline.Source source)
            source.youzaiworldcore$outline(YzuiGlyphOutline.padding(bitmap.getOversample()));
    }

    @Inject(method = "stitch", at = @At("RETURN"))
    private void youzaiworldcore$markOutline(GlyphInfo info, GlyphBitmap bitmap,
            CallbackInfoReturnable<BakedSheetGlyph> cir) {
        if (texturePrefix.equals(YzuiTypography.OUTLINE_FACE.id()) && bitmap instanceof YzuiGlyphOutline.Source
                && (Object) cir.getReturnValue() instanceof YzuiTypography.FittedGlyph fitted)
            fitted.youzaiworldcore$markOutline();
    }
}
