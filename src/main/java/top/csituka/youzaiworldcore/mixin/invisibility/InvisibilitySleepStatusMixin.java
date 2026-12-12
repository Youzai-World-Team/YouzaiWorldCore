package top.csituka.youzaiworldcore.mixin.invisibility;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 跳过夜晚所需人数不包含隐身者，避免幽灵人数阻止普通玩家睡眠。 */
@Mixin(SleepStatus.class)
public abstract class InvisibilitySleepStatusMixin {
    @ModifyVariable(method = {"update", "areEnoughDeepSleeping"}, at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayer> youzaiworldcore$visibleSleepers(List<ServerPlayer> players) {
        return players.stream().filter(player -> !InvisibilityManager.isInvisible(player)).toList();
    }
}
