package top.csituka.youzaiworldcore.client.screen.element;

import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.jspecify.annotations.Nullable;

/** 自行裁剪和绘制多层内容的菜单子页。宿主仍管理导航栈、弹窗和原版控件的输入与旁白。 */
public interface MenuWorkspace extends MenuElementGroup {
    /** 标题右侧需要留给操作控件的宽度。 */
    int headerControlsWidth();

    /** 全屏层打开后只注册该层的控件，隐藏菜单返回与关闭按钮。 */
    boolean fullscreen();

    /** 全屏层开合期间也由页面安排菜单外框的绘制顺序。 */
    boolean coversMenu();

    /** 在菜单所在的图层调用 drawFrame 绘制公共标题和导航。 */
    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, Runnable drawFrame);

    /** 将点击换算到当前可见图层，返回空值表示拦截此次点击。 */
    @Nullable MouseButtonEvent prepareClick(MouseButtonEvent event);

    /** 特殊操作由页面处理，普通按键调用 dispatch 走原版焦点导航。 */
    boolean keyPressed(KeyEvent key, BooleanSupplier dispatch);
}
