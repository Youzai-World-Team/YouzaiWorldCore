package top.csituka.youzaiworldcore.client.render;

/** 页面绘制期间临时使用逻辑鼠标坐标，结束后恢复原版提取器的物理坐标。 */
public interface GuiMousePositionAccess {
    record Position(int x, int y) { }
    Position youzaiworldcore$swapMouse(int x, int y);
}
