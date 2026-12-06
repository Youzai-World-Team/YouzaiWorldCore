package top.csituka.youzaiworldcore.client.render;

import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;

/** JEI 左侧制作途径的可见槽位桥接，坐标与布局继续由 JEI 计算。 */
public interface YzuiJeiRouteRail {
    /** 返回当前布局的槽位快照，用于按实际命中槽位选择途径。 */
    List<IRecipeSlotDrawable> youzaiworldcore$routeSlots();

    /** 标记当前途径；负数表示沿用原来的工作方块列表。 */
    void youzaiworldcore$selectRoute(int index);
}
