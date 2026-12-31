package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;

/** 只对 YZUI 的高采样字形做线性过滤，物品图标、表情和原版字体仍由原版选择采样方式。 */
@Mixin(GlyphRenderState.class)
public abstract class YzuiGlyphSamplerMixin {
    @Shadow public abstract TextRenderable renderable();

    @ModifyArg(method = "textureSetup", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/SamplerCache;getClampToEdge(Lcom/mojang/renderpearl/api/textures/FilterMode;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"))
    private FilterMode youzaiworldcore$filter(FilterMode original) {
        if (!(renderable() instanceof TextRenderable.Styled glyph)) return original;
        var font = glyph.style().getFont();
        return font == YzuiTypography.FACE || font == YzuiTypography.BOLD_FACE
                || font == YzuiTypography.OUTLINE_FACE || YzuiTypography.MDI.equals(font)
                ? FilterMode.LINEAR : original;
    }
}
