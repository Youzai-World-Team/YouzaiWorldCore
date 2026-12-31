package top.csituka.youzaiworldcore.client.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 启动窗口与游戏共用的几何加载动画。轮廓只在首次使用时计算，不需要游戏纹理或字体。 */
public final class LoadingIndicator {
    private static final long STEP = 650_000_000L;
    private static final int SEGMENTS = 36;
    private static final int SUBDIVISIONS = 4;
    public static final int POINTS = SEGMENTS * SUBDIVISIONS;

    // 对应 picpony-front 的柔和星芒、九瓣饼干、五边形、胶囊、太阳、四瓣饼干和椭圆。
    private static final float[][] SHAPES = {
            polygon(20, 0.68, 0.16, 0.16, 0),
            polygon(18, 0.85, 0.42, 0.05, -Math.PI / 2),
            polygon(5, 1, 0.44, 0.44, -Math.PI / 2),
            pill(),
            polygon(16, 0.72, 0.24, 0.08, 0),
            polygon(8, 0.56, 0.46, 0.14, Math.PI / 4),
            oval()
    };

    private LoadingIndicator() {}

    /** 每步匀速旋转 50°，叠加与轮廓形变同步的 90° 弹簧旋转。 */
    public static Frame sample(long elapsedNanos) {
        long time = Math.max(0, elapsedNanos);
        long step = time / STEP;
        double fraction = (time % STEP) / (double) STEP;
        double t = (time % STEP) * 1e-9 * Math.sqrt(200);
        double morph = 1 - Math.exp(-0.6 * t) * (Math.cos(0.8 * t) + 0.75 * Math.sin(0.8 * t));
        double degrees = (step % 18 * 140 + 50 * fraction + 90 * morph) % 360;
        return new Frame((int) (step % SHAPES.length), (float) morph, (float) Math.toRadians(degrees));
    }

    /** 以原点为中心、半径为 1 的轮廓；坐标数组仅在内部共享，提交后可跨线程读取。 */
    public record Frame(int shape, float morph, float radians) {
        public float x(int i) { return coordinate(2 * i); }
        public float y(int i) { return coordinate(2 * i + 1); }

        private float coordinate(int offset) {
            float a = SHAPES[shape][offset], b = SHAPES[(shape + 1) % SHAPES.length][offset];
            return a + (b - a) * morph;
        }
    }

    // ===== 一次性生成与前端相同的圆角和曲线采样点 =====
    private record Point(double x, double y) {
        static Point polar(double radius, double angle) {
            return new Point(radius * Math.cos(angle), radius * Math.sin(angle));
        }
        Point add(Point p) { return new Point(x + p.x, y + p.y); }
        Point sub(Point p) { return new Point(x - p.x, y - p.y); }
        Point scale(double k) { return new Point(x * k, y * k); }
        double length() { return Math.hypot(x, y); }
        Point unit() { return scale(1 / length()); }
        double angle() { return Math.atan2(y, x); }
        Point tilt() { return new Point((x + y) * Math.sqrt(0.5), (y - x) * Math.sqrt(0.5)); }
    }

    private static float[] polygon(int count, double inner, double outerRadius, double innerRadius, double rotation) {
        Point[] vertices = new Point[count];
        for (int i = 0; i < count; i++)
            vertices[i] = Point.polar(i % 2 == 0 ? 1 : inner, rotation + i * Math.TAU / count);
        var samples = new ArrayList<Point>();
        for (int i = 0; i < count; i++) {
            Point p = vertices[i];
            Point before = vertices[(i + count - 1) % count].sub(p), after = vertices[(i + 1) % count].sub(p);
            Point a = before.unit(), b = after.unit();
            double half = Math.acos(Math.clamp(a.x * b.x + a.y * b.y, -1, 1)) / 2;
            double rounding = i % 2 == 0 ? outerRadius : innerRadius;
            double cut = Math.min(rounding / Math.tan(half), 0.49 * Math.min(before.length(), after.length()));
            double radius = cut * Math.tan(half);
            Point center = p.add(a.add(b).unit().scale(radius / Math.sin(half)));
            Point start = p.add(a.scale(cut)), end = p.add(b.scale(cut));
            double angle = start.sub(center).angle();
            double sweep = Math.IEEEremainder(end.sub(center).angle() - angle, Math.TAU);
            if (!samples.isEmpty()) line(samples, start);
            for (int j = 0; j < 20; j++)
                samples.add(center.add(Point.polar(radius, angle + sweep * j / 20)));
            samples.add(end);
        }
        line(samples, samples.getFirst());
        return contour(samples);
    }

    private static void line(List<Point> samples, Point end) {
        Point start = samples.getLast(), delta = end.sub(start);
        for (int i = 1; i < 10; i++) samples.add(start.add(delta.scale(i / 10.0)));
    }

    private static float[] pill() {
        var points = new ArrayList<Point>();
        for (int side : new int[]{1, -1}) {
            for (int i = 0; i < 48; i++) {
                double a = Math.PI * i / 48 - Math.PI / 2;
                points.add(new Point(0.34 + 0.66 * Math.cos(a), 0.66 * Math.sin(a)).scale(side).tilt());
            }
            for (int i = 0; i < 16; i++)
                points.add(new Point(0.34 - 0.68 * i / 16, 0.66).scale(side).tilt());
        }
        return contour(points);
    }

    private static float[] oval() {
        var points = new ArrayList<Point>();
        for (int i = 0; i < 160; i++) {
            double a = Math.TAU * i / 160;
            points.add(new Point(Math.cos(a), 0.68 * Math.sin(a)).tilt());
        }
        return contour(points);
    }

    // 从正右侧出发，按弧长均分为 36 段三次曲线。曲线求值与线性插值可交换，
    // 因而可先把各关键帧细分，绘制时无需重复构建贝塞尔曲线。
    private static float[] contour(List<Point> points) {
        var xs = points.stream().mapToDouble(Point::x).summaryStatistics();
        var ys = points.stream().mapToDouble(Point::y).summaryStatistics();
        Point center = new Point((xs.getMin() + xs.getMax()) / 2, (ys.getMin() + ys.getMax()) / 2);
        points.replaceAll(p -> p.sub(center));
        int first = 0;
        double max = 0;
        for (int i = 0; i < points.size(); i++) {
            Point p = points.get(i);
            max = Math.max(max, p.length());
            if (Math.abs(p.angle()) < Math.abs(points.get(first).angle())) first = i;
        }
        Collections.rotate(points, -first);
        points.add(points.getFirst());
        double[] lengths = new double[points.size()];
        for (int i = 1; i < lengths.length; i++)
            lengths[i] = lengths[i - 1] + points.get(i).sub(points.get(i - 1)).length();
        double step = lengths[lengths.length - 1] / SEGMENTS;
        Point[] knots = new Point[SEGMENTS], tangents = new Point[SEGMENTS];
        for (int i = 0; i < SEGMENTS; i++) {
            knots[i] = at(points, lengths, i * step);
            Point before = at(points, lengths, (i - 0.08) * step);
            tangents[i] = at(points, lengths, (i + 0.08) * step).sub(before).unit().scale(step);
        }
        float[] result = new float[2 * POINTS];
        double scale = 0.904 / max;
        for (int i = 0; i < POINTS; i++) {
            int a = i / SUBDIVISIONS, b = (a + 1) % SEGMENTS;
            double t = (i % SUBDIVISIONS) / (double) SUBDIVISIONS, s = 1 - t;
            Point p = knots[a].scale(s * s * (1 + 2 * t)).add(knots[b].scale(t * t * (1 + 2 * s)))
                    .add(tangents[a].scale(t * s * s)).sub(tangents[b].scale(s * t * t));
            result[2 * i] = (float) (p.x * scale);
            result[2 * i + 1] = (float) (p.y * scale);
        }
        return result;
    }

    private static Point at(List<Point> points, double[] lengths, double distance) {
        if (distance < 0) distance += lengths[lengths.length - 1];
        int i = 1;
        while (lengths[i] < distance) i++;
        Point start = points.get(i - 1);
        double t = (distance - lengths[i - 1]) / (lengths[i] - lengths[i - 1]);
        return start.add(points.get(i).sub(start).scale(t));
    }
}
