package top.csituka.youzaiworldcore.client.chat;

import top.csituka.youzaiworldcore.client.animation.YzuiSpring;

/** 补全浮层的可逆淡入淡出。候选内容变化不重启动画，失焦时从最后显示帧收起。 */
public final class ChatCompletionMotion {
    private long started;
    private boolean showing;
    private float from, opacity;

    /** 使用同一帧时间采样候选与用法说明，静态模式直接抵达终点。 */
    public float sample(boolean visible, boolean animated, long nowNanos) {
        float target = visible ? 1f : 0f;
        if (visible != showing || !animated) {
            showing = visible;
            started = nowNanos;
            from = animated ? opacity : target;
        }
        if (from == target) return opacity = target;
        var curve = visible ? YzuiSpring.DEFAULT_EFFECTS : YzuiSpring.FAST_EFFECTS;
        float amount = curve.progress((nowNanos - started) / 1_000_000_000.0);
        opacity = from + (target - from) * amount;
        if (amount == 1f) from = opacity = target;
        return opacity;
    }
}
