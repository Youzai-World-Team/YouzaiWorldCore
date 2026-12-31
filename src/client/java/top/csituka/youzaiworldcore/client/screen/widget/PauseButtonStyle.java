package top.csituka.youzaiworldcore.client.screen.widget;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 为原版暂停按钮附加图标与操作层级，保留按钮实例、回调、提示及禁用状态。 */
public final class PauseButtonStyle {
    /** 继续游戏和退出分别占据列表首尾。 */
    public enum Row { RESUME, ACTION, EXIT }

    private static final Map<AbstractButton, Decoration> STYLES = new WeakHashMap<>();

    private PauseButtonStyle() { }

    /** 弱引用随页面回收，不保存配置或玩家数据。 */
    public static void set(AbstractButton button, MdiIcon icon, Row style) {
        STYLES.put(button, new Decoration(icon, style));
    }

    /** 返回是否接管背景；其余按钮继续使用共用控件样式。 */
    public static boolean background(GuiGraphicsExtractor g, AbstractButton button, float hover) {
        Decoration decoration = get(button);
        if (decoration == null) return false;
        int x = button.getX(), y = button.getY(), w = button.getWidth(), h = button.getHeight();
        float opacity = button.getAlpha() * (button.active ? 1f : 0.45f);
        boolean first = decoration.style() == Row.RESUME, last = decoration.style() == Row.EXIT;
        YzuiListRow.draw(g, x, y, w, h, first, last, hover, button.active && button.isFocused(), opacity);
        YzuiRipple.draw(g, button, x, y, w, h, YzuiListRow.radius(first), YzuiListRow.radius(last),
                YzuiTheme.text(), opacity);
        return true;
    }

    /** 名称靠左，操作图标靠右，完整名称继续由原版提示和朗读提供。 */
    public static boolean label(GuiGraphicsExtractor g, AbstractButton button) {
        Decoration decoration = get(button);
        if (decoration == null) return false;
        int ink = switch (decoration.style()) {
            case RESUME -> YzuiTheme.primary();
            case EXIT -> YzuiTheme.error();
            case ACTION -> YzuiTheme.text();
        };
        int color = YzuiTheme.alpha(ink, button.getAlpha() * (button.active ? 1f : 0.68f));
        int x = button.getX(), y = button.getY(), w = button.getWidth(), h = button.getHeight();
        int padding = YzuiListRow.PADDING;
        var client = Minecraft.getInstance();
        // 原版仅在有未提交的举报时，在退出行右端往左 17 个单位处绘制草稿。
        boolean draft = decoration.style() == Row.EXIT && client.getReportingContext().hasDraftReport();
        int iconX = x + w - padding - 12 - (draft ? 14 : 0);
        decoration.icon().render(g, iconX, y + (h - 12) / 2f, 12, color);
        var font = client.font;
        YzuiTheme.label(g, font, button.getMessage(), x + padding, y + (h - font.lineHeight) / 2,
                iconX - x - 2 * padding, color, false);
        return true;
    }

    private static Decoration get(AbstractButton button) {
        return ClientExternalSettings.usesNewLayout() ? STYLES.get(button) : null;
    }

    private record Decoration(MdiIcon icon, Row style) { }
}
