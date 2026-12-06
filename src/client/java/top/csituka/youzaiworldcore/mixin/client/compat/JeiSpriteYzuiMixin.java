package top.csituka.youzaiworldcore.mixin.client.compat;

import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 不处理 mask，继续由插件绘制动画进度；静态槽位和图标使用同一主题。 */
@Pseudo
@Mixin(targets = {"mezz.jei.common.gui.elements.DrawableSprite",
        "net.mezzdev.config.gui.textures.ConfigDrawableStatic"}, remap = false)
public abstract class JeiSpriteYzuiMixin {
    @Shadow(remap = false) @Final private Supplier<TextureAtlasSprite> spriteSupplier;
    @Shadow(remap = false) @Final private int width;
    @Shadow(remap = false) @Final private int height;

    @Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIII)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$sprite(GuiGraphicsExtractor g, int x, int y, int maskTop, int maskBottom,
            int maskLeft, int maskRight, CallbackInfo ci) {
        if (!YzuiJeiStyle.enabled() || maskTop != 0 || maskBottom != 0 || maskLeft != 0 || maskRight != 0) return;
        TextureAtlasSprite sprite = spriteSupplier == null ? null : spriteSupplier.get();
        if (sprite == null) {
            ci.cancel();
            return;
        }
        int w = width > 0 ? width : sprite.contents().width();
        int h = height > 0 ? height : sprite.contents().height();
        if (YzuiJeiStyle.sprite(g, sprite.contents().name(), x, y, w, h)) ci.cancel();
    }
}
