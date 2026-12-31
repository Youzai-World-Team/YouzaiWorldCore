package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiGlyphOutline;

/** 在原版 FreeType 完成栅格化之后绘制外轮廓。留白向四周对称扩展，不改变基线与步进。 */
@Mixin(targets = "com.mojang.blaze3d.font.TrueTypeGlyphProvider$Glyph$1")
public abstract class YzuiTrueTypeBitmapMixin implements YzuiGlyphOutline.Source {
    @Shadow public abstract float getOversample();
    @Unique private int youzaiworldcore$padding;

    @Override
    public void youzaiworldcore$outline(int padding) {
        youzaiworldcore$padding = padding;
    }

    @ModifyReturnValue(method = {"getPixelWidth", "getPixelHeight"}, at = @At("RETURN"), require = 2)
    private int youzaiworldcore$extent(int pixels) {
        return pixels + 2 * youzaiworldcore$padding;
    }

    @ModifyReturnValue(method = "getBearingLeft", at = @At("RETURN"))
    private float youzaiworldcore$left(float left) {
        return left - youzaiworldcore$padding / getOversample();
    }

    @ModifyReturnValue(method = "getBearingTop", at = @At("RETURN"))
    private float youzaiworldcore$top(float top) {
        return top + youzaiworldcore$padding / getOversample();
    }

    @ModifyReturnValue(method = "isColored", at = @At("RETURN"))
    private boolean youzaiworldcore$selectAtlasFormat(boolean colored) {
        var device = RenderSystem.tryGetDevice();
        if (device == null) return colored;
        var info = device.getDeviceInfo();
        // RADV 上用原版彩色字形图集保存 TrueType 的透明度，绕开 R8 图集与强度采样管线。
        return colored || "Vulkan".equals(info.backendName()) && info.driverInfo().contains("radv");
    }

    @WrapOperation(method = "upload", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;writeToTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lcom/mojang/blaze3d/platform/NativeImage;IIII)V"))
    private void youzaiworldcore$upload(CommandEncoder encoder, GpuTexture texture, NativeImage image,
            int mip, int layer, int x, int y, Operation<Void> original) {
        if (youzaiworldcore$padding == 0) {
            youzaiworldcore$uploadCoverage(encoder, texture, image, mip, layer, x, y, original);
            return;
        }
        int extra = 2 * youzaiworldcore$padding;
        try (var outline = new NativeImage(NativeImage.Format.LUMINANCE, image.getWidth() + extra,
                image.getHeight() + extra, false)) {
            YzuiGlyphOutline.render(image.getPixelBytes(), image.getWidth(), image.getHeight(),
                    getOversample(), outline.getPixelBytes());
            youzaiworldcore$uploadCoverage(encoder, texture, outline, mip, layer, x, y, original);
        }
    }

    @Unique
    private static void youzaiworldcore$uploadCoverage(CommandEncoder encoder, GpuTexture texture, NativeImage coverage,
            int mip, int layer, int x, int y, Operation<Void> original) {
        if (texture.getFormat() != GpuFormat.RGBA8_UNORM) {
            original.call(encoder, texture, coverage, mip, layer, x, y);
            return;
        }
        int width = coverage.getWidth(), height = coverage.getHeight();
        try (var rgba = new NativeImage(width, height, false)) {
            var pixels = coverage.getPixelBytes();
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    int alpha = pixels.get(row * width + column) & 0xFF;
                    rgba.setPixelABGR(column, row, alpha << 24 | 0xFFFFFF);
                }
            }
            original.call(encoder, texture, rgba, mip, layer, x, y);
        }
    }
}
