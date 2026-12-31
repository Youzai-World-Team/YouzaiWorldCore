package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * YZUI 共用几何图形。布局仍使用屏幕坐标，弧线、笔画和贴图圆角统一交由 GUI 渲染器采样。
 * 面板与输入控件使用相同的外沿，半透明描边只覆盖边缘。
 */
public final class RoundedRect {
    private RoundedRect() {
    }

    /** 由客户端提取器实现，保存提交时的矩阵、裁切和透明度。 */
    public interface Canvas {
        /** 坐标为图形中心，角度为弧度。描边宽度为零时填充，纹理使用局部坐标映射。 */
        default void youzaiworldcore$shape(float cx, float cy, float width, float height, float topRadius,
                float bottomRadius, float stroke, float angle, int color, Texture texture) {
            youzaiworldcore$shape(cx, cy, width, height, topRadius, topRadius, bottomRadius, bottomRadius,
                    stroke, angle, color, texture);
        }

        /** 网格四角按左上、右上、左下、右下排列，同一轮廓也用于焦点和涟漪。 */
        void youzaiworldcore$shape(float cx, float cy, float width, float height,
                float topLeft, float topRight, float bottomLeft, float bottomRight,
                float stroke, float angle, int color, Texture texture);
    }

    /** 图形中心及两个局部坐标轴对应的纹理坐标，允许旋转地形而保持圆形视口不动。 */
    public record Texture(Identifier id, float centerU, float centerV, float ux, float uy, float vx, float vy) {
        public float u(float x, float y) { return centerU + ux * x + uy * y; }
        public float v(float x, float y) { return centerV + vx * x + vy * y; }
    }

    /** 按指定圆角填充，零半径使用矩形。 */
    public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0)
            return;
        if (radius > 0 && (Object) g instanceof Canvas canvas) {
            canvas.youzaiworldcore$shape(x + w * 0.5f, y + h * 0.5f, w, h, radius, radius, 0, 0, color, null);
        } else {
            g.fill(x, y, x + w, y + h, color);
        }
    }

    /** 窄进度段的圆角随长度收缩，越过直径时轮廓保持连续。 */
    public static void fillOrSquare(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        fill(g, x, y, w, h, radius, color);
    }

    /** 轮廓向内绘制；物理线宽至少一个屏幕像素。 */
    public static void stroke(GuiGraphicsExtractor g, int x, int y, int w, int h,
            int radius, float width, int color) {
        if (w < 2 || h < 2 || width <= 0 || (color >>> 24) == 0)
            return;
        if ((Object) g instanceof Canvas canvas && radius > 0) {
            canvas.youzaiworldcore$shape(x + w * 0.5f, y + h * 0.5f, w, h, radius, radius, width, 0, color, null);
        } else {
            g.fill(x, y, x + w, y + 1, color);
            g.fill(x, y + h - 1, x + w, y + h, color);
            g.fill(x, y + 1, x + 1, y + h - 1, color);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
        }
    }

    /** 浮点控件轮廓。上下圆角可独立设置，弹窗与锚点相接时不需要叠加色块。 */
    public static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h,
            float topRadius, float bottomRadius, float stroke, int color) {
        panel(g, x, y, w, h, topRadius, topRadius, bottomRadius, bottomRadius, stroke, color);
    }

    /** 四角独立的分组背景，避免多块半透明图形拼接时的重叠与缝隙。 */
    public static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h,
            float topLeft, float topRight, float bottomLeft, float bottomRight, float stroke, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0)
            return;
        if ((Object) g instanceof Canvas canvas) {
            canvas.youzaiworldcore$shape(x + w * 0.5f, y + h * 0.5f, w, h,
                    topLeft, topRight, bottomLeft, bottomRight, stroke, 0, color, null);
        } else if (stroke > 0) {
            stroke(g, Math.round(x), Math.round(y), Math.round(w), Math.round(h), 0, stroke, color);
        } else {
            g.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), color);
        }
    }

    /** 横向轨道两端使用独立圆角，旋转局部轮廓以复用面板的上下圆角与抗锯齿。 */
    public static void track(GuiGraphicsExtractor g, float left, float right, float cy, float height,
            float leftRadius, float rightRadius, int color) {
        if (right <= left || height <= 0 || (color >>> 24) == 0)
            return;
        if ((Object) g instanceof Canvas canvas) {
            canvas.youzaiworldcore$shape((left + right) * 0.5f, cy, height, right - left, rightRadius, leftRadius,
                    0, (float) (Math.PI * 0.5), color, null);
        } else {
            panel(g, left, cy - height * 0.5f, right - left, height, 0, 0, 0, color);
        }
    }

    /** 滑块与轨道按浮点位置绘制，保留动画的亚像素位移。 */
    public static void pill(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        float r = Math.min(w, h) * 0.5f;
        panel(g, x, y, w, h, r, r, 0, color);
    }

    /** 圆头线段，两个端点都位于笔画的中心线上。 */
    public static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1,
            float thickness, int color) {
        if (thickness <= 0 || (color >>> 24) == 0)
            return;
        if ((Object) g instanceof Canvas canvas) {
            float dx = x1 - x0, dy = y1 - y0;
            canvas.youzaiworldcore$shape((x0 + x1) * 0.5f, (y0 + y1) * 0.5f,
                    (float) Math.hypot(dx, dy) + thickness, thickness, thickness * 0.5f, thickness * 0.5f,
                    0, (float) Math.atan2(dy, dx), color, null);
        } else {
            g.fill((int) Math.min(x0, x1), (int) Math.min(y0, y1),
                    (int) Math.max(x0, x1) + 1, (int) Math.max(y0, y1) + 1, color);
        }
    }

    /** 兼容已有传入独立内外半径的控件。 */
    public static void fillWithBorder(GuiGraphicsExtractor g, int x, int y, int w, int h,
            int outerRadius, int innerRadius, int borderColor, int fillColor) {
        fill(g, x, y, w, h, outerRadius, fillColor);
        stroke(g, x, y, w, h, outerRadius, Math.max(1, outerRadius - innerRadius), borderColor);
    }

    /** 整图居中等比覆盖，纹理坐标和抗锯齿轮廓由同一份几何生成。 */
    @SuppressWarnings("null")
    public static void texture(GuiGraphicsExtractor g, Identifier texture,
            int x, int y, int w, int h, int radius, int imageWidth, int imageHeight, int tint) {
        if (w <= 0 || h <= 0 || imageWidth <= 0 || imageHeight <= 0 || (tint >>> 24) == 0)
            return;
        double scale = Math.max(w / (double) imageWidth, h / (double) imageHeight);
        int tw = Math.max(w, (int) Math.ceil(imageWidth * scale));
        int th = Math.max(h, (int) Math.ceil(imageHeight * scale));
        if (radius > 0 && (Object) g instanceof Canvas canvas) {
            canvas.youzaiworldcore$shape(x + w * 0.5f, y + h * 0.5f, w, h, radius, radius, 0, 0, tint,
                    new Texture(texture, 0.5f, 0.5f, 1f / tw, 0, 0, 1f / th));
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, (tw - w) / 2f, (th - h) / 2f, w, h, tw, th, tint);
        }
    }

    /** 按固定的视口一次绘制地图，圆角与地形使用同一条抗锯齿边缘。 */
    public static void projectedTexture(GuiGraphicsExtractor g, Texture texture,
            int x, int y, int w, int h, int radius, int tint) {
        ((Canvas) (Object) g).youzaiworldcore$shape(x + w * 0.5f, y + h * 0.5f, w, h,
                radius, radius, 0, 0, tint, texture);
    }
}
