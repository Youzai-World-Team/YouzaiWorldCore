package top.csituka.youzaiworldcore.client.animation;

/** 原版通知的局部滑动和淡入淡出，不改变队列的计时、插槽与提示音。 */
public final class YzuiToastMotion {
    private static final int MARGIN = 8;
    private static final int SLOT_HEIGHT = 32;

    private YzuiToastMotion() {}

    /** 26.3 的可见比例已经过二次加速，先还原时间，再应用短距离减速进入和加速退出。 */
    public static float visibility(float portion, boolean hiding, boolean animated) {
        if (!animated) return hiding ? 0f : 1f;
        float shown = Math.clamp(portion, 0f, 1f);
        float time = (float) Math.sqrt(hiding ? 1f - shown : shown);
        return hiding ? 1f - YzuiMotion.accelerate(time) : YzuiMotion.decelerate(time);
    }

    /** 正在播放保留左上方独立位置，避免与右侧队列共用首个槽位。 */
    public static float x(int screenWidth, int width, boolean left, float visibility) {
        float margin = Math.min(MARGIN, Math.max(0, screenWidth - width) / 2f);
        float offset = 32 * (1f - visibility);
        return left ? margin - offset : screenWidth - width - margin + offset;
    }

    /** 多行通知占用多个原版槽位，下一条的位置按槽位高度而非自身高度计算。 */
    public static int y(int firstSlot, boolean left) {
        return MARGIN - 1 + (left ? 0 : firstSlot * SLOT_HEIGHT);
    }
}
