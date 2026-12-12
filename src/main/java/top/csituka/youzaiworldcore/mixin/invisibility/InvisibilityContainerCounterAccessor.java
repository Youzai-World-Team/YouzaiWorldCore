package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读取得普通玩家的开启人数，供本人动画在多人共用时保持正确状态。 */
@Mixin(ContainerOpenersCounter.class)
public interface InvisibilityContainerCounterAccessor {
    @Accessor("openCount")
    int youzaiworldcore$publicOpenCount();
}
