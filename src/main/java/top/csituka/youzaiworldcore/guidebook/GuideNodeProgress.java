package top.csituka.youzaiworldcore.guidebook;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.Map;

/**
 * 单个玩家的节点快照，分别保存完成状态、提前达成的条件与奖励历史。
 * <p>条件允许在解锁前记录；是否可以完成由依赖图与完成条件接口决定。
 * 快照不可变，可用于世界持久化、网络同步与管理员单次撤销。
 */
public record GuideNodeProgress(boolean completed, Set<String> achievedCriteria, GuideRewardProgress rewards,
                                Map<String, String> observations, boolean freshObservationRequired) {
    public static final GuideNodeProgress EMPTY = new GuideNodeProgress(false, Set.of(), GuideRewardProgress.EMPTY);
    public GuideNodeProgress(boolean completed, Set<String> achievedCriteria, GuideRewardProgress rewards) {
        this(completed, achievedCriteria, rewards, Map.of(), false);
    }

    public GuideNodeProgress {
        Objects.requireNonNull(achievedCriteria, "已达成条件不能为空");
        achievedCriteria.forEach(GuideNodeProgress::validateCriterion);
        achievedCriteria = Set.copyOf(achievedCriteria);
        Objects.requireNonNull(rewards, "奖励状态不能为空");
        observations = Map.copyOf(Objects.requireNonNull(observations, "条件观察记录不能为空"));
    }

    /** 保存一个已达成的条件，不要求节点已经解锁，也不直接完成节点。 */
    public GuideNodeProgress recordCriterion(String criterion) {
        validateCriterion(criterion);
        if (achievedCriteria.contains(criterion)) return this;
        Set<String> updated = new LinkedHashSet<>(achievedCriteria);
        updated.add(criterion);
        return new GuideNodeProgress(completed, updated, rewards, observations, freshObservationRequired);
    }

    /** 将节点标记为完成；奖励资格仍由独立的奖励状态控制。 */
    public GuideNodeProgress complete() {
        return new GuideNodeProgress(true, achievedCriteria, rewards, observations, freshObservationRequired);
    }

    /** 取消完成并清除缓存条件，保留奖励历史，避免旧条件立即触发重新完成。 */
    public GuideNodeProgress invalidate() {
        return new GuideNodeProgress(false, Set.of(), rewards, observations, true);
    }

    /** reset 同时清除完成状态、条件记录和奖励历史，不追回已经给予玩家的奖励。 */
    public GuideNodeProgress reset() {
        return new GuideNodeProgress(false, Set.of(), rewards.resetHistory(), Map.of(), false);
    }

    /** 返回更新后的奖励快照，供服务端领取与管理员奖励开关使用。 */
    public GuideNodeProgress withRewards(GuideRewardProgress updated) {
        return new GuideNodeProgress(completed, achievedCriteria, updated, observations, freshObservationRequired);
    }

    /** 撤销时恢复进度与条件，但保留操作前后实际已经发放的奖励记录。 */
    public GuideNodeProgress restoreFrom(GuideNodeProgress previous) {
        Objects.requireNonNull(previous, "先前节点状态不能为空");
        return new GuideNodeProgress(previous.completed, previous.achievedCriteria,
                rewards.restoreFrom(previous.rewards), previous.observations,
                previous.freshObservationRequired || (!previous.completed && completed));
    }

    /** 保存实际条件观察；取消完成后的首次轮询仅建立基线，后续新变化才重新记录达成。 */
    public GuideNodeProgress observe(Map<String, String> values, Set<String> satisfied) {
        Set<String> achieved = new LinkedHashSet<>(achievedCriteria);
        if (!freshObservationRequired) for (String criterion : satisfied)
            if (!Objects.equals(observations.get(criterion), values.get(criterion))) achieved.add(criterion);
        return new GuideNodeProgress(completed, achieved, rewards, values, false);
    }

    private static void validateCriterion(String criterion) {
        if (Objects.requireNonNull(criterion, "条件名不能为空").isBlank()) {
            throw new IllegalArgumentException("条件名不能是空字符串");
        }
    }
}
