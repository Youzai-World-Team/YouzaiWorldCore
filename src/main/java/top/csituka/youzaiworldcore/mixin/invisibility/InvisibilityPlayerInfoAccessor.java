package top.csituka.youzaiworldcore.mixin.invisibility;

import java.util.List;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 仅为每位接收者新建的包设置原始条目，保留其他模块修改的名称与延迟。 */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface InvisibilityPlayerInfoAccessor {
    @Mutable
    @Accessor("entries")
    void youzaiworldcore$setVisibleEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}
