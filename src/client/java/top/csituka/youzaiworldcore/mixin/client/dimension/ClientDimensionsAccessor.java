package top.csituka.youzaiworldcore.mixin.client.dimension;

import java.util.Set;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 更新原版客户端用于维度指令补全的列表，无需重新连接服务器。 */
@Mixin(ClientPacketListener.class)
public interface ClientDimensionsAccessor {
    @Accessor("levels") void youzaiworldcore$setLevels(Set<ResourceKey<Level>> levels);
}
