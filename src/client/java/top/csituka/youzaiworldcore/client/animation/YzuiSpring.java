package top.csituka.youzaiworldcore.client.animation;

/** 与 picpony-front 共用的单位质量弹簧。空间曲线允许回弹，透明度曲线使用临界阻尼。 */
public enum YzuiSpring {
    FAST_SPATIAL(0.6, 800, 0.348),
    DEFAULT_SPATIAL(0.8, 380, 0.412),
    SLOW_SPATIAL(0.8, 200, 0.569),
    FAST_EFFECTS(1, 3800, 0.138),
    DEFAULT_EFFECTS(1, 1600, 0.212),
    SLOW_EFFECTS(1, 800, 0.300);

    private final double decay, phase, duration, end;

    YzuiSpring(double damping, double stiffness, double duration) {
        decay = damping * Math.sqrt(stiffness);
        phase = Math.sqrt(stiffness * (1 - damping * damping));
        this.duration = duration;
        end = response(duration, 0);
    }

    /** 从静止到落稳的时长，单位为秒。 */
    public double duration() { return duration; }

    /** 在指定时长精确到达终点，允许调用者用负时间延迟一层内容。 */
    public float progress(double seconds) {
        return seconds <= 0 ? 0 : seconds >= duration ? 1 : (float) (response(seconds, 0) / end);
    }

    /** 选择列表快速折返时保留初速度，由列表单独归一化终值。 */
    double response(double t, double velocity) {
        double remaining = phase == 0 ? 1 + (decay - velocity) * t
                : Math.cos(phase * t) + (decay - velocity) / phase * Math.sin(phase * t);
        return 1 - Math.exp(-decay * t) * remaining;
    }
}
