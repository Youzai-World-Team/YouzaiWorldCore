package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.mail.Mail;
import top.csituka.youzaiworldcore.mail.MailAttachment;
import top.csituka.youzaiworldcore.mail.AttachmentType;
import top.csituka.youzaiworldcore.mail.MailRef;
import top.csituka.youzaiworldcore.mail.MailType;
import top.csituka.youzaiworldcore.network.MailActionPayload;
import top.csituka.youzaiworldcore.network.MailOpenPayload;
import top.csituka.youzaiworldcore.network.MailStreamCodecs;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.util.ItemStackNbtUpgrader;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** 收件列表、分类、正文和附件共用同一份选择状态，坐标由所在页面提供。 */
@SuppressWarnings("null")
public final class MailInbox {
    private static final String MODULE = "MailScreen";
    private static final MailUi.Rect EMPTY = new MailUi.Rect(0, 0, 0, 0);
    private static final DateTimeFormatter ROW_TIME = DateTimeFormatter.ofPattern("MM/dd HH:mm")
            .withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DETAIL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());
    private final Font font = Minecraft.getInstance().font;
    private final MailViewport viewport;
    private final MailUi actions = new MailUi();
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private boolean compact;
    private Filter activeFilter = Filter.ALL;
    private UUID selectedMailId;
    private final YzuiScroll listScroll = new YzuiScroll();
    private final YzuiScroll detailMotion = new YzuiScroll();
    private int maxDetailScroll;
    private boolean detailVisible;

    private MailUi.Rect pageRect = EMPTY;
    private MailUi.Rect listRect = EMPTY;
    private MailUi.Rect detailRect = EMPTY;
    private MailUi.Rect deleteReadRect = EMPTY;
    private MailUi.Rect purgeExpiredRect = EMPTY;
    private MailUi.Rect claimRect = EMPTY;
    private MailUi.Rect starRect = EMPTY;
    private MailUi.Rect deleteRect = EMPTY;
    private final MailUi.Rect[] tabRects = new MailUi.Rect[Filter.values().length];

    /** 菜单页直接使用菜单的逻辑坐标，独立信箱另有自己的缩放视口。 */
    public MailInbox() {
        this(null);
    }

    MailInbox(MailViewport viewport) {
        this.viewport = viewport;
    }

    /** 只在打开信箱时请求快照，切页预览和重新排版不触发请求。 */
    public static void request() {
        ClientPlayNetworking.send(new MailOpenPayload());
        DebugLogger.CLIENT.debug(MODULE, "已打开玩家信箱");
    }

    private int rowHeight() {
        return compact && pageRect.height() < 200 ? 34 : 46;
    }

    /** 在调用方预留的内容区内排列分类、收件列表、详情和底部操作。 */
    public void render(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean compact,
            int mouseX, int mouseY) {
        this.compact = compact;
        pageRect = new MailUi.Rect(x, y, width, height);
        List<MailStreamCodecs.MailRefAndMail> inbox = visibleInbox();
        var selected = resolveSelection(inbox);
        if (selected == null) {
            detailVisible = false;
            selectedMailId = null;
        }
        java.util.Arrays.fill(tabRects, null);
        claimRect = starRect = deleteRect = deleteReadRect = purgeExpiredRect = EMPTY;
        if (inbox.isEmpty()) {
            listRect = detailRect = EMPTY;
            renderEmptyState(graphics);
            return;
        }
        if (!showingDetail()) {
            renderTabs(graphics, mouseX, mouseY, inbox);
            renderBatchActions(graphics, mouseX, mouseY, inbox);
        }
        renderMailbox(graphics, mouseX, mouseY, inbox, selected);
    }

    private void renderTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
            List<MailStreamCodecs.MailRefAndMail> inbox) {
        int unread = (int) inbox.stream().filter(pair -> !pair.ref().isRead()).count();
        int starred = (int) inbox.stream().filter(pair -> pair.ref().isStarred()).count();
        String[] labels = { "全部", "未读 (" + unread + ")", "已收藏 (" + starred + ")" };
        int x = pageRect.x();
        int y = pageRect.y();
        int[] widths = { 45, 78, 92 };

        for (int i = 0; i < labels.length; i++) {
            MailUi.Rect rect = new MailUi.Rect(x, y, widths[i], 26);
            tabRects[i] = rect;
            int color = activeFilter.ordinal() == i || rect.contains(mouseX, mouseY) ? MailUi.textPrimary() : MailUi.textSecondary();
            actions.wave(graphics, rect, 6, 0, YzuiTheme.primary());
            graphics.text(font, labels[i], rect.x(), rect.y() + 5, color, false);
            if (activeFilter.ordinal() == i) {
                graphics.fill(rect.x(), rect.bottom() - 2, rect.right() - 12, rect.bottom(), viewport == null ? YzuiTheme.pageAccent() : MailUi.yellow());
            }
            x += widths[i] + 8;
        }
    }

    private void renderMailbox(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
            List<MailStreamCodecs.MailRefAndMail> inbox, MailStreamCodecs.MailRefAndMail selected) {
        // 菜单中发布和已发送按钮与分类同行，窄屏展开详情时仍为它们留出空间。
        int top = pageRect.y() + (!showingDetail() || viewport == null && MailClientState.canSend ? 34 : 0);
        int height = pageRect.bottom() - top - (showingDetail() ? 0 : 31);
        int width = pageRect.width();
        if (showingDetail()) {
            listRect = EMPTY;
            detailRect = new MailUi.Rect(pageRect.x(), top, width, height);
            renderDetailPanel(graphics, mouseX, mouseY, selected);
            return;
        }
        int listWidth = compact ? width : Math.clamp((int) (width * 0.37f), 220, 275);
        listRect = new MailUi.Rect(pageRect.x(), top, listWidth, height);
        var filtered = filteredInbox(inbox);
        renderListPanel(graphics, mouseX, mouseY, filtered);
        if (compact) {
            detailRect = EMPTY;
            return;
        }
        detailRect = new MailUi.Rect(listRect.right() + 16, top, width - listWidth - 16, height);
        if (selected != null) {
            renderDetailPanel(graphics, mouseX, mouseY, selected);
        } else {
            String hint = filtered.isEmpty() ? "当前分类暂无邮件" : "请选择一封邮件查看详情";
            MailUi.centeredText(graphics, font, Component.literal(hint), detailRect, MailUi.textSecondary());
        }
    }

    private void renderListPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
            List<MailStreamCodecs.MailRefAndMail> entries) {
        graphics.text(font, "收件箱", listRect.x() + 12, listRect.y() + 10, MailUi.textPrimary(), false);
        String count = "共 " + entries.size() + " 封";
        graphics.text(font, count, listRect.right() - font.width(count) - 12, listRect.y() + 10,
                MailUi.textSecondary(), false);

        int bodyTop = listRect.y() + 30;
        int visibleRows = Math.max(1, (listRect.height() - 30) / rowHeight());
        listScroll.sample(entries.size() - visibleRows);
        int scrollOffset = listScroll.rowAt(0, rowHeight());
        int end = Math.min(entries.size(), scrollOffset + visibleRows + 1);

        if (entries.isEmpty()) {
            MailUi.centeredText(graphics, font, Component.literal("当前分类暂无邮件"),
                    new MailUi.Rect(listRect.x(), bodyTop, listRect.width(), listRect.height() - 30),
                    MailUi.textSecondary());
            return;
        }

        graphics.enableScissor(listRect.x(), bodyTop, listRect.right(), bodyTop + visibleRows * rowHeight());
        try {
            for (int i = scrollOffset; i < end; i++) {
                int rowY = bodyTop + i * rowHeight() - listScroll.pixels(rowHeight());
                var row = new MailUi.Rect(listRect.x(), rowY, listRect.width(), rowHeight());
                renderRow(graphics, entries.get(i), row, row.contains(mouseX, mouseY));
            }
        } finally {
            graphics.disableScissor();
        }
        if (entries.size() > visibleRows) {
            scrollbar.draw(graphics, listRect.x(), listRect.right() - 3, bodyTop + 2, listRect.height() - 34,
                    visibleRows, entries.size(), listScroll.position(), mouseX, mouseY, 1f);
        }
    }

    private void renderRow(GuiGraphicsExtractor graphics, MailStreamCodecs.MailRefAndMail pair,
            MailUi.Rect rowRect, boolean hovered) {
        boolean selected = pair.mail().getId().equals(selectedMailId);
        if (selected || hovered) {
            graphics.fill(rowRect.x(), rowRect.y(), rowRect.right(), rowRect.bottom(),
                    selected ? MailUi.rowSelected() : MailUi.rowHovered());
        }
        actions.rowWave(graphics, pair.mail().getId(), rowRect);
        if (selected) {
            graphics.fill(rowRect.x(), rowRect.y(), rowRect.x() + 3, rowRect.bottom(), MailUi.yellow());
        }

        int iconColor = typeColor(pair.mail().getType());
        typeIcon(pair.mail().getType()).render(graphics, rowRect.x() + 10, rowRect.y() + 13, 12, iconColor);
        if (!pair.ref().isRead()) {
            graphics.fill(rowRect.x() + 25, rowRect.y() + 17, rowRect.x() + 31, rowRect.y() + 23, MailUi.red());
        }

        int textX = rowRect.x() + 38;
        int titleRight = rowRect.right() - (pair.ref().isStarred() ? 29 : 10);
        if (pair.ref().isClaimed() || pair.mail().isExpired()) {
            String status = pair.ref().isClaimed() ? "已领取" : "已过期";
            titleRight -= font.width(status);
            graphics.text(font, status, titleRight, rowRect.y() + 7,
                    pair.ref().isClaimed() ? MailUi.green() : MailUi.red(), false);
            titleRight -= 6;
        }
        String titleText = MailUi.ellipsize(font, pair.mail().getTitle(), titleRight - textX);
        graphics.text(font, titleText, textX, rowRect.y() + 8,
                pair.ref().isRead() ? YzuiTheme.textMuted() : MailUi.textPrimary(), false);
        String time = ROW_TIME.format(Instant.ofEpochMilli(pair.mail().getCreatedTime()));
        int timeX = rowRect.right() - font.width(time) - (pair.mail().hasAttachments() ? 26 : 10);
        String sender = safe(pair.mail().getSender(), "系统");
        graphics.text(font, MailUi.ellipsize(font, sender, timeX - textX - 6), textX, rowRect.y() + 25,
                MailUi.textSecondary(), false);
        graphics.text(font, time, timeX, rowRect.y() + 25, YzuiTheme.textMuted(), false);

        if (pair.ref().isStarred()) {
            MdiIcon.STAR.render(graphics, rowRect.right() - 21, rowRect.y() + 6, 11, MailUi.orange());
        }
        if (pair.mail().hasAttachments()) {
            MdiIcon.ATTACHMENT.render(graphics, rowRect.right() - 20, rowRect.y() + 24, 10, YzuiTheme.textMuted());
        }
    }

    private void renderDetailPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
            MailStreamCodecs.MailRefAndMail pair) {
        Mail mail = pair.mail();
        MailRef ref = pair.ref();
        int x = detailRect.x() + 14;
        int bodyBottom = detailRect.bottom() - 44;
        int detailScroll = (int) Math.round(detailMotion.sample(maxDetailScroll));
        graphics.enableScissor(detailRect.x(), detailRect.y(), detailRect.right(), bodyBottom);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(0, -detailScroll);
            renderBody(graphics, mail, x, bodyBottom, mouseX, mouseY, detailScroll);
        } finally {
            graphics.pose().popMatrix();
            graphics.disableScissor();
        }
        int buttonY = detailRect.bottom() - 35;
        boolean canClaim = mail.getType() == MailType.REWARD && !mail.isExpired() && !ref.isClaimed();
        boolean canDelete = canDeleteIndividually(pair);
        claimRect = new MailUi.Rect(x, buttonY, 78, 24);
        starRect = new MailUi.Rect(x + 88, buttonY, 82, 24);
        deleteRect = new MailUi.Rect(x + 180, buttonY, 52, 24);
        actions.button(graphics, font, claimRect, ref.isClaimed() ? "已领取" : "领取奖励",
                YzuiTheme.primary(), YzuiTheme.onPrimary(), claimRect.contains(mouseX, mouseY), canClaim);
        actions.button(graphics, font, starRect, ref.isStarred() ? "取消星标" : "收藏星标",
                YzuiTheme.secondaryContainer(), MailUi.yellow(), starRect.contains(mouseX, mouseY), true);
        actions.button(graphics, font, deleteRect, "删除",
                YzuiTheme.errorContainer(), YzuiTheme.error(), deleteRect.contains(mouseX, mouseY), canDelete);
    }

    private void renderBody(GuiGraphicsExtractor graphics, Mail mail, int x, int bodyBottom,
            int mouseX, int mouseY, int detailScroll) {
        int typeColor = typeColor(mail.getType());
        int y = detailRect.y() + 14;
        int innerWidth = detailRect.width() - 28;
        int contentMouseY = mouseY + detailScroll;
        typeIcon(mail.getType()).render(graphics, x, y - 1, 11, typeColor);
        graphics.text(font, typeLabel(mail.getType()), x + 15, y, typeColor, false);
        y += 20;
        for (FormattedCharSequence line : font.split(Component.literal(mail.getTitle()), innerWidth)) {
            graphics.text(font, line, x, y, MailUi.textPrimary(), false);
            y += font.lineHeight + 2;
        }
        y += 4;
        String sentAt = DETAIL_TIME.format(Instant.ofEpochMilli(mail.getCreatedTime()));
        for (FormattedCharSequence line : font
                .split(Component.literal("发件人: " + safe(mail.getSender(), "系统") + "   " + sentAt), innerWidth)) {
            graphics.text(font, line, x, y, MailUi.textSecondary(), false);
            y += font.lineHeight + 2;
        }
        graphics.text(font, mail.isExpired() ? "已过期"
                : mail.getExpireTime() == null ? "永久有效"
                        : "剩余 " + formatRemaining(mail.getExpireTime() - System.currentTimeMillis()),
                x, y + 4,
                mail.isExpired() ? MailUi.red() : MailUi.green(), false);
        y += 24;
        graphics.text(font, "正文", x, y, MailUi.textPrimary(), false);
        y += 16;
        for (FormattedCharSequence line : font.split(Component.literal(safe(mail.getBody(), "（无正文）")), innerWidth)) {
            graphics.text(font, line, x, y, MailUi.textSecondary(), false);
            y += font.lineHeight + 2;
        }
        List<MailAttachment> attachments = mail.getAttachments();
        if (attachments != null && !attachments.isEmpty()) {
            y += 12;
            graphics.text(font, "附件 (" + attachments.size() + ")", x, y, MailUi.textPrimary(), false);
            y += 18;
            int chipX = x;
            for (MailAttachment attachment : attachments) {
                ItemStack stack = attachment.type() == AttachmentType.ITEM ? decodeAttachmentItem(attachment)
                        : ItemStack.EMPTY;
                String label = attachmentLabel(attachment);
                int chipWidth = stack.isEmpty() ? Math.min(innerWidth, font.width(label) + 12) : 18;
                if (chipX + chipWidth > x + innerWidth) {
                    chipX = x;
                    y += 22;
                }
                if (!stack.isEmpty()) {
                    graphics.item(stack, chipX, y, 0);
                    graphics.itemDecorations(font, stack, chipX, y);
                    if (mouseX >= chipX && mouseX < chipX + 16 && contentMouseY >= y && contentMouseY < y + 16
                            && mouseY >= detailRect.y() && mouseY < bodyBottom)
                        graphics.setTooltipForNextFrame(font, stack, viewport == null ? mouseX : viewport.toScreenX(mouseX),
                                viewport == null ? mouseY : viewport.toScreenY(mouseY));
                } else {
                    graphics.text(font, MailUi.ellipsize(font, label, chipWidth - 8), chipX + 4, y + 4,
                            MailUi.textSecondary(), false);
                }
                chipX += chipWidth + 6;
            }
            y += 22;
        }
        maxDetailScroll = Math.max(0, y + 12 - bodyBottom);
    }

    private void renderBatchActions(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
            List<MailStreamCodecs.MailRefAndMail> inbox) {
        int y = pageRect.bottom() - 23;
        deleteReadRect = new MailUi.Rect(pageRect.x(), y, 88, 23);
        purgeExpiredRect = new MailUi.Rect(deleteReadRect.right() + 8, y, 96, 23);
        boolean hasRead = inbox.stream().anyMatch(pair -> canDeleteByReadFilter(pair));
        boolean hasExpired = inbox.stream().anyMatch(pair -> pair.mail().isExpired() && !pair.ref().isStarred());
        actions.button(graphics, font, deleteReadRect, "删除全部已读", YzuiTheme.primaryContainer(),
                YzuiTheme.onPrimaryContainer(),
                deleteReadRect.contains(mouseX, mouseY), hasRead);
        actions.button(graphics, font, purgeExpiredRect, "清理过期邮件", YzuiTheme.primaryContainer(),
                YzuiTheme.onPrimaryContainer(),
                purgeExpiredRect.contains(mouseX, mouseY), hasExpired);
        graphics.text(font, compact ? "" : "清理前请确认，已收藏的过期邮件将保留", purgeExpiredRect.right() + 10, y + 7,
                MailUi.textSecondary(), false);
    }

    private void renderEmptyState(GuiGraphicsExtractor graphics) {
        int centerX = pageRect.x() + pageRect.width() / 2;
        int centerY = pageRect.y() + pageRect.height() / 2 - 12;
        MdiIcon.MAIL_OPEN.render(graphics, centerX - 16, centerY - 38, 32, MailUi.textSecondary());
        String heading = "邮箱空空如也";
        graphics.text(font, heading, centerX - font.width(heading) / 2, centerY + 15,
                MailUi.textPrimary(), false);
        String description = "服务器发送的公告、通知与奖励都会显示在这里";
        description = MailUi.ellipsize(font, description, pageRect.width() - 24);
        graphics.text(font, description, centerX - font.width(description) / 2, centerY + 42,
                MailUi.textSecondary(), false);
        if (centerY + 75 + font.lineHeight > pageRect.bottom()) return;
        String hint = "新邮件到达时将显示红色未读角标";
        graphics.text(font, hint, centerX - font.width(hint) / 2, centerY + 75,
                MailUi.textSecondary(), false);
    }

    /** 右键只给列表中的邮件切换星标，其他操作仅响应左键。 */
    public boolean click(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT)
            return false;
        List<MailStreamCodecs.MailRefAndMail> inbox = visibleInbox();
        if (!inbox.isEmpty()) {
            for (int i = 0; i < tabRects.length; i++) {
                if (button == InputConstants.MOUSE_BUTTON_LEFT && tabRects[i] != null && actions.press(tabRects[i], mouseX, mouseY)) {
                    activeFilter = Filter.values()[i];
                    listScroll.jump(0);
                    selectedMailId = null;
                    detailVisible = false;
                    detailMotion.jump(0);
                    return true;
                }
            }

            List<MailStreamCodecs.MailRefAndMail> filtered = filteredInbox(inbox);
            int bodyTop = listRect.y() + 30;
            if (listRect.contains(mouseX, mouseY) && mouseY >= bodyTop) {
                int index = listScroll.rowAt(mouseY - bodyTop, rowHeight());
                if (mouseY - bodyTop < Math.max(1, (listRect.height() - 30) / rowHeight()) * rowHeight() && index >= 0 && index < filtered.size()) {
                    MailStreamCodecs.MailRefAndMail pair = filtered.get(index);
                    int rowY = bodyTop + index * rowHeight() - listScroll.pixels(rowHeight());
                    actions.press(pair.mail().getId(), new MailUi.Rect(listRect.x(), rowY, listRect.width(), rowHeight()), mouseX, mouseY);
                    if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                        toggleStar(pair);
                    } else {
                        selectEntry(pair.mail(), pair.ref());
                    }
                    return true;
                }
            }

            if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
            MailStreamCodecs.MailRefAndMail selected = resolveSelection(inbox);
            if (selected != null) {
                if (actions.press(claimRect, mouseX, mouseY)) {
                    claim(selected);
                    return true;
                }
                if (actions.press(starRect, mouseX, mouseY)) {
                    toggleStar(selected);
                    return true;
                }
                if (actions.press(deleteRect, mouseX, mouseY)) {
                    if (canDeleteIndividually(selected)) {
                        deleteMail(selected.mail().getId());
                    }
                    return true;
                }
            }

            if (actions.press(deleteReadRect, mouseX, mouseY)) {
                List<UUID> ids = inbox.stream()
                        .filter(pair -> canDeleteByReadFilter(pair))
                        .map(pair -> pair.mail().getId()).toList();
                deleteMails(ids, "已删除全部已读邮件");
                return true;
            }
            if (actions.press(purgeExpiredRect, mouseX, mouseY)) {
                List<UUID> ids = inbox.stream()
                        .filter(pair -> pair.mail().isExpired() && !pair.ref().isStarred())
                        .map(pair -> pair.mail().getId()).toList();
                deleteMails(ids, "已清理当前信箱的过期邮件");
                return true;
            }
        }
        return false;
    }

    /** 滚动鼠标下的列表或长正文，按最近一次绘制的边界命中。 */
    public boolean scroll(double mouseX, double mouseY, double scrollY) {
        if (detailRect.contains(mouseX, mouseY)) {
            detailMotion.by(-scrollY * 24, maxDetailScroll);
            return true;
        }
        if (!listRect.contains(mouseX, mouseY)) {
            return false;
        }
        List<MailStreamCodecs.MailRefAndMail> filtered = filteredInbox(visibleInbox());
        int visibleRows = Math.max(1, (listRect.height() - 30) / rowHeight());
        int maxOffset = Math.max(0, filtered.size() - visibleRows);
        listScroll.rows(scrollY, maxOffset);
        return true;
    }

    boolean showingDetail() {
        return compact && detailVisible;
    }

    /** 窄屏先收起详情，保留原来的选择、筛选与滚动位置。 */
    public boolean backToList() {
        if (!showingDetail())
            return false;
        detailVisible = false;
        return true;
    }

    /** 选择邮件并在首次展示时标记为已读。 */
    private void selectEntry(Mail mail, MailRef ref) {
        if (!mail.getId().equals(selectedMailId))
            detailMotion.jump(0);
        selectedMailId = mail.getId();
        detailVisible = true;
        markRead(ref);
        DebugLogger.CLIENT.debug(MODULE, "已选择邮件: mailId={}", mail.getId());
    }

    /** 只为玩家实际打开的未读邮件发包，本地立即更新未读数。 */
    private void markRead(MailRef ref) {
        if (ref == null || ref.isRead()) {
            return;
        }
        ref.setRead(true);
        ClientPlayNetworking.send(new MailActionPayload(ref.getMailId(), MailActionPayload.ACTION_READ));
        MailClientState.recalculateUnreadCount();
    }

    /** 领取奖励：先本地乐观置位让按钮立刻变「已领取」，服务端随后回推权威状态。 */
    private void claim(MailStreamCodecs.MailRefAndMail pair) {
        if (pair.mail().getType() != MailType.REWARD || pair.mail().isExpired() || pair.ref().isClaimed()) {
            return;
        }
        ClientPlayNetworking.send(new MailActionPayload(pair.mail().getId(), MailActionPayload.ACTION_CLAIM));
        pair.ref().setClaimed(true);
        markRead(pair.ref());
        DebugLogger.CLIENT.debug(MODULE, "请求领取邮件奖励: mailId={}", pair.mail().getId());
    }

    private void toggleStar(MailStreamCodecs.MailRefAndMail pair) {
        boolean starred = !pair.ref().isStarred();
        pair.ref().setStarred(starred);
        ClientPlayNetworking.send(new MailActionPayload(pair.mail().getId(),
                starred ? MailActionPayload.ACTION_STAR : MailActionPayload.ACTION_UNSTAR));
        DebugLogger.CLIENT.debug(MODULE, "邮件星标状态已切换: mailId={}, starred={}", pair.mail().getId(), starred);
    }

    private void deleteMail(UUID mailId) {
        deleteMails(List.of(mailId), "已删除邮件");
    }

    private void deleteMails(List<UUID> ids, String logMessage) {
        if (ids.isEmpty()) {
            return;
        }
        for (UUID id : ids) {
            ClientPlayNetworking.send(new MailActionPayload(id, MailActionPayload.ACTION_DELETE));
        }
        MailClientState.currentInbox.removeIf(pair -> ids.contains(pair.mail().getId()));
        MailClientState.recalculateUnreadCount();
        if (selectedMailId != null && ids.contains(selectedMailId)) {
            selectedMailId = null;
        }
        MailToast.show(logMessage + " ×" + ids.size(), true);
        DebugLogger.CLIENT.debug(MODULE, "{}: count={}", logMessage, ids.size());
    }

    private List<MailStreamCodecs.MailRefAndMail> visibleInbox() {
        return MailClientState.currentInbox.stream()
                .filter(pair -> pair.mail() != null && !pair.mail().isHidden())
                .sorted(Comparator.comparingLong((MailStreamCodecs.MailRefAndMail pair) -> pair.mail().getCreatedTime())
                        .reversed())
                .toList();
    }

    private List<MailStreamCodecs.MailRefAndMail> filteredInbox(List<MailStreamCodecs.MailRefAndMail> inbox) {
        List<MailStreamCodecs.MailRefAndMail> filtered = new ArrayList<>();
        for (MailStreamCodecs.MailRefAndMail pair : inbox) {
            if (activeFilter == Filter.UNREAD && pair.ref().isRead()) {
                continue;
            }
            if (activeFilter == Filter.STARRED && !pair.ref().isStarred()) {
                continue;
            }
            filtered.add(pair);
        }
        return filtered;
    }

    /**
     * 解析当前选中的邮件。
     * <p>
     * 仅在玩家主动点击邮件时设置 {@code selectedMailId}，右侧详情区在未选中时显示为空。
     * 邮件被标记为已读的时机由 {@link #selectEntry} 控制，与自动选中解耦。
     * </p>
     */
    private MailStreamCodecs.MailRefAndMail resolveSelection(List<MailStreamCodecs.MailRefAndMail> filtered) {
        if (selectedMailId != null) {
            for (MailStreamCodecs.MailRefAndMail pair : filtered) {
                if (pair.mail().getId().equals(selectedMailId)) {
                    return pair;
                }
            }
        }
        // 不自动选中：保持 selectedMailId 为 null，右侧显示为空
        return null;
    }

    /**
     * 判断一封已读邮件是否可被「删除全部已读」操作删除。
     * <ul>
     * <li>未读邮件不可删除。</li>
     * <li>星标邮件始终受保护，不可删除。</li>
     * <li>有未领取奖励且未过期的邮件按未读处理，不可删除。</li>
     * </ul>
     */
    private static boolean canDeleteByReadFilter(MailStreamCodecs.MailRefAndMail pair) {
        if (!pair.ref().isRead()) {
            return false;
        }
        // 星标邮件始终受保护
        if (pair.ref().isStarred()) {
            return false;
        }
        // 未领取的奖励邮件，未过期时按未读处理
        if (pair.mail().getType() == MailType.REWARD && !pair.ref().isClaimed() && !pair.mail().isExpired()) {
            return false;
        }
        return true;
    }

    /**
     * 判断一封邮件是否可被右侧删除按钮单封删除。
     * <ul>
     * <li>有未领取奖励且未过期的邮件不可删除。</li>
     * <li>星标邮件始终受保护，不可删除。</li>
     * </ul>
     */
    private static boolean canDeleteIndividually(MailStreamCodecs.MailRefAndMail pair) {
        // 未领取奖励且未过期 → 不可删除
        if (pair.mail().getType() == MailType.REWARD && !pair.ref().isClaimed() && !pair.mail().isExpired()) {
            return false;
        }
        // 星标邮件始终受保护
        if (pair.ref().isStarred()) {
            return false;
        }
        return true;
    }

    private static MdiIcon typeIcon(MailType type) {
        return switch (type) {
            case ANNOUNCEMENT -> MdiIcon.NOTICE;
            case NOTICE -> MdiIcon.BELL;
            case REWARD -> MdiIcon.REWARD;
        };
    }

    private static String typeLabel(MailType type) {
        return switch (type) {
            case ANNOUNCEMENT -> "公告";
            case NOTICE -> "通知";
            case REWARD -> "奖励";
        };
    }

    private static int typeColor(MailType type) {
        return switch (type) {
            case ANNOUNCEMENT, REWARD -> MailUi.green();
            case NOTICE -> MailUi.yellow();
        };
    }

    private static String attachmentLabel(MailAttachment attachment) {
        return switch (attachment.type()) {
            case ITEM -> "物品 ×" + Math.max(1, attachment.amount());
            case COMMAND -> "指令";
            case VANILLA_EXP -> "原版经验 ×" + attachment.amount();
            case VANILLA_LEVEL -> "原版等级 ×" + attachment.amount();
            case ADVENTURE_EXP -> "冒险经验 ×" + attachment.amount();
            case ADVENTURE_LEVEL -> "冒险等级 ×" + attachment.amount();
        };
    }

    private static String safe(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String formatRemaining(long milliseconds) {
        if (milliseconds <= 0) {
            return "已过期";
        }
        long days = milliseconds / 86_400_000L;
        long hours = milliseconds % 86_400_000L / 3_600_000L;
        if (days > 0) {
            return days + "天 " + hours + "小时";
        }
        long minutes = milliseconds % 3_600_000L / 60_000L;
        return hours + "小时 " + minutes + "分钟";
    }

    /**
     * 将 ITEM 类型附件的 NBT 字符串解码为 ItemStack。
     */
    private static ItemStack decodeAttachmentItem(MailAttachment attachment) {
        if (attachment.itemNbt() == null || attachment.itemNbt().isBlank()
                || Minecraft.getInstance().level == null) {
            return ItemStack.EMPTY;
        }
        try {
            var tag = TagParser.parseCompoundFully(attachment.itemNbt());
            var lookup = Minecraft.getInstance().level.registryAccess();
            // 按附件记录的数据版本用原版 DataFixer 升级（未记录时按 26.2 旧数据处理）
            ItemStack stack = ItemStack.CODEC.parse(lookup.createSerializationContext(NbtOps.INSTANCE),
                    ItemStackNbtUpgrader.upgrade(Minecraft.getInstance().getFixerUpper(), tag,
                            attachment.effectiveDataVersion()))
                    .result().orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                stack.setCount(Math.min(Math.max(1, attachment.amount()), stack.getMaxStackSize()));
            }
            return stack;
        } catch (Exception e) {
            DebugLogger.CLIENT.exception(MODULE, "decodeAttachmentItem", e);
            return ItemStack.EMPTY;
        }
    }

    private enum Filter {
        ALL,
        UNREAD,
        STARRED
    }
}
