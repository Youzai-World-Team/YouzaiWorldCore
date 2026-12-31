package top.csituka.youzaiworldcore.client.screen.widget;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 列表、横排和网格共用的分组按钮，背景、焦点和涟漪使用同一轮廓。 */
public class YzuiListButton extends TransparentButton {
    private final @Nullable YzuiListRow cell;
    private boolean selected;

    /** 单独显示的导航卡片可以不传分组轮廓。 */
    public YzuiListButton(int x, int y, int width, int height, Component label, @Nullable YzuiListRow cell,
            Runnable action) {
        super(x, y, width, height, label, action);
        this.cell = cell;
    }

    protected final boolean grouped() {
        return cell != null;
    }

    /** 标记当前页面，移开鼠标或焦点后仍保留选中状态。 */
    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    @Override
    protected void drawBackground(GuiGraphicsExtractor g, float hover, float opacity, YzuiTheme.ButtonStyle style) {
        var shape = cell;
        if (shape == null) {
            super.drawBackground(g, hover, opacity, style);
            return;
        }
        shape.draw(g, getX(), getY(), getWidth(), getHeight(), hover, active && isFocused(), selected, opacity);
        YzuiRipple.draw(g, this, getX(), getY(), getWidth(), getHeight(), shape.topLeft(), shape.topRight(),
                shape.bottomLeft(), shape.bottomRight(), YzuiTheme.text(), opacity);
    }
}
