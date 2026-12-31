package top.csituka.youzaiworldcore.client.render;

/** 启动窗口和资源重载共用的 MD3 Expressive 进度模型。每个窗口各自保存动画，不访问游戏资源。 */
public final class LoadingProgress {
    private static final double OMEGA = Math.sqrt(50);
    private long lastTime;
    private double position, velocity;
    private float target;

    /** 资源准备和应用时任务总数可能增长；保留已显示的进度，直到原版开始淡出才填满。 */
    public float resources(float progress, boolean complete) {
        if (complete) return 1f;
        float part = Float.isFinite(progress) ? Math.clamp(progress, 0f, 1f) : 0;
        return Math.max(target, Math.min(0.99f, part));
    }

    /** 按真实时间推进临界阻尼弹簧。阶段重置、加载完成和关闭动画时立即对齐真实进度。 */
    public Frame sample(float progress, float width, boolean animated, long now) {
        float next = Float.isFinite(progress) ? Math.clamp(progress, 0f, 1f) : 0;
        if (!animated || lastTime == 0 || next < target || next == 1 || next == 0) {
            position = next;
            velocity = 0;
        } else {
            double dt = Math.max(0, now - lastTime) / 1_000_000_000d;
            double delta = position - next, impulse = velocity + OMEGA * delta;
            double decay = Math.exp(-OMEGA * dt);
            position = Math.clamp(next + (delta + impulse * dt) * decay, position, (double) next);
            velocity = (velocity - OMEGA * impulse * dt) * decay;
        }
        lastTime = now;
        target = next;
        return frame((float) position, width, animated, now);
    }

    /** 播放和拖动时直接使用当前进度，波形、端帽和终点与加载遮罩共用。 */
    public static Frame frame(float fraction, float width, boolean animated, long now) {
        float end = Math.clamp(fraction, 0, 1) * width;
        float track = Math.min(width, end + Math.min(2, end));
        float amplitude = animated ? 1.5f * Math.clamp(Math.min(end, width - end) / 12, 0, 1) : 0;
        float phase = (now % 1_000_000_000L) / 1_000_000_000f;
        return new Frame(end, track, Math.clamp(width - track, 0, 2), amplitude, phase);
    }

    /** 以 GUI 单位表示，Swing 绘制时放大两倍。近两端平滑收束，端帽始终落在水平中线上。 */
    public record Frame(float end, float track, float stop, float amplitude, float phase) {
        public float wave(float x) {
            float ramp = Math.clamp(Math.min(x - 1, end - 1 - x) / 5, 0, 1);
            return amplitude * ramp * ramp * (3 - 2 * ramp) * (float) Math.sin(2 * Math.PI * (x / 20 - phase));
        }
    }
}
