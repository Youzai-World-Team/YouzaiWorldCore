package top.csituka.youzaiworldcore.guidebook;

import java.util.Objects;

/**
 * 节点奖励状态：手动奖励开关与经验、手动奖励的发放记录独立保存。
 * <p>经验不受手动奖励开关影响。普通取消完成和撤销保留已发放记录；
 * 管理员明确执行 reset 时清除记录，允许下一轮完成再次领取。
 * 本类只记录状态，实际物品、经验与效果由服务端发放层处理。
 */
public record GuideRewardProgress(boolean manualEnabled, boolean experienceIssued, boolean manualClaimed) {
    public static final GuideRewardProgress EMPTY = new GuideRewardProgress(true, false, false);

    /** 判断已完成节点是否还有未发放的自动经验。 */
    public boolean canIssueExperience(boolean completed) {
        return completed && !experienceIssued;
    }

    /** 判断节点是否存在可手动领取的奖励，同时作为未领取红点的依据。 */
    public boolean canClaimManual(boolean completed, boolean hasManualRewards) {
        return completed && hasManualRewards && manualEnabled && !manualClaimed;
    }

    /** 对应 set reward true/false；调整领取权限，不清除任何发放记录。 */
    public GuideRewardProgress withManualEnabled(boolean enabled) {
        return new GuideRewardProgress(enabled, experienceIssued, manualClaimed);
    }

    /** 仅由服务端在经验成功发放后登记；重复登记不改变状态。 */
    public GuideRewardProgress markExperienceIssued() {
        return new GuideRewardProgress(manualEnabled, true, manualClaimed);
    }

    /** 仅由服务端在手动奖励成功发放后登记；领取前应校验 canClaimManual。 */
    public GuideRewardProgress markManualClaimed() {
        return new GuideRewardProgress(manualEnabled, experienceIssued, true);
    }

    /** 明确重置发放历史，保留管理员配置的手动奖励禁用状态。 */
    public GuideRewardProgress resetHistory() {
        return new GuideRewardProgress(manualEnabled, false, false);
    }

    /** 撤销时恢复先前的开关，合并已发放记录，避免撤销导致重复领取。 */
    public GuideRewardProgress restoreFrom(GuideRewardProgress previous) {
        Objects.requireNonNull(previous, "先前奖励状态不能为空");
        return new GuideRewardProgress(previous.manualEnabled,
                experienceIssued || previous.experienceIssued, manualClaimed || previous.manualClaimed);
    }
}
