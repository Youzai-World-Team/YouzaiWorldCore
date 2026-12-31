package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiControls;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiPopupAnimation;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 发布页「选取玩家」弹窗。
 * <p>
 * 列出账户系统中全部已注册玩家代号（含离线玩家，数据由
 * {@code MailPlayerListPayload} 写入 {@link MailClientState#registeredPlayers}），
 * 每行一个复选框，顶部提供搜索框。与 {@code MailComposeScreen} 的物品选取弹窗一样，
 * 采用「自绘 + 自行处理输入」的模态实现，不进原版组件树，避免与表单输入框抢焦点。
 * </p>
 * <p>坐标全部为设计空间坐标，由所属界面在缩放矩阵内调用。</p>
 */
@SuppressWarnings("null")
final class MailPlayerPicker {
    private final MailUi actions = new MailUi();
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);

    private static final String MODULE = "MailPlayerPicker";

    private static final int PANEL_WIDTH = 340;
    private static final int PANEL_HEIGHT = 252;
    private static final int ROW_HEIGHT = 17;

    private final YzuiPopupAnimation animation = new YzuiPopupAnimation();
    private YzuiSearchBox search;
    private final YzuiScroll listScroll = new YzuiScroll();
    private final Set<String> selected = new LinkedHashSet<>();
    private Consumer<List<String>> onConfirm;

    private MailUi.Rect panelRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect listRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect invertRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect clearRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect cancelRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect confirmRect = new MailUi.Rect(0, 0, 0, 0);

    boolean isOpen() {
        return animation.isVisible();
    }

    boolean acceptsInput() { return animation.acceptsInput(); }

    /**
     * 打开弹窗。
     *
     * @param preselected 已选中的玩家代号（回填复选框）
     * @param onConfirm   点击「确定」后的回调，参数为最终选中的玩家代号列表
     */
    void open(Collection<String> preselected, Consumer<List<String>> onConfirm) {
        animation.show(MailViewport.DESIGN_WIDTH, MailViewport.DESIGN_HEIGHT);
        Component hint = Component.literal("搜索玩家代号…");
        search = new YzuiSearchBox(Minecraft.getInstance().font, 0, 0, PANEL_WIDTH - 24, 20, hint);
        search.setHint(hint);
        search.setMaxLength(128);
        search.setResponder(value -> listScroll.jump(0));
        search.setFocused(true);
        this.listScroll.jump(0);
        this.onConfirm = onConfirm;
        this.selected.clear();
        if (preselected != null) {
            this.selected.addAll(preselected);
        }
        DebugLogger.CLIENT.debug(MODULE, "打开选取玩家弹窗: 预选 {} 人, 名单 {} 人", this.selected.size(), MailClientState.registeredPlayers.size());
    }
    void close() {
        animation.hide();
        onConfirm = null;
    }

    // ===== 渲染 =====

    /**
     * 绘制弹窗（含遮罩）。
     *
     * @param designWidth  设计空间宽
     * @param designHeight 设计空间高
     */
    void render(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY,
                int designWidth, int designHeight) {
        if (!animation.update(designWidth, designHeight)) return;
        animation.scrim(graphics);
        int localX = (int) Math.floor(animation.toLocalX(mouseX));
        int localY = (int) Math.floor(animation.toLocalY(mouseY));
        var previous = animation.begin(graphics);
        try {
            renderPanel(graphics, font, acceptsInput() ? localX : -10000,
                    acceptsInput() ? localY : -10000, designWidth, designHeight);
        } finally {
            animation.end(graphics, previous);
        }
    }

    private void renderPanel(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY,
                             int designWidth, int designHeight) {
        panelRect = new MailUi.Rect((designWidth - PANEL_WIDTH) / 2, (designHeight - PANEL_HEIGHT) / 2,
                PANEL_WIDTH, PANEL_HEIGHT);
        YzuiDialog.surface(graphics, panelRect.x(), panelRect.y(), panelRect.width(), panelRect.height());

        int x = panelRect.x() + 12;
        graphics.text(font, "选取玩家", x, panelRect.y() + 11, MailUi.textPrimary(), false);
        String counter = "已选 " + selected.size() + " 人";
        graphics.text(font, counter, panelRect.right() - font.width(counter) - 12, panelRect.y() + 11,
                MailUi.textSecondary(), false);

        // ===== 搜索框 =====
        search.setRectangle(panelRect.width() - 24, 20, x, panelRect.y() + 28);
        search.extractRenderState(graphics, mouseX, mouseY, 0);

        listRect = new MailUi.Rect(x, search.getBottom() + 8, panelRect.width() - 24, 140);
        MailUi.roundedRect(graphics, listRect.x(), listRect.y(), listRect.width(), listRect.height(), 4,
                YzuiTheme.surfaceLow());

        List<String> filtered = filteredNames();
        int visibleRows = Math.max(1, listRect.height() / ROW_HEIGHT);
        listScroll.sample(filtered.size() - visibleRows);

        if (MailClientState.registeredPlayers.isEmpty()) {
            MailUi.centeredText(graphics, font, net.minecraft.network.chat.Component.literal("正在加载玩家名单..."),
                    listRect, MailUi.textMuted());
        } else if (filtered.isEmpty()) {
            MailUi.centeredText(graphics, font, net.minecraft.network.chat.Component.literal("没有匹配的玩家代号"),
                    listRect, MailUi.textMuted());
        } else {
            int scrollOffset = listScroll.rowAt(0, ROW_HEIGHT);
            int end = Math.min(filtered.size(), scrollOffset + visibleRows + 1);
            graphics.enableScissor(listRect.x(), listRect.y(), listRect.right(), listRect.y() + visibleRows * ROW_HEIGHT);
            for (int i = scrollOffset; i < end; i++) {
                String name = filtered.get(i);
                int rowY = listRect.y() + i * ROW_HEIGHT - listScroll.pixels(ROW_HEIGHT);
                MailUi.Rect rowRect = new MailUi.Rect(listRect.x(), rowY, listRect.width(), ROW_HEIGHT);
                boolean hovered = rowRect.contains(mouseX, mouseY);
                if (hovered) {
                    graphics.fill(rowRect.x(), rowRect.y(), rowRect.right(), rowRect.bottom(), YzuiTheme.surfaceHigh());
                }
                actions.rowWave(graphics, name, rowRect);
                boolean checked = selected.contains(name);
                int boxX = rowRect.x() + 8;
                int boxY = rowRect.y() + 4;
                graphics.fill(boxX, boxY, boxX + 10, boxY + 10, checked ? YzuiTheme.primary() : YzuiTheme.outline());
                graphics.fill(boxX + 1, boxY + 1, boxX + 9, boxY + 9, checked ? YzuiTheme.primary() : YzuiTheme.surface());
                if (checked) {
                    YzuiControls.check(graphics, boxX + 5, boxY + 5, 7, YzuiTheme.onPrimary());
                }
                graphics.text(font, MailUi.ellipsize(font, name, rowRect.width() - 36), rowRect.x() + 24,
                        rowRect.y() + 5, checked ? MailUi.textPrimary() : YzuiTheme.textMuted(), false);
            }

            graphics.disableScissor();
            if (filtered.size() > visibleRows) {
                scrollbar.draw(graphics, listRect.x(), listRect.right() - 4, listRect.y(), listRect.height(),
                        visibleRows, filtered.size(), listScroll.position(), mouseX, mouseY, 1f);
            }
        }

        // ===== 底部按钮 =====
        int buttonY = panelRect.bottom() - 34;
        invertRect = new MailUi.Rect(x, buttonY, 50, 22);
        clearRect = new MailUi.Rect(invertRect.right() + 8, buttonY, 50, 22);
        confirmRect = new MailUi.Rect(panelRect.right() - 62, buttonY, 50, 22);
        cancelRect = new MailUi.Rect(confirmRect.x() - 58, buttonY, 50, 22);
        actions.button(graphics, font, invertRect, "反选", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                invertRect.contains(mouseX, mouseY), !filtered.isEmpty());
        actions.button(graphics, font, clearRect, "清空", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                clearRect.contains(mouseX, mouseY), !selected.isEmpty());
        actions.button(graphics, font, cancelRect, "取消", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                cancelRect.contains(mouseX, mouseY), true);
        actions.button(graphics, font, confirmRect, "确定", YzuiTheme.primary(), YzuiTheme.onPrimary(),
                confirmRect.contains(mouseX, mouseY), true);
    }

    // ===== 输入 =====

    /** 处理点击；弹窗打开时始终吞掉事件（模态）。 */
    boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isOpen()) {
            return false;
        }
        if (!acceptsInput()) return true;
        double mouseX = animation.toLocalX(event.x()), mouseY = animation.toLocalY(event.y());
        if (search.mouseClicked(new MouseButtonEvent(mouseX, mouseY, event.buttonInfo()), doubleClick)) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (actions.press(confirmRect, mouseX, mouseY)) {
            List<String> result = new ArrayList<>(selected);
            Consumer<List<String>> callback = onConfirm;
            close();
            if (callback != null) {
                callback.accept(result);
            }
            DebugLogger.CLIENT.debug(MODULE, "确认选取玩家: {} 人", result.size());
            return true;
        }
        if (actions.press(cancelRect, mouseX, mouseY)) {
            close();
            return true;
        }
        if (actions.press(clearRect, mouseX, mouseY)) {
            selected.clear();
            return true;
        }
        if (actions.press(invertRect, mouseX, mouseY)) {
            List<String> filtered = filteredNames();
            for (String name : filtered) {
                if (!selected.remove(name)) {
                    selected.add(name);
                }
            }
            return true;
        }
        if (listRect.contains(mouseX, mouseY)) {
            List<String> filtered = filteredNames();
            int index = listScroll.rowAt(mouseY - listRect.y(), ROW_HEIGHT);
            if (mouseY - listRect.y() < Math.max(1, listRect.height() / ROW_HEIGHT) * ROW_HEIGHT && index >= 0 && index < filtered.size()) {
                String name = filtered.get(index);
                int rowY = listRect.y() + index * ROW_HEIGHT - listScroll.pixels(ROW_HEIGHT);
                actions.press(name, new MailUi.Rect(listRect.x(), rowY, listRect.width(), ROW_HEIGHT), mouseX, mouseY);
                if (!selected.remove(name)) {
                    selected.add(name);
                }
            }
            return true;
        }
        if (!panelRect.contains(mouseX, mouseY)) {
            // 点击面板外视为取消
            close();
        }
        return true;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!isOpen()) {
            return false;
        }
        if (!acceptsInput()) return true;
        mouseX = animation.toLocalX(mouseX);
        mouseY = animation.toLocalY(mouseY);
        if (listRect.contains(mouseX, mouseY)) {
            int visibleRows = Math.max(1, listRect.height() / ROW_HEIGHT);
            int maxOffset = Math.max(0, filteredNames().size() - visibleRows);
            listScroll.rows(delta, maxOffset);
        }
        return true;
    }

    /** 搜索框优先处理编辑和清空，再由弹窗接收退出及确认。 */
    boolean keyPressed(KeyEvent event) {
        if (!isOpen()) {
            return false;
        }
        if (!acceptsInput()) return true;
        if (search.keyPressed(event)) return true;
        switch (event.key()) {
            case InputConstants.KEY_ESCAPE -> close();
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                List<String> result = new ArrayList<>(selected);
                Consumer<List<String>> callback = onConfirm;
                close();
                if (callback != null) {
                    callback.accept(result);
                }
            }
            default -> { }
        }
        return true;
    }

    boolean charTyped(CharacterEvent event) {
        if (acceptsInput()) search.charTyped(event);
        return true;
    }

    /** 按搜索词过滤后的玩家代号列表。 */
    private List<String> filteredNames() {
        List<String> all = MailClientState.registeredPlayers;
        String query = search.getValue();
        if (query.isBlank()) {
            return all;
        }
        String lower = query.toLowerCase(java.util.Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String name : all) {
            if (name.toLowerCase(java.util.Locale.ROOT).contains(lower)) {
                result.add(name);
            }
        }
        return result;
    }
}
