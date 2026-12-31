package top.csituka.youzaiworldcore.client.screen.widget;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.gui.components.AbstractWidget;

/**
 * 为屏幕预览和设置列表中的控件指定绘制样式。
 * <p>采用弱引用保存控件，界面关闭后不会阻止预览控件被回收。</p>
 */
public final class YzuiStyleOverride {

    public static final int STYLE_INHERIT = 0;
    /** 仅首次导览的原版示例控件交由游戏绘制，和当前开关状态无关。 */
    public static final int STYLE_VANILLA_PREVIEW = 1;
    /** 设置列表为标题预留独立空间，轨道仍使用原版滑块的点击区域。 */
    public static final int STYLE_SETTINGS_SLIDER = 3;

    public static final int STYLE_DIALOG_PRIMARY = 4;
    public static final int STYLE_DIALOG_SECONDARY = 5;

    private static final Map<AbstractWidget, Integer> OVERRIDES = new WeakHashMap<>();

    private YzuiStyleOverride() {
    }

    /** 为指定控件设置绘制样式。 */
    public static void set(AbstractWidget widget, int styleOverride) {
        if (styleOverride == STYLE_INHERIT) {
            OVERRIDES.remove(widget);
        } else {
            OVERRIDES.put(widget, styleOverride);
        }
    }

    /** @return 指定控件的样式覆盖模式 */
    public static int get(AbstractWidget widget) {
        return OVERRIDES.getOrDefault(widget, STYLE_INHERIT);
    }
}
