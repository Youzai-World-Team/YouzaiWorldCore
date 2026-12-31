package top.csituka.youzaiworldcore.client.screen.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** 密码和密钥输入框。原版格式化器和 YZUI 自绘路径都只显示圆点，旁白只读字段名称。 */
@SuppressWarnings("null")
public final class SecretEditBox extends EditBox {
    public SecretEditBox(Font font, int x, int y, int width, int height, Component label) {
        super(font, x, y, width, height, label);
        addFormatter((text, _) -> Component.literal(mask(text)).getVisualOrderText());
    }

    /** 与原值维持相同的光标和选区索引。 */
    public static String mask(String text) {
        return "•".repeat(text.length());
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        return getMessage().copy();
    }
}
