import java.nio.charset.StandardCharsets;
import java.util.List;
import top.csituka.youzaiworldcore.guidebook.GuideSnapshotAssembler;

/** 验证快照分片的乱序、重复、过期、边界限制及真实 UTF-8 字符往返。 */
public final class GuideSnapshotChecks {
    private static int checks;
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable work, String message) {
        try { work.run(); } catch (IllegalArgumentException expected) { check(true, message); return; }
        throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var assembler = new GuideSnapshotAssembler();
        check(assembler.accept(1, 1, 2, "后半段").isEmpty(), "乱序分片到达时不发布残缺状态");
        check(assembler.accept(1, 1, 2, "后半段").isEmpty(), "重复分片不重复计数");
        check(assembler.accept(1, 0, 2, "前半段").orElseThrow().equals("前半段后半段"), "完整后按分片序号组合");
        check(assembler.accept(1, 0, 2, "旧").isEmpty(), "已发布的旧快照不重新发布");
        check(assembler.accept(2, 0, 2, "新").isEmpty(), "保留未完成的新快照");
        check(assembler.accept(3, 0, 1, "更新").orElseThrow().equals("更新"), "较新的完整快照替代未完成旧快照");
        check(assembler.accept(2, 1, 2, "旧").isEmpty(), "迟到旧分片不覆盖当前快照");
        rejects(() -> assembler.accept(4, 0, 0, ""), "拒绝零分片数量");
        rejects(() -> assembler.accept(4, 0, 129, ""), "拒绝超过内存界限的数量");
        rejects(() -> assembler.accept(4, -1, 2, ""), "拒绝负数下标");
        rejects(() -> assembler.accept(4, 2, 2, ""), "拒绝越界下标");
        rejects(() -> assembler.accept(4, 0, 1, "a".repeat(16_001)), "拒绝超长分片");
        assembler.accept(4, 0, 2, "first");
        rejects(() -> assembler.accept(4, 1, 3, "other"), "拒绝同版本数量变化");
        rejects(() -> assembler.accept(4, 0, 2, "changed"), "拒绝同位置内容冲突");
        assembler.clear();
        check(assembler.accept(1, 0, 1, "新连接").orElseThrow().equals("新连接"), "离开服务器后重新接受新会话版本");
        String json = "汉".repeat(15_999) + "🌳" + "𠮷" + "剩余".repeat(9000);
        List<String> parts = GuideSnapshotAssembler.split(json);
        check(parts.stream().allMatch(part -> part.length() <= 16_000), "所有分片遵守网络字符上限");
        String restored = String.join("", parts.stream().map(part -> new String(part.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8)).toList());
        check(restored.equals(json), "真实 UTF-8 编码保留边界处的表情和扩展汉字");
        check(GuideSnapshotAssembler.split("").equals(List.of("")), "空快照仍提供一个分片");
        rejects(() -> GuideSnapshotAssembler.split("a".repeat(16_000 * 128 + 1)), "拒绝总体积超限的快照");
        System.out.println("指引分片同步验证通过：" + checks + " 项");
    }
}
