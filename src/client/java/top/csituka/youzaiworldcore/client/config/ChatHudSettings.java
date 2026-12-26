package top.csituka.youzaiworldcore.client.config;

import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.List;

/** 增强聊天 HUD 的本机设置，统一保存于 chat_hud_module；消息历史不落盘。 */
public final class ChatHudSettings {
    public static final int HISTORY_LIMIT = 2000;
    private static int width = 300, height = 180;
    private static boolean pinned = true, timestamps = true, mentions = true, sound = true;
    public enum TemporaryMode { FIXED, BARRAGE }
    private static TemporaryMode temporaryMode = TemporaryMode.FIXED;
    private static boolean background = true;
    private static List<String> keywords = List.of(), blockedPlayers = List.of(), blockedPhrases = List.of();
    private static List<String> keywordMatchers = List.of(), phraseMatchers = List.of();
    private static java.util.Set<String> playerMatchers = java.util.Set.of();
    private static long revision;

    private ChatHudSettings() {
    }

    public static int width() {
        return width;
    }

    public static int height() {
        return height;
    }

    public static boolean pinned() {
        return pinned;
    }
    public static TemporaryMode temporaryMode() { return temporaryMode; }
    public static void temporaryMode(TemporaryMode value) { temporaryMode = value; save(); }
    public static boolean background() { return background; }
    public static void background(boolean value) { background = value; save(); }

    public static boolean timestamps() {
        return timestamps;
    }

    public static boolean mentions() {
        return mentions;
    }

    public static boolean sound() {
        return sound;
    }

    public static List<String> keywords() {
        return keywords;
    }

    public static List<String> blockedPlayers() {
        return blockedPlayers;
    }

    public static List<String> blockedPhrases() {
        return blockedPhrases;
    }

    public static long revision() {
        return revision;
    }

    public static boolean blocked(String sender, String text) {
        if (!playerMatchers.isEmpty() && playerMatchers.contains(sender.toLowerCase(java.util.Locale.ROOT)))
            return true;
        if (phraseMatchers.isEmpty())
            return false;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        return phraseMatchers.stream().anyMatch(lower::contains);
    }

    public static boolean keywordMatch(String text) {
        if (keywordMatchers.isEmpty())
            return false;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        return keywordMatchers.stream().anyMatch(lower::contains);
    }

    private static void matchers() {
        keywordMatchers = keywords.stream().filter(s -> !s.isEmpty()).map(s -> s.toLowerCase(java.util.Locale.ROOT))
                .toList();
        phraseMatchers = blockedPhrases.stream().filter(s -> !s.isEmpty())
                .map(s -> s.toLowerCase(java.util.Locale.ROOT)).toList();
        playerMatchers = blockedPlayers.stream().map(s -> s.toLowerCase(java.util.Locale.ROOT))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        revision++;
    }

    public static void size(int w, int h) {
        width = Math.clamp(w, 40, 1600);
        height = Math.clamp(h, 30, 1000);
    }

    public static void pinned(boolean value) {
        pinned = value;
        save();
    }

    public static void timestamps(boolean value) {
        timestamps = value;
        save();
    }

    public static void mentions(boolean value) {
        mentions = value;
        save();
    }

    public static void sound(boolean value) {
        sound = value;
        save();
    }

    public static void terms(String reminders, String players, String phrases) {
        keywords = terms(reminders);
        blockedPlayers = terms(players);
        blockedPhrases = terms(phrases);
        save();
    }

    public static void blockPlayer(String name) {
        if (!name.isBlank() && blockedPlayers.stream().noneMatch(name::equalsIgnoreCase)) {
            var next = new ArrayList<>(blockedPlayers);
            next.add(name);
            blockedPlayers = List.copyOf(next);
        }
        save();
    }

    @SuppressWarnings("null")
    private static List<String> terms(String text) {
        return List.copyOf(java.util.Arrays.stream(text.split("[,，\\n]")).map(String::trim).filter(s -> !s.isEmpty())
                .map(s -> s.substring(0, Math.min(s.length(), 128))).distinct().limit(100).toList());
    }

    public static void load() {
        var section = ClientGlobalSettings.section(ClientGlobalSettings.CHAT_HUD_MODULE);
        if (section.isEmpty()) {
            writeDefaults();
            return;
        }
        width = section.getInt("width", 300, 40, 1600);
        height = section.getInt("height", 180, 30, 1000);
        pinned = section.getBoolean("pinned", true);
        temporaryMode = section.getEnum("temporary_mode", TemporaryMode.FIXED, TemporaryMode.class);
        background = section.getBoolean("background", true);
        timestamps = section.getBoolean("timestamps", true);
        mentions = section.getBoolean("mentions", true);
        sound = section.getBoolean("sound", true);
        keywords = List.copyOf(section.getStringList("keywords", List.of()));
        blockedPlayers = List.copyOf(section.getStringList("blocked_players", List.of()));
        blockedPhrases = List.copyOf(section.getStringList("blocked_phrases", List.of()));
        matchers();
    }

    public static void writeDefaults() {
        width = 300;
        height = 180;
        pinned = timestamps = mentions = sound = true;
        temporaryMode = TemporaryMode.FIXED; background = true;
        keywords = List.of();
        blockedPlayers = List.of();
        blockedPhrases = List.of();
        save();
    }

    public static void save() {
        matchers();
        var section = ClientGlobalSettings.section(ClientGlobalSettings.CHAT_HUD_MODULE);
        section.set("width", width);
        section.set("height", height);
        section.set("pinned", pinned);
        section.set("temporary_mode", temporaryMode.name());
        section.set("background", background);
        section.set("timestamps", timestamps);
        section.set("mentions", mentions);
        section.set("sound", sound);
        section.set("keywords", json(keywords));
        section.set("blocked_players", json(blockedPlayers));
        section.set("blocked_phrases", json(blockedPhrases));
        ClientGlobalSettings.save();
    }

    private static JsonArray json(List<String> values) {
        var result = new JsonArray();
        values.forEach(result::add);
        return result;
    }
}
