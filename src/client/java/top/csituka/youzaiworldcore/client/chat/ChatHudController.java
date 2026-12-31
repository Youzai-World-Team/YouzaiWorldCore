package top.csituka.youzaiworldcore.client.chat;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.chat.ChatConversation;
import top.csituka.youzaiworldcore.chat.ChatConversation.Channel;
import top.csituka.youzaiworldcore.chat.ChatMessageInfo;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.screen.ChatHudSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiListButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;

/** 全屏聊天的两栏、气泡、玩家查找与历史定位；原版负责编辑、补全和签名发送。 */
@SuppressWarnings("null")
public final class ChatHudController {
    private static final List<Channel> CHANNELS = List.of(Channel.ALL, Channel.WORLD, Channel.DIMENSION, Channel.COMMAND);
    private static final MdiIcon CHAT = MdiIcon.of("chat-outline");
    private final YzuiScrollbar contactsBar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private final YzuiScrollbar messagesBar = new YzuiScrollbar(YzuiScrollbar.Size.PAGE);
    private final ChatScreen screen;
    private final EditBox input, players, search;
    private final CommandSuggestions suggestions;
    private final Font font;
    private final TransparentButton settings, send;
    private final List<YzuiListButton> channels = new ArrayList<>();
    private YzuiChatLayout layout;
    private final List<Row> rows = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Integer> matches = new ArrayList<>();
    private final LinkedHashSet<String> historyContacts = new LinkedHashSet<>();
    private long contactsRevision = -1;
    private List<String> contacts = List.of();
    private final Object contactPress = new Object();
    private String pressedContact = "";
    private final YzuiScroll contactScroll = new YzuiScroll();
    private final YzuiScroll messageScroll = new YzuiScroll();
    private int scroll, contentHeight, matchIndex = -1, historyIndex = -1, cacheKey;
    private boolean cacheValid;
    private String recalled = "";
    private record Row(ChatHudHistory.Entry entry, List<FormattedCharSequence> lines, List<FormattedCharSequence> label,
            boolean bubble, boolean own, int width, int height) { }
    private record Hit(int x, int y, FormattedCharSequence text) { }

    public ChatHudController(ChatScreen screen, EditBox input, CommandSuggestions suggestions, Font font) {
        this.screen = screen; this.input = input; this.suggestions = suggestions; this.font = font;
        input.setCanLoseFocus(true);
        players = new YzuiSearchBox(font, 0, 0, 100, 20, Component.literal("查找玩家 / 私聊"));
        players.setMaxLength(64); players.setHint(Component.literal("查找玩家 / 私聊"));
        players.setResponder(value -> { contactScroll.jump(0); updateContacts(); });
        search = new YzuiSearchBox(font, 0, 0, 100, 20, Component.literal("查找当前聊天记录"));
        search.setMaxLength(200); search.setHint(Component.literal("查找当前聊天记录"));
        search.setResponder(value -> { cacheValid = false; matchIndex = -1; rebuildRows(); locate(1); });
        for (int i = 0; i < CHANNELS.size(); i++) {
            Channel channel = CHANNELS.get(i);
            var button = new YzuiListButton(0, 0, 60, 22, Component.literal(name(channel)),
                    YzuiListRow.vertical(i == 0, i == CHANNELS.size() - 1), () -> select(channel, ""));
            button.setTextLeftAligned(true);
            button.setTrailingIcon(icon(channel));
            button.setTextColor(() -> ChatHudState.channel() == channel ? YzuiTheme.onPrimaryContainer() : YzuiTheme.text());
            channels.add(button);
        }
        settings = new TransparentButton(0, 0, 32, 20, Component.literal("设置"), () -> {
            ChatHudState.draft(input.getValue()); Minecraft.getInstance().gui.setScreen(new ChatHudSettingsScreen(screen));
        }).setStyle(YzuiTheme.ButtonStyle.TONAL).setIcon(MdiIcon.SETTINGS);
        send = new TransparentButton(0, 0, 40, 22, Component.literal("发送"), () -> {
            if (input.getValue().isBlank() || !suggestions.hasAllowedInput()) return;
            // 和回车共用原版提交及草稿逻辑，避免按钮在退场开始前清空输入框。
            screen.setFocused(input);
            screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
        }).setStyle(YzuiTheme.ButtonStyle.FILLED).setIcon(MdiIcon.SEND);
        if (!ChatHudState.draft().isEmpty()) input.setValue(ChatHudState.draft());
        else if (input.getValue().startsWith("/")) ChatHudState.conversation(Channel.COMMAND, "");
        update();
    }
    public List<AbstractWidget> widgets() {
        var result = new ArrayList<AbstractWidget>(channels); result.add(players); result.add(search); result.add(settings); result.add(send); return result;
    }
    public boolean inputFocused() { return input.isFocused(); }
    private static MdiIcon icon(Channel channel) {
        return switch (channel) {
            case ALL -> CHAT;
            case WORLD -> MdiIcon.WORLD;
            case DIMENSION -> MdiIcon.DIMENSION;
            case COMMAND -> MdiIcon.COMMAND;
            case PRIVATE -> MdiIcon.ACCOUNT;
        };
    }
    private static String name(Channel channel) {
        return switch (channel) { case ALL -> "全体"; case WORLD -> "世界"; case DIMENSION -> "维度"; case COMMAND -> "指令"; case PRIVATE -> "私聊"; };
    }
    private void select(Channel channel, String target) {
        ChatHudState.conversation(channel, target); messageScroll.jump(0); scroll = 0; cacheValid = false;
        suggestions.hide(); search.setValue(""); screen.setFocused(input);
        if (channel == Channel.COMMAND && input.getValue().isEmpty()) input.setValue("/");
        update();
    }
    public void update() {
        layout = YzuiChatRenderer.layout();
        var l = layout;
        int sideWidth = Math.max(20, l.x() - 16);
        int headerY = l.compact() ? 7 : 9;
        players.setRectangle(sideWidth, 20, 8, headerY);
        search.setRectangle(Math.max(20, l.textWidth() - 28), 20, l.textX(), headerY);
        settings.setRectangle(22, 20, l.textX() + l.textWidth() - 22, headerY);
        input.setRectangle(Math.max(20, l.textWidth() - 38), 22, l.textX(), l.fieldY());
        send.setRectangle(32, 22, l.textX() + l.textWidth() - 32, l.fieldY());
        send.active = !input.getValue().isBlank() && suggestions.hasAllowedInput();
        input.setTextColor(YzuiTheme.text()); input.setTextColorUneditable(YzuiTheme.textMuted());
        players.setTextColor(YzuiTheme.text()); search.setTextColor(YzuiTheme.text());
        for (int i = 0; i < channels.size(); i++) {
            var button = channels.get(i);
            button.setRectangle(sideWidth, l.channelStep() - YzuiListRow.GAP, 8, l.channelTop() + i * l.channelStep());
            int padding = sideWidth < 60 ? 4 : YzuiListRow.PADDING;
            button.setTextInsets(padding, padding);
            button.setSelected(ChatHudState.channel() == CHANNELS.get(i));
        }
        updateContacts(); rebuildRows();
    }
    private void updateContacts() {
        // 动画的每一帧只合并在线名单，历史发送者在消息变化时重新提取。
        if (contactsRevision != ChatHudState.historyRevision()) {
            historyContacts.clear();
            for (var entry : ChatHudState.entries())
                if (!entry.info.sender().isBlank() && ChatConversation.bubble(entry.original.content()))
                    historyContacts.add(entry.info.sender());
            contactsRevision = ChatHudState.historyRevision();
        }
        var names = new LinkedHashSet<String>(); var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.getOnlinePlayers().forEach(player -> names.add(player.getProfile().name()));
        names.addAll(historyContacts);
        if (!ChatHudState.target().isBlank()) names.add(ChatHudState.target());
        String term = players.getValue().strip().toLowerCase(Locale.ROOT);
        contacts = names.stream().filter(value -> value.toLowerCase(Locale.ROOT).contains(term))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        if (contacts.isEmpty() && players.getValue().strip().matches("[A-Za-z0-9_]{1,16}")) contacts = List.of(players.getValue().strip());
    }
    private int contactsTop() { return layout.contactsTop(); }
    private int contactRows() { return layout.contactRows(); }
    private boolean accepts(ChatHudHistory.Entry entry) {
        if (entry.hidden || ChatHudSettings.blocked(entry.info.sender(), entry.original.content().getString())) return false;
        var c = ChatConversation.inspect(entry.original.content());
        return switch (ChatHudState.channel()) {
            case ALL -> c.channel() != Channel.PRIVATE;
            case WORLD, DIMENSION -> c.channel() == ChatHudState.channel();
            case COMMAND -> !ChatConversation.bubble(entry.original.content()) || entry.info.kind() == ChatMessageInfo.Kind.GAME;
            case PRIVATE -> c.channel() == Channel.PRIVATE && (c.senderId().equals(ownId())
                    ? c.targetName().equalsIgnoreCase(ChatHudState.target()) : entry.info.sender().equalsIgnoreCase(ChatHudState.target()));
        };
    }
    private void rebuildRows() {
        var l = YzuiChatRenderer.layout();
        int key = java.util.Objects.hash(l.width(), ChatHudState.historyRevision(), ChatHudSettings.revision(),
                ChatHudState.channel(), ChatHudState.target(), search.getValue(), YzuiTheme.palette());
        if (cacheValid && key == cacheKey) return;
        int before = contentHeight; rows.clear(); matches.clear(); contentHeight = 0;
        String term = search.getValue().strip().toLowerCase(Locale.ROOT);
        for (var entry : ChatHudState.entries()) if (accepts(entry)) {
            boolean bubble = ChatConversation.bubble(entry.original.content());
            boolean own = entry.info.sender().equalsIgnoreCase(ownName());
            Component body = bubble ? entry.info.body() : ChatMessageRenderer.present(entry.original.content());
            var lines = font.split(ChatHudState.highlight(body, ownName()), Math.max(12, l.textWidth() - (bubble ? 66 : 16)));
            int w = lines.stream().mapToInt(font::width).max().orElse(0);
            var label = font.split(ChatConversation.identity(entry.original.content()), Math.max(12, l.textWidth() - 66));
            int h = lines.size() * 12 + (bubble ? label.size() * 10 + 22 : 16);
            rows.add(new Row(entry, lines, label, bubble, own, w, h));
            if (!term.isEmpty() && entry.original.content().getString().toLowerCase(Locale.ROOT).contains(term)) matches.add(rows.size() - 1);
            contentHeight += h;
        }
        if (scroll > 0) scroll = Math.max(0, scroll + contentHeight - before);
        scroll = Math.clamp(scroll, 0, maxScroll());
        if (contentHeight != before && scroll > 0) messageScroll.jump(scroll);
        cacheKey = key; cacheValid = true;
    }
    private int top() { return layout.headerHeight(); }
    private int bottom() { return layout.messageBottom(); }
    private int maxScroll() { return Math.max(0, contentHeight - Math.max(0, bottom() - top())); }
    private void locate(int direction) {
        if (matches.isEmpty()) return;
        matchIndex = Math.floorMod(matchIndex + direction, matches.size());
        int index = matches.get(matchIndex), offset = 0;
        for (int i = 0; i < index; i++) offset += rows.get(i).height;
        scroll = Math.clamp(contentHeight - offset - Math.max(1, bottom() - top()) / 2, 0, maxScroll());
        messageScroll.jump(scroll);
    }
    public boolean key(KeyEvent event) {
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) { suggestions.hide(); screen.setFocused(search); return true; }
        if (event.hasControlDown() && event.isCycleFocus()) {
            int index = Math.max(0, CHANNELS.indexOf(ChatHudState.channel()));
            select(CHANNELS.get(Math.floorMod(index + (event.hasShiftDown() ? -1 : 1), CHANNELS.size())), ""); return true;
        }
        if (search.isFocused() || players.isFocused()) {
            if (event.isEscape()) {
                var field = search.isFocused() ? search : players;
                if (!field.getValue().isEmpty()) field.keyPressed(event);
                else screen.setFocused(input);
                return true;
            }
            if (event.isConfirmation()) { if (search.isFocused()) locate(event.hasShiftDown() ? -1 : 1);
                else if (!contacts.isEmpty()) select(Channel.PRIVATE, contacts.getFirst()); return true; }
        }
        return false;
    }
    /** 仅空输入开始回溯；已填入的历史可继续浏览，修改后退出回溯。 */
    public void history(int direction) {
        if (!inputFocused()) return;
        if (historyIndex >= 0 && !input.getValue().equals(recalled)) historyIndex = -1;
        if (historyIndex < 0 && !input.getValue().isEmpty()) return;
        var history = ChatHudState.sent(); if (history.isEmpty()) return;
        if (historyIndex < 0) historyIndex = history.size();
        historyIndex = Math.clamp(historyIndex + direction, 0, history.size());
        recalled = historyIndex == history.size() ? "" : history.get(historyIndex); input.setValue(recalled);
    }
    public boolean click(MouseButtonEvent event) {
        if (inputFocused() && suggestions.mouseClicked(event)) return true;
        for (var widget : widgets()) if (widget.visible && widget.isMouseOver(event.x(), event.y()) && widget.mouseClicked(event, false)) {
            if (widget instanceof EditBox) { suggestions.hide(); screen.setFocused(widget); } return true;
        }
        var l = YzuiChatRenderer.layout();
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && (contactsBar.beginDrag(event.x(), event.y(), l.x() - 4, contactsTop(), contactRows() * 26,
                        contactRows(), contacts.size(), contactScroll.position())
                || messagesBar.beginDrag(event.x(), event.y(), screen.width - 4, top(), bottom() - top(),
                        bottom() - top(), contentHeight, maxScroll() - scroll)))
            return drag(event);
        if (event.x() >= 8 && event.x() < l.x() - 8 && event.y() >= contactsTop()
                && event.y() < contactsTop() + contactRows() * 26) {
            int index = contactScroll.rowAt(event.y() - contactsTop(), 26);
            if (index < contacts.size()) {
                pressedContact = contacts.get(index);
                int y = contactsTop() + index * 26 - contactScroll.pixels(26);
                YzuiRipple.press(contactPress, event.x() - 8, event.y() - y, l.x() - 16, 24);
                select(Channel.PRIVATE, pressedContact);
                return true;
            }
        }
        return false;
    }
    public boolean scroll(double x, double y, double amount) {
        if (inputFocused() && suggestions.mouseScrolled(amount)) return true;
        if (x < YzuiChatRenderer.layout().x()) {
            contactScroll.rows(amount, contacts.size() - contactRows()); return true;
        }
        messageScroll.by(amount * 36, maxScroll());
        scroll = messageScroll.pixels(1); return true;
    }
    /** 消息列表从底部计数，联系人列表从顶部计数。 */
    public boolean drag(MouseButtonEvent event) {
        if (contactsBar.dragging()) {
            contactScroll.jump(Math.round(contactsBar.draggedTo(event.y()) * Math.max(0, contacts.size() - contactRows())));
            return true;
        }
        if (messagesBar.dragging()) {
            scroll = (int) Math.round((1 - messagesBar.draggedTo(event.y())) * maxScroll());
            messageScroll.jump(scroll);
            return true;
        }
        return false;
    }

    public boolean release() {
        return contactsBar.release() || messagesBar.release();
    }

    /** 与原版点击样式查找器使用相同字形和坐标，保留链接、插入与物品悬停。 */
    public void capture(ActiveTextCollector collector) { for (Hit hit : hits) collector.accept(hit.x, hit.y, hit.text); }

    /** 会话与导航使用不同的表面层级，搜索和编辑控件沿用原版命中范围。 */
    public void background(GuiGraphicsExtractor g, int mx, int my) {
        update(); var l = layout;
        g.fill(0, 0, screen.width, screen.height, YzuiTheme.surface());
        int inset = l.compact() ? 2 : 4;
        RoundedRect.fill(g, l.x(), inset, l.width() - inset, l.height() - 2 * inset, 14, YzuiTheme.surfaceLow());
        drawHeader(g);
        if (contactRows() > 0) drawContacts(g, mx, my);
        scroll = (int) Math.round(messageScroll.sample(maxScroll()));
        YzuiTheme.field(g, input.getX(), input.getY(), input.getWidth(), input.getHeight(),
                input.isFocused(), input.isActive(), 1f);
        drawMessages(g);
        if (!l.compact()) g.text(font, font.plainSubstrByWidth("Enter 发送 · ↑↓ 回看历史 · <item> 展示主手物品", l.textWidth()),
                l.textX(), l.fieldY() + 27, YzuiTheme.textMuted(), false);
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        var channel = ChatHudState.channel();
        String title = channel == Channel.PRIVATE ? "私聊 · " + ChatHudState.target() : name(channel);
        int x = layout.textX(), width = layout.textWidth();
        if (!search.getValue().isBlank()) {
            String count = matches.isEmpty() ? "无匹配记录" : (matchIndex + 1) + "/" + matches.size();
            int badge = Math.min(width / 2, font.width(count) + 12);
            RoundedRect.pill(g, x + width - badge, 31, badge, 15, YzuiTheme.primaryContainer());
            YzuiTheme.label(g, font, Component.literal(count), x + width - badge + 3, 34,
                    badge - 6, YzuiTheme.onPrimaryContainer(), true);
            width -= badge + 6;
        }
        icon(channel).render(g, x, 33, 11, YzuiTheme.primary());
        YzuiTheme.label(g, font, Component.literal(title), x + 15, 34, width - 15, YzuiTheme.text(), false);
    }

    private void drawContacts(GuiGraphicsExtractor g, int mx, int my) {
        var l = layout;
        g.text(font, font.plainSubstrByWidth("玩家 / 私聊", l.x() - 16), 10, contactsTop() - 14, YzuiTheme.textMuted(), false);
        contactScroll.sample(contacts.size() - contactRows());
        int first = contactScroll.rowAt(0, 26);
        g.enableScissor(0, contactsTop(), l.x(), contactsTop() + contactRows() * 26);
        for (int i = first; i <= first + contactRows() && i < contacts.size(); i++) {
            String contact = contacts.get(i);
            int y = contactsTop() + i * 26 - contactScroll.pixels(26);
            boolean selected = ChatHudState.channel() == Channel.PRIVATE && contact.equalsIgnoreCase(ChatHudState.target());
            boolean hovered = mx >= 8 && mx < l.x() - 8 && my >= y && my < y + 24;
            if (selected || hovered)
                RoundedRect.pill(g, 8, y, l.x() - 16, 24, selected ? YzuiTheme.primaryContainer() : YzuiTheme.surfaceHigh());
            if (contact.equals(pressedContact))
                YzuiRipple.draw(g, contactPress, 8, y, l.x() - 16, 24, 12, 12, YzuiTheme.text(), 1f);
            face(g, contact, "", 14, y + 5, 14);
            g.text(font, font.plainSubstrByWidth(contact, Math.max(8, l.x() - 46)), 32, y + 8,
                    selected ? YzuiTheme.onPrimaryContainer() : YzuiTheme.text(), false);
        }
        g.disableScissor();
    }
    private void drawMessages(GuiGraphicsExtractor g) {
        hits.clear(); var l = layout; int y = bottom() - contentHeight + scroll;
        g.enableScissor(l.x() + 1, top(), screen.width, Math.max(top() + 1, bottom()));
        try {
            var collector = g.textRenderer(GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR);
            collector.defaultParameters(collector.defaultParameters().withOpacity(GuiAnimationController.contentOpacity()));
            for (int index = 0; index < rows.size(); index++) {
                Row row = rows.get(index); int rowY = y; y += row.height;
                if (y <= top() || rowY >= bottom()) continue;
                int textX;
                if (row.bubble) {
                    int faceX = row.own ? screen.width - 38 : l.x() + 10;
                    face(g, row.entry.info.sender(), ChatConversation.inspect(row.entry.original.content()).senderId(), faceX, rowY + 4, 24);
                    int bubbleX = row.own ? faceX - row.width - 22 : faceX + 32;
                    int labelY = rowY + 2;
                    for (var line : row.label) {
                        int labelX = row.own ? Math.max(l.textX(), faceX - font.width(line) - 8) : bubbleX;
                        text(collector, line, labelX, labelY); labelY += 10;
                    }
                    int labelHeight = row.label.size() * 10 + 6;
                    RoundedRect.panel(g, bubbleX, rowY + labelHeight, row.width + 16, row.lines.size() * 12 + 10,
                            row.own ? 10 : 3, row.own ? 3 : 10, 10, 10, 0,
                            row.own ? YzuiTheme.primaryContainer() : YzuiTheme.surfaceHigh());
                    textX = bubbleX + 8; rowY += labelHeight + 5;
                } else { textX = l.x() + (l.width() - row.width) / 2; rowY += 4; }
                if (matchIndex >= 0 && matchIndex < matches.size() && matches.get(matchIndex) == index)
                    RoundedRect.stroke(g, textX - 4, rowY - 4, row.width + 8, row.lines.size() * 12 + 6,
                            5, 1, YzuiTheme.primary());
                for (var line : row.lines) { text(collector, line, textX, rowY); rowY += 12; }
                if (rowY <= bottom() && rowY >= top()) ChatHudState.seen(row.entry.original);
            }
            if (rows.isEmpty()) {
                int cx = l.x() + l.width() / 2, cy = (top() + bottom()) / 2;
                boolean showIcon = bottom() - top() >= 54;
                if (showIcon) {
                    RoundedRect.pill(g, cx - 18, cy - 23, 36, 26, YzuiTheme.primaryContainer());
                    icon(ChatHudState.channel()).render(g, cx - 8, cy - 18, 16, YzuiTheme.onPrimaryContainer());
                }
                g.centeredText(font, Component.literal("暂无聊天记录"), cx, cy + (showIcon ? 10 : -4), YzuiTheme.textMuted());
            }
        } finally { g.disableScissor(); }
    }
    private void text(ActiveTextCollector collector, FormattedCharSequence line, int x, int y) {
        var visible = YzuiChatRenderer.text(line);
        collector.accept(x, y, visible);
        if (y >= top() && y + 9 <= bottom()) hits.add(new Hit(x, y, visible));
    }
    private void face(GuiGraphicsExtractor g, String name, String id, int x, int y, int size) {
        var connection = Minecraft.getInstance().getConnection(); var info = connection == null ? null : connection.getPlayerInfo(name);
        UUID uuid;
        try { uuid = UUID.fromString(id); } catch (IllegalArgumentException ignored) { uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        PlayerFaceExtractor.extractRenderState(g, info == null ? DefaultPlayerSkin.get(uuid) : info.getSkin(), x, y, size);
    }
    private static String ownName() { var player = Minecraft.getInstance().player; return player == null ? "" : player.getScoreboardName(); }
    private static String ownId() { var player = Minecraft.getInstance().player; return player == null ? "" : player.getUUID().toString(); }
    /** 全屏内使用正文高亮，提醒卡片只在世界 HUD 中显示，避免遮挡搜索与编辑。 */
    public void overlay(GuiGraphicsExtractor g, int mx, int my) {
        var l = YzuiChatRenderer.layout();
        contactsBar.draw(g, 0, l.x() - 4, contactsTop(), contactRows() * 26,
                contactRows(), contacts.size(), contactScroll.position(), mx, my, 1f);
        messagesBar.draw(g, l.x(), screen.width - 4, top(), bottom() - top(),
                bottom() - top(), contentHeight, maxScroll() - scroll, mx, my, 1f);
    }
}
