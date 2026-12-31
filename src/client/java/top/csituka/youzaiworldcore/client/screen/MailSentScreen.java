package top.csituka.youzaiworldcore.client.screen;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.network.MailRecallPayload;
import top.csituka.youzaiworldcore.network.MailSentListRequestPayload;
import top.csituka.youzaiworldcore.network.MailStreamCodecs;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/**
 * 管理员已发送邮件列表，支持刷新、编辑与撤回。
 * <p>已过期的邮件不再提供编辑与撤回入口（撤回对已过期邮件无意义，编辑亦无法再被领取）。</p>
 */
@SuppressWarnings("null")
public class MailSentScreen extends MailBaseScreen {
    private final MailUi actions = new MailUi();
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);

    private static final String MODULE = "MailSentScreen";
    private boolean compact() { return pageRect.width() < 700; }
    private int rowHeight() { return compact() ? 62 : 46; }
    private int actionX() { return compact() ? tableRect.right() - 98 : tableRect.x() + tableRect.width() * 80 / 100; }

    private final YzuiScroll listScroll = new YzuiScroll();
    private MailUi.Rect pageRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect tableRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect refreshRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect backRect = new MailUi.Rect(0, 0, 0, 0);
    private MailUi.Rect closeRect = new MailUi.Rect(0, 0, 0, 0);

    public MailSentScreen() {
        this(null);
    }

    public MailSentScreen(net.minecraft.client.gui.screens.Screen parent) {
        super(Component.translatable("youzaiworldcore.message.gui.mail.sent.title"), parent);
    }

    @Override
    protected void init() {
        super.init();
        DebugLogger.CLIENT.debug(MODULE, "已打开已发送邮件页面");
    }

    @Override
    protected void renderMailContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        pageRect = MailUi.centeredPage(824, 464, viewport.width(), viewport.height());
        MailUi.drawPage(graphics, pageRect);
        renderHeader(graphics, mouseX, mouseY);
        renderTable(graphics, mouseX, mouseY);
        renderWidgets(graphics, mouseX, mouseY, partialTick);
    }

    private void renderHeader(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int titleX = pageRect.x() + 34;
        int titleY = pageRect.y() + (compact() ? 16 : 34);
        MdiIcon.SEND.render(graphics, titleX, titleY, 14, MailUi.textPrimary());
        graphics.pose().pushMatrix();
        graphics.pose().scale(1.45f, 1.45f);
        graphics.text(font, "已发送邮件", (int) ((titleX + 28) / 1.45f), (int) (titleY / 1.45f),
                MailUi.textPrimary(), false);
        graphics.pose().popMatrix();

        int buttonY = pageRect.y() + (compact() ? 42 : 34);
        closeRect = new MailUi.Rect(pageRect.right() - (compact() ? 58 : 80), buttonY, 46, 22);
        backRect = new MailUi.Rect(closeRect.x() - 54, buttonY, 46, 22);
        refreshRect = new MailUi.Rect(backRect.x() - 56, buttonY, 48, 22);
        actions.button(graphics, font, refreshRect, "刷新", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                refreshRect.contains(mouseX, mouseY), true);
        actions.button(graphics, font, backRect, "返回", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                backRect.contains(mouseX, mouseY), true);
        actions.button(graphics, font, closeRect, "关闭", YzuiTheme.primaryContainer(), YzuiTheme.onPrimaryContainer(),
                closeRect.contains(mouseX, mouseY), true);
    }

    private void renderTable(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        tableRect = new MailUi.Rect(pageRect.x() + (compact() ? 12 : 34), pageRect.y() + 76,
                pageRect.width() - (compact() ? 24 : 68), pageRect.height() - 88);
        MailUi.roundedRect(graphics, tableRect.x(), tableRect.y(), tableRect.width(), tableRect.height(), 5,
                MailUi.panelBackground());
        graphics.fill(tableRect.x(), tableRect.y(), tableRect.right(), tableRect.y() + 30, MailUi.panelHeader());

        int subjectX = tableRect.x() + 14;
        int scopeX = tableRect.x() + tableRect.width() * 29 / 100;
        int sentTimeX = tableRect.x() + tableRect.width() * 50 / 100;
        int expireX = tableRect.x() + tableRect.width() * 68 / 100;
        int actionX = actionX();
        int headerY = tableRect.y() + 10;
        graphics.text(font, "主题", subjectX, headerY, MailUi.textSecondary(), false);
        if (!compact()) graphics.text(font, "接收范围", scopeX, headerY, MailUi.textSecondary(), false);
        if (!compact()) graphics.text(font, "发送时间", sentTimeX, headerY, MailUi.textSecondary(), false);
        if (!compact()) graphics.text(font, "到期", expireX, headerY, MailUi.textSecondary(), false);
        graphics.text(font, "操作", actionX, headerY, MailUi.textSecondary(), false);

        List<MailStreamCodecs.MailSummary> entries = sortedEntries();
        if (entries.isEmpty()) {
            MailUi.centeredText(graphics, font, Component.literal("暂未发送邮件"),
                    new MailUi.Rect(tableRect.x(), tableRect.y() + 30, tableRect.width(), tableRect.height() - 30),
                    MailUi.textMuted());
            return;
        }

        int visibleRows = visibleRows();
        listScroll.sample(entries.size() - visibleRows);
        int scrollOffset = listScroll.rowAt(0, rowHeight());
        int end = Math.min(entries.size(), scrollOffset + visibleRows + 1);
        graphics.enableScissor(tableRect.x(), tableRect.y() + 30, tableRect.right(), tableRect.y() + 30 + visibleRows * rowHeight());
        for (int i = scrollOffset; i < end; i++) {
            MailStreamCodecs.MailSummary summary = entries.get(i);
            int rowY = tableRect.y() + 30 + i * rowHeight() - listScroll.pixels(rowHeight());
            MailUi.Rect rowRect = new MailUi.Rect(tableRect.x(), rowY, tableRect.width(), rowHeight());
            boolean hovered = rowRect.contains(mouseX, mouseY);
            int background = hovered ? MailUi.rowHovered()
                    : (i % 2 == 0 ? MailUi.panelBackground() : MailUi.rowAlternate());
            graphics.fill(rowRect.x(), rowRect.y(), rowRect.right(), rowRect.bottom(), background);

            if (compact()) {
                graphics.text(font, MailUi.ellipsize(font, summary.title(), actionX - subjectX - 10), subjectX, rowY + 10, MailUi.textPrimary(), false);
                String info = summary.scopeSummary() + " · " + new SimpleDateFormat("MM/dd HH:mm").format(new Date(summary.sentTime()));
                graphics.text(font, MailUi.ellipsize(font, info, tableRect.width() - 28), subjectX, rowY + 40, MailUi.textSecondary(), false);
                if (isExpired(summary)) graphics.text(font, "已过期", actionX, rowY + 18, MailUi.red(), false);
                else {
                    actions.button(graphics, font, editRect(rowY, actionX), "编辑", YzuiTheme.secondaryContainer(), MailUi.yellow(), editRect(rowY, actionX).contains(mouseX, mouseY), true);
                    actions.button(graphics, font, recallRect(rowY, actionX), "撤回", YzuiTheme.errorContainer(), YzuiTheme.error(), recallRect(rowY, actionX).contains(mouseX, mouseY), true);
                }
                continue;
            }
            int textY = rowY + 18;
            graphics.text(font, MailUi.ellipsize(font, summary.title(), scopeX - subjectX - 18),
                    subjectX, textY, MailUi.textPrimary(), false);
            graphics.text(font, MailUi.ellipsize(font, summary.scopeSummary(), sentTimeX - scopeX - 18),
                    scopeX, textY, YzuiTheme.textMuted(), false);
            String sentAt = new SimpleDateFormat("MM/dd HH:mm").format(new Date(summary.sentTime()));
            graphics.text(font, sentAt, sentTimeX, textY, MailUi.textSecondary(), false);

            boolean expired = isExpired(summary);
            if (summary.expireTime() == null) {
                graphics.text(font, "永久", expireX, textY, MailUi.green(), false);
            } else if (expired) {
                graphics.text(font, "已过期", expireX, textY, MailUi.red(), false);
            } else {
                long remain = summary.expireTime() - System.currentTimeMillis();
                long days = Math.max(1, (remain + 86_399_999L) / 86_400_000L);
                graphics.text(font, "剩余 " + days + "d", expireX, textY, MailUi.green(), false);
            }

            if (expired) {
                // 已过期：不提供编辑与撤回，仅提示状态
                graphics.text(font, "已过期，不可操作", actionX, textY, MailUi.textMuted(), false);
            } else {
                MailUi.Rect edit = editRect(rowY, actionX);
                MailUi.Rect recall = recallRect(rowY, actionX);
                actions.button(graphics, font, edit, "编辑", YzuiTheme.secondaryContainer(), MailUi.yellow(),
                        edit.contains(mouseX, mouseY), true);
                actions.button(graphics, font, recall, "撤回", YzuiTheme.errorContainer(), YzuiTheme.error(),
                        recall.contains(mouseX, mouseY), true);
            }
        }

        graphics.disableScissor();
        if (entries.size() > visibleRows) {
            scrollbar.draw(graphics, tableRect.x(), tableRect.right() - 3, tableRect.y() + 32, tableRect.height() - 36,
                    visibleRows, entries.size(), listScroll.position(), mouseX, mouseY, 1f);
        }

        if (!compact()) graphics.text(font, "已领取奖励附件的邮件不可编辑；已过期的邮件不再提供编辑与撤回",
                tableRect.x() + 14, tableRect.bottom() - 18, MailUi.textMuted(), false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (isExiting()) return true;
        double mouseX = viewport.toDesignX(event.x());
        double mouseY = viewport.toDesignY(event.y());
        if (actions.press(refreshRect, mouseX, mouseY)) {
            ClientPlayNetworking.send(new MailSentListRequestPayload());
            MailToast.show("正在刷新已发送邮件...", true);
            DebugLogger.CLIENT.debug(MODULE, "已请求刷新已发送邮件");
            return true;
        }
        if (actions.press(backRect, mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (actions.press(closeRect, mouseX, mouseY)) {
            closeToGame();
            return true;
        }

        List<MailStreamCodecs.MailSummary> entries = sortedEntries();
        if (!tableRect.contains(mouseX, mouseY) || mouseY < tableRect.y() + 30
                || mouseY >= tableRect.y() + 30 + visibleRows() * rowHeight()) return false;
        int actionX = actionX();
        int visibleRows = visibleRows();
        int scrollOffset = listScroll.rowAt(0, rowHeight());
        int end = Math.min(entries.size(), scrollOffset + visibleRows + 1);
        for (int i = scrollOffset; i < end; i++) {
            MailStreamCodecs.MailSummary summary = entries.get(i);
            if (isExpired(summary)) {
                continue;
            }
            int rowY = tableRect.y() + 30 + i * rowHeight() - listScroll.pixels(rowHeight());
            if (actions.press(editRect(rowY, actionX), mouseX, mouseY)) {
                MailNavigationRequests.edit(this, summary.mailId());
                DebugLogger.CLIENT.debug(MODULE, "已请求编辑邮件: mailId={}", summary.mailId());
                return true;
            }
            if (actions.press(recallRect(rowY, actionX), mouseX, mouseY)) {
                ClientPlayNetworking.send(new MailRecallPayload(summary.mailId()));
                MailClientState.currentSentList.removeIf(entry -> entry.mailId().equals(summary.mailId()));
                DebugLogger.CLIENT.debug(MODULE, "已请求撤回邮件: mailId={}", summary.mailId());
                return true;
            }
        }
        return super.mouseClicked(event, isActuallyClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isExiting()) return true;
        double designX = viewport.toDesignX(mouseX);
        double designY = viewport.toDesignY(mouseY);
        if (!tableRect.contains(designX, designY)) {
            return false;
        }
        int visibleRows = visibleRows();
        int maxOffset = Math.max(0, sortedEntries().size() - visibleRows);
        listScroll.rows(scrollY, maxOffset);
        return true;
    }

    private MailUi.Rect editRect(int rowY, int actionX) {
        return new MailUi.Rect(actionX, rowY + 11, 38, 24);
    }

    private MailUi.Rect recallRect(int rowY, int actionX) {
        return new MailUi.Rect(actionX + 46, rowY + 11, 38, 24);
    }

    private int visibleRows() {
        return Math.max(1, (tableRect.height() - (compact() ? 30 : 55)) / rowHeight());
    }

    private static boolean isExpired(MailStreamCodecs.MailSummary summary) {
        return summary.expireTime() != null && System.currentTimeMillis() > summary.expireTime();
    }

    private List<MailStreamCodecs.MailSummary> sortedEntries() {
        return MailClientState.currentSentList.stream()
                .sorted(Comparator.comparingLong(MailStreamCodecs.MailSummary::sentTime).reversed())
                .toList();
    }

    /** 返回上一层（收件箱），而非直接关闭界面。 */
    @Override
    public void onClose() {
        MailToast.clear();
        top.csituka.youzaiworldcore.client.animation.GuiAnimationController.setScreenImmediately(
                net.minecraft.client.Minecraft.getInstance().gui, parent == null ? new MailScreen() : parent);
    }
}
