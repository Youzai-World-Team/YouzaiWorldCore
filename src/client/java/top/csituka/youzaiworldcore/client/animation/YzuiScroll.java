package top.csituka.youzaiworldcore.client.animation;

/** 单个滚动区域的缓动。单位由调用方决定，命中使用上一帧已显示的位置。 */
public final class YzuiScroll {
    private static final long DURATION = 165_000_000L;
    private double start, position, target;
    private long started;

    /** 平滑滚动时叠加同向输入，反向时从屏幕上的位置立即折返。 */
    public void by(double delta, double max) {
        by(delta, max, System.nanoTime());
    }

    void by(double delta, double max, long now) {
        if (delta == 0 || !Double.isFinite(delta)) return;
        double base = delta * (target - position) < 0 ? position : target;
        double next = Math.clamp(base + delta, 0, Math.max(0, max));
        if (next == target) return;
        // 触控板可能在两帧之间连发事件，续滚沿用已经过去的时间，避免不断重启而停在原地。
        start = moving() && delta * (target - position) > 0 ? interpolate(now) : position;
        target = next;
        started = now;
        if (!GuiAnimationController.isEnabled()) jump(next);
    }

    /** 按整行停靠，反向时从当前行折返。 */
    public int rows(double wheel, int max) {
        if (wheel == 0) return (int) Math.round(target);
        double direction = -Math.signum(wheel);
        double base = direction * (target - position) < 0 ? position : target;
        double next = direction > 0 ? Math.floor(base) + 1 : Math.ceil(base) - 1;
        by(next - base, max);
        return (int) Math.round(target);
    }

    /** 每帧在排版前取一次；缩短列表时同步收紧目标与可见位置。 */
    public double sample(double max) {
        return sample(max, System.nanoTime());
    }

    double sample(double max, long now) {
        max = Math.max(0, max);
        if (position > max || target > max) {
            start = position = Math.min(position, max);
            started = now;
            target = Math.min(target, max);
        }
        if (moving()) position = GuiAnimationController.isEnabled() ? interpolate(now) : target;
        return position;
    }

    private double interpolate(long now) {
        double t = Math.clamp((double) (now - started) / DURATION, 0, 1);
        double left = 1 - t;
        return t == 1 ? target : target + (start - target) * left * left * left;
    }

    /** 拖动手柄、切换列表、定位键盘焦点时直接停止惯性。 */
    public void jump(double value) {
        start = position = target = Math.max(0, value);
    }

    /** 最近绘制的偏移量，读取时不推进时钟。 */
    public double position() { return position; }

    /** 当前是否还有未完成的滚动。 */
    public boolean moving() { return position != target; }

    /** 以行为单位保存位置的列表，绘制和命中都使用同一像素偏移。 */
    public int pixels(int step) { return (int) Math.round(position * step); }

    /** 将视口内的纵坐标转换为数据行号，保留顶部露出的半行。 */
    public int rowAt(double y, int step) { return (int) Math.floor((y + pixels(step)) / step); }

    /** 在原版控件检查悬停和排列子项之前推进滚动。 */
    public interface Area {
        void youzaiworldcore$advanceScroll();
    }
}
