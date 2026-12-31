package top.csituka.youzaiworldcore.client.screen.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** 标记即时筛选与独立搜索框，沿用原版编辑、选择和输入法，不根据本地化文案猜测用途。 */
@SuppressWarnings("null")
public final class YzuiSearchBox extends EditBox {
    private final float radius;

    /** 独立搜索框默认使用胶囊形。 */
    public YzuiSearchBox(Font font, int x, int y, int width, int height, Component label) {
        this(font, x, y, width, height, height / 2f, label);
    }

    /** 嵌入工具栏的搜索框可与同排按钮共用圆角。 */
    public YzuiSearchBox(Font font, int x, int y, int width, int height, float radius, Component label) {
        super(font, x, y, width, height, label);
        this.radius = radius;
    }

    /** 搜索框表面及焦点轮廓的半径。 */
    public float radius() {
        return radius;
    }
}
