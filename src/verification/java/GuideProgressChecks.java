import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import top.csituka.youzaiworldcore.guidebook.GuideGraph;
import top.csituka.youzaiworldcore.guidebook.GuideNodeProgress;
import top.csituka.youzaiworldcore.guidebook.GuidePlayerProgress;
import top.csituka.youzaiworldcore.guidebook.GuideRequirements;
import top.csituka.youzaiworldcore.guidebook.GuideRewardProgress;
import top.csituka.youzaiworldcore.guidebook.GuideUndoHistory;

/** 验证生产状态模型的提前条件、连锁完成、奖励防重、明确重置与管理员单次撤销。 */
public final class GuideProgressChecks {
        private static int checks;

        private static void check(boolean result, String message) {
                checks++;
                if (!result)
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

        private static GuideRequirements<String> needs(String... ids) {
                return new GuideRequirements<>(List.of(ids).stream().map(List::of).toList());
        }

        private static void rewards() {
                var reward = GuideRewardProgress.EMPTY;
                check(!reward.canIssueExperience(false), "未完成节点不发经验");
                check(reward.canIssueExperience(true), "完成后自动经验可发放");
                check(!reward.canClaimManual(false, true), "未完成节点不能领取手动奖励");
                check(!reward.canClaimManual(true, false), "未配置手动奖励的节点没有红点");
                check(reward.canClaimManual(true, true), "已完成且有奖励时允许手动领取");
                var disabled = reward.withManualEnabled(false);
                check(disabled.canIssueExperience(true), "管理员禁止手动奖励不影响自动经验");
                check(!disabled.canClaimManual(true, true), "禁用手动奖励后不能领取也不显示红点");
                check(disabled.withManualEnabled(true).canClaimManual(true, true), "重新启用未领取的手动奖励");
                var issued = reward.markExperienceIssued().markManualClaimed();
                check(!issued.canIssueExperience(true), "经验只发放一次");
                check(!issued.canClaimManual(true, true), "手动奖励只领取一次");
                check(!issued.withManualEnabled(false).withManualEnabled(true).canClaimManual(true, true),
                                "开关切换不会清除已领取历史");
                check(issued.markExperienceIssued().markManualClaimed().equals(issued), "重复登记发放状态具有幂等性");

                var completed = GuideNodeProgress.EMPTY.complete().withRewards(issued);
                var cancelled = completed.invalidate();
                check(!cancelled.completed() && cancelled.rewards().equals(issued), "取消完成保留已发放历史");
                check(!cancelled.complete().rewards().canIssueExperience(true), "取消后再次完成不会重复经验");
                check(!cancelled.complete().rewards().canClaimManual(true, true), "取消后再次完成不会重复手动奖励");
                var reset = completed.reset();
                check(!reset.completed() && reset.rewards().canIssueExperience(true), "reset 清除历史，下一轮可重新获得经验");
                check(reset.rewards().canClaimManual(true, true), "reset 清除历史，下一轮可重新领取手动奖励");
                check(!completed.withRewards(issued.withManualEnabled(false)).reset().rewards().manualEnabled(),
                                "reset 保留管理员的手动奖励禁用设置");
                check(completed.rewards().experienceIssued() && completed.rewards().manualClaimed(), "重置不修改旧快照");

                var undone = completed.restoreFrom(GuideNodeProgress.EMPTY);
                check(!undone.completed(), "撤销完成恢复未完成状态");
                check(undone.rewards().experienceIssued() && undone.rewards().manualClaimed(), "撤销保留实际发放的奖励历史");
                check(reset.restoreFrom(completed).rewards().equals(issued), "撤销 reset 恢复原有发放记录");
                check(completed.withRewards(issued.withManualEnabled(false)).restoreFrom(completed).rewards()
                                .manualEnabled(),
                                "撤销奖励开关恢复原有领取权限");
        }

        @SuppressWarnings("null")
        private static void progression() {
                var held = GuideNodeProgress.EMPTY.observe(Map.of("held", "2"), Set.of("held"));
                check(held.achievedCriteria().contains("held"), "首次观察可以记录已有条件");
                var cancelledHeld = held.complete().invalidate().observe(Map.of("held", "2"), Set.of("held"));
                check(cancelledHeld.achievedCriteria().isEmpty(), "取消完成后的首次观察只建立基线");
                check(cancelledHeld.observe(Map.of("held", "2"), Set.of("held")).achievedCriteria().isEmpty(),
                                "未变化的旧条件不会自动覆盖管理指令");
                check(cancelledHeld.observe(Map.of("held", "3"), Set.of("held")).achievedCriteria().contains("held"),
                                "新的游戏行为重新达成条件");
                check(held.reset().observe(Map.of("held", "2"), Set.of("held")).achievedCriteria().contains("held"),
                                "reset 重新检查现有条件，允许新一轮完成和领奖");
                Map<String, GuideRequirements<String>> dependencies = new LinkedHashMap<>();
                dependencies.put("start", needs());
                dependencies.put("wood", needs("start"));
                dependencies.put("stone", needs("wood"));
                dependencies.put("side", needs("start"));
                dependencies.put("end", needs("stone", "side"));
                var graph = new GuideGraph<>(dependencies);
                Map<String, GuideRequirements<String>> conditions = Map.of(
                                "start", needs("arrival"), "wood", needs("log"), "stone", needs("cobble"),
                                "side", needs("learning"), "end", needs("artifact"));

                var early = GuidePlayerProgress.EMPTY.recordCriterion("wood", "log").recordCriterion("end", "artifact");
                check(early.node("end").achievedCriteria().contains("artifact") && !early.node("end").completed(),
                                "锁定节点也保存提前达成的条件");
                check(early.completeEligible(graph, conditions).equals(early), "自动推进不会补全缺少条件的前置");
                var started = early.recordCriterion("start", "arrival").completeEligible(graph, conditions);
                check(started.node("start").completed() && started.node("wood").completed(), "前置完成后自动使用提前记录");
                check(!started.node("stone").completed() && !started.node("end").completed(), "汇合依赖未满足时保持锁定");
                var finished = started.recordCriterion("stone", "cobble").recordCriterion("side", "learning")
                                .completeEligible(graph, conditions);
                check(finished.node("end").completed(), "多前置满足后自动连锁完成提前达成的后继");
                check(finished.completeEligible(graph, conditions) == finished, "没有新完成时不创建冗余快照");
                check(finished.recordCriterion("wood", "log") == finished, "重复条件记录不创建冗余快照");
                check(!finished.node("end").rewards().experienceIssued(), "状态计算不擅自登记或发放奖励");

                var issued = finished.withNode("wood", finished.node("wood").withRewards(
                                GuideRewardProgress.EMPTY.markExperienceIssued().markManualClaimed()));
                var before = issued.capture(graph.invalidationOrder("wood"));
                var cancelled = issued.setCompleted(graph, "wood", false);
                check(!cancelled.node("wood").completed() && !cancelled.node("stone").completed()
                                && !cancelled.node("end").completed(), "取消节点递归全部子节点");
                check(cancelled.node("side").completed(), "取消节点不修改另一条分支");
                check(cancelled.node("wood").rewards().experienceIssued(), "递归取消不清除奖励记录");
                check(cancelled.node("end").achievedCriteria().isEmpty(), "递归取消清除旧的提前条件");
                check(!cancelled.completeEligible(graph, conditions).node("wood").completed(), "已清除条件不会立即自动重做");
                var advancedElsewhere = cancelled.recordCriterion("side", "extra");
                var restored = advancedElsewhere.restoreNodes(before);
                check(restored.node("wood").completed() && restored.node("end").completed(), "撤销恢复指令涉及节点的进度");
                check(restored.node("side").achievedCriteria().contains("extra"), "撤销不覆盖指令以外的后续进展");
                check(restored.node("wood").rewards().manualClaimed(), "撤销不会重新开放已领取奖励");

                var forced = GuidePlayerProgress.EMPTY.setCompleted(graph, "end", true);
                check(forced.nodes().values().stream().allMatch(GuideNodeProgress::completed)
                                && forced.nodes().size() == 5,
                                "管理员强制完成递归全部父节点");
                var disabled = forced.withNode("wood", forced.node("wood").withRewards(
                                GuideRewardProgress.EMPTY.withManualEnabled(false))).setCompleted(graph, "end", true);
                check(!disabled.node("wood").rewards().manualEnabled(), "强制完成尊重已配置的手动奖励禁用状态");
                var reset = issued.reset();
                check(reset.nodes().values().stream().noneMatch(GuideNodeProgress::completed), "reset 清除全部节点完成状态");
                check(reset.nodes().values().stream().allMatch(value -> value.achievedCriteria().isEmpty()),
                                "reset 清除全部提前条件");
                check(!reset.node("wood").rewards().experienceIssued() && !reset.node("wood").rewards().manualClaimed(),
                                "reset 清除所有经验和手动奖励发放历史");
                check(reset.recordCriterion("wood", "log").recordCriterion("start", "arrival")
                                .completeEligible(graph, conditions).node("wood").rewards().canIssueExperience(true),
                                "reset 后重新正常完成可以再次获得经验");

                immutable(() -> issued.nodes().clear(), "玩家状态集合不可变");
                immutable(() -> before.clear(), "撤销捕获结果不可变");
                immutable(() -> finished.node("wood").achievedCriteria().clear(), "已达成条件集合不可变");
                check(GuidePlayerProgress.EMPTY.node("new").equals(GuideNodeProgress.EMPTY), "新节点使用默认状态");
        }

        private static void undo() {
                UUID firstAdmin = new UUID(0, 1), secondAdmin = new UUID(0, 2);
                UUID firstPlayer = new UUID(1, 1), secondPlayer = new UUID(1, 2);
                var history = new GuideUndoHistory();
                var playerNodes = new LinkedHashMap<String, GuideNodeProgress>();
                playerNodes.put("start", GuideNodeProgress.EMPTY);
                var players = new LinkedHashMap<UUID, Map<String, GuideNodeProgress>>();
                players.put(firstPlayer, playerNodes);
                players.put(secondPlayer, Map.of("start", GuideNodeProgress.EMPTY.complete()));
                var operation = new GuideUndoHistory.Operation(players);
                history.remember(firstAdmin, operation);
                playerNodes.clear();
                players.clear();
                check(history.peek(firstAdmin).orElseThrow().previous().size() == 2, "all 的单条指令保存所有受影响玩家");
                check(history.peek(firstAdmin).orElseThrow().previous().get(firstPlayer).containsKey("start"),
                                "撤销记录深拷贝输入的玩家及节点集合");
                check(history.peek(secondAdmin).isEmpty(), "其他管理员不能取得第一位管理员的撤销记录");
                var newer = new GuideUndoHistory.Operation(
                                Map.of(firstPlayer, Map.of("wood", GuideNodeProgress.EMPTY)));
                history.remember(firstAdmin, newer);
                history.remember(secondAdmin, operation);
                check(history.consume(firstAdmin).orElseThrow().equals(newer), "只撤销该执行者最近一条管理指令");
                check(history.consume(firstAdmin).isEmpty(), "只能撤销一次，不会回退到更早的指令");
                check(history.peek(secondAdmin).orElseThrow().equals(operation), "一个管理员撤销不影响另一个管理员");
                immutable(() -> operation.previous().clear(), "撤销玩家集合不可变");
                immutable(() -> operation.previous().get(firstPlayer).clear(), "撤销节点集合不可变");
                history.clear();
                check(history.peek(secondAdmin).isEmpty(), "服务端会话结束可清除撤销记录");
        }

        public static void main(String[] args) {
                rewards();
                progression();
                undo();
                System.out.println("指引状态与撤销验证通过：" + checks + " 项");
        }
}
