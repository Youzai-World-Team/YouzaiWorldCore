package top.csituka.youzaiworldcore.mixin.invisibility;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只刷新已经登记的实体，不创建追踪器或加载区块。 */
@Mixin(ChunkMap.class)
public interface InvisibilityChunkMapAccessor {
    @Accessor("entityMap")
    Int2ObjectMap<?> youzaiworldcore$invisibilityEntityMap();

}
