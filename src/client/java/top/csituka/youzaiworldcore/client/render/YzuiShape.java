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

/**
 * 一次提交一个完整图形。沿轮廓向两侧各延伸半个物理像素，交给 GPU 插值透明度。
 * 实心区域、描边与抗锯齿边缘共用顶点，半透明表面不会因重叠三角形出现接缝。
 */
@SuppressWarnings("null")
public record YzuiShape(Matrix3x2fc pose, float halfWidth, float halfHeight,
        float topLeft, float topRight, float bottomLeft, float bottomRight,
        float stroke, float pixel, int color, RoundedRect.Texture texture,
        TextureSetup textureSetup, ScreenRectangle scissorArea, ScreenRectangle bounds)
        implements GuiElementRenderState {

    private static final int MAX_STEPS = 32;
    private static final Point[][] CONTOURS = contours();

    /** 同原版文字一样，提取时保存变换与裁切快照，后续矩阵出栈不会改变已提交的图形。 */
    public static void submit(GuiRenderState state, ActiveTextCollector.Parameters parameters,
            float cx, float cy, float width, float height,
            float topLeft, float topRight, float bottomLeft, float bottomRight,
            float stroke, float angle, int color, RoundedRect.Texture texture) {
        if ((color >>> 24) == 0 || width <= 0 || height <= 0)
            return;
        var pose = new Matrix3x2f(parameters.pose()).translate(cx, cy);
        if (angle != 0)
            pose.rotate(angle);
        var client = Minecraft.getInstance();
        float scale = (float) Math.sqrt(Math.abs(pose.determinant())) * client.getWindow().getGuiScale();
        if (!(scale > 0) || !Float.isFinite(scale))
            return;
        float pixel = 1f / scale;
        float hw = width * 0.5f, hh = height * 0.5f;
        float limit = Math.min(hw, hh);
        float line = stroke > 0 ? Math.max(stroke, pixel) : 0;
        if (line >= limit)
            line = 0;
        var clip = parameters.scissor();
        var bounds = bounds(pose, hw + pixel * 0.5f, hh + pixel * 0.5f, clip);
        if (bounds == null)
            return;
        TextureSetup setup = TextureSetup.noTexture();
        if (texture != null) {
            var image = client.getTextureManager().getTexture(texture.id());
            setup = TextureSetup.singleTexture(image.getTextureView(), image.getSampler());
        }
        state.addGuiElement(new YzuiShape(pose, hw, hh,
                Math.clamp(topLeft, 0f, limit), Math.clamp(topRight, 0f, limit),
                Math.clamp(bottomLeft, 0f, limit), Math.clamp(bottomRight, 0f, limit), line,
                Math.min(pixel, 2 * limit), color, texture, setup, clip, bounds));
    }

    /** 变换四角的包围盒向外取整，避免旋转图标和缩放中的细线被 GUI 分层器漏掉。 */
    static ScreenRectangle bounds(Matrix3x2fc m, float hw, float hh, ScreenRectangle clip) {
        float ex = Math.abs(m.m00()) * hw + Math.abs(m.m10()) * hh;
        float ey = Math.abs(m.m01()) * hw + Math.abs(m.m11()) * hh;
        int left = (int) Math.floor(m.m20() - ex), top = (int) Math.floor(m.m21() - ey);
        var area = new ScreenRectangle(left, top, (int) Math.ceil(m.m20() + ex) - left,
                (int) Math.ceil(m.m21() + ey) - top);
        return clip == null ? area : area.intersection(clip);
    }

    @Override
    public RenderPipeline pipeline() {
        return texture == null ? RenderPipelines.GUI : RenderPipelines.GUI_TEXTURED;
    }

    @Override
    public void buildVertices(VertexConsumer out) {
        // 弧线细分随屏幕半径增长，四分之一圆的弦高误差约 0.15 个物理像素。
        float radius = Math.max(Math.max(topLeft, topRight), Math.max(bottomLeft, bottomRight));
        int steps = Math.clamp((int) Math.ceil(1.5 * Math.sqrt(radius / pixel)), 2, MAX_STEPS);
        Point[] points = CONTOURS[steps];
        int clear = color & 0xFFFFFF;
        float aa = pixel * 0.5f;
        band(out, points, -aa, aa, clear, color);
        if (stroke == 0) {
            band(out, points, aa, Math.max(halfWidth, halfHeight), color, color);
        } else {
            if (stroke > pixel)
                band(out, points, aa, stroke - aa, color, color);
            band(out, points, stroke - aa, stroke + aa, color, clear);
        }
    }

    private void band(VertexConsumer out, Point[] points, float outer, float inner, int from, int to) {
        Point previous = points[points.length - 1];
        for (Point point : points) {
            vertex(out, previous, outer, from);
            vertex(out, point, outer, from);
            vertex(out, point, inner, to);
            vertex(out, previous, inner, to);
            previous = point;
        }
    }

    private void vertex(VertexConsumer out, Point point, float inset, int tint) {
        float radius = point.sy < 0 ? (point.sx < 0 ? topLeft : topRight) : (point.sx < 0 ? bottomLeft : bottomRight);
        float r = Math.max(0, radius - inset);
        float x = point.sx * Math.max(0, halfWidth - inset - r) + point.nx * r;
        float y = point.sy * Math.max(0, halfHeight - inset - r) + point.ny * r;
        out.addVertexWith2DPose(pose, x, y);
        if (texture != null)
            out.setUv(texture.u(x, y), texture.v(x, y));
        out.setColor(tint);
    }

    /** 四角中心所在象限与圆弧单位向量，按原版 GUI 四边形的绕序预先计算。 */
    private record Point(int sx, int sy, float nx, float ny) {}

    private static Point[][] contours() {
        Point[][] result = new Point[MAX_STEPS + 1][];
        for (int n = 2; n <= MAX_STEPS; n++) {
            Point[] points = new Point[4 * (n + 1)];
            for (int i = 0; i <= n; i++) {
                double angle = Math.PI * 0.5 * i / n;
                float x = (float) Math.sin(angle), y = (float) Math.cos(angle);
                points[i] = new Point(-1, -1, -x, -y);
                points[n + 1 + i] = new Point(-1, 1, -y, x);
                points[2 * (n + 1) + i] = new Point(1, 1, x, y);
                points[3 * (n + 1) + i] = new Point(1, -1, y, -x);
            }
            result[n] = points;
        }
        return result;
    }
}
