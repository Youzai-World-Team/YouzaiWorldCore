package top.csituka.youzaiworldcore.client.netmusic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;

/** 音乐菜单内的参数表单。公共弹窗接管按钮、输入和动效，调整窗口时保留原控件。 */
@SuppressWarnings("null")
final class MusicMenuForm implements ConfirmationDialog.Body {
    record Submit(String label, Consumer<List<String>> action) {}

    private static final int STEP = 38;
    private final Font font;
    private final List<Submit> choices;
    private final List<EditBox> fields = new ArrayList<>();
    private String error = "";
    private boolean compact;

    MusicMenuForm(Font font, List<String> labels, List<Submit> choices) {
        this.font = font;
        this.choices = choices;
        for (String label : labels) {
            var field = new EditBox(font, 0, 0, 256, 22, Component.literal(label));
            field.setMaxLength(256);
            field.setResponder(value -> error = "");
            fields.add(field);
        }
    }

    @Override public int height() { return STEP * fields.size() + 12; }
    @Override public List<EditBox> widgets() { return fields; }
    @Override public boolean confirm() { return submit(choices.getFirst()); }
    @Override public String secondaryLabel() { return choices.size() > 1 ? choices.get(1).label() : ""; }
    @Override public boolean secondary() { return submit(choices.get(1)); }

    @Override
    public void arrange(YzuiDialog layout) {
        compact = layout.bodyHeight() < height();
        int stride = compact ? (layout.bodyHeight() - 12) / fields.size() : STEP;
        int inset = compact ? layout.innerWidth() / 2 : 0;
        for (int i = 0; i < fields.size(); i++) {
            fields.get(i).setRectangle(layout.innerWidth() - inset, Math.min(22, stride - 2),
                    layout.left() + inset, layout.bodyY() + i * stride + (compact ? 0 : 12));
        }
    }

    private boolean submit(Submit submit) {
        List<String> values = fields.stream().map(box -> box.getValue().strip()).toList();
        try {
            submit.action.accept(values);
            return true;
        } catch (NumberFormatException | ArithmeticException e) {
            error = "请输入有效数字";
        } catch (IllegalArgumentException e) {
            error = java.util.Objects.toString(e.getMessage(), "输入无效");
        } catch (RuntimeException e) {
            error = "操作未能完成，请重试";
        }
        return false;
    }

    @Override
    public void render(GuiGraphicsExtractor g, YzuiDialog layout) {
        for (EditBox field : fields) {
            int y = compact ? field.getY() + (field.getHeight() - font.lineHeight) / 2 : field.getY() - 12;
            YzuiTheme.label(g, font, field.getMessage(), layout.left(), y,
                    compact ? field.getX() - layout.left() - 4 : field.getWidth(),
                    field.isFocused() ? YzuiTheme.primary() : YzuiTheme.textMuted(), false);
        }
        if (!error.isEmpty()) {
            YzuiTheme.label(g, font, Component.literal(error), layout.left(), layout.bodyY() + layout.bodyHeight() - 12,
                    layout.innerWidth(), YzuiTheme.warning(), false);
        }
    }
}
