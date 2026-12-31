package top.csituka.youzaiworldcore.client.animation;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/** 从工作区一侧开合知识书。反向时沿用上一帧的位置，输入沿用实际绘制的边界。 */
public final class RecipeBookReveal {
    private static final long DURATION = 220_000_000L;
    private long started;
    private double from, progress = 1;
    private int retreat;
    private @Nullable Runnable close;

    /** 直接加载已开启的指南时不播放动画，也不保留旧界面的回调。 */
    public void reset() {
        started = 0;
        progress = 1;
        retreat = 0;
        close = null;
    }

    /** 展开前先按目标布局安放控件；中途反向时不从头播放。 */
    public void open() {
        if (!closing()) progress = 0;
        start(null);
    }

    /** 收起完成后再让主面板复位，避免容器遮住仍在绘制的指南。 */
    public void close(Runnable action) {
        start(action);
    }

    private void start(@Nullable Runnable action) {
        close = action;
        from = progress;
        started = System.nanoTime();
        if (!GuiAnimationController.isEnabled() || from == (closing() ? 0 : 1)) finish();
    }

    public boolean closing() {
        return close != null;
    }

    /** 按同一帧的开合比例定位主面板，并记录离展开终点的距离。 */
    public int position(int centered, int expanded) {
        retreat = expanded - interpolate(centered, expanded);
        return expanded - retreat;
    }

    /** 自行排版的酿造指南随主面板一起移动，不需要再裁掉右侧偏移量。 */
    public int interpolate(int centered, int expanded) {
        return centered + (int) Math.round((expanded - centered) * progress);
    }

    public boolean active() {
        return started != 0;
    }

    /** 在切换屏幕或结束收起前只提交一次，允许回调重新初始化页面。 */
    public void finish() {
        Runnable action = close;
        reset();
        if (action != null) action.run();
    }

    /** 在布局和绘制之前采样一次；返回 true 表示仍需裁剪。 */
    public boolean sample(long now) {
        if (started == 0) return false;
        double distance = closing() ? from : 1 - from;
        double t = Math.clamp((now - started) / (DURATION * Math.sqrt(distance)), 0.0, 1.0);
        if (t >= 1 || !GuiAnimationController.isEnabled()) {
            finish();
            return false;
        }
        double eased = t * (2 - t);
        progress = from + ((closing() ? 0 : 1) - from) * eased;
        return true;
    }

    /** 裁剪范围只影响指南内容，调用方在 finally 中结束裁剪。 */
    public void clip(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        g.enableScissor(x + hidden(width), y, x + width - retreat, y + height);
    }

    /** 收起时立即停止接收输入，展开时只有已显示区域可以操作。 */
    public boolean blocks(double mouseX, int x, int width) {
        return mouseX >= x && mouseX < x + (closing() ? width - retreat : hidden(width));
    }

    private int hidden(int width) {
        return (int) Math.round(width * (1 - progress)) - retreat;
    }

    /** 主面板运动时，书页原来的右侧区域应将输入交还容器。 */
    public boolean beyondEdge(double mouseX, int right) {
        return mouseX >= right - retreat && mouseX < right;
    }
}
