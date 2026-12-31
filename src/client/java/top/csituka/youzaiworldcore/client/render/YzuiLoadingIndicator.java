package top.csituka.youzaiworldcore.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;

/** 左下角的几何加载提示。相邻等待页面共用时钟，图形与右侧文字使用相同的前景色。 */
@SuppressWarnings("null")
public record YzuiLoadingIndicator(Matrix3x2fc pose, LoadingIndicator.Frame frame, int color, float pixel,
        ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
    private static final int MARGIN = 16;
    public static final int RADIUS = 10, TEXT_OFFSET = 2 * RADIUS + 12;
    public static final int TEXT_X = MARGIN + TEXT_OFFSET;
    private static final long START = System.nanoTime();

    /** 由 GUI 提取器保留当前矩阵和裁剪区。 */
    public interface Canvas {
        void youzaiworldcore$loadingIndicator(int cx, int cy, LoadingIndicator.Frame frame, int color);
    }

    /** 绘制指示器并返回状态文字的垂直中心。 */
    public static int draw(GuiGraphicsExtractor graphics) {
        int cy = graphics.guiHeight() - MARGIN - RADIUS;
        draw(graphics, MARGIN + RADIUS, cy, 0xFFFFFFFF, !GuiAnimationController.prefersStaticVisuals());
        return cy;
    }

    /** 局部等待区沿用世界加载的轮廓、转速和时钟，关闭界面动画时显示静态首帧。 */
    public static void draw(GuiGraphicsExtractor graphics, int cx, int cy, int color) {
        draw(graphics, cx, cy, color, GuiAnimationController.isEnabled());
    }

    private static void draw(GuiGraphicsExtractor graphics, int cx, int cy, int color, boolean animated) {
        ((Canvas) (Object) graphics).youzaiworldcore$loadingIndicator(cx, cy,
                LoadingIndicator.sample(animated ? System.nanoTime() - START : 0), GuiAnimationController.fadeColor(color));
    }

    /** 完整轮廓一次提交，抗锯齿宽度按物理像素计算。 */
    public static void submit(GuiRenderState state, ActiveTextCollector.Parameters parameters,
            int cx, int cy, LoadingIndicator.Frame frame, int color) {
        if ((color >>> 24) == 0) return;
        var pose = new Matrix3x2f(parameters.pose()).translate(cx, cy);
        float scale = (float) Math.sqrt(Math.abs(pose.determinant())) * Minecraft.getInstance().getWindow().getGuiScale();
        if (!(scale > 0)) return;
        var bounds = YzuiShape.bounds(pose, RADIUS, RADIUS, parameters.scissor());
        if (bounds != null)
            state.addGuiElement(new YzuiLoadingIndicator(pose.rotate(frame.radians()), frame, color,
                    Math.min(1f, 1f / scale), parameters.scissor(), bounds));
    }

    @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
    @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }

    @Override
    public void buildVertices(VertexConsumer out) {
        // 按原版 GUI 绕序反向遍历。每个扇区与其透明边共用端点，凹角处不重叠。
        int clear = color & 0xFFFFFF;
        float x = frame.x(0), y = frame.y(0);
        float inner = RADIUS - 0.6f * pixel, outer = RADIUS + 0.6f * pixel;
        for (int i = LoadingIndicator.POINTS - 1; i >= 0; i--) {
            float nx = frame.x(i), ny = frame.y(i);
            out.addVertexWith2DPose(pose, x * outer, y * outer).setColor(clear);
            out.addVertexWith2DPose(pose, nx * outer, ny * outer).setColor(clear);
            out.addVertexWith2DPose(pose, nx * inner, ny * inner).setColor(color);
            out.addVertexWith2DPose(pose, x * inner, y * inner).setColor(color);
            out.addVertexWith2DPose(pose, x * inner, y * inner).setColor(color);
            out.addVertexWith2DPose(pose, nx * inner, ny * inner).setColor(color);
            out.addVertexWith2DPose(pose, 0, 0).setColor(color);
            out.addVertexWith2DPose(pose, 0, 0).setColor(color);
            x = nx;
            y = ny;
        }
    }
}
