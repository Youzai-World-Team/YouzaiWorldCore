package top.csituka.youzaiworldcore.guidebook;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 按指令执行者保存上一条管理操作，支持一条指令修改多个玩家，并且只能撤销一次。
 * <p>仅保存该指令影响的节点快照，避免撤销时覆盖其他节点的正常进展。
 * 由服务端主线程使用；权限检查、恢复依赖关系和持久化由指令服务负责。
 * 服务端停止或切换指引定义时应清除内存记录。
 */
public final class GuideUndoHistory {
    private final Map<UUID, Operation> previousOperations = new HashMap<>();

    /** 一条管理指令影响的全部玩家及其被修改节点的操作前状态。 */
    public record Operation(Map<UUID, Map<String, GuideNodeProgress>> previous) {
        public Operation {
            Objects.requireNonNull(previous, "操作快照不能为空");
            Map<UUID, Map<String, GuideNodeProgress>> copied = new LinkedHashMap<>();
            previous.forEach((player, nodes) -> {
                Objects.requireNonNull(player, "玩家 UUID 不能为空");
                Objects.requireNonNull(nodes, "玩家节点快照不能为空");
                Map<String, GuideNodeProgress> nodeCopies = new LinkedHashMap<>();
                nodes.forEach((id, progress) -> {
                    if (Objects.requireNonNull(id, "节点 ID 不能为空").isBlank()) {
                        throw new IllegalArgumentException("节点 ID 不能是空字符串");
                    }
                    nodeCopies.put(id, Objects.requireNonNull(progress, "节点状态不能为空"));
                });
                copied.put(player, Collections.unmodifiableMap(nodeCopies));
            });
            previous = Collections.unmodifiableMap(copied);
        }
    }

    /** 管理操作成功后记录快照，替换该执行者上一条记录，不形成多层撤销栈。 */
    public void remember(UUID administrator, Operation operation) {
        previousOperations.put(Objects.requireNonNull(administrator, "执行者 UUID 不能为空"),
                Objects.requireNonNull(operation, "操作快照不能为空"));
    }

    /** 查询待撤销操作；指令层可先完成恢复校验，成功后再消费记录。 */
    public Optional<Operation> peek(UUID administrator) {
        return Optional.ofNullable(previousOperations.get(
                Objects.requireNonNull(administrator, "执行者 UUID 不能为空")));
    }

    /** 消费上一条记录；同一执行者再次调用不会取到更早的操作。 */
    public Optional<Operation> consume(UUID administrator) {
        return Optional.ofNullable(previousOperations.remove(
                Objects.requireNonNull(administrator, "执行者 UUID 不能为空")));
    }

    /** 清除当前服务端会话的全部撤销记录。 */
    public void clear() {
        previousOperations.clear();
    }
}
