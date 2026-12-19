package top.csituka.youzaiworldcore.mixin.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 使用原版参数调用暮色传送器；静态桥接由真实 Mixin 生成，无暮色类编译依赖。 */
@Pseudo
@Mixin(targets = "twilightforest.world.TFTeleporter", remap = false)
public interface TwilightTeleporterAccessor {
    @Invoker(value = "createTransition", remap = false)
    static TeleportTransition youzaiworldcore$createTransition(Entity entity, ServerLevel level, BlockPos pos, boolean oneWay) {
        throw new AssertionError("暮色传送器 Mixin 未应用");
    }
}
