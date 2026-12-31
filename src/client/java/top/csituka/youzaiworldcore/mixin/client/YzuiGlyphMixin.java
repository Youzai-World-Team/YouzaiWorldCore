package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;

/** 只复用字形的图集区域，不复制纹理。缓存附在原字形上，资源重载时随旧字形释放。 */
@Mixin(BakedSheetGlyph.class)
public abstract class YzuiGlyphMixin implements YzuiTypography.FittedGlyph {
    @Shadow @Final private GlyphInfo info;
    @Shadow @Final private GlyphRenderTypes renderTypes;
    @Shadow @Final private GpuTextureView textureView;
    @Shadow @Final private float u0;
    @Shadow @Final private float u1;
    @Shadow @Final private float v0;
    @Shadow @Final private float v1;
    @Shadow @Final private float left;
    @Shadow @Final private float right;
    @Shadow @Final private float up;
    @Shadow @Final private float down;
    @Unique private BakedGlyph youzaiworldcore$fitted;
    @Unique private BakedGlyph youzaiworldcore$naturalBold;
    @Unique private FontDescription youzaiworldcore$fittedFont;
    @Unique private boolean youzaiworldcore$intrinsicBold;
    @Unique private boolean youzaiworldcore$outline;

    @Override public void youzaiworldcore$markOutline() { youzaiworldcore$outline = true; }
    @Override public boolean youzaiworldcore$isOutline() { return youzaiworldcore$outline; }

    /** 仅跳过真粗体字形的偏移重绘和额外外扩。 */
    @ModifyExpressionValue(method = {"renderChar", "left", "top", "right", "bottom"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Style;isBold()Z"), require = 5)
    private boolean youzaiworldcore$syntheticBold(boolean bold) {
        return bold && !youzaiworldcore$intrinsicBold;
    }

    @Override
    public BakedGlyph youzaiworldcore$naturalBold() {
        if (youzaiworldcore$naturalBold == null) {
            var glyph = new BakedSheetGlyph(new YzuiTypography.IntrinsicAdvance(info.getAdvance()), renderTypes,
                    textureView, u0, u1, v0, v1, left, right, up, down);
            ((YzuiGlyphMixin) (Object) glyph).youzaiworldcore$intrinsicBold = true;
            youzaiworldcore$naturalBold = glyph;
        }
        return youzaiworldcore$naturalBold;
    }

    @Override
    public BakedGlyph youzaiworldcore$fit(GlyphInfo metrics, FontDescription font) {
        if (youzaiworldcore$fitted != null && youzaiworldcore$fitted.info() == metrics && youzaiworldcore$fittedFont == font)
            return youzaiworldcore$fitted;
        boolean bold = font == YzuiTypography.BOLD_FACE;
        float width = metrics.getAdvance(bold);
        youzaiworldcore$fittedFont = font;
        if (font == YzuiTypography.EMOJI) {
            // 位图的步进由非透明像素决定，可能比整个图块窄。按图块居中，保持表情原有的纵向中心。
            float span = right - left;
            float scale = Math.min(1f, width / Math.max(0.01f, span));
            float margin = (width - span * scale) * 0.5f;
            float inset = (down - up) * (1 - scale) * 0.5f;
            return youzaiworldcore$fitted = new BakedSheetGlyph(metrics, renderTypes, textureView,
                    u0, u1, v0, v1, margin, width - margin, up + inset, down - inset);
        }
        float scale = Math.min(1f, width / Math.max(0.01f, info.getAdvance()));
        float offset = (width - info.getAdvance() * scale) * 0.5f;
        var fitted = new BakedSheetGlyph(metrics, renderTypes, textureView,
                u0, u1, v0, v1, offset + left * scale, offset + right * scale, up, down);
        // 只标记排版副本，不能改变同一图集上供资源包直接使用的原字形。
        ((YzuiGlyphMixin) (Object) fitted).youzaiworldcore$intrinsicBold = bold;
        return youzaiworldcore$fitted = fitted;
    }
}
