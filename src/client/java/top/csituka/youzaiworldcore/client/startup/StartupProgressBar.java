package top.csituka.youzaiworldcore.client.startup;

import java.awt.BasicStroke;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JProgressBar;
import top.csituka.youzaiworldcore.client.render.LoadingProgress;

/** 在 Minecraft 创建渲染窗口前，复用游戏加载页的进度模型和原有状态刷新定时器。 */
@SuppressWarnings("serial")
final class StartupProgressBar extends JProgressBar {
    private static final BasicStroke WAVE_STROKE = new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private final LoadingProgress animation = new LoadingProgress();

    StartupProgressBar() {
        super(0, 10_000);
        setOpaque(false);
        setBorderPainted(false);
        setStringPainted(false);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // 保留亚像素坐标，避免 Java2D 把缓慢移动的波峰吸附到像素网格。
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.translate(0, getHeight() / 2.0);
            g.scale(2, 2);
            float width = getWidth() / 2f;
            var frame = animation.sample((float) getPercentComplete(), width, true, System.nanoTime());
            g.setColor(getBackground());
            g.fill(new RoundRectangle2D.Float(frame.track(), -1, width - frame.track(), 2, 2, 2));
            g.setColor(getForeground());
            float stop = frame.stop();
            g.fill(new Ellipse2D.Float(width - stop, -stop / 2, stop, stop));
            if (frame.end() <= 2) {
                g.fill(new RoundRectangle2D.Float(0, -1, frame.end(), 2, 2, 2));
                return;
            }
            g.setStroke(WAVE_STROKE);
            g.draw(wavePath(frame));
        } finally {
            g.dispose();
        }
    }

    /** 相邻三次贝塞尔曲线共用切线，末段按实际剩余宽度收平，两个圆头始终位于中线上。 */
    private static Path2D.Float wavePath(LoadingProgress.Frame frame) {
        float end = frame.end() - 1;
        var path = new Path2D.Float(Path2D.WIND_NON_ZERO, (int) Math.ceil(end));
        path.moveTo(1, 0);
        float x = 1, y = 0, slope = 0;
        while (x < end) {
            float next = Math.min(x + 1, end);
            float height = frame.wave(next);
            float tangent = next == end ? 0 : (frame.wave(next + 0.25f) - frame.wave(next - 0.25f)) * 2;
            float handle = (next - x) / 3;
            path.curveTo(x + handle, y + slope * handle, next - handle, height - tangent * handle, next, height);
            x = next;
            y = height;
            slope = tangent;
        }
        return path;
    }
}
