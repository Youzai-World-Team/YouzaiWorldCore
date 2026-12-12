package top.csituka.youzaiworldcore.mixin.invisibility;

import java.util.List;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 周期重算时也排除隐身者，避免打开菜单后被计数器重新纳入。 */
@Mixin(ContainerOpenersCounter.class)
public abstract class InvisibilityContainerCounterMixin {
    @Inject(method = "getEntitiesWithContainerOpen", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$visibleOpeners(CallbackInfoReturnable<List<ContainerUser>> cir) {
        cir.setReturnValue(cir.getReturnValue().stream()
                .filter(user -> !InvisibilityManager.isInvisible(user.getLivingEntity())).toList());
    }
}
