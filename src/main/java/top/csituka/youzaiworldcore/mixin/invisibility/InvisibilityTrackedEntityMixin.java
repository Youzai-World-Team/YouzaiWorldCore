package top.csituka.youzaiworldcore.mixin.invisibility;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import top.csituka.youzaiworldcore.invisibility.InvisibilityTrackedEntity;

/** 立即更新 seenBy；移除观察者后，原版不再向其广播位置、装备和状态。 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class InvisibilityTrackedEntityMixin implements InvisibilityTrackedEntity {
    @Shadow public abstract void updatePlayers(List<ServerPlayer> players);

    @Override
    public void youzaiworldcore$refreshVisibility(List<ServerPlayer> players) {
        updatePlayers(players);
    }
}
