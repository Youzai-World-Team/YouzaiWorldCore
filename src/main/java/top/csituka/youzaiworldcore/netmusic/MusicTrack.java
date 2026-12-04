package top.csituka.youzaiworldcore.netmusic;

import java.util.Locale;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.NonNull;

/** 播放同步所需的歌曲资料，不包含账号、密钥或播放地址。 */
public record MusicTrack(long id, @NonNull String name, @NonNull String artists, int durationMs) {
    private static final int MAX_TEXT_LENGTH = 160;
    private static final int MAX_DURATION_MS = 24 * 60 * 60 * 1000;

    public MusicTrack {
        if (id < 1 || durationMs < 1 || durationMs > MAX_DURATION_MS) {
            throw new IllegalArgumentException("歌曲 ID 或时长无效");
        }
        name = displayText(name, "未知歌曲");
        artists = displayText(artists, "未知作曲家");
    }

    @SuppressWarnings("null") // JDT 无法从 IntStream.collect 推断结果类型的空值约束。
    private static @NonNull String displayText(String value, @NonNull String fallback) {
        String text = value.codePoints().filter(c -> !Character.isISOControl(c) && c != '§')
                .limit(MAX_TEXT_LENGTH / 2).collect(StringBuilder::new, StringBuilder::appendCodePoint,
                        StringBuilder::append).toString().strip();
        return text.isBlank() ? fallback : text;
    }

    public String description() {
        return name + " - " + artists + " | " + id + " | " + formatTime(durationMs);
    }

    public static String formatTime(long ms) {
        long seconds = Math.max(0, ms) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    static void encode(FriendlyByteBuf buf, MusicTrack track) {
        buf.writeVarLong(track.id());
        buf.writeUtf(track.name(), MAX_TEXT_LENGTH);
        buf.writeUtf(track.artists(), MAX_TEXT_LENGTH);
        buf.writeVarInt(track.durationMs());
    }

    static MusicTrack decode(FriendlyByteBuf buf) {
        return new MusicTrack(buf.readVarLong(), buf.readUtf(MAX_TEXT_LENGTH), buf.readUtf(MAX_TEXT_LENGTH),
                buf.readVarInt());
    }
}
