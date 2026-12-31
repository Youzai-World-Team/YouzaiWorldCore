package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/** 兼容分别提交轨道、滑块的界面。只记坐标，不跨帧持有提取器、矩阵或窗口。 */
public final class YzuiScrollSprites {
    private final YzuiScrollbar bar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private int left, top, height, width, mx, my;
    private float center;
    private boolean pending;
    private boolean dragging;

    /** 已知局部鼠标位置的工作台直接使用原版坐标。 */
    public void track(int left, int x, int y, int w, int h, int mx, int my) {
        this.left = left;
        this.top = y;
        this.height = h;
        this.width = w;
        this.center = x + w * 0.5f;
        this.mx = mx;
        this.my = my;
        pending = true;
    }

    /** 第三方贴图回调没有局部指针参数，按提取时的矩阵逆变换。 */
    public void track(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        var client = Minecraft.getInstance();
        var mouse = client.mouseHandler;
        var window = client.getWindow();
        var point = new Matrix3x2f(g.pose()).invert().transformPosition(
                (float) mouse.getScaledXPos(window), (float) mouse.getScaledYPos(window), new Vector2f());
        track(x, x, y, w, h, (int) Math.floor(point.x), (int) Math.floor(point.y));
    }

    /** 复用原版或模组计算的手柄位置，保持拖动时指针与手柄的相对位置。 */
    public void handle(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (!pending || Math.abs(center - x - w * 0.5f) > 1 || y < top || y + h > top + height)
            track(g, x, y, w, h);
        pending = false;
        if (h <= 0 || width <= 0)
            return;
        boolean over = Math.abs(mx - center) <= width * 0.5f && my >= top && my < top + height;
        dragging = (dragging || over) && Minecraft.getInstance().mouseHandler.isLeftPressed();
        var geo = new YzuiScrollbar.Geometry(top, height, h, height - h, y);
        bar.draw(g, left, center, top, height, geo, mx, my, width, dragging, 1f);
    }
}
