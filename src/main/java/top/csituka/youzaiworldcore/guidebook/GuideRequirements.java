package top.csituka.youzaiworldcore.guidebook;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 指引的不可变前置条件：各组之间必须全部满足，组内满足任意一个即可。
 * <p>例如 {@code [[烈焰粉], [末影珍珠]]} 表示同时需要两者；
 * {@code [[岩浆池, 传送门遗迹]]} 表示两条路线任选其一。空列表表示没有前置条件。
 * 泛型允许数据加载层使用原版 Identifier，独立逻辑验证使用字符串。
 */
public record GuideRequirements<T>(List<List<T>> groups) {

    public GuideRequirements {
        Objects.requireNonNull(groups, "前置条件组不能为空");
        groups = groups.stream().map(group -> {
            Objects.requireNonNull(group, "前置条件组不能为空");
            if (group.isEmpty()) {
                throw new IllegalArgumentException("前置条件组不能是空列表");
            }
            List<T> copy = List.copyOf(group);
            if (new LinkedHashSet<>(copy).size() != copy.size()) {
                throw new IllegalArgumentException("同组前置条件不能重复：" + copy);
            }
            return copy;
        }).toList();
    }

    /** 判断所有前置条件组是否满足；无前置的根节点始终允许开始。 */
    public boolean isSatisfied(Predicate<T> completed) {
        Objects.requireNonNull(completed, "完成状态查询不能为空");
        return groups.stream().allMatch(group -> group.stream().anyMatch(completed));
    }

    /** 按定义顺序返回去重后的全部前置 ID，供连线、校验与管理员递归使用。 */
    public Set<T> references() {
        Set<T> references = new LinkedHashSet<>();
        groups.forEach(references::addAll);
        return Collections.unmodifiableSet(references);
    }
}
