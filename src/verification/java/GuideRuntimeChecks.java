import com.google.gson.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import top.csituka.youzaiworldcore.guidebook.*;
import top.csituka.youzaiworldcore.network.GuideBookPackets;
import java.util.*;

/** 使用真实 Minecraft 26.3、Gson 与 Netty 验证节点定义及网络 Codec。 */
public final class GuideRuntimeChecks {
    private static int checks;

    private static void check(boolean result, String message) {
        checks++;
        if (!result)
            throw new AssertionError(message);
    }

    private static void rejects(Runnable work, String message) {
        try {
            work.run();
        } catch (RuntimeException expected) {
            check(true, message);
            return;
        }
        throw new AssertionError(message);
    }

    private static JsonObject node() {
        return JsonParser
                .parseString(
                        """
                                {"route":"test:route", "title":{"text":"测试节点"}, "description":"节点说明", "icon":{"id":"minecraft:book"},
                                 "criteria":{"found":{"type":"minecraft:inventory","item":"minecraft:oak_log"}},
                                 "parents":[], "experience":5, "rewards":[{"type":"item","id":"minecraft:bread","count":2}],
                                 "references":[{"type":"recipe","item":"minecraft:bread"},{"type":"wiki","url":"https://zh.minecraft.wiki/w/面包"}]}
                                """)
                .getAsJsonObject();
    }

    private static void definitions() {
        GuideConditions.initialize();
        JsonObject original = node();
        var parsed = GuideDefinitions.parseNode("test:node", original);
        check(parsed.title().getString().equals("测试节点"), "真实原版富文本 Codec 解析标题");
        check(parsed.description().getString().equals("节点说明"), "原版文本 Codec 支持简写字符串");
        check(parsed.requirements().references().equals(Set.of("found")), "省略 requirements 默认同时满足所有条件");
        check(parsed.parents().references().isEmpty(), "根节点允许没有前置");
        GuideConditions.validate(parsed.criteria().get("found"));
        check(true, "实际条件注册表接受合法物品条件");
        original.addProperty("description", "已修改");
        check(parsed.description().getString().equals("节点说明"), "定义深拷贝外部输入");
        var noReward = node();
        noReward.remove("rewards");
        noReward.remove("experience");
        var defaults = GuideDefinitions.parseNode("test:defaults", noReward);
        check(defaults.rewards().isEmpty() && defaults.experience() > 0, "无额外奖励仍有自动经验");
        var invalid = node();
        invalid.addProperty("experience", 1.2);
        rejects(() -> GuideDefinitions.parseNode("test:bad", invalid), "拒绝小数经验");
        var negative = node();
        negative.addProperty("experience", -1);
        rejects(() -> GuideDefinitions.parseNode("test:bad", negative), "拒绝负数经验");
        var missing = node();
        missing.remove("title");
        rejects(() -> GuideDefinitions.parseNode("test:bad", missing), "拒绝缺失标题");
        var criteria = node();
        criteria.add("criteria", new JsonObject());
        rejects(() -> GuideDefinitions.parseNode("test:bad", criteria), "拒绝无完成条件节点");
        var mismatch = node();
        mismatch.addProperty("id", "test:another");
        rejects(() -> GuideDefinitions.parseNode("test:bad", mismatch), "拒绝内部 ID 与文件不一致");
        var requirements = node();
        requirements.add("requirements", JsonParser.parseString("[[\"missing\"]]"));
        rejects(() -> GuideDefinitions.parseNode("test:bad", requirements), "拒绝引用未定义条件");
        var icon = node();
        icon.add("icon", JsonParser.parseString("{\"item\":\"minecraft:book\"}"));
        rejects(() -> GuideDefinitions.parseNode("test:bad", icon), "拒绝旧版图标字段，使用真实 26.3 id 字段");
        var reward = node();
        reward.add("rewards", JsonParser.parseString("[{\"type\":\"unknown\"}]"));
        rejects(() -> GuideDefinitions.parseNode("test:bad", reward), "拒绝未知奖励类型");
        var reference = node();
        reference.add("references", JsonParser.parseString("[{\"type\":\"wiki\",\"url\":\"file:///tmp/local\"}]"));
        rejects(() -> GuideDefinitions.parseNode("test:bad", reference), "拒绝无效外部引用协议");
        rejects(() -> GuideConditions.validate(JsonParser.parseString("{\"type\":\"test:missing\"}").getAsJsonObject()),
                "拒绝未注册的条件接口");
        rejects(() -> GuideConditions.validate(JsonParser
                .parseString(
                        "{\"type\":\"minecraft:inventory\",\"item\":\"minecraft:stone\",\"tag\":\"minecraft:logs\"}")
                .getAsJsonObject()), "物品与标签条件不允许同时配置");
        @SuppressWarnings("null")
        var graph = new GuideDefinitions.Snapshot(Map.of("test:route", new JsonObject()), Map.of("test:node", parsed));
        check(graph.graph.topologicalOrder().equals(List.of("test:node")), "节点定义实际生成依赖图");
        var serialized = graph.json();
        serialized.getAsJsonObject("nodes").getAsJsonObject("test:node").addProperty("title", "外部改变");
        check(graph.nodes.get("test:node").title().getString().equals("测试节点"), "同步 JSON 不修改服务端定义");
    }

    @SuppressWarnings("null")
    private static void codecs() {
        @SuppressWarnings("null")
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var request = new GuideBookPackets.Action("claim", "test:node");
            GuideBookPackets.Action.STREAM_CODEC.encode(buffer, request);
            check(GuideBookPackets.Action.STREAM_CODEC.decode(buffer).equals(request), "实际 C2S Codec 往返");
            buffer.clear();
            var snapshot = new GuideBookPackets.Snapshot(5, 0, 1, "{\"title\":\"汉字🌳\"}");
            GuideBookPackets.Snapshot.STREAM_CODEC.encode(buffer, snapshot);
            check(GuideBookPackets.Snapshot.STREAM_CODEC.decode(buffer).equals(snapshot), "实际 S2C Codec 保留中文与表情");
            String text = "汉".repeat(15_999) + "🌳" + "正文".repeat(8000);
            var chunks = GuideSnapshotAssembler.split(text);
            var assembler = new GuideSnapshotAssembler();
            String result = "";
            for (int i = 0; i < chunks.size(); i++) {
                buffer.clear();
                GuideBookPackets.Snapshot.STREAM_CODEC.encode(buffer,
                        new GuideBookPackets.Snapshot(8, i, chunks.size(), chunks.get(i)));
                var received = GuideBookPackets.Snapshot.STREAM_CODEC.decode(buffer);
                var complete = assembler.accept(received.revision(), received.index(), received.count(),
                        received.json());
                if (complete.isPresent())
                    result = complete.get();
            }
            check(result.equals(text), "实际网络 Codec 加分片组装保留边界处代理对");
            buffer.clear();
            rejects(() -> GuideBookPackets.Action.STREAM_CODEC.encode(buffer,
                    new GuideBookPackets.Action("claim", "a".repeat(257))), "实际网络编码限制节点 ID 长度");
        } finally {
            buffer.release();
        }
        Gson gson = new Gson();
        var progress = GuidePlayerProgress.EMPTY.recordCriterion("test:node", "found")
                .withNode("test:reward", GuideNodeProgress.EMPTY.complete()
                        .withRewards(GuideRewardProgress.EMPTY.markExperienceIssued()));
        check(gson.fromJson(gson.toJson(progress), GuidePlayerProgress.class).equals(progress),
                "真实 Gson 持久化往返保留条件和奖励记录");
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        definitions();
        codecs();
        System.out.println("指引定义与网络 Codec 验证通过：" + checks + " 项");
        System.exit(0); // 原版 Bootstrap 的后台线程不能延长独立验证进程的寿命。
    }
}
