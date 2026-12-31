package top.csituka.youzaiworldcore.client.screen.widget;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** 随列表移动的按钮：仅在正文范围内绘制、悬停和接收鼠标点击。 */
@SuppressWarnings("null")
public class YzuiScrollButton extends TransparentButton {
    private final int top, bottom;

    /** 上下界采用列表所在界面的坐标。 */
    public YzuiScrollButton(int x, int y, int width, int height, Component message, Runnable action, int top, int bottom) {
        super(x, y, width, height, message, action);
        this.top = top;
        this.bottom = bottom;
        visible = y < bottom && y + height > top;
    }

    /** 整行滚出视口后也退出键盘导航。 */
    public void positionRow(int y) {
        setY(y);
        visible = y < bottom && getBottom() > top;
    }

    @Override public boolean isMouseOver(double x, double y) {
        return y >= top && y < bottom && super.isMouseOver(x, y);
    }

    @Override protected final void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        boolean clipped = getY() < top || getBottom() > bottom;
        if (clipped) g.enableScissor(getX(), top, getRight(), bottom);
        try {
            drawRow(g, mx, my >= top && my < bottom ? my : -10000, delta);
        } finally {
            if (clipped) g.disableScissor();
        }
    }

    protected void drawRow(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractWidgetRenderState(g, mx, my, delta);
    }
}
