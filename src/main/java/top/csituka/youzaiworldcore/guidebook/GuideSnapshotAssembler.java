package top.csituka.youzaiworldcore.guidebook;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 有界分片组装器，只发布完整的新快照，拒绝冲突分片并忽略过期版本。 */
public final class GuideSnapshotAssembler {
    public static final int CHUNK_SIZE = 16_000, MAX_PARTS = 128;
    private long revision = Long.MIN_VALUE, published = Long.MIN_VALUE;
    private String[] chunks;
    private int received;
    /** 按字符上限分片，并保留 UTF-16 代理对，避免 UTF-8 网络编码破坏表情或扩展汉字。 */
    public static List<String> split(String json) {
        List<String> chunks = new ArrayList<>();
        for (int start = 0; start < json.length();) {
            int end = Math.min(json.length(), start + CHUNK_SIZE);
            if (end < json.length() && Character.isHighSurrogate(json.charAt(end - 1)) && Character.isLowSurrogate(json.charAt(end))) end--;
            chunks.add(json.substring(start, end)); start = end;
        }
        if (chunks.isEmpty()) chunks.add("");
        if (chunks.size() > MAX_PARTS) throw new IllegalArgumentException("手册同步数据超过上限");
        return List.copyOf(chunks);
    }
    public Optional<String> accept(long incoming, int index, int count, String json) {
        if (count < 1 || count > MAX_PARTS || index < 0 || index >= count || json == null || json.length() > CHUNK_SIZE)
            throw new IllegalArgumentException("无效的手册分片");
        if (incoming <= published || incoming < revision) return Optional.empty();
        if (incoming > revision) { revision = incoming; chunks = new String[count]; received = 0; }
        if (chunks == null || chunks.length != count) throw new IllegalArgumentException("手册分片数量不一致");
        if (chunks[index] != null) {
            if (!chunks[index].equals(json)) throw new IllegalArgumentException("手册分片内容冲突");
            return Optional.empty();
        }
        chunks[index] = json; received++;
        if (received != count) return Optional.empty();
        String result = String.join("", chunks); published = revision; chunks = null;
        return Optional.of(result);
    }
    public void clear() { revision = Long.MIN_VALUE; published = Long.MIN_VALUE; chunks = null; received = 0; }
}
