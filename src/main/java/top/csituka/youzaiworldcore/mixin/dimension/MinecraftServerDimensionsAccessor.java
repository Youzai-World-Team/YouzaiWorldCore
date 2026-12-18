package top.csituka.youzaiworldcore.mixin.dimension;

import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 访问原版的维度集合、世界存储锁和区块执行器，供运行时维度生命周期使用。 */
@Mixin(MinecraftServer.class)
public interface MinecraftServerDimensionsAccessor {
    @Accessor("levels") Map<ResourceKey<Level>, ServerLevel> youzaiworldcore$getLevels();
    @Accessor("storageSource") LevelStorageSource.LevelStorageAccess youzaiworldcore$getStorage();
    @Accessor("executor") Executor youzaiworldcore$getExecutor();
}
