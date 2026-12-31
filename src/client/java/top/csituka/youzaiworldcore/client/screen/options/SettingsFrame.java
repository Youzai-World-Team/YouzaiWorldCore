package top.csituka.youzaiworldcore.client.screen.options;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiTabBar;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride;

/** 顶部标题与搜索、单行分页栏、分组列表和底部操作共用一条居中的内容列。 */
final class SettingsFrame {
    final int bodyX, bodyY, bodyWidth, bodyHeight;
    final SettingsList content;
    final EditBox search;
    private final Screen screen;
    private final boolean compactDialog;
    private final int x, y, width, height;
    private final List<AbstractWidget> chrome = new ArrayList<>();
    private final Consumer<AbstractWidget> addWidget;
    private final YzuiTabBar tabs;
    private final List<AbstractWidget> footer;
    private final TransparentButton back;
    private final List<SettingsList.Row> sections;

    SettingsFrame(Screen screen, List<SettingsList.Row> rows, List<AbstractWidget> footer,
            Consumer<AbstractWidget> addWidget, String query, double scroll, boolean searchable) {
        this(screen, rows, footer, addWidget, query, scroll, searchable, null);
    }

    SettingsFrame(Screen screen, List<SettingsList.Row> rows, List<AbstractWidget> footer,
            Consumer<AbstractWidget> addWidget, String query, double scroll, boolean searchable,
            SettingsList.Row selectedSection) {
        this(screen, rows, footer, addWidget, query, scroll, searchable, selectedSection, new SettingsViewState());
    }

    @SuppressWarnings("null")
    SettingsFrame(Screen screen, List<SettingsList.Row> rows, List<AbstractWidget> footer,
            Consumer<AbstractWidget> addWidget, String query, double scroll, boolean searchable,
            SettingsList.Row selectedSection, SettingsViewState viewState) {
        this.screen = screen;
        this.addWidget = addWidget;
        this.footer = List.copyOf(footer);
        compactDialog = screen instanceof YzuiOptionsScreen options && options.isPopup();
        width = compactDialog ? YzuiDialog.widthFor(screen.width) : Math.min(484, screen.width - 24);
        var font = Minecraft.getInstance().font;
        // 标题最多三行，长说明和网址留在可滚动正文中，避免挤出底部操作。
        int titleHeight = compactDialog
                ? Math.clamp(font.split(screen.getTitle(), Math.max(1, width - 2 * YzuiDialog.PADDING)).size(), 1, 3)
                        * (font.lineHeight + 2)
                : 0;
        sections = searchable ? rows.stream().filter(row -> row.navigation).toList() : List.of();
        boolean hasTabs = sections.size() > 1;
        int titleBottom = compactDialog ? YzuiDialog.PADDING + titleHeight + 8 : 44 + (hasTabs ? YzuiTabBar.HEIGHT + 8 : 0);
        int messageHeight = compactDialog
                ? rows.stream().mapToInt(row -> row.heightFor(Math.max(1, width - 36))).sum() + 4
                : 0;
        height = compactDialog ? Math.min(screen.height - 2 * YzuiDialog.PADDING, titleBottom + Math.max(24, messageHeight) + YzuiDialog.FOOTER)
                : screen.height - 20;
        x = (screen.width - width) / 2;
        y = compactDialog ? (screen.height - height) / 2 : 10;
        boolean unified = screen instanceof YzuiOptionsScreen options && options.isUnified();
        bodyX = x + (compactDialog ? 12 : 16);
        bodyY = y + titleBottom;
        bodyWidth = width - 24;
        bodyHeight = Math.max(compactDialog ? 24 : 40, height - titleBottom - (compactDialog ? YzuiDialog.FOOTER : 44));

        back = new TransparentButton(bodyX, y + 12, 28, 26, Component.translatable("gui.back"), screen::onClose)
                .setIcon(MdiIcon.CHEVRON_LEFT);
        back.setStyle(YzuiTheme.ButtonStyle.TEXT);
        back.setTooltip(Tooltip.create(Component.translatable("gui.back")));
        back.active = screen.shouldCloseOnEsc();
        if (!compactDialog)
            addChrome(back);
        Component searchLabel = unified
                ? YzuiOptionsScreen.text("search.all")
                : YzuiOptionsScreen.text("search");
        int searchWidth = Math.min(188, bodyWidth / 2);
        search = new YzuiSearchBox(font, bodyX + bodyWidth - 10 - searchWidth, y + 15, searchWidth, 20, searchLabel);
        search.setHint(searchLabel);
        search.setMaxLength(128);
        search.setValue(query);
        search.visible = searchable;
        search.active = searchable;
        if (searchable)
            addChrome(search);

        content = new SettingsList(bodyX, bodyY, bodyWidth, bodyHeight, searchable, screen.width);
        content.useViewState(viewState);
        content.setRows(rows, query, hasTabs || unified, selectedSection);
        if (scroll > 0)
            content.setScrollAmount(scroll);
        search.setResponder(content::filter);
        if (hasTabs) {
            tabs = new YzuiTabBar(content.getRowLeft(), y + 42, content.getRowWidth(),
                    YzuiOptionsScreen.text("sections"), sections.stream().map(row -> row.label).toList(),
                    sections.indexOf(content.activeSection()), index -> {
                        content.showSection(sections.get(index));
                        if (!search.getValue().isEmpty())
                            search.setValue("");
                    });
            addChrome(tabs);
        } else {
            tabs = null;
        }
        addWidget.accept(content);

        int total = Math.max(1, footer.size());
        int footerWidth = compactDialog ? width - 2 * YzuiDialog.PADDING : content.getRowWidth();
        int gap = compactDialog ? YzuiDialog.GAP : 8;
        int buttonWidth = Math.min(compactDialog ? 92 : 170, Math.max(1, (footerWidth - (total - 1) * gap) / total));
        int left = (compactDialog ? x + width - YzuiDialog.PADDING : content.getRowLeft() + footerWidth)
                - (buttonWidth * total + (total - 1) * gap);
        for (int i = 0; i < footer.size(); i++) {
            // 原版确认页把肯定操作放在第一项，保留控件身份及其延时解锁、回调和旁白。
            int index = compactDialog ? (i + 1) % total : i;
            AbstractWidget button = footer.get(index);
            if (compactDialog) YzuiStyleOverride.set(button, index == 0
                    ? YzuiStyleOverride.STYLE_DIALOG_PRIMARY : YzuiStyleOverride.STYLE_DIALOG_SECONDARY);
            button.setRectangle(buttonWidth, compactDialog ? YzuiDialog.ACTION_HEIGHT : 24, left + i * (buttonWidth + gap),
                    y + height - (compactDialog ? YzuiDialog.PADDING + YzuiDialog.ACTION_HEIGHT : 34));
            addChrome(button);
        }
    }

    private void addChrome(AbstractWidget widget) {
        chrome.add(widget);
        addWidget.accept(widget);
    }

    @SuppressWarnings("null")
    void render(GuiGraphicsExtractor g) {
        content.refreshFont();
        if (tabs != null)
            tabs.setSelected(sections.indexOf(content.activeSection()));
        // 普通设置页已由 YzuiBackdrop 绘制整屏遮罩，只有确认弹窗需要独立卡片。
        if (compactDialog) YzuiDialog.surface(g, x, y, width, height);
        var font = Minecraft.getInstance().font;
        if (compactDialog) {
            YzuiTheme.wrapped(g, font, screen.getTitle(), x + YzuiDialog.PADDING, y + YzuiDialog.PADDING, width - 2 * YzuiDialog.PADDING,
                    Math.max(1, (bodyY - y - YzuiDialog.PADDING - 8) / (font.lineHeight + 2)), YzuiTheme.text());
        } else {
            int right = search.visible ? search.getX() - 8 : x + width - 16;
            YzuiTheme.label(g, font, screen.getTitle(), x + 48, y + 20, right - x - 48, YzuiTheme.text(), false);
        }
        if (content.children().isEmpty() && content.visible) {
            YzuiTheme.label(g, font, YzuiOptionsScreen.text("empty"), bodyX + 12, content.getY() + 20,
                    bodyWidth - 24, YzuiTheme.textMuted(), true);
        }
    }

    private void setChromeActive(boolean active) {
        for (AbstractWidget widget : chrome) {
            // 原版完成按钮的禁用状态由语言、游戏规则等各自维护。
            if (!footer.contains(widget))
                widget.active = active;
        }
    }

    void updateBackState() {
        back.active = screen.shouldCloseOnEsc();
    }

    @SuppressWarnings("null")
    void setBusy(Component message) {
        boolean active = message == null;
        setChromeActive(active);
        for (AbstractWidget button : footer) {
            button.active = active;
            button.setMessage(active ? Component.translatable("gui.done") : message);
        }
        updateBackState();
    }

    void restoreFocus(AbstractWidget widget) {
        if (widget == null)
            return;
        if (widget instanceof YzuiTabBar && tabs != null) {
            screen.setFocused(tabs);
            return;
        }
        if (chrome.contains(widget)) {
            screen.setFocused(widget);
            return;
        }
        for (SettingsList.Row row : content.children()) {
            for (AbstractWidget control : row.widgets) {
                if (SettingsChoiceControl.source(control) == SettingsChoiceControl.source(widget)) {
                    screen.setFocused(content);
                    content.setFocused(row);
                    row.setFocused(control);
                    return;
                }
            }
        }
    }
}
