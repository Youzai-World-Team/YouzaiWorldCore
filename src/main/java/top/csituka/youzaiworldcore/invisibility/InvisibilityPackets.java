package top.csituka.youzaiworldcore.invisibility;

import java.util.List;
import java.util.ArrayList;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.mixin.invisibility.InvisibilityPlayerInfoAccessor;

/** 按接收者过滤玩家信息；不修改广播给其他人的原包。 */
public final class InvisibilityPackets {
    private InvisibilityPackets() {
    }

    @SuppressWarnings("null")
    public static @Nullable Packet<?> filter(Packet<?> packet, ServerPlayer viewer) {
        if (packet instanceof ClientboundBundlePacket bundle) {
            var packets = new ArrayList<Packet<? super ClientGamePacketListener>>();
            boolean changed = false;
            for (var child : bundle.subPackets()) {
                Packet<?> filtered = filter(child, viewer);
                changed |= filtered != child;
                if (filtered != null) {
                    @SuppressWarnings("unchecked")
                    var clientPacket = (Packet<? super ClientGamePacketListener>) filtered;
                    packets.add(clientPacket);
                }
            }
            return !changed ? packet : packets.isEmpty() ? null : new ClientboundBundlePacket(packets);
        }
        if (packet instanceof ClientboundPlayerInfoUpdatePacket info) {
            var entries = info.entries().stream()
                    .filter(entry -> InvisibilityManager.canSee(viewer, entry.profileId())).toList();
            if (entries.size() == info.entries().size())
                return packet;
            if (entries.isEmpty())
                return null;
            var copy = new ClientboundPlayerInfoUpdatePacket(info.actions().clone(), List.of());
            ((InvisibilityPlayerInfoAccessor) copy).youzaiworldcore$setVisibleEntries(entries);
            return copy;
        }
        if (packet instanceof ClientboundPlayerInfoRemovePacket info && !InvisibilityManager.isHidingPlayerInfo()) {
            var uuids = info.profileIds().stream().filter(uuid -> InvisibilityManager.canSee(viewer, uuid)).toList();
            if (uuids.size() == info.profileIds().size())
                return packet;
            return uuids.isEmpty() ? null : new ClientboundPlayerInfoRemovePacket(uuids);
        }
        return packet;
    }
}
