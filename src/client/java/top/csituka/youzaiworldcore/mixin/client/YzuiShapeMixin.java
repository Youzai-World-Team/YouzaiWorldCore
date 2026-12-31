package top.csituka.youzaiworldcore.mixin.client;

import top.csituka.youzaiworldcore.client.render.LoadingIndicator;
import top.csituka.youzaiworldcore.client.render.YzuiLoadingIndicator;
import top.csituka.youzaiworldcore.client.render.LoadingProgress;
import top.csituka.youzaiworldcore.client.render.YzuiWave;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiPageLayer;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiShape;
import top.csituka.youzaiworldcore.client.render.YzuiPalette;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 复用原版快照获取当前矩阵和嵌套裁切，直接提交几何时只叠乘一次页面透明度。 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class YzuiShapeMixin implements RoundedRect.Canvas, YzuiWave.Canvas, YzuiLoadingIndicator.Canvas, YzuiPageWindow.Canvas {
    @Shadow @Final private GuiRenderState guiRenderState;

    @Shadow
    private ActiveTextCollector.Parameters createDefaultTextParameters(float opacity) {
        throw new AssertionError();
    }

    @Override
    public void youzaiworldcore$pageBoundary(boolean begin, int fade, int top, int bottom) {
        YzuiPageLayer.boundary(guiRenderState, createDefaultTextParameters(1f), begin, fade, top, bottom);
    }

    @Override
    public void youzaiworldcore$shape(float cx, float cy, float width, float height,
            float topLeft, float topRight, float bottomLeft, float bottomRight,
            float stroke, float angle, int color, RoundedRect.Texture texture) {
        YzuiShape.submit(guiRenderState, createDefaultTextParameters(1f), cx, cy, width, height,
                topLeft, topRight, bottomLeft, bottomRight, stroke, angle, GuiAnimationController.fadeColor(color), texture);
    }

    @Override
    public void youzaiworldcore$loadingIndicator(int cx, int cy, LoadingIndicator.Frame frame, int color) {
        YzuiLoadingIndicator.submit(guiRenderState, createDefaultTextParameters(1f), cx, cy, frame, color);
    }

    @Override
    public void youzaiworldcore$wave(float x, float cy, LoadingProgress.Frame frame, int color) {
        YzuiWave.submit(guiRenderState, createDefaultTextParameters(1f), x, cy, frame, GuiAnimationController.fadeColor(color));
    }

    /** 堆叠数贴在物品右下角，白色图标上也能读清无阴影数字。 */
    @SuppressWarnings("null")
    @WrapOperation(method = "itemCount", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"))
    private void youzaiworldcore$count(GuiGraphicsExtractor g, Font font, String label, int x, int y, int color,
            boolean shadow, Operation<Void> original) {
        if (!YzuiTheme.styleContent() || label.isEmpty()) {
            original.call(g, font, label, x, y, color, shadow);
            return;
        }
        int width = font.width(label);
        g.pose().pushMatrix();
        try {
            g.pose().translate(x + width - 1, y + 0.5f);
            g.pose().scale(0.78f, 0.78f);
            RoundedRect.fill(g, -width - 1, -1, width + 2, font.lineHeight + 1, 3,
                    YzuiTheme.alpha(YzuiPalette.DARK.surface(), 0.82f));
            original.call(g, font, label, -width, 0, color, false);
        } finally {
            g.pose().popMatrix();
        }
    }
}
