package top.csituka.youzaiworldcore.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** 加载波纹一次提交连续的色带和抗锯齿边缘，淡出期间相邻段不会重复叠色。 */
@SuppressWarnings("null")
public record YzuiWave(Matrix3x2fc pose, LoadingProgress.Frame frame, int color, float pixel,
        ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
    /** 资源加载时字体和模组纹理尚不可用，直接由原版 GUI 提取器提交。 */
    public interface Canvas {
        void youzaiworldcore$wave(float x, float cy, LoadingProgress.Frame frame, int color);
    }

    /** 保存当前变换、裁剪区和不可变动画帧。 */
    public static void submit(GuiRenderState state, ActiveTextCollector.Parameters parameters,
            float x, float cy, LoadingProgress.Frame frame, int color) {
        var pose = new Matrix3x2f(parameters.pose()).translate(x, cy);
        float pixel = 1f / Minecraft.getInstance().getWindow().getGuiScale();
        float half = frame.end() / 2;
        var bounds = YzuiShape.bounds(new Matrix3x2f(pose).translate(half, 0), half + pixel,
                frame.amplitude() + 1 + pixel, parameters.scissor());
        if (bounds != null)
            state.addGuiElement(new YzuiWave(pose, frame, color, pixel, parameters.scissor(), bounds));
    }

    @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
    @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }

    @Override
    public void buildVertices(VertexConsumer out) {
        // 两个半圆端帽各分四段。主体每 GUI 单位采样一次，复用前一截面的顶点位置。
        int segments = (int) Math.ceil(frame.end() - 2);
        float x = 0, y = 0, radius = 0;
        int clear = color & 0xFFFFFF;
        for (int i = -3; i <= segments + 4; i++) {
            boolean cap = i < 0 || i > segments;
            double angle = (i < 0 ? i : i - segments) * Math.PI / 8;
            float nx = cap ? (i < 0 ? 1 : frame.end() - 1) + (float) Math.sin(angle)
                    : 1 + i * (frame.end() - 2) / segments;
            float ny = cap ? 0 : frame.wave(nx);
            float nr = cap ? Math.max(0, (float) Math.cos(angle)) : 1;
            float aa = Math.min(radius, pixel * 0.5f), nextAA = Math.min(nr, pixel * 0.5f);
            strip(out, x, nx, y - radius - aa, ny - nr - nextAA, y - radius + aa, ny - nr + nextAA, clear, color);
            strip(out, x, nx, y - radius + aa, ny - nr + nextAA, y + radius - aa, ny + nr - nextAA, color, color);
            strip(out, x, nx, y + radius - aa, ny + nr - nextAA, y + radius + aa, ny + nr + nextAA, color, clear);
            x = nx;
            y = ny;
            radius = nr;
        }
    }

    private void strip(VertexConsumer out, float x, float right, float top, float topRight,
            float bottom, float bottomRight, int a, int b) {
        out.addVertexWith2DPose(pose, x, top).setColor(a);
        out.addVertexWith2DPose(pose, x, bottom).setColor(b);
        out.addVertexWith2DPose(pose, right, bottomRight).setColor(b);
        out.addVertexWith2DPose(pose, right, topRight).setColor(a);
    }
}
