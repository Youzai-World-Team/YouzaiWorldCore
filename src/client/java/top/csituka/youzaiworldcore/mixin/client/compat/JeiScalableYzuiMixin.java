package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 覆盖 JEI 自有背景，未知配方插件的 drawable 保留原实现。 */
@Pseudo
@Mixin(targets = "mezz.jei.common.gui.elements.ScalableDrawable", remap = false)
public abstract class JeiScalableYzuiMixin {
    @Shadow @Final private Identifier spriteId;

    @Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$background(GuiGraphicsExtractor g, int x, int y, int width, int height, CallbackInfo ci) {
        if (YzuiJeiStyle.scalable(g, spriteId, x, y, width, height)) ci.cancel();
    }
}
