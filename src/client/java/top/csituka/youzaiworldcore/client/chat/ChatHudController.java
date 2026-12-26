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
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.ChatHudSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 全屏聊天的两栏、气泡、玩家查找与历史定位；原版负责编辑、补全和签名发送。 */
@SuppressWarnings("null")
public final class ChatHudController {
    private final ChatScreen screen;
    private final EditBox input, players, search;
    private final CommandSuggestions suggestions;
    private final Font font;
    private final TransparentButton settings, send;
    private final List<TransparentButton> channels = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Integer> matches = new ArrayList<>();
    private List<String> contacts = List.of();
    private int scroll, contactScroll, contentHeight, matchIndex = -1, historyIndex = -1, cacheKey;
    private boolean cacheValid;
    private String recalled = "";
    private record Row(ChatHudHistory.Entry entry, List<FormattedCharSequence> lines, List<FormattedCharSequence> label,
            boolean bubble, boolean own, int width, int height) { }
    private record Hit(int x, int y, FormattedCharSequence text) { }

    public ChatHudController(ChatScreen screen, EditBox input, CommandSuggestions suggestions, Font font) {
        this.screen = screen; this.input = input; this.suggestions = suggestions; this.font = font;
        input.setCanLoseFocus(true);
        players = new EditBox(font, 0, 0, 100, 20, Component.literal("查找玩家 / 私聊"));
        players.setMaxLength(64); players.setHint(Component.literal("查找玩家 / 私聊"));
        players.setResponder(value -> { contactScroll = 0; updateContacts(); });
        search = new EditBox(font, 0, 0, 100, 20, Component.literal("查找当前聊天记录"));
        search.setMaxLength(200); search.setHint(Component.literal("查找当前聊天记录"));
        search.setResponder(value -> { cacheValid = false; matchIndex = -1; rebuildRows(); locate(1); });
        for (Channel channel : List.of(Channel.ALL, Channel.WORLD, Channel.DIMENSION, Channel.COMMAND)) {
            channels.add(new TransparentButton(0, 0, 60, 22, Component.literal(name(channel)), () -> select(channel, "")));
        }
        settings = new TransparentButton(0, 0, 32, 20, Component.literal("设置"), () -> {
            ChatHudState.draft(input.getValue()); Minecraft.getInstance().gui.setScreen(new ChatHudSettingsScreen(screen));
        }).setStyle(YzuiTheme.ButtonStyle.TEXT);
        send = new TransparentButton(0, 0, 40, 22, Component.literal("发送"), () -> {
            if (input.getValue().isBlank()) return;
            screen.handleChatInput(input.getValue(), true); input.setValue(""); screen.onClose();
        }).setStyle(YzuiTheme.ButtonStyle.FILLED);
        if (!ChatHudState.draft().isEmpty()) input.setValue(ChatHudState.draft());
        else if (input.getValue().startsWith("/")) ChatHudState.conversation(Channel.COMMAND, "");
        update();
    }
    public List<AbstractWidget> widgets() {
        var result = new ArrayList<AbstractWidget>(channels); result.add(players); result.add(search); result.add(settings); result.add(send); return result;
    }
    public boolean inputFocused() { return input.isFocused(); }
    private static String name(Channel channel) {
        return switch (channel) { case ALL -> "全体"; case WORLD -> "世界"; case DIMENSION -> "维度"; case COMMAND -> "指令"; case PRIVATE -> "私聊"; };
    }
    private void select(Channel channel, String target) {
        ChatHudState.conversation(channel, target); scroll = 0; cacheValid = false;
        if (channel == Channel.COMMAND && input.getValue().isEmpty()) input.setValue("/");
        search.setValue(""); screen.setFocused(input); suggestions.hide(); update();
    }
    public void update() {
        var l = YzuiChatRenderer.layout();
        players.setRectangle(Math.max(20, l.x() - 16), 20, 8, 10);
        search.setRectangle(Math.max(20, l.width() - 68), 20, l.x() + 10, 10);
        settings.setRectangle(36, 20, screen.width - 46, 10);
        input.setRectangle(Math.max(20, l.textWidth() - 46), 22, l.textX(), l.fieldY());
        send.setRectangle(40, 22, screen.width - 50, l.fieldY());
        input.setTextColor(YzuiTheme.text()); input.setTextColorUneditable(YzuiTheme.textMuted());
        players.setTextColor(YzuiTheme.text()); search.setTextColor(YzuiTheme.text());
        for (int i = 0; i < channels.size(); i++) {
            var button = channels.get(i); button.setRectangle(Math.max(20, l.x() - 16), channelStep() - 2, 8, 40 + i * channelStep());
            button.setStyle(ChatHudState.channel().ordinal() == i ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TEXT);
        }
        updateContacts(); rebuildRows();
    }
    private void updateContacts() {
        var names = new LinkedHashSet<String>(); var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.getOnlinePlayers().forEach(player -> names.add(player.getProfile().name()));
        for (var entry : ChatHudState.entries()) if (ChatConversation.bubble(entry.original.content()) && !entry.info.sender().isBlank()) names.add(entry.info.sender());
        if (!ChatHudState.target().isBlank()) names.add(ChatHudState.target());
        String term = players.getValue().strip().toLowerCase(Locale.ROOT);
        contacts = names.stream().filter(value -> value.toLowerCase(Locale.ROOT).contains(term))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        if (contacts.isEmpty() && players.getValue().strip().matches("[A-Za-z0-9_]{1,16}")) contacts = List.of(players.getValue().strip());
        contactScroll = Math.clamp(contactScroll, 0, Math.max(0, contacts.size() - contactRows()));
    }
    private int channelStep() { return Math.clamp((screen.height - 80) / 4, 18, 25); }
    private int contactsTop() { return 60 + channelStep() * 4; }
    private int contactRows() { return Math.max(0, (screen.height - contactsTop() - 5) / 26); }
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
        scroll = Math.clamp(scroll, 0, maxScroll()); cacheKey = key; cacheValid = true;
    }
    private int top() { return 48; }
    private int bottom() { return YzuiChatRenderer.layout().messageBottom(); }
    private int maxScroll() { return Math.max(0, contentHeight - Math.max(0, bottom() - top())); }
    private void locate(int direction) {
        if (matches.isEmpty()) return;
        matchIndex = Math.floorMod(matchIndex + direction, matches.size());
        int index = matches.get(matchIndex), offset = 0;
        for (int i = 0; i < index; i++) offset += rows.get(i).height;
        scroll = Math.clamp(contentHeight - offset - Math.max(1, bottom() - top()) / 2, 0, maxScroll());
    }
    public boolean key(KeyEvent event) {
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) { suggestions.hide(); screen.setFocused(search); return true; }
        if (event.hasControlDown() && event.isCycleFocus()) {
            var values = List.of(Channel.ALL, Channel.WORLD, Channel.DIMENSION, Channel.COMMAND);
            int index = Math.max(0, values.indexOf(ChatHudState.channel()));
            select(values.get(Math.floorMod(index + (event.hasShiftDown() ? -1 : 1), values.size())), ""); return true;
        }
        if (search.isFocused() || players.isFocused()) {
            if (event.isEscape()) { screen.setFocused(input); return true; }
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
        if (event.x() >= 8 && event.x() < l.x() - 8 && event.y() >= contactsTop()) {
            int index = contactScroll + (int) (event.y() - contactsTop()) / 26;
            if (index < contacts.size()) { select(Channel.PRIVATE, contacts.get(index)); return true; }
        }
        return false;
    }
    public boolean scroll(double x, double y, double amount) {
        if (inputFocused() && suggestions.mouseScrolled(amount)) return true;
        if (x < YzuiChatRenderer.layout().x()) {
            contactScroll = Math.clamp(contactScroll - (int) Math.signum(amount), 0, Math.max(0, contacts.size() - contactRows())); return true;
        }
        scroll = Math.clamp(scroll + (int) (amount * 36), 0, maxScroll()); return true;
    }
    public boolean drag(MouseButtonEvent event) { return false; }
    public boolean release() { return false; }

    /** 与原版点击样式查找器使用相同字形和坐标，保留链接、插入与物品悬停。 */
    public void capture(ActiveTextCollector collector) { for (Hit hit : hits) collector.accept(hit.x, hit.y, hit.text); }

    public void background(GuiGraphicsExtractor g) {
        update(); var l = YzuiChatRenderer.layout();
        g.fill(0, 0, screen.width, screen.height, YzuiTheme.surface());
        g.fill(0, 0, l.x(), screen.height, YzuiTheme.surfaceLow());
        g.fill(l.x(), 0, l.x() + 1, screen.height, YzuiTheme.outlineVariant());
        String title = ChatHudState.channel() == Channel.PRIVATE ? "私聊 · " + ChatHudState.target() : name(ChatHudState.channel());
        g.text(font, font.plainSubstrByWidth(title, Math.max(20, l.textWidth() - 70)), l.textX(), 36, YzuiTheme.textMuted(), false);
        if (!matches.isEmpty()) g.text(font, (matchIndex + 1) + "/" + matches.size(), screen.width - 60, 36, YzuiTheme.primary(), false);
        else if (!search.getValue().isBlank()) g.text(font, "无匹配记录", l.textX() + 40, 36, YzuiTheme.textMuted(), false);
        if (contactsTop() <= screen.height) g.text(font, "玩家 / 私聊", 10, contactsTop() - 14, YzuiTheme.textMuted(), false);
        for (int i = 0; i < contactRows() && i + contactScroll < contacts.size(); i++) {
            String contact = contacts.get(i + contactScroll); int y = contactsTop() + i * 26;
            if (ChatHudState.channel() == Channel.PRIVATE && contact.equalsIgnoreCase(ChatHudState.target()))
                RoundedRect.fill(g, 8, y, l.x() - 16, 24, 4, YzuiTheme.primaryContainer());
            face(g, contact, "", 10, y + 4, 16);
            g.text(font, font.plainSubstrByWidth(contact, Math.max(8, l.x() - 40)), 30, y + 8, YzuiTheme.text(), false);
        }
        YzuiTheme.field(g, input.getX(), input.getY(), input.getWidth(), input.getHeight(), 0f, true, true, 1f);
        drawMessages(g);
        if (!l.compact()) g.text(font, font.plainSubstrByWidth("Enter 发送 · ↑↓ 回看历史 · <item> 展示主手物品", l.textWidth()),
                l.textX(), l.fieldY() + 27, YzuiTheme.textMuted(), false);
    }
    private void drawMessages(GuiGraphicsExtractor g) {
        hits.clear(); var l = YzuiChatRenderer.layout(); int y = bottom() - contentHeight + scroll;
        g.enableScissor(l.x() + 1, top(), screen.width, Math.max(top() + 1, bottom()));
        try {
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
                        text(g, line, labelX, labelY); labelY += 10;
                    }
                    int labelHeight = row.label.size() * 10 + 6;
                    RoundedRect.fill(g, bubbleX, rowY + labelHeight, row.width + 16, row.lines.size() * 12 + 10, 6,
                            row.own ? YzuiTheme.primaryContainer() : YzuiTheme.surfaceHigh());
                    textX = bubbleX + 8; rowY += labelHeight + 5;
                } else { textX = l.x() + (l.width() - row.width) / 2; rowY += 4; }
                if (matchIndex >= 0 && matchIndex < matches.size() && matches.get(matchIndex) == index)
                    g.outline(textX - 3, rowY - 3, row.width + 6, row.lines.size() * 12 + 6, YzuiTheme.primary());
                for (var line : row.lines) { text(g, line, textX, rowY); rowY += 12; }
                if (rowY <= bottom() && rowY >= top()) ChatHudState.seen(row.entry.original);
            }
            if (rows.isEmpty()) g.centeredText(font, Component.literal("暂无聊天记录"), l.x() + l.width() / 2, top() + 20, YzuiTheme.textMuted());
        } finally { g.disableScissor(); }
    }
    private void text(GuiGraphicsExtractor g, FormattedCharSequence line, int x, int y) {
        var visible = YzuiChatRenderer.text(line);
        g.textRenderer(GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR).accept(x, y, visible);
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
    public void overlay(GuiGraphicsExtractor g, int mx, int my) { }
}
