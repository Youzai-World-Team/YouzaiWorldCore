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

/** MezzConfig GUI 可缺失；不从共享主题类引用插件类型。 */
@Pseudo
@Mixin(targets = "net.mezzdev.config.gui.textures.ConfigScalableDrawable", remap = false)
public abstract class MezzScalableYzuiMixin {
    @Shadow @Final private Supplier<TextureAtlasSprite> spriteSupplier;

    @Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$background(GuiGraphicsExtractor g, int x, int y, int width, int height, CallbackInfo ci) {
        if (!YzuiJeiStyle.enabled()) return;
        TextureAtlasSprite sprite = spriteSupplier == null ? null : spriteSupplier.get();
        if (sprite == null || YzuiJeiStyle.scalable(g, sprite.contents().name(), x, y, width, height)) ci.cancel();
    }
}
