package top.csituka.youzaiworldcore.client.render;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import top.csituka.youzaiworldcore.client.animation.RecipeBookReveal;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;

/** 配方书背景、分类按钮和鼠标命中共用同一组边界。 */
public final class YzuiRecipeBook {
    public static final int STRIP = 39;
    private static final int INSET = 8;

    private YzuiRecipeBook() { }

    /** 分类刷新时将可见列表的首尾轮廓写入原按钮。 */
    public interface Tab {
        void youzaiworldcore$setRow(YzuiListRow row);
    }

    /** 配方书和容器共用一次进度采样。 */
    public interface Panel {
        RecipeBookReveal youzaiworldcore$motion();
    }

    /** 在容器子类开始绘制前同步主面板、槽位与按钮。 */
    public interface Host {
        void youzaiworldcore$positionBook();
    }

    public static boolean newLayout() {
        return ClientExternalSettings.usesNewLayout() && YzuiTheme.isModScreen(Minecraft.getInstance().gui.screen());
    }

    public static boolean styleButtons() {
        if (!ClientExternalSettings.isYzuiEnabled()) return false;
        var screen = Minecraft.getInstance().gui.screen();
        return YzuiTheme.isModScreen(screen) || !ClientExternalSettings.usesNewLayout()
                && screen instanceof AbstractRecipeBookScreen<?>;
    }

    /** 按可见分类均分高度，少量分类仍保持紧凑；舍入余量分配到各行。 */
    public static void layoutTabs(List<RecipeBookTabButton> tabs, int originX, int originY) {
        int count = 0;
        for (var tab : tabs) if (tab.visible) count++;
        int gap = YzuiListRow.GAP;
        int available = Math.min(RecipeBookComponent.IMAGE_HEIGHT - 2 * INSET + gap, count * (32 + gap));
        int index = 0;
        for (var tab : tabs) {
            if (!tab.visible) continue;
            int top = index * available / count;
            int bottom = (index + 1) * available / count - gap;
            tab.setRectangle(32, bottom - top, originX - STRIP + INSET, originY + INSET + top);
            ((Tab) tab).youzaiworldcore$setRow(YzuiListRow.vertical(index == 0, index == count - 1));
            index++;
        }
    }
}
