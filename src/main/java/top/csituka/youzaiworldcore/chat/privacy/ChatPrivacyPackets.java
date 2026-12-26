package top.csituka.youzaiworldcore.chat.privacy;

import java.util.Optional;
import net.minecraft.commands.arguments.ArgumentSignatures;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;

/** 两端共用的签名剔除；保留正文、时间、盐和最后已见消息确认，参考 No Chat Reports。 */
public final class ChatPrivacyPackets {
    private ChatPrivacyPackets() {
    }

    @SuppressWarnings("null")
    public static ServerboundChatPacket strip(ServerboundChatPacket packet) {
        return packet.signature().isEmpty() ? packet
                : new ServerboundChatPacket(packet.message(),
                        packet.timeStamp(), packet.salt(), Optional.empty(), packet.lastSeenMessages());
    }

    public static ServerboundChatCommandSignedPacket strip(ServerboundChatCommandSignedPacket packet) {
        return packet.argumentSignatures().entries().isEmpty() ? packet
                : new ServerboundChatCommandSignedPacket(
                        packet.command(), packet.timeStamp(), packet.salt(), ArgumentSignatures.EMPTY,
                        packet.lastSeenMessages());
    }

    public static Packet<?> strip(Packet<?> packet) {
        if (packet instanceof ServerboundChatPacket chat)
            return strip(chat);
        if (packet instanceof ServerboundChatCommandSignedPacket command)
            return strip(command);
        return packet;
    }
}
