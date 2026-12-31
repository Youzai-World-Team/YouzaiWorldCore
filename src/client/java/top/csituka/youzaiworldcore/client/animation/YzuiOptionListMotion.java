package top.csituka.youzaiworldcore.client.animation;

/** 选择列表共用一个可反向的弹簧位置，面板、行、箭头和接缝均从该位置取样。 */
public final class YzuiOptionListMotion {
    private long start;
    private double from, velocity, end = 1;
    private boolean opening;
    private float position;

    /** 每帧取样一次；中途反向时从上一帧看到的位置出发，限制极短行程的初速。 */
    public void sample(boolean open, boolean animated, int height, long now) {
        if (!animated) {
            opening = open;
            from = position = open ? 1 : 0;
            velocity = 0;
            return;
        }
        if (open != opening) {
            double age = (now - start) / 1e9;
            double speed = age <= 0 || age >= duration() ? 0 : (at(age + 0.0005) - at(age - 0.0005)) * 1000;
            from = position;
            opening = open;
            double distance = target() - from;
            velocity = Math.abs(distance * height) < 1 ? 0
                    : Math.clamp(speed * duration() / distance, -3, 6) / duration();
            end = spring().response(duration(), velocity);
            // 首次展开提前一帧，反转时则保持当前画面。
            start = now - (open && from == 0 ? 16_666_667L : 0);
        }
        if (from == target()) return;
        double time = (now - start) / 1e9;
        if (time >= duration()) {
            from = position = target();
        } else {
            position = (float) Math.max(0, at(Math.max(0, time)));
        }
    }

    private int target() { return opening ? 1 : 0; }
    private YzuiSpring spring() { return opening ? YzuiSpring.FAST_SPATIAL : YzuiSpring.DEFAULT_EFFECTS; }
    private double duration() { return spring().duration(); }
    private double at(double time) { return from + (target() - from) * spring().response(time, velocity) / end; }

    private float smooth() {
        float t = Math.min(1, position);
        return t * t * (3 - 2 * t);
    }

    /** 接缝率先变圆或收窄，箭头跟随面板轻微回弹。 */
    public float contact() { float t = 1 - Math.min(1, position); return 1 - t * t; }
    public float turn() { return (position + smooth()) / 2; }
    public float ink() { return (contact() + smooth()) / 2; }
    public int rowOffset(boolean upward) { return Math.round((upward ? 8 : -8) * (1 - position)); }

    /** 回弹最多多走 4 个 GUI 像素，长列表不会放大回弹距离。 */
    public float extent(int height) {
        float edge = turn() * height;
        float over = edge - height;
        return over <= 0 ? edge : height + (float) (over / Math.hypot(1, over / 4));
    }
}
