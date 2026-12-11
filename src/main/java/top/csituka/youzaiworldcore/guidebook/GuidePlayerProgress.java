package top.csituka.youzaiworldcore.guidebook;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;

/**
 * 玩家指引状态的不可变快照，执行条件记录、自动推进与管理员进度操作。
 * <p>不会操作玩家实体或发放奖励。服务端持久化和奖励发放层应先处理状态，
 * 再依据节点的独立奖励记录发放并登记；客户端只读取同步后的快照。
 */
public record GuidePlayerProgress(Map<String, GuideNodeProgress> nodes) {
    public static final GuidePlayerProgress EMPTY = new GuidePlayerProgress(Map.of());

    public GuidePlayerProgress {
        Objects.requireNonNull(nodes, "玩家节点状态不能为空");
        Map<String, GuideNodeProgress> copied = new LinkedHashMap<>();
        nodes.forEach((id, progress) -> {
            validateId(id);
            copied.put(id, Objects.requireNonNull(progress, "节点状态不能为空"));
        });
        nodes = Collections.unmodifiableMap(copied);
    }

    /** 查询已保存的节点；尚无记录的节点返回默认未完成状态，不写入快照。 */
    public GuideNodeProgress node(String id) {
        validateId(id);
        return nodes.getOrDefault(id, GuideNodeProgress.EMPTY);
    }

    /** 更新单个节点，供服务端奖励登记与同步缓存使用。 */
    public GuidePlayerProgress withNode(String id, GuideNodeProgress progress) {
        validateId(id);
        Objects.requireNonNull(progress, "节点状态不能为空");
        if (progress.equals(node(id))) return this;
        Map<String, GuideNodeProgress> updated = new LinkedHashMap<>(nodes);
        updated.put(id, progress);
        return new GuidePlayerProgress(updated);
    }

    /** 记录提前达成的条件；调用层应先验证该节点和条件确实存在。 */
    public GuidePlayerProgress recordCriterion(String id, String criterion) {
        return withNode(id, node(id).recordCriterion(criterion));
    }

    /**
     * 按拓扑顺序完成已满足依赖及条件的节点，一次扫描即可处理连锁解锁。
     * 自动完成不会强行补全父节点；尚未解锁节点的条件记录继续保留。
     */
    public GuidePlayerProgress completeEligible(GuideGraph<String> graph,
            Map<String, GuideRequirements<String>> completionConditions) {
        Objects.requireNonNull(graph, "指引网络不能为空");
        Objects.requireNonNull(completionConditions, "完成条件定义不能为空");
        if (!completionConditions.keySet().equals(new LinkedHashSet<>(graph.topologicalOrder()))) {
            throw new IllegalArgumentException("完成条件定义必须与指引网络的节点完全对应");
        }
        completionConditions.values().forEach(value -> Objects.requireNonNull(value, "节点完成条件不能为空"));
        Map<String, GuideNodeProgress> updated = new LinkedHashMap<>(nodes);
        boolean changed = false;
        for (String id : graph.topologicalOrder()) {
            GuideNodeProgress progress = updated.getOrDefault(id, GuideNodeProgress.EMPTY);
            if (!progress.completed()
                    && graph.isUnlocked(id, parent -> updated.getOrDefault(parent, GuideNodeProgress.EMPTY).completed())
                    && completionConditions.get(id).isSatisfied(progress.achievedCriteria()::contains)) {
                updated.put(id, progress.complete());
                changed = true;
            }
        }
        return changed ? new GuidePlayerProgress(updated) : this;
    }

    /** 管理员设为完成递归全部父节点，设为未完成递归全部子节点，奖励历史保持不变。 */
    public GuidePlayerProgress setCompleted(GuideGraph<String> graph, String id, boolean completed) {
        Objects.requireNonNull(graph, "指引网络不能为空");
        Map<String, GuideNodeProgress> updated = new LinkedHashMap<>(nodes);
        for (String target : completed ? graph.completionOrder(id) : graph.invalidationOrder(id)) {
            GuideNodeProgress progress = updated.getOrDefault(target, GuideNodeProgress.EMPTY);
            updated.put(target, completed ? progress.complete() : progress.invalidate());
        }
        return new GuidePlayerProgress(updated);
    }

    /** reset 清空进度、提前条件与发放历史，保留管理员的手动奖励开关。 */
    public GuidePlayerProgress reset() {
        Map<String, GuideNodeProgress> updated = new LinkedHashMap<>();
        nodes.forEach((id, progress) -> updated.put(id, progress.reset()));
        return new GuidePlayerProgress(updated);
    }

    /** 保存指定节点的操作前状态，包括尚未保存的新节点，用于一条指令的撤销记录。 */
    public Map<String, GuideNodeProgress> capture(Iterable<String> ids) {
        Objects.requireNonNull(ids, "待保存节点不能为空");
        Map<String, GuideNodeProgress> captured = new LinkedHashMap<>();
        for (String id : ids) captured.put(id, node(id));
        return Collections.unmodifiableMap(captured);
    }

    /** 仅恢复该指令影响的节点，保留其他节点的进展与操作前后已发放的奖励。 */
    public GuidePlayerProgress restoreNodes(Map<String, GuideNodeProgress> previous) {
        Objects.requireNonNull(previous, "操作前节点快照不能为空");
        Map<String, GuideNodeProgress> updated = new LinkedHashMap<>(nodes);
        previous.forEach((id, progress) -> updated.put(id, node(id).restoreFrom(progress)));
        return new GuidePlayerProgress(updated);
    }

    private static void validateId(String id) {
        if (Objects.requireNonNull(id, "节点 ID 不能为空").isBlank()) {
            throw new IllegalArgumentException("节点 ID 不能是空字符串");
        }
    }
}
