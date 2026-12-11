package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiViewport;
import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.screen.YzuiWorkstationScreen;

/** 工作方块的屏幕与 26.4 子控件共用同一精灵主题，保留原版输入和动态预览。 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class WorkstationSpriteYzuiMixin {
    @Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$themeWorkstationSprite(GuiPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, CallbackInfo callback) {
        var screen = YzuiViewport.renderingScreen();
        if (screen == null) screen = Minecraft.getInstance().gui.screen();
        if (screen instanceof YzuiWorkstationScreen && YzuiWorkstationStyle.drawSprite(
                (GuiGraphicsExtractor) (Object) this, sprite, x, y, width, height)) callback.cancel();
    }
}
