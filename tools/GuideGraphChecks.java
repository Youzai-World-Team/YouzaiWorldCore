import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import top.csituka.youzaiworldcore.guidebook.GuideGraph;
import top.csituka.youzaiworldcore.guidebook.GuideRequirements;

/** 独立运行生产依赖图，验证汇合、多前置、管理员递归与异常数据包边界。 */
public final class GuideGraphChecks {
    private static int checks;

    private static void check(boolean result, String message) {
        checks++;
        if (!result) throw new AssertionError(message);
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            check(true, message);
            return;
        }
        throw new AssertionError(message);
    }

    private static void immutable(Runnable action, String message) {
        try {
            action.run();
        } catch (UnsupportedOperationException expected) {
            check(true, message);
            return;
        }
        throw new AssertionError(message);
    }

    private static GuideRequirements<String> root() {
        return new GuideRequirements<>(List.of());
    }

    private static GuideRequirements<String> needs(String... ids) {
        return new GuideRequirements<>(List.of(ids).stream().map(List::of).toList());
    }

    private static void network() {
        Map<String, GuideRequirements<String>> definitions = new LinkedHashMap<>();
        definitions.put("start", root());
        definitions.put("lava", needs("start"));
        definitions.put("ruins", needs("start"));
        definitions.put("nether", new GuideRequirements<>(List.of(List.of("lava", "ruins"))));
        definitions.put("blaze", needs("nether"));
        definitions.put("pearl", needs("start"));
        definitions.put("eye", needs("blaze", "pearl"));
        definitions.put("independent", root());
        var graph = new GuideGraph<>(definitions);

        check(graph.isUnlocked("start", Set.<String>of()::contains), "根节点没有前置");
        check(!graph.isUnlocked("nether", Set.of("start")::contains), "未满足任意入口时锁定");
        check(graph.isUnlocked("nether", Set.of("lava")::contains), "岩浆池路线可以解锁下界");
        check(graph.isUnlocked("nether", Set.of("ruins")::contains), "遗迹路线可以解锁下界");
        check(!graph.isUnlocked("eye", Set.of("blaze")::contains), "多前置不会被其中一项提前解锁");
        check(graph.isUnlocked("eye", Set.of("blaze", "pearl")::contains), "两项前置满足后解锁");
        check(graph.completionOrder("eye").equals(List.of("start", "lava", "ruins", "pearl",
                "nether", "blaze", "eye")), "设为完成递归全部祖先并按前置优先排序");
        check(graph.invalidationOrder("lava").equals(List.of("eye", "blaze", "nether", "lava")),
                "取消完成递归全部后代，不修改旁支和独立主线");
        check(graph.completionOrder("independent").equals(List.of("independent")), "独立主线保持独立");
        check(graph.completionOrder("eye").stream().filter("start"::equals).count() == 1,
                "汇合节点的共同祖先只处理一次");
        check(graph.children("start").equals(List.of("lava", "ruins", "pearl")), "连线保持定义顺序");

        definitions.clear();
        check(graph.topologicalOrder().size() == 8, "输入修改不会影响已发布的图");
        immutable(() -> graph.topologicalOrder().clear(), "排序结果不可变");
        immutable(() -> graph.children("start").clear(), "子节点集合不可变");
        immutable(() -> graph.completionOrder("eye").clear(), "递归结果不可变");
        rejects(() -> graph.children("missing"), "未知节点查询明确失败");
        rejects(() -> graph.completionOrder("missing"), "未知节点递归明确失败");
    }

    private static void malformed() {
        rejects(() -> new GuideGraph<>(Map.of("a", needs("missing"))), "拒绝悬空引用");
        rejects(() -> new GuideGraph<>(Map.of("a", needs("a"))), "拒绝自连接");
        rejects(() -> new GuideGraph<>(Map.of("a", needs("b"), "b", needs("a"))), "拒绝双节点环");
        rejects(() -> new GuideGraph<>(Map.of("a", root(), "b", needs("c"), "c", needs("b"))),
                "独立可排序节点不会掩盖另一条路线的环");
        rejects(() -> new GuideGraph<>(Map.of("a", root(), "b",
                new GuideRequirements<>(List.of(List.of("a", "c"))), "c", needs("b"))),
                "任选分支中的循环依赖也必须拒绝");
        rejects(() -> new GuideRequirements<>(List.of(List.of())), "拒绝不可能满足的空组");
        rejects(() -> new GuideRequirements<>(List.of(List.of("a", "a"))), "拒绝同组重复 ID");
        check(new GuideGraph<String>(Map.of()).topologicalOrder().isEmpty(), "允许没有加载任何路线");

        var original = new ArrayList<>(List.of("a", "b"));
        var groups = new ArrayList<List<String>>();
        groups.add(original);
        var required = new GuideRequirements<>(groups);
        original.clear();
        groups.clear();
        check(required.references().equals(Set.of("a", "b")), "条件组执行深拷贝");
        immutable(() -> required.groups().clear(), "外层条件组不可变");
        immutable(() -> required.groups().getFirst().clear(), "内层条件组不可变");
        immutable(() -> required.references().clear(), "引用集合不可变");

        var repeatedAcrossGroups = new GuideGraph<>(Map.of("a", root(), "b",
                new GuideRequirements<>(List.of(List.of("a"), List.of("a")))));
        check(repeatedAcrossGroups.completionOrder("b").equals(List.of("a", "b")),
                "不同条件组引用同一父节点不会重复计入图的入度");
    }

    private static void deepChain() {
        Map<Integer, GuideRequirements<Integer>> definitions = new LinkedHashMap<>();
        definitions.put(0, new GuideRequirements<>(List.of()));
        for (int i = 1; i < 10_000; i++) {
            definitions.put(i, new GuideRequirements<>(List.of(List.of(i - 1))));
        }
        var graph = new GuideGraph<>(definitions);
        var completing = graph.completionOrder(9_999);
        var invalidating = graph.invalidationOrder(0);
        check(completing.size() == 10_000 && completing.getFirst() == 0 && completing.getLast() == 9_999,
                "一万节点深链能完整递归父节点且无栈溢出");
        check(invalidating.size() == 10_000 && invalidating.getFirst() == 9_999 && invalidating.getLast() == 0,
                "一万节点深链能完整递归子节点且无栈溢出");
    }

    public static void main(String[] args) {
        network();
        malformed();
        deepChain();
        System.out.println("指引依赖图验证通过：" + checks + " 项");
    }
}
