package top.csituka.youzaiworldcore.guidebook;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 指引网络的不可变有向无环图，支持跨路线连接、汇合和多前置条件。
 * <p>
 * 构造时拒绝缺失引用、自连接与循环依赖。排序、连线与递归共享同一份图；
 * 管理员设为完成时递归全部父节点，设为未完成时递归全部子节点。
 * 本类只计算依赖，不修改玩家状态或发放奖励。
 */
public final class GuideGraph<T> {
    private final Map<T, GuideRequirements<T>> requirements;
    private final Map<T, List<T>> children;
    private final List<T> topologicalOrder;

    @SuppressWarnings("null")
    public GuideGraph(Map<T, GuideRequirements<T>> definitions) {
        Objects.requireNonNull(definitions, "节点定义不能为空");
        Map<T, GuideRequirements<T>> copied = new LinkedHashMap<>();
        definitions.forEach((id, required) -> copied.put(
                Objects.requireNonNull(id, "节点 ID 不能为空"),
                Objects.requireNonNull(required, "节点前置条件不能为空")));

        Map<T, List<T>> childLists = new LinkedHashMap<>();
        Map<T, Integer> parentCounts = new LinkedHashMap<>();
        copied.keySet().forEach(id -> childLists.put(id, new ArrayList<>()));
        copied.forEach((id, required) -> {
            Set<T> parents = required.references();
            for (T parent : parents) {
                if (!copied.containsKey(parent)) {
                    throw new IllegalArgumentException("节点 " + id + " 引用了不存在的前置节点：" + parent);
                }
                if (id.equals(parent)) {
                    throw new IllegalArgumentException("节点不能连接自身：" + id);
                }
                childLists.get(parent).add(id);
            }
            parentCounts.put(id, parents.size());
        });

        ArrayDeque<T> ready = new ArrayDeque<>();
        parentCounts.forEach((id, count) -> {
            if (count == 0)
                ready.addLast(id);
        });
        List<T> ordered = new ArrayList<>(copied.size());
        while (!ready.isEmpty()) {
            T id = ready.removeFirst();
            ordered.add(id);
            for (T child : childLists.get(id)) {
                int remaining = parentCounts.get(child) - 1;
                parentCounts.put(child, remaining);
                if (remaining == 0)
                    ready.addLast(child);
            }
        }
        if (ordered.size() != copied.size()) {
            @SuppressWarnings("null")
            List<T> unresolved = parentCounts.entrySet().stream()
                    .filter(entry -> entry.getValue() > 0).map(Map.Entry::getKey).toList();
            throw new IllegalArgumentException("指引网络存在循环依赖，无法排序的节点：" + unresolved);
        }

        childLists.replaceAll((id, values) -> List.copyOf(values));
        requirements = Collections.unmodifiableMap(copied);
        children = Collections.unmodifiableMap(childLists);
        topologicalOrder = List.copyOf(ordered);
    }

    /** 返回稳定的父节点在前、子节点在后的全图顺序。 */
    public List<T> topologicalOrder() {
        return topologicalOrder;
    }

    /** 返回节点的直接前置条件，保留任选其一的组结构。 */
    public GuideRequirements<T> requirements(T id) {
        GuideRequirements<T> required = requirements.get(id);
        if (required == null)
            throw new IllegalArgumentException("不存在的指引节点：" + id);
        return required;
    }

    /** 返回节点的直接子节点，供树图连线与详情展示使用。 */
    public List<T> children(T id) {
        requirements(id);
        return children.get(id);
    }

    /** 判断节点是否解锁；完成条件的提前记录由玩家状态层独立保存。 */
    public boolean isUnlocked(T id, Predicate<T> completed) {
        return requirements(id).isSatisfied(completed);
    }

    /**
     * 返回管理员设为完成时应处理的全部父节点及目标自身，父节点优先且不重复。
     * 按需求递归所有父节点，包含任选分支中的全部父节点。
     */
    public List<T> completionOrder(T id) {
        return orderedClosure(id, true);
    }

    /** 返回管理员设为未完成时应处理的全部子节点及目标自身，子节点优先且不重复。 */
    public List<T> invalidationOrder(T id) {
        return orderedClosure(id, false);
    }

    private List<T> orderedClosure(T id, boolean completing) {
        requirements(id);
        Set<T> visited = new LinkedHashSet<>();
        ArrayDeque<T> pending = new ArrayDeque<>();
        visited.add(id);
        pending.addLast(id);
        // 使用显式队列，避免大型数据包的深链导致调用栈溢出。
        while (!pending.isEmpty()) {
            T current = pending.removeFirst();
            Iterable<T> adjacent = completing ? requirements.get(current).references() : children.get(current);
            for (T next : adjacent) {
                if (visited.add(next))
                    pending.addLast(next);
            }
        }
        List<T> order = completing ? topologicalOrder : topologicalOrder.reversed();
        return order.stream().filter(visited::contains).toList();
    }
}
