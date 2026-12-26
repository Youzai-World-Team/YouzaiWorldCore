package top.csituka.youzaiworldcore.client.chat;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import top.csituka.youzaiworldcore.chat.ChatMessageInfo;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** 会话内原始消息元数据与未读状态；显示过滤不删除原始消息。 */
public final class ChatHudHistory {
    public enum Group {
        ALL, CHAT, PRIVATE, EVENT, MOD;

        public boolean accepts(ChatMessageInfo.Kind kind) {
            return this == ALL || switch (kind) {
                case CHAT -> this == CHAT;
                case PRIVATE -> this == PRIVATE;
                case MOD -> this == MOD;
                default -> this == EVENT;
            };
        }

        public String key() {
            return "chat.youzaiworldcore.hud.tab." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Entry {
        public final GuiMessage original;
        public final ChatMessageInfo info;
        public final long time;
        public boolean unread, hidden;
        public int displayKey = Integer.MIN_VALUE;
        public net.minecraft.network.chat.Component display;

        Entry(GuiMessage original, long time, boolean unread) {
            this.original = original;
            this.info = ChatMessageInfo.inspect(original.content());
            this.time = time;
            this.unread = unread;
        }
    }

    private final int limit;
    private final IdentityHashMap<GuiMessage, Entry> entries = new IdentityHashMap<>();
    private final ArrayDeque<GuiMessage> order = new ArrayDeque<>();
    private final IdentityHashMap<GuiMessage, GuiMessage> aliases = new IdentityHashMap<>();
    private final IdentityHashMap<GuiMessage, Set<GuiMessage>> groups = new IdentityHashMap<>();

    public ChatHudHistory(int limit) {
        this.limit = limit;
    }

    public Entry get(GuiMessage message) {
        return entries.get(aliases.getOrDefault(message, message));
    }

    public boolean contains(GuiMessage message) {
        return entries.containsKey(message);
    }

    public Entry observe(GuiMessage message, long time, boolean unread) {
        Entry existing = entries.get(message);
        if (existing != null)
            return existing;
        var entry = new Entry(message, time, unread);
        entries.put(message, entry);
        order.addLast(message);
        while (order.size() > limit)
            entries.remove(order.removeFirst());
        return entry;
    }

    public void link(GuiMessage original, GuiMessage display, GuiMessage replaced) {
        aliases.put(display, original);
        Set<GuiMessage> owners = Collections.newSetFromMap(new IdentityHashMap<>());
        if (replaced != null) {
            Set<GuiMessage> previous = groups.remove(replaced);
            if (previous != null)
                owners.addAll(previous);
        }
        owners.add(original);
        groups.put(display, owners);
    }

    public boolean seen(GuiMessage display) {
        boolean changed = false;
        Set<GuiMessage> owners = groups.get(display);
        if (owners == null) {
            Entry entry = get(display);
            if (entry != null && entry.unread) {
                entry.unread = false;
                changed = true;
            }
        } else
            for (GuiMessage original : owners) {
                Entry entry = entries.get(original);
                if (entry != null && entry.unread) {
                    entry.unread = false;
                    changed = true;
                }
            }
        return changed;
    }

    public int[] counts(java.util.function.Predicate<Entry> visible) {
        int[] counts = new int[Group.values().length];
        for (Entry entry : entries.values())
            if (entry.unread && visible.test(entry)) {
                counts[Group.ALL.ordinal()]++;
                Group group = switch (entry.info.kind()) {
                    case CHAT -> Group.CHAT;
                    case PRIVATE -> Group.PRIVATE;
                    case MOD -> Group.MOD;
                    default -> Group.EVENT;
                };
                counts[group.ordinal()]++;
            }
        return counts;
    }

    public int unread(Group group, java.util.function.Predicate<Entry> visible) {
        return (int) entries.values().stream().filter(e -> e.unread && group.accepts(e.info.kind()) && visible.test(e))
                .count();
    }

    public void allRead() {
        entries.values().forEach(entry -> entry.unread = false);
    }

    public void hide(GuiMessage display) {
        Set<GuiMessage> owners = groups.get(display);
        if (owners == null) {
            var entry = get(display);
            if (entry != null)
                entry.hidden = true;
        } else
            owners.forEach(original -> {
                var entry = entries.get(original);
                if (entry != null)
                    entry.hidden = true;
            });
    }

    public void replay() {
        aliases.clear();
        groups.clear();
    }

    @SuppressWarnings("null")
    public void retain(List<GuiMessage> messages) {
        Set<GuiMessage> retained = Collections.newSetFromMap(new IdentityHashMap<>());
        retained.addAll(messages);
        entries.keySet().removeIf(message -> !retained.contains(message));
        order.removeIf(message -> !retained.contains(message));
        aliases.entrySet().removeIf(pair -> !retained.contains(pair.getValue()));
        groups.values().forEach(set -> set.removeIf(message -> !retained.contains(message)));
        groups.values().removeIf(Set::isEmpty);
    }

    public int size() {
        return entries.size();
    }

    /** 返回接收顺序的原始历史，气泡列表不使用合并后的原版显示队列。 */
    @SuppressWarnings("null")
    public List<Entry> entries() {
        return order.stream().map(entries::get).filter(java.util.Objects::nonNull).toList();
    }

    public void clear() {
        entries.clear();
        order.clear();
        replay();
    }
}
