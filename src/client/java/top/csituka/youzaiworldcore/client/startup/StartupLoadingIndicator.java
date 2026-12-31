package top.csituka.youzaiworldcore.client.startup;

import top.csituka.youzaiworldcore.client.render.LoadingIndicator;
import top.csituka.youzaiworldcore.util.DebugLogger;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;

/** 启动窗口的实心几何加载动画，沿用状态行的前景色。 */
@SuppressWarnings("serial")
public final class StartupLoadingIndicator extends JComponent {
    private static final int COMPONENT_SIZE = 40;
    private static final int REPAINT_INTERVAL_MILLIS = 16;

    private final Timer repaintTimer;
    private long animationStartedAtNanos;
    private LoadingIndicator.Frame frame = LoadingIndicator.sample(0);

    /** 创建指定前景色的几何指示器。 */
    public StartupLoadingIndicator(Color color) {
        Dimension size = new Dimension(COMPONENT_SIZE, COMPONENT_SIZE);
        setPreferredSize(size);
        setMinimumSize(size);
        setMaximumSize(size);
        setForeground(color);
        setOpaque(false);
        setFocusable(false);

        this.repaintTimer = new Timer(REPAINT_INTERVAL_MILLIS, event -> onAnimationFrame());
        this.repaintTimer.setCoalesce(true);
        this.repaintTimer.setRepeats(true);
    }

    /**
     * 从第一帧开始播放加载动画；重复调用不会创建额外计时器。
     */
    public void startAnimation() {
        if (this.repaintTimer.isRunning()) {
            return;
        }

        this.animationStartedAtNanos = System.nanoTime();
        this.frame = LoadingIndicator.sample(0);
        this.repaintTimer.start();
        repaint();
        DebugLogger.CLIENT.debug("StartupLoadingIndicator", "启动窗口加载动画已开始");
    }

    /**
     * 停止动画并取消后续重绘任务，保留当前帧。
     */
    public void stopAnimation() {
        if (!this.repaintTimer.isRunning()) {
            return;
        }

        this.repaintTimer.stop();
        DebugLogger.CLIENT.debug("StartupLoadingIndicator", "启动窗口加载动画已停止");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void removeNotify() {
        stopAnimation();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(getForeground());
            double radius = Math.min(getWidth(), getHeight()) / 2.0;
            g.translate(getWidth() / 2.0, getHeight() / 2.0);
            g.rotate(frame.radians());
            g.scale(radius, radius);
            var path = new Path2D.Float(Path2D.WIND_NON_ZERO, LoadingIndicator.POINTS);
            path.moveTo(frame.x(0), frame.y(0));
            for (int i = 1; i < LoadingIndicator.POINTS; i++) path.lineTo(frame.x(i), frame.y(i));
            path.closePath();
            g.fill(path);
        } finally {
            g.dispose();
        }
    }

    private void onAnimationFrame() {
        if (!isDisplayable() || !isShowing()) {
            stopAnimation();
            return;
        }
        frame = LoadingIndicator.sample(System.nanoTime() - animationStartedAtNanos);
        repaint();
    }
}
