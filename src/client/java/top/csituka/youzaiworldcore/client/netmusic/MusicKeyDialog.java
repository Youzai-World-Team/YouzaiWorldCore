package top.csituka.youzaiworldcore.client.netmusic;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.SecretEditBox;

/** 绑定本机密钥的公共弹窗正文。不会预填旧密钥或把输入带入错误提示。 */
@SuppressWarnings("null")
final class MusicKeyDialog implements ConfirmationDialog.Body {
    private final Font font;
    private final SecretEditBox field;
    private final Runnable saved;
    private String error = "";

    MusicKeyDialog(Font font, Runnable saved) {
        this.font = font;
        this.saved = saved;
        var label = Component.literal("ChKSz API 密钥");
        field = new SecretEditBox(font, 0, 0, 256, 22, label);
        field.setMaxLength(256);
        field.setHint(label);
        field.setResponder(value -> error = "");
    }

    @Override public int height() { return 40; }
    @Override public List<EditBox> widgets() { return List.of(field); }
    @Override public void close() { field.setValue(""); }

    @Override
    public void arrange(YzuiDialog layout) {
        field.setRectangle(layout.innerWidth(), 22, layout.left(), layout.bodyY());
    }

    @Override
    public void render(GuiGraphicsExtractor g, YzuiDialog layout) {
        YzuiTheme.label(g, font, Component.literal(error.isEmpty() ? "密钥仅保存在本机" : error),
                layout.left(), layout.bodyY() + 29, layout.innerWidth(),
                error.isEmpty() ? YzuiTheme.textMuted() : YzuiTheme.warning(), false);
    }

    @Override
    public boolean confirm() {
        String key = field.getValue().strip();
        if (!ChkszMusicApi.validKey(key)) {
            error = "密钥应以 chksz_ 开头";
            return false;
        }
        try {
            NetMusicClientConfig.setKey(key);
        } catch (RuntimeException e) {
            error = "无法保存本机密钥";
            return false;
        }
        saved.run();
        return true;
    }
}
