package top.csituka.youzaiworldcore.client.animation;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/** 设置、统计、进度、导览和音乐共用的翻页弹簧。旧页只保留绘制数据，不接收输入。 */
public final class YzuiPageMotion<T> {
    // picpony-front 的 PAGER_SPRING（临界阻尼、刚度 400）在 1/512 处收束。
    private static final int DURATION_MS = 424;
    private static final double RATE = 8.489;
    private static final double DECAY = Math.exp(-RATE);
    // 前端 64 px 的分带折合 32 个 GUI 单位。
    private static final int BAND = 32;
    private static final double LAG_MS = 15;

    private @Nullable T leaving;
    private int source, target, travel, height;
    private long start;
    private int elapsed;
    private double from, duration, launch, end;
    private double[] positions = new double[0];
    private double[] retention = new double[0];

    /** 整页翻动时所有内容共享一个位移，横向和纵向都无需按行计算延迟。 */
    public void startPage(int source, int target, int distance, T leaving, long now) {
        start(source, target, distance, 1, leaving, now);
    }

    /** 确认换页时启动。点回出发页会保留各行的当前位置，点第三页则从当前目标页重新出发。 */
    public void start(int source, int target, int distance, int height, T leaving, long now) {
        if (source < 0 || source == target || distance <= 0 || height <= 0 || !GuiAnimationController.isEnabled()) {
            finish();
            return;
        }
        int travel = Integer.compare(target, source) * distance;
        double slope = RATE / 2;
        if (sample(now) != null && source == this.target && target == this.source
                && travel == -this.travel && height == this.height) {
            double remaining = positions[0];
            if (remaining < 0.0001) {
                finish();
                return;
            }
            double t = elapsed / duration;
            double speed = (1 - from) * (launch + RATE * (RATE - launch) * t) * Math.exp(-RATE * t) / (end * duration);
            duration = DURATION_MS * Math.max(0.6, Math.sqrt(remaining));
            slope = Math.max(slope / DURATION_MS, speed) * duration / remaining;
            for (int i = 0; i < positions.length; i++)
                positions[i] = 1 - positions[i];
        } else {
            duration = DURATION_MS;
            positions = new double[Math.round(height / (float) BAND) + 1];
            retention = new double[positions.length];
            for (int i = 1; i < positions.length; i++)
                retention[i] = Math.exp(-1 / lag(i, height));
        }
        this.source = source;
        this.target = target;
        this.travel = travel;
        this.height = height;
        this.leaving = leaving;
        start = now;
        elapsed = 0;
        from = positions[0];
        // 将归一化初速换为弹簧参数，限制短距离掉头时的初速，防止越过终点。
        launch = slope * DECAY >= 1 ? RATE - 0.5
                : Math.min(RATE - 0.5, slope * (1 - (1 + RATE) * DECAY) / (1 - slope * DECAY));
        end = response(1);
    }

    private double response(double t) {
        return 1 - (1 + (RATE - launch) * t) * Math.exp(-RATE * t);
    }

    private static double lag(int band, int height) {
        return LAG_MS * Math.min(band * BAND, height) / height;
    }

    /** 每帧只推进一次。以毫秒为步长平滑每个高度带，使低帧率和中途折返时的滞后量一致。 */
    public @Nullable T sample(long now) {
        if (leaving == null)
            return null;
        long age = (now - start) / 1_000_000L;
        if (!GuiAnimationController.isEnabled() || age >= duration) {
            finish();
            return null;
        }
        while (elapsed < age) {
            double here = positions[0];
            double next = from + (1 - from) * response(++elapsed / duration) / end;
            positions[0] = next;
            for (int i = 1; i < positions.length; i++) {
                double behind = (next - here) * lag(i, height);
                positions[i] = next - behind + (positions[i] - here + behind) * retention[i];
            }
        }
        return leaving;
    }

    /** 以内容视口顶部为零点，同一高度的新旧内容始终相隔一个固定行程。 */
    public float offset(boolean departing, int top) {
        if (leaving == null)
            return 0;
        int band = Math.round(Math.clamp(top, 0, height) / (float) BAND);
        return (float) (travel * ((departing ? 0 : 1) - positions[band]));
    }

    /** 只平移当前内容块，外层视口裁剪与控件的实际命中坐标保持不动。 */
    public void draw(GuiGraphicsExtractor g, boolean departing, int top, Runnable draw) {
        translate(g, offset(departing, top), 0, draw);
    }

    /** 纵向整页使用同一弹簧位置，保持一行内的文字、按钮和裁剪边界对齐。 */
    public void drawVertical(GuiGraphicsExtractor g, boolean departing, Runnable draw) {
        translate(g, 0, offset(departing, 0), draw);
    }

    private static void translate(GuiGraphicsExtractor g, float x, float y, Runnable draw) {
        if (x == 0 && y == 0) {
            draw.run();
            return;
        }
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, y);
            draw.run();
        } finally {
            g.pose().popMatrix();
        }
    }

    /** 是否仍有旧页要绘制。 */
    public boolean active() {
        return leaving != null;
    }

    /** 在重排或操作目标页控件前立即就位，释放旧页引用。 */
    public void finish() {
        leaving = null;
    }
}
