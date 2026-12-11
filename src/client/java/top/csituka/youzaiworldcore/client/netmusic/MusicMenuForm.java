package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 音乐表单，密钥只进入客户端配置，输入框与旁白均不显示原值。 */
@SuppressWarnings("null")
final class MusicMenuForm extends Screen implements YzuiMenuScreen {
    record Submit(String label, Consumer<List<String>> action) {}
    private final MusicMenuScreen parent;
    private final boolean secret;
    private final List<String> fieldNames;
    private final List<Submit> choices;
    private final List<EditBox> fields = new ArrayList<>();
    private String error = "";

    MusicMenuForm(MusicMenuScreen parent, String caption, boolean secret, List<String> fields, List<Submit> choices) {
        super(Component.literal(caption));
        this.parent = parent;
        this.secret = secret;
        this.fieldNames = fields;
        this.choices = choices;
    }

    @Override
    protected void init() {
        List<String> drafts = fields.stream().map(EditBox::getValue).toList();
        fields.clear();
        for (int i = 0; i < fieldNames.size(); i++) {
            Component caption = Component.literal(fieldNames.get(i));
            EditBox box = secret ? new EditBox(font, left() + 12, row(i), panelWidth() - 24, 20, caption) {
                @Override
                protected MutableComponent createNarrationMessage() { return caption.copy(); }
            } : new EditBox(font, left() + 12, row(i), panelWidth() - 24, 20, caption);
            box.setMaxLength(256);
            box.setHint(caption);
            if (secret) box.addFormatter((text, _) -> Component.literal("•".repeat(text.length())).getVisualOrderText());
            if (i < drafts.size()) box.setValue(drafts.get(i));
            fields.add(addRenderableWidget(box));
        }
        setInitialFocus(fields.getFirst());
        int y = top() + paneHeight() - 33;
        int count = choices.size() + 1;
        int buttonWidth = (panelWidth() - 24 - (count - 1) * 5) / count;
        for (int i = 0; i < choices.size(); i++) {
            Submit submit = choices.get(i);
            addRenderableWidget(new TransparentButton(left() + 12 + i * (buttonWidth + 5),
                    y, buttonWidth, 22, Component.literal(submit.label), () -> submit(submit)));
        }
        addRenderableWidget(new TransparentButton(left() + 12 + choices.size() * (buttonWidth + 5),
                y, buttonWidth, 22, Component.translatable("gui.cancel"), this::onClose)
                .setStyle(YzuiTheme.ButtonStyle.TEXT));
    }

    private void submit(Submit submit) {
        List<String> values = fields.stream().map(box -> box.getValue().strip()).toList();
        try {
            submit.action.accept(values);
            if (minecraft.gui.screen() == this) onClose();
        } catch (NumberFormatException | ArithmeticException e) {
            error = "请输入有效数字";
        } catch (IllegalArgumentException e) {
            String detail = e.getMessage();
            error = secret ? ("密钥应以 chksz_ 开头".equals(detail) ? detail : "无法保存本机密钥")
                    : java.util.Objects.toString(detail, "输入无效");
        } catch (RuntimeException e) {
            error = secret ? "无法保存本机密钥" : "操作未能完成，请重试";
        }
    }

    private int panelWidth() { return Math.min(350, width - 20); }
    private int paneHeight() { return 76 + fieldNames.size() * 27; }
    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - paneHeight()) / 2; }
    private int row(int i) { return top() + 29 + i * 27; }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        if (getFocused() instanceof EditBox && (event.key() == InputConstants.KEY_RETURN
                || event.key() == InputConstants.KEY_NUMPADENTER)) {
            submit(choices.getFirst());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() { parent.open(parent); }

    @Override public void removed() {
        if (secret) fields.forEach(box -> box.setValue(""));
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        YzuiMenuPanel.card(graphics, left(), top(), panelWidth(), paneHeight());
        YzuiTheme.label(graphics, font, title, left() + 12, top() + 11, panelWidth() - 24, YzuiTheme.text(), false);
        if (!error.isEmpty()) {
            YzuiTheme.label(graphics, font, Component.literal(error), left() + 12, top() + paneHeight() - 44,
                    panelWidth() - 24, YzuiTheme.warning(), false);
        }
        super.extractRenderState(graphics);
    }
}
