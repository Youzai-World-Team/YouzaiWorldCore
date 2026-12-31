package top.csituka.youzaiworldcore.client.render;

import java.nio.ByteBuffer;

/** 在字形入图集时按灰度覆盖率生成圆形外轮廓。原图和描边都由字体系统随资源重载释放。 */
public final class YzuiGlyphOutline {
    private static final float RADIUS = 0.7f;

    private YzuiGlyphOutline() {}

    /** 每次烘焙都有独立的位图，只有描边图集中的 TrueType 位图需要扩边。 */
    public interface Source {
        /** 在图集分配位置之前设置四边留白，单位为采样像素。 */
        void youzaiworldcore$outline(int padding);
    }

    /** 最外围保留一个透明采样点，避免线性过滤读到相邻字形。 */
    public static int padding(float oversample) {
        return (int) Math.ceil(RADIUS * oversample) + 1;
    }

    /** 从原字形向外取圆形邻域的最大覆盖率。灰度边缘补偿最后一个像素，重叠笔画不会累加透明度。 */
    public static void render(ByteBuffer source, int width, int height, float oversample, ByteBuffer target) {
        int pad = padding(oversample), stride = width + 2 * pad;
        float radius = RADIUS * oversample;
        // 只在圆的最外一圈做线性过渡，极淡的笔画不会被放大成实心色块。
        int extent = pad - 1, diameter = 2 * extent + 1;
        int[] weights = new int[diameter * diameter];
        for (int dy = -extent, i = 0; dy <= extent; dy++) {
            for (int dx = -extent; dx <= extent; dx++)
                weights[i++] = (int) Math.round(Math.clamp(radius + 1 - Math.hypot(dx, dy), 0, 1) * 255);
        }
        for (int y = 0; y < height + 2 * pad; y++) {
            for (int x = 0; x < stride; x++) {
                int sx = x - pad, sy = y - pad;
                int ink = sx >= 0 && sy >= 0 && sx < width && sy < height ? source.get(sy * width + sx) & 255 : 0;
                int coverage = ink;
                int lastRow = Math.min(height - 1, sy + extent), lastCol = Math.min(width - 1, sx + extent);
                for (int row = Math.max(0, sy - extent); row <= lastRow && coverage < 255; row++) {
                    int offset = (row - sy + extent) * diameter + extent - sx;
                    for (int col = Math.max(0, sx - extent); col <= lastCol; col++) {
                        int sample = source.get(row * width + col) & 255;
                        if (sample > coverage) coverage = Math.max(coverage, (sample * weights[offset + col] + 127) / 255);
                    }
                }
                // 正文随后覆盖该层，按合成后的目标覆盖率反求边缘灰度，避免半透明笔画周围出现细缝。
                int edge = ink == 255 ? 0 : ((coverage - ink) * 255 + (255 - ink) / 2) / (255 - ink);
                target.put(y * stride + x, (byte) edge);
            }
        }
    }
}
