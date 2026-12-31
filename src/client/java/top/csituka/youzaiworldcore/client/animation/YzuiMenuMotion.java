package top.csituka.youzaiworldcore.client.animation;

/** 命令菜单的缩放、底板透明度与行透明度。反向时从最后提交的一帧继续。 */
public record YzuiMenuMotion(float scale, float opacity, float ink) {
    public static final YzuiMenuMotion HIDDEN = new YzuiMenuMotion(0, 0, 0);
    public static final YzuiMenuMotion SHOWN = new YzuiMenuMotion(1, 1, 1);

    /** 输入为自本次开合起经过的纳秒。退出时透明度归零即结束，避免缩过原点后翻转。 */
    public YzuiMenuMotion sample(boolean opening, boolean animated, long elapsed) {
        var target = opening ? SHOWN : HIDDEN;
        double t = elapsed / 1e9;
        var fade = YzuiSpring.FAST_EFFECTS;
        if (!animated || this == target || t >= (opening ? YzuiSpring.FAST_SPATIAL : fade).duration()) return target;
        if (t <= 0) return this;
        float travel = YzuiSpring.FAST_SPATIAL.progress(t);
        float size = scale + (target.scale - scale) * travel;
        if (!opening && size <= 0) return HIDDEN;
        double delay = opening && ink < 0.05f ? fade.duration() / 2 : 0;
        return new YzuiMenuMotion(size, opacity + (target.opacity - opacity) * fade.progress(t),
                ink + (target.ink - ink) * fade.progress(t - delay));
    }
}
