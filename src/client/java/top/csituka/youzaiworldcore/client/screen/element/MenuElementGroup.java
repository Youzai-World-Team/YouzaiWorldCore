package top.csituka.youzaiworldcore.client.screen.element;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;

import java.util.List;

/** Shift+F 菜单子页只提供内容和交互，遮罩、标题与导航由菜单统一绘制。 */
public interface MenuElementGroup {

    int LARGE_BUTTON_WIDTH = 120;
    int LARGE_BUTTON_HEIGHT = 80;
    int SMALL_BUTTON_WIDTH = 100;
    int SMALL_BUTTON_HEIGHT = 35;
    int NARROW_BUTTON_WIDTH = 80;
    int WIDE_BUTTON_WIDTH = 140;
    int BOTTOM_BUTTON_HEIGHT = 30;
    int BUTTON_SPACING = 10;
    int ROW_SPACING = 10;

    String getTitleText();

    String getSubtitleText();

    boolean isRoot();

    /** 页面显示时刷新数据；逐帧绘制与布局预览不发送请求。 */
    default void onShown() { }

    /** 只在当前页正式显示期间检查请求时限，不推进过渡预览。 */
    default void tick() { }

    List<AbstractWidget> createButtons(MenuScreen screen, int screenWidth, int screenHeight, float scale, float alpha);

    /** 复用控件时只刷新动态状态，不重新创建布局、悬停动画或下拉选择。 */
    default void updateButtons(List<AbstractWidget> buttons) { }

    default void renderCustomContent(GuiGraphicsExtractor guiGraphics, int screenWidth, int screenHeight, float alpha, float xOffset, int mouseX, int mouseY) {
    }

    /** 开始离开当前页时取消依赖前台页面的请求，窗口重排不触发。 */
    default void onHidden(MenuScreen screen) { }

    /** 优先返回页内列表，未消费时由菜单返回上一级。 */
    default boolean handleBack() { return false; }

    /** 自绘内容与控件共用菜单逻辑坐标。 */
    default boolean mouseClicked(MouseButtonEvent event) { return false; }

    /** 只滚动指针下的自绘区域。 */
    default boolean mouseScrolled(double mouseX, double mouseY, double scrollY) { return false; }
}
