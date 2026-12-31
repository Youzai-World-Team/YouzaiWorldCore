package top.csituka.youzaiworldcore.client.screen.element;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.title.TitleClientState;
import top.csituka.youzaiworldcore.title.TitleDefinition;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** Shift+F 称号子页。菜单负责遮罩与导航，称号列表只在收到新快照或翻页时更新。 */
@SuppressWarnings("null")
public final class TitleMenuElements implements MenuElementGroup {
    private static final String TEXT = "screen.youzaiworldcore.title_management.";
    private static final int MAX_WIDTH = 480, MAX_ROWS = 9;
    private static final int HEADER_HEIGHT = 48, REFRESH_WIDTH = 80;
    private static final int ROW_HEIGHT = 28, ROW_STRIDE = 34;
    private static final int PAGE_LABEL_WIDTH = 72, PAGER_WIDTH = ROW_HEIGHT * 2 + PAGE_LABEL_WIDTH;

    private List<TitleDefinition> titles = List.of();
    private int revision = -1, displayedPage = -1;
    private int page, pages, slots;
    private MenuLayout.Rect content;
    private Component current, owned;

    @Override public boolean isRoot() { return false; }
    @Override public String getTitleText() { return I18n.get(TEXT + "title"); }

    @Override
    public String getSubtitleText() {
        return TitleClientState.loading() ? I18n.get(TEXT + "loading") : null;
    }

    @Override
    public void onShown() {
        TitleClientState.requestRefresh();
        DebugLogger.CLIENT.debug("TitleMenuElements", "已打开文字称号管理页");
    }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        var layout = new MenuLayout(width, height);
        int header = layout.contentHeight() < HEADER_HEIGHT + ROW_STRIDE + ROW_HEIGHT ? 30 : HEADER_HEIGHT;
        // 窗口重排后仍显示原先的首行，页码按新的每页容量换算。
        int first = page * slots;
        slots = Math.clamp((layout.contentHeight() - header - ROW_HEIGHT) / ROW_STRIDE, 1, MAX_ROWS);
        page = first / slots;
        int h = header + slots * ROW_STRIDE + ROW_HEIGHT;
        content = new MenuLayout.Rect(layout.left(MAX_WIDTH), layout.centeredTop(h), layout.contentWidth(MAX_WIDTH), h);
        int footer = content.bottom() - ROW_HEIGHT;
        List<AbstractWidget> buttons = new ArrayList<>();
        var refresh = new TransparentButton(content.right() - REFRESH_WIDTH, content.y(), REFRESH_WIDTH, 24,
                Component.translatable(TEXT + "refresh"), TitleClientState::requestRefresh).setStyle(YzuiTheme.ButtonStyle.TEXT);
        refresh.setTooltip(Tooltip.create(refresh.getMessage()));
        buttons.add(refresh);
        for (int i = 0; i < slots; i++) {
            int slot = i;
            var row = new TransparentButton(content.x(), content.y() + header + i * ROW_STRIDE,
                    content.width(), ROW_HEIGHT, Component.empty(),
                    () -> TitleClientState.equip(titles.get(page * slots + slot).id()));
            row.setTextLeftAligned(true);
            row.setTextInsets(12, 12);
            buttons.add(row);
        }
        var none = new TransparentButton(content.x(), footer, content.width(), ROW_HEIGHT,
                Component.translatable(TEXT + "none"), () -> TitleClientState.equip(""));
        none.setTooltip(Tooltip.create(none.getMessage()));
        buttons.add(none);
        buttons.add(new TransparentButton(content.right() - PAGER_WIDTH, footer, ROW_HEIGHT, ROW_HEIGHT,
                Component.translatable("gui.recipebook.previous_page"), () -> page--).setIcon(MdiIcon.CHEVRON_LEFT));
        buttons.add(new TransparentButton(content.right() - ROW_HEIGHT, footer, ROW_HEIGHT, ROW_HEIGHT,
                Component.translatable("gui.recipebook.next_page"), () -> page++).setIcon(MdiIcon.CHEVRON_RIGHT));
        displayedPage = -1;
        updateButtons(buttons);
        return buttons;
    }

    @Override
    public void updateButtons(List<AbstractWidget> buttons) {
        if (revision != TitleClientState.revision()) {
            revision = TitleClientState.revision();
            titles = TitleClientState.ownedDefinitions();
            current = Component.translatable(TEXT + "current", currentTitleLabel());
            owned = Component.translatable(TEXT + "owned").append(" (" + titles.size() + ")");
        } else if (displayedPage == page) {
            return;
        }
        pages = Math.max(1, (titles.size() + slots - 1) / slots);
        displayedPage = page = Math.clamp(page, 0, pages - 1);
        boolean ready = !TitleClientState.loading();
        buttons.getFirst().active = ready;
        for (int slot = 0; slot < slots; slot++) {
            var row = (TransparentButton) buttons.get(1 + slot);
            int index = page * slots + slot;
            row.visible = index < titles.size();
            row.active = ready && row.visible;
            if (!row.visible) {
                row.setFocused(false);
                continue;
            }
            var title = titles.get(index);
            boolean equipped = title.id().equals(TitleClientState.equippedTitleId());
            row.setMessage(title.asComponent());
            row.setTooltip(Tooltip.create(row.getMessage()));
            row.setLeadingIcon(equipped ? MdiIcon.CHECK : null);
            row.setTextColor(equipped ? YzuiTheme::pageAccent : YzuiTheme::text);
        }
        var none = (TransparentButton) buttons.get(1 + slots);
        boolean unequipped = TitleClientState.equippedTitleId().isBlank();
        none.setLeadingIcon(unequipped ? MdiIcon.CHECK : null);
        none.setStyle(unequipped ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT);
        none.setSize(content.width() - (pages > 1 ? PAGER_WIDTH + 12 : 0), ROW_HEIGHT);
        none.active = ready;
        var previous = buttons.get(2 + slots);
        var next = buttons.get(3 + slots);
        previous.visible = next.visible = pages > 1;
        previous.active = page > 0;
        next.active = page + 1 < pages;
        if (!previous.active) previous.setFocused(false);
        if (!next.active) next.setFocused(false);
        DebugLogger.CLIENT.debug("TitleMenuElements", "称号列表：数量={}，页码={}/{}，每页={}", titles.size(), page + 1, pages, slots);
    }

    private Component currentTitleLabel() {
        String id = TitleClientState.equippedTitleId();
        if (id.isBlank()) return Component.translatable(TEXT + "none");
        return titles.stream().filter(title -> title.id().equals(id)).findFirst()
                .map(TitleDefinition::asComponent).orElse(Component.literal("{" + id + "}"));
    }

    @Override
    public void renderCustomContent(GuiGraphicsExtractor graphics, int width, int height, float alpha,
            float xOffset, int mouseX, int mouseY) {
        var font = Minecraft.getInstance().font;
        int footer = content.bottom() - ROW_HEIGHT;
        int listTop = footer - slots * ROW_STRIDE;
        YzuiTheme.label(graphics, font, current, content.x(), content.y() + 7,
                content.width() - REFRESH_WIDTH - 8, YzuiTheme.text(), false);
        if (listTop - content.y() >= HEADER_HEIGHT)
            YzuiTheme.label(graphics, font, owned, content.x(), listTop - 16, content.width(), YzuiTheme.textMuted(), false);
        if (titles.isEmpty() && !TitleClientState.loading())
            YzuiTheme.label(graphics, font, Component.translatable(TEXT + "empty"), content.x(),
                    (listTop + footer - font.lineHeight) / 2, content.width(), YzuiTheme.textMuted(), true);
        if (pages > 1)
            YzuiTheme.label(graphics, font, Component.literal((page + 1) + " / " + pages),
                    content.right() - PAGER_WIDTH + ROW_HEIGHT, footer + (ROW_HEIGHT - font.lineHeight) / 2,
                    PAGE_LABEL_WIDTH, YzuiTheme.textMuted(), true);
    }
}
