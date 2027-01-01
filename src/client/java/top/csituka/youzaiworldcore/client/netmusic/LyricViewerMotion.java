package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMotion;
import top.csituka.youzaiworldcore.client.animation.YzuiSpring;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiPalette;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 对应 picpony-front 的 PicLightbox。位移允许回弹，透明度和底层圆角单调变化。 */
final class LyricViewerMotion {
    private static final Frame HIDDEN = new Frame(0, 0, 0);
    private static final Frame SHOWN = new Frame(1, 1, 1);
    private Frame frame = HIDDEN, from = HIDDEN, target = HIDDEN;
    private long start;

    /** 临界阻尼的解析解。滚动和两个模式开关独立计时，折返保留上一帧的位置与速度。 */
    static final class Glide {
        private final double rate;
        private final long duration;
        private double origin, speed, position, velocity;
        private float target;
        private long start;
        private boolean moving;

        Glide(float initial, int milliseconds) {
            duration = milliseconds * 1_000_000L;
            rate = 9_000d / milliseconds;
            snap(initial);
        }

        void snap(float value) {
            position = target = value;
            velocity = 0;
            moving = false;
        }

        void to(float next, long now, boolean animated) {
            if (!animated) {
                snap(next);
                return;
            }
            if (target == next) return;
            if (moving) value(now, true);
            origin = position;
            speed = velocity;
            target = next;
            start = now;
            moving = true;
        }

        float value(long now, boolean animated) {
            if (!moving) return target;
            if (!animated || now - start >= duration) {
                snap(target);
                return target;
            }
            double seconds = Math.max(0, now - start) * 1e-9;
            double delta = origin - target;
            double slope = speed + rate * delta;
            double decay = Math.exp(-rate * seconds);
            double distance = (delta + slope * seconds) * decay;
            double remaining = (speed - rate * slope * seconds) * decay;
            // 大跨度浏览后回到播放位置时，平滑消除弹簧末段的残差，最后一帧的位置和速度都归位。
            double t = Math.max(0, (now - start) * 3d / duration - 2);
            double weight = 1 - t * t * (3 - 2 * t);
            position = target + distance * weight;
            velocity = remaining * weight - distance * (6 * t * (1 - t)) * 3e9 / duration;
            return (float) position;
        }
    }

    /** 在同一透明度和变换下绘制封面、标题及其歌手链接，支持嵌套全屏开合动画。 */
    static void group(GuiGraphicsExtractor g, float alpha, float offsetX, float offsetY, float scale, Runnable draw) {
        if (alpha <= 0) return;
        if (alpha >= 1 && scale == 1 && offsetX == 0 && offsetY == 0) {
            draw.run();
            return;
        }
        var pose = new YzuiMotion.Frame(alpha, scale, offsetY, offsetX);
        var previous = GuiAnimationController.pushContent(pose);
        g.pose().pushMatrix();
        try {
            g.pose().translate(offsetX, offsetY);
            g.pose().scale(scale, scale);
            draw.run();
        } finally {
            g.pose().popMatrix();
            GuiAnimationController.restoreContent(previous);
        }
    }

    /** 反向切换从用户刚看到的位置开始，输入也使用这一帧的纵向偏移。 */
    boolean start(boolean show, long now) {
        from = frame;
        target = show ? SHOWN : HIDDEN;
        start = now;
        return update(now);
    }

    void finish() {
        frame = target;
    }

    boolean update(long now) {
        boolean opening = target == SHOWN;
        var travel = opening ? YzuiSpring.SLOW_SPATIAL : YzuiSpring.DEFAULT_EFFECTS;
        var effects = opening ? YzuiSpring.SLOW_EFFECTS : YzuiSpring.DEFAULT_EFFECTS;
        double time = (now - start) / 1_000_000_000d;
        if (frame.equals(target) || !GuiAnimationController.isEnabled() || time >= travel.duration()) {
            finish();
            return false;
        }
        float move = travel.progress(time), fade = effects.progress(time);
        float round = effects.progress(time * effects.duration() / travel.duration());
        frame = new Frame(from.position + (target.position - from.position) * move,
                from.opacity + (target.opacity - from.opacity) * fade, from.corner + (target.corner - from.corner) * round);
        return true;
    }

    Frame frame() { return frame; }

    record Frame(float position, float opacity, float corner) {
        float offset(int height) { return height * (1 - position); }

        /** 菜单整体退至 92%，歌词、封面和播放栏作为同一层从下方进入。 */
        void draw(GuiGraphicsExtractor g, int width, int height, Runnable menu, Runnable lyrics) {
            if (position < 1 || opacity < 1) {
                g.fill(0, 0, width, height, YzuiTheme.alpha(YzuiPalette.DARK.background(), opacity));
                var depth = new YzuiMotion.Frame(1 - 0.2f * opacity, 1 - 0.08f * position, 0);
                surface(g, width, height, depth, () -> {
                    RoundedRect.fill(g, 0, 0, width, height, Math.round(14 * corner),
                            YzuiTheme.alpha(YzuiTheme.palette().surface(), opacity));
                    menu.run();
                });
            }
            if (opacity <= 0) return;
            surface(g, width, height, new YzuiMotion.Frame(opacity, 1, offset(height)), () -> {
                // 底部多铺一成，弹簧越过终点时也不会露出底下的菜单。
                g.fill(0, 0, width, height + Math.ceilDiv(height, 10), YzuiTheme.palette().background());
                lyrics.run();
            });
        }

        private static void surface(GuiGraphicsExtractor g, int width, int height, YzuiMotion.Frame pose, Runnable draw) {
            g.nextStratum();
            g.pose().pushMatrix();
            var previous = GuiAnimationController.pushContent(pose);
            try {
                g.pose().translate(pose.translateX(width), pose.translateY(height));
                g.pose().scale(pose.scale(), pose.scale());
                draw.run();
            } finally {
                GuiAnimationController.restoreContent(previous);
                g.pose().popMatrix();
            }
        }
    }
}
