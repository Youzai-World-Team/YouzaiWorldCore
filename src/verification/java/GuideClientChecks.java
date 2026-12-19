import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import top.csituka.youzaiworldcore.client.guidebook.GuideBookClient;
import top.csituka.youzaiworldcore.guidebook.*;

/** 使用真实客户端缓存测试自动推荐、手动追踪与未领取提示，不依赖图形窗口。 */
public final class GuideClientChecks {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value)
            throw new AssertionError(message);
    }

    private static void set(String name, Object value) throws Exception {
        var field = GuideBookClient.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private static GuideDefinitions.Node node(String id, boolean main, int order, List<List<String>> parents,
            boolean rewards) {
        JsonObject value = JsonParser.parseString("""
                {"route":"test:route","title":"测试节点","description":"目标说明","icon":{"id":"minecraft:book"},
                 "criteria":{"ready":{"type":"minecraft:manual"}},"experience":5}
                """).getAsJsonObject();
        value.addProperty("main", main);
        value.addProperty("order", order);
        value.add("parents", new com.google.gson.Gson().toJsonTree(parents));
        if (rewards)
            value.add("rewards", JsonParser.parseString("[{\"type\":\"item\",\"id\":\"minecraft:bread\"}]"));
        return GuideDefinitions.parseNode(id, value);
    }

    @SuppressWarnings("null")
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        check(!GuideBookClient.pending(""), "空选择不会产生未领取提示");
        check(GuideBookClient.current() == null, "空快照没有推荐节点");
        Map<String, GuideDefinitions.Node> nodes = new LinkedHashMap<>();
        nodes.put("test:branch", node("test:branch", false, 0, List.of(), true));
        nodes.put("test:root", node("test:root", true, 10, List.of(), false));
        nodes.put("test:child", node("test:child", true, 11, List.of(List.of("test:root")), false));
        set("definitions", new GuideDefinitions.Snapshot(Map.of("test:route", new JsonObject()), nodes));
        check(GuideBookClient.current().id().equals("test:root"), "自动推荐优先可进行的主线");
        check(!GuideBookClient.pending("test:missing"), "未知节点没有未领取奖励");
        var progress = GuidePlayerProgress.EMPTY.recordCriterion("test:child", "ready");
        set("progress", progress);
        check(GuideBookClient.current().id().equals("test:root"), "提前条件不让未解锁子节点取代前置推荐");
        set("tracked", "test:child");
        check(GuideBookClient.current().id().equals("test:child"), "手动追踪可以展示尚有前置的目标");
        set("tracked", "test:missing");
        check(GuideBookClient.current().id().equals("test:root"), "失效追踪自动回退推荐");
        progress = progress.withNode("test:root", GuideNodeProgress.EMPTY.complete());
        set("progress", progress);
        check(GuideBookClient.current().id().equals("test:child"), "父节点完成后自动推荐子节点");
        progress = progress.withNode("test:branch", GuideNodeProgress.EMPTY.complete());
        set("progress", progress);
        set("tracked", "");
        check(GuideBookClient.anyPending() && GuideBookClient.pending("test:branch"), "已完成且未领奖节点显示全局和节点提醒");
        check(GuideBookClient.current().id().equals("test:branch"), "自动模式优先提醒待领取奖励");
        progress = progress.withNode("test:branch",
                progress.node("test:branch").withRewards(GuideRewardProgress.EMPTY.withManualEnabled(false)));
        set("progress", progress);
        check(!GuideBookClient.anyPending(), "禁止手动奖励后不再提醒领取");
        set("tracked", "test:child");
        set("lastCompleted", "test:root");
        set("completedAt", System.nanoTime());
        check(GuideBookClient.current().id().equals("test:root"), "完成反馈期间展示刚完成的节点");
        set("completedAt", System.nanoTime() - 3_000_000_000L);
        check(GuideBookClient.current().id().equals("test:child"), "完成反馈结束后恢复手动追踪");
        progress = progress.withNode("test:child", progress.node("test:child").complete());
        set("progress", progress);
        set("tracked", "");
        check(GuideBookClient.current() == null, "全部完成且没有待领取奖励时结束推荐");
        System.out.println("手册客户端推荐与提醒验证通过：" + checks + " 项。");
        System.exit(0);
    }
}
