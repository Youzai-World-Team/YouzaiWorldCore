package top.csituka.youzaiworldcore.client.screen.widget;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.animation.YzuiPopupAnimation;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;

/** 自适应模态卡片：背景保留父页面，绘制和命中共用缩放/位移动画。 */
public class ConfirmationDialog {
    /** 自定义正文沿用公共弹窗的布局、遮罩、动效和输入处理。 */
    public interface Body {
        /** 正文请求的高度，最终由屏幕可用高度限制。 */
        int height();

        /** 绘制正文，输入框由弹窗统一绘制。 */
        void render(GuiGraphicsExtractor g, YzuiDialog layout);

        /** 初始化及调整窗口时重新排列正文控件。 */
        default void arrange(YzuiDialog layout) {}

        /** 正文控件按键盘焦点顺序排列，允许异步替换列表内容。 */
        default List<? extends AbstractWidget> widgets() { return List.of(); }

        /** 可选的第二项提交操作。 */
        default String secondaryLabel() { return ""; }

        /** 与主操作使用相同的提交、校验和关闭规则。 */
        default boolean secondary() { return false; }

        /** 是否允许按下主操作。 */
        default boolean canConfirm() { return true; }

        /** 返回真才关闭弹窗，允许原地校验或刷新内容。 */
        boolean confirm();

        /** 仅在弹窗可交互时推进异步操作。 */
        default void tick() {}

        /** 关闭时立即取消待处理的操作。 */
        default void close() {}
    }

    private Body body;
    private YzuiDialog layout;
    private TransparentButton secondaryButton;
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private final String title;
    private final String[] messages;
    private final Runnable onConfirm, onCancel;
    private final String confirmButtonText, cancelButtonText;
    private final boolean singleButtonMode;
    private final YzuiScroll messageScroll = new YzuiScroll();
    private int dialogX, dialogY, dialogWidth, dialogHeight, messageHeight;
    private int canvasWidth, canvasHeight;
    private List<FormattedCharSequence> lines = List.of();
    private TransparentButton confirmButton, cancelButton;
    private final YzuiPopupAnimation animation = new YzuiPopupAnimation();

    public ConfirmationDialog(String title, String[] messages, Runnable onConfirm, Runnable onCancel) {
        this(title, messages, I18n.get("youzaiworldcore.message.gui.confirm_yes"),
                I18n.get("youzaiworldcore.message.gui.confirm_cancel"), onConfirm, onCancel);
    }

    /** 危险操作使用具体动作名称，取消按钮可明确表示继续编辑。 */
    public ConfirmationDialog(String title, String[] messages, String confirmText, String cancelText,
            Runnable onConfirm, Runnable onCancel) {
        this.title = title;
        this.messages = messages;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
        confirmButtonText = confirmText;
        cancelButtonText = cancelText;
        singleButtonMode = false;
    }

    /** 带动态正文和可选第二项提交操作的弹窗。 */
    public ConfirmationDialog(String title, Body body, String confirmText, String cancelText) {
        this(title, new String[0], confirmText, cancelText, null, null);
        this.body = body;
    }

    public ConfirmationDialog(String title, String[] messages, String buttonText, Runnable onClick) {
        this.title = title;
        this.messages = messages;
        this.onConfirm = onClick;
        this.onCancel = null;
        confirmButtonText = buttonText;
        cancelButtonText = null;
        singleButtonMode = true;
    }

    @SuppressWarnings("null")
    public void init(int screenWidth, int screenHeight) {
        canvasWidth = screenWidth;
        canvasHeight = screenHeight;
        var font = Minecraft.getInstance().font;
        dialogWidth = YzuiDialog.widthFor(screenWidth);
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (String message : messages) {
            wrapped.addAll(font.split(Component.literal(message == null ? "" : message), Math.max(1, dialogWidth - 2 * YzuiDialog.PADDING - 4)));
        }
        lines = List.copyOf(wrapped);
        layout = YzuiDialog.fit(screenWidth, screenHeight,
                body == null ? lines.size() * (font.lineHeight + 3) : body.height());
        dialogHeight = layout.height();
        messageHeight = layout.bodyHeight();
        messageScroll.sample(maxScrollLine());
        dialogX = layout.x();
        dialogY = layout.y();
        boolean extra = body != null && !body.secondaryLabel().isEmpty();
        int actionWidth = extra ? (layout.innerWidth() - 2 * YzuiDialog.GAP) / 3 : layout.actionWidth();
        int right = layout.left() + layout.innerWidth() - actionWidth;
        int step = actionWidth + YzuiDialog.GAP;
        confirmButton = new TransparentButton(right, layout.actionY(), actionWidth,
                YzuiDialog.ACTION_HEIGHT, Component.literal(confirmButtonText),
                () -> {
                    if (body != null && (!body.canConfirm() || !body.confirm())) return;
                    hide();
                    if (onConfirm != null)
                        onConfirm.run();
                });
        confirmButton.setStyle(YzuiTheme.ButtonStyle.FILLED);
        confirmButton.active = body == null || body.canConfirm();
        if (singleButtonMode) {
            cancelButton = null;
            confirmButton.setFocused(true);
        } else {
            if (extra) {
                secondaryButton = new TransparentButton(right - step, layout.actionY(), actionWidth, YzuiDialog.ACTION_HEIGHT,
                        Component.literal(body.secondaryLabel()), () -> {
                            if (body.secondary()) hide();
                        });
            }
            cancelButton = new TransparentButton(right - (extra ? 2 : 1) * step, layout.actionY(), actionWidth, YzuiDialog.ACTION_HEIGHT,
                    Component.literal(cancelButtonText), () -> {
                        hide();
                        if (onCancel != null)
                            onCancel.run();
                    });
            cancelButton.setStyle(YzuiTheme.ButtonStyle.TEXT);
            if (body != null) body.arrange(layout);
            if (body == null || body.widgets().isEmpty()) cancelButton.setFocused(true);
            else if (body.widgets().stream().noneMatch(AbstractWidget::isFocused)) body.widgets().getFirst().setFocused(true);
        }
    }

    public void show() {
        messageScroll.jump(0);
        animation.show(canvasWidth, canvasHeight);
    }

    /** 自定义正文与宿主页面一起更新，不在渲染时发起请求。 */
    public void tick() {
        if (body != null && isFullyVisible()) {
            body.tick();
            confirmButton.active = body.canConfirm();
        }
    }

    /** 显式取消时调用取消回调，通过服务端撤销或页面移除关闭时只调用 hide。 */
    public void cancel() {
        if (isFullyVisible() && cancelButton != null) cancelButton.onClick(null, false);
    }

    public void hide() {
        if (body != null) {
            body.widgets().forEach(widget -> widget.setFocused(false));
            body.close();
        }
        animation.hide();
    }

    public boolean isVisible() {
        return animation.isVisible();
    }

    public boolean isFullyVisible() {
        return animation.acceptsInput();
    }

    @SuppressWarnings("null")
    public void render(GuiGraphicsExtractor g, int screenWidth, int screenHeight) {
        if (!animation.update(screenWidth, screenHeight))
            return;
        animation.scrim(g);
        var previous = animation.begin(g);
        try {
            YzuiDialog.surface(g, dialogX, dialogY, dialogWidth, dialogHeight);
            var font = Minecraft.getInstance().font;
            YzuiTheme.label(g, font, Component.literal(title), dialogX + YzuiDialog.PADDING, dialogY + YzuiDialog.PADDING,
                    dialogWidth - 2 * YzuiDialog.PADDING, YzuiTheme.text(), false);
            if (body != null) {
                body.render(g, layout);
                return;
            }
            int top = dialogY + YzuiDialog.BODY_TOP, lineHeight = font.lineHeight + 3;
            g.enableScissor(dialogX + YzuiDialog.PADDING, top, dialogX + dialogWidth - YzuiDialog.PADDING, top + messageHeight);
            messageScroll.sample(maxScrollLine());
            int offset = messageScroll.pixels(lineHeight);
            int scrollLine = offset / lineHeight;
            int count = Math.min(lines.size(), scrollLine + Math.max(1, messageHeight / lineHeight) + 1);
            for (int row = scrollLine; row < count; row++) {
                g.text(font, lines.get(row), dialogX + YzuiDialog.PADDING, top + row * lineHeight - offset,
                        YzuiTheme.textMuted(), false);
            }
            g.disableScissor();
        } finally {
            animation.end(g, previous);
        }
    }

    public void renderButtons(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        if (!isVisible())
            return;
        int x = isFullyVisible() ? (int) Math.floor(animation.toLocalX(mouseX)) : -10000;
        int y = isFullyVisible() ? (int) Math.floor(animation.toLocalY(mouseY)) : -10000;
        var previous = animation.begin(g);
        try {
            int lineHeight = Minecraft.getInstance().font.lineHeight + 3;
            if (body == null) {
                scrollbar.draw(g, dialogX, dialogX + dialogWidth - 8, dialogY + YzuiDialog.BODY_TOP, messageHeight,
                        Math.max(1, messageHeight / lineHeight), lines.size(), messageScroll.position(), x, y, 1f);
            } else {
                confirmButton.active = body.canConfirm();
                for (var widget : body.widgets()) widget.extractRenderState(g, x, y, tick);
                if (secondaryButton != null) secondaryButton.render(g, x, y, tick);
            }
            confirmButton.render(g, x, y, tick);
            if (cancelButton != null)
                cancelButton.render(g, x, y, tick);
        } finally {
            animation.end(g, previous);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY) {
        if (!isFullyVisible())
            return isVisible();
        double x = animation.toLocalX(mouseX), y = animation.toLocalY(mouseY);
        var event = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (body != null) {
            for (var widget : body.widgets()) {
                if (!widget.active || !widget.visible || !widget.isMouseOver(x, y)) continue;
                for (var control : controls()) control.setFocused(control == widget);
                widget.mouseClicked(event, false);
                return true;
            }
        }
        if (secondaryButton != null && secondaryButton.isMouseOver(x, y))
            secondaryButton.onClick(event, true);
        else if (confirmButton.isMouseOver(x, y))
            confirmButton.onClick(event, true);
        else if (cancelButton != null && cancelButton.isMouseOver(x, y))
            cancelButton.onClick(event, true);
        return true;
    }

    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!isFullyVisible())
            return isVisible();
        x = animation.toLocalX(x);
        y = animation.toLocalY(y);
        if (x >= dialogX && x < dialogX + dialogWidth && y >= dialogY && y < dialogY + dialogHeight) {
            messageScroll.rows(vertical, maxScrollLine());
        }
        return true;
    }

    /** 当前正文，用于将异步响应路由到仍在显示的表单。 */
    public Body body() { return body; }

    private List<AbstractWidget> controls() {
        List<AbstractWidget> result = new ArrayList<>();
        if (body != null) result.addAll(body.widgets());
        if (cancelButton != null) result.add(cancelButton);
        if (secondaryButton != null) result.add(secondaryButton);
        result.add(confirmButton);
        return result;
    }

    private EditBox focusedInput() {
        if (body != null) {
            for (var widget : body.widgets()) {
                if (widget instanceof EditBox field && field.isFocused()) return field;
            }
        }
        return null;
    }

    /** 消费模态期间的字符输入，不传给底层搜索框。 */
    @SuppressWarnings("null")
    public boolean charTyped(CharacterEvent event) {
        EditBox input = focusedInput();
        if (isFullyVisible() && input != null) input.charTyped(event);
        return isVisible();
    }

    @SuppressWarnings("null")
    public boolean keyPressed(KeyEvent event) {
        if (!isFullyVisible())
            return isVisible();
        if (event.key() == InputConstants.KEY_ESCAPE && cancelButton != null)
            cancelButton.onClick(null, false);
        else if (body != null) {
            if (WidgetFocus.keyPressed(event, controls())) return true;
            EditBox input = focusedInput();
            if (input != null) {
                if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)
                    confirmButton.onClick(null, false);
                else input.keyPressed(event);
            }
        } else if (event.key() == InputConstants.KEY_DOWN || event.key() == InputConstants.KEY_UP) {
            messageScroll.jump(messageScroll.rows(event.key() == InputConstants.KEY_DOWN ? -1 : 1, maxScrollLine()));
        } else
            WidgetFocus.keyPressed(event,
                    singleButtonMode ? List.of(confirmButton) : List.of(cancelButton, confirmButton));
        return true;
    }

    private int maxScrollLine() {
        int lineHeight = Minecraft.getInstance().font.lineHeight + 3;
        return Math.max(0, lines.size() - Math.max(1, messageHeight / lineHeight));
    }
}
