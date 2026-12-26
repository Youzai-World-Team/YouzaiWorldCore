package top.csituka.youzaiworldcore.client.chat;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.network.ChatLocalRecordPayload;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** 本机筛选、未读与提醒状态。断开连接后清空原始消息和所有会话状态。 */
@SuppressWarnings("null")
public final class ChatHudState {
    private static final ChatHudHistory HISTORY = new ChatHudHistory(ChatHudSettings.HISTORY_LIMIT);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final ArrayDeque<Alert> ALERTS = new ArrayDeque<>();
    private static final ChatTransientMessages TEMPORARY = new ChatTransientMessages();
    private static final java.util.ArrayList<String> SENT = new java.util.ArrayList<>();
    private static String draft = "", target = "";
    private static top.csituka.youzaiworldcore.chat.ChatConversation.Channel channel = top.csituka.youzaiworldcore.chat.ChatConversation.Channel.ALL;
    private static long historyRevision;
    private static ChatHudHistory.Group group = ChatHudHistory.Group.ALL;
    private static String search = "";
    private static boolean replaying, searching;
    private static long lastSound;
    private static boolean dirtyCounts = true;
    private static int[] counts = new int[5];
    private static long settingsRevision = -1;

    private ChatHudState() {
    }

    public record Alert(String sender, String text, long expires, ChatHudHistory.Group group) {
    }

    public static void initialize() {
        ChatHudSettings.load();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clear();
            client.gui.hud.getChat().clearMessages(false);
        });
    }

    public static ChatHudHistory.Group group() {
        return group;
    }

    public static boolean searching() {
        return searching;
    }

    public static String search() {
        return search;
    }

    public static void searching(boolean value) {
        searching = value;
        if (!value)
            search("");
    }

    public static void group(ChatHudHistory.Group value) {
        group = value;
        refresh();
    }

    public static void search(String value) {
        search = value.toLowerCase(Locale.ROOT);
        refresh();
    }

    public static void refresh() {
        var mc = Minecraft.getInstance();
        if (mc.gui != null)
            mc.gui.hud.getChat().rescaleChat();
    }

    public static void clear() {
        HISTORY.clear();
        ALERTS.clear();
        TEMPORARY.clear();
        SENT.clear();
        draft = target = "";
        channel = top.csituka.youzaiworldcore.chat.ChatConversation.Channel.ALL;
        search = "";
        searching = false;
        group = ChatHudHistory.Group.ALL;
        dirtyCounts = true;
        historyRevision++;
    }

    public static ChatTransientMessages temporary() {
        return TEMPORARY;
    }

    public static java.util.List<ChatHudHistory.Entry> entries() {
        return HISTORY.entries();
    }

    public static long historyRevision() {
        return historyRevision;
    }

    public static String draft() {
        return draft;
    }

    public static void draft(String value) {
        draft = value;
    }

    public static String target() {
        return target;
    }

    public static top.csituka.youzaiworldcore.chat.ChatConversation.Channel channel() {
        return channel;
    }

    public static void conversation(top.csituka.youzaiworldcore.chat.ChatConversation.Channel value, String player) {
        channel = value;
        target = player;
    }

    public static java.util.List<String> sent() {
        return java.util.List.copyOf(SENT);
    }

    public static void sent(String text) {
        if (top.csituka.youzaiworldcore.client.netmusic.NetMusicClientCommand.isSecretChat(text)) {
            draft = "";
            return;
        }
        if (!text.isBlank() && (SENT.isEmpty() || !SENT.getLast().equals(text)))
            SENT.add(text);
        while (SENT.size() > 100)
            SENT.removeFirst();
        draft = "";
    }

    public static void beginReplay() {
        replaying = true;
        HISTORY.replay();
    }

    public static void endReplay() {
        replaying = false;
    }

    public static void retain(List<GuiMessage> messages) {
        HISTORY.retain(messages);
        dirtyCounts = true;
    }

    public static void link(GuiMessage original, GuiMessage display, GuiMessage replaced) {
        HISTORY.link(original, display, replaced);
    }

    public static void seen(GuiMessage display) {
        if (HISTORY.seen(display))
            dirtyCounts = true;
    }

    public static void allRead() {
        HISTORY.allRead();
        dirtyCounts = true;
    }

    public static void hide(GuiMessage message) {
        HISTORY.hide(message);
        dirtyCounts = true;
        refresh();
    }

    public static void feedback(String text) {
        ALERTS.addLast(new Alert(Component.translatable("chat.youzaiworldcore.title").getString(), text,
                System.currentTimeMillis() + 2500, group));
        while (ALERTS.size() > 3)
            ALERTS.removeFirst();
    }

    public static int unread(ChatHudHistory.Group value) {
        if (dirtyCounts || settingsRevision != ChatHudSettings.revision()) {
            counts = HISTORY.counts(
                    entry -> !entry.hidden && allowed(entry.info.sender(), entry.original.content().getString()));
            dirtyCounts = false;
            settingsRevision = ChatHudSettings.revision();
        }
        return counts[value.ordinal()];
    }

    public static ChatHudHistory.Entry entry(GuiMessage display) {
        return HISTORY.get(display);
    }

    public static boolean accepts(GuiMessage message) {
        var entry = HISTORY.get(message);
        var info = entry == null ? top.csituka.youzaiworldcore.chat.ChatMessageInfo.inspect(message.content())
                : entry.info;
        String text = entry == null ? message.content().getString() : entry.original.content().getString();
        return (entry == null || !entry.hidden) && allowed(info.sender(), text) && group.accepts(info.kind())
                && (search.isEmpty() || text.toLowerCase(Locale.ROOT).contains(search));
    }

    private static boolean allowed(String sender, String text) {
        return !ChatHudSettings.blocked(sender, text);
    }

    public static void observe(GuiMessage message) {
        if (HISTORY.get(message) != null)
            return;
        var mc = Minecraft.getInstance();
        var info = top.csituka.youzaiworldcore.chat.ChatMessageInfo.inspect(message.content());
        boolean readable = allowed(info.sender(), message.content().getString());
        HISTORY.observe(message, System.currentTimeMillis(), !replaying && readable);
        historyRevision++;
        if (!replaying && readable)
            TEMPORARY.add(message.content(), System.currentTimeMillis());
        dirtyCounts = true;
        if (replaying || mc.player == null)
            return;
        if (message.source() == GuiMessageSource.SYSTEM_CLIENT
                && ClientPlayNetworking.canSend(ChatLocalRecordPayload.ID)) {
            String text = message.content().getString();
            if (!text.isBlank())
                ClientPlayNetworking.send(new ChatLocalRecordPayload(UUID.randomUUID().toString(),
                        text.substring(0, Math.min(text.length(), 8192))));
        }
        String body = info.body().getString();
        String own = mc.player.getName().getString();
        boolean mention = info.kind() != top.csituka.youzaiworldcore.chat.ChatMessageInfo.Kind.PRIVATE
                && ChatHudSettings.mentions() && mentions(body, own);
        boolean keyword = ChatHudSettings.keywordMatch(body);
        if (readable && !info.sender().equalsIgnoreCase(own) && (mention || keyword)) {
            ALERTS.addLast(new Alert(info.sender(), body, System.currentTimeMillis() + 8000, category(info.kind())));
            while (ALERTS.size() > 3)
                ALERTS.removeFirst();
            if (ChatHudSettings.sound() && System.currentTimeMillis() - lastSound > 1500) {
                lastSound = System.currentTimeMillis();
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.4f));
            }
        }
    }

    public static boolean mentions(String text, String name) {
        return !name.isEmpty() && Pattern.compile("(?<![\\p{L}\\p{N}_])@" + Pattern.quote(name) + "(?![\\p{L}\\p{N}_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text).find();
    }

    private static ChatHudHistory.Group category(top.csituka.youzaiworldcore.chat.ChatMessageInfo.Kind kind) {
        return switch (kind) {
            case CHAT -> ChatHudHistory.Group.CHAT;
            case PRIVATE -> ChatHudHistory.Group.PRIVATE;
            case MOD -> ChatHudHistory.Group.MOD;
            default -> ChatHudHistory.Group.EVENT;
        };
    }

    public static List<Alert> alerts() {
        ALERTS.removeIf(alert -> alert.expires < System.currentTimeMillis());
        return List.copyOf(ALERTS);
    }

    public static Component decorate(GuiMessage original, Component styled) {
        observe(original);
        if (!YzuiTheme.enabled())
            return styled;
        Component body = highlight(styled);
        var entry = HISTORY.get(original);
        return ChatHudSettings.timestamps() && entry != null
                ? Component.literal("[" + TIME.format(Instant.ofEpochMilli(entry.time)) + "] ")
                        .withStyle(s -> s.withColor(YzuiTheme.textMuted() & 0xFFFFFF)).append(body)
                : body;
    }

    /** 重排仅重做换行，稳定的时间戳、前缀和高亮副本按外观配置缓存。 */
    public static Component rendered(GuiMessage original) {
        observe(original);
        var entry = HISTORY.get(original);
        var mc = Minecraft.getInstance();
        int key = java.util.Objects.hash(top.csituka.youzaiworldcore.client.config.ChatStyleSettings.getMode(),
                YzuiTheme.palette(), YzuiTheme.visualStyle(), YzuiTheme.enabled(), ChatHudSettings.revision(),
                mc.player == null ? "" : mc.player.getName().getString());
        if (entry.display == null || entry.displayKey != key) {
            entry.display = decorate(original, ChatMessageRenderer.render(original.content()));
            entry.displayKey = key;
        }
        return entry.display;
    }

    private static Component highlight(Component source) {
        var mc = Minecraft.getInstance();
        if (mc.player == null)
            return source;
        return highlight(source, mc.player.getName().getString());
    }

    /** 对显示文本高亮，同时保留头像对象与原始点击、悬停、字体样式。 */
    public static Component highlight(Component source, String name) {
        var visible = new StringBuilder();
        source.visit((style, text) -> {
            visible.append(text);
            return java.util.Optional.empty();
        }, source.getStyle());
        String full = visible.toString();
        var ranges = new java.util.ArrayList<int[]>();
        if (ChatHudSettings.mentions()) {
            var matcher = Pattern.compile("(?<![\\p{L}\\p{N}_])@" + Pattern.quote(name) + "(?![\\p{L}\\p{N}_])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(full);
            while (matcher.find())
                ranges.add(new int[] { matcher.start(), matcher.end() });
        }
        for (String term : ChatHudSettings.keywords()) {
            if (term.isEmpty())
                continue;
            var matcher = Pattern.compile(Pattern.quote(term), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(full);
            while (matcher.find())
                ranges.add(new int[] { matcher.start(), matcher.end() });
        }
        if (ranges.isEmpty())
            return source;
        return highlightNode(source, Style.EMPTY, new int[] { 0 }, ranges);
    }

    private static Component highlightNode(Component source, Style parent, int[] cursor, java.util.List<int[]> ranges) {
        Style inherited = source.getStyle().applyTo(parent);
        net.minecraft.network.chat.MutableComponent result;
        if (source.getContents() instanceof net.minecraft.network.chat.contents.ObjectContents) {
            // 对象在样式访问中占一个字形，但纯文本中可能为空；不能拆成普通字符或错移后续范围。
            result = net.minecraft.network.chat.MutableComponent.create(source.getContents()).setStyle(inherited);
            source.getContents().visit((style, text) -> {
                cursor[0] += text.length();
                return java.util.Optional.empty();
            }, inherited);
        } else {
            result = Component.empty().setStyle(inherited);
            source.getContents().visit((style, text) -> {
                text.codePoints().forEach(codepoint -> {
                    int index = cursor[0];
                    Style ink = ranges.stream().anyMatch(range -> index >= range[0] && index < range[1])
                            ? style.withBold(true).withColor(YzuiTheme.primary() & 0xFFFFFF)
                            : style;
                    result.append(Component.literal(new String(Character.toChars(codepoint))).setStyle(ink));
                    cursor[0] += Character.charCount(codepoint);
                });
                return java.util.Optional.empty();
            }, inherited);
        }
        for (Component sibling : source.getSiblings())
            result.append(highlightNode(sibling, inherited, cursor, ranges));
        return result;
    }
}
