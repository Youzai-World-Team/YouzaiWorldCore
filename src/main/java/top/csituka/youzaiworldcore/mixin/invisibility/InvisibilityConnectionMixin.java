package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityPackets;

/** 覆盖初始化、定期延迟更新、AFK 名称更新及真实退出信息。 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class InvisibilityConnectionMixin {
    @WrapMethod(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V")
    private void youzaiworldcore$filterPlayerInfo(Packet<?> packet, @Nullable ChannelFutureListener listener,
            Operation<Void> original) {
        if ((Object) this instanceof ServerGamePacketListenerImpl connection) {
            packet = InvisibilityPackets.filter(packet, connection.getPlayer());
        }
        if (packet != null) original.call(packet, listener);
    }
}
