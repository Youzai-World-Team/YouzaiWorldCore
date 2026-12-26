import io.netty.buffer.Unpooled;
import java.time.Instant;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.arguments.ArgumentSignatures;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyPackets;
import top.csituka.youzaiworldcore.network.ChatPrivacyPayload;

/** 真实 26.3 聊天数据包与握手编解码回归；不运行游戏。 */
public final class ChatPrivacyChecks {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition)
            throw new AssertionError(message);
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();
        MessageSignature signature = new MessageSignature(new byte[MessageSignature.BYTES]);
        BitSet bits = new BitSet();
        bits.set(1);
        bits.set(9);
        LastSeenMessages.Update seen = new LastSeenMessages.Update(7, bits, (byte) 42);
        Instant time = Instant.parse("2026-12-26T12:00:00Z");
        @SuppressWarnings("null")
        ServerboundChatPacket chat = new ServerboundChatPacket("你好 [i] @玩家", time, 713L, Optional.of(signature), seen);
        ServerboundChatPacket stripped = ChatPrivacyPackets.strip(chat);
        check(stripped.signature().isEmpty(), "普通聊天签名未剔除");
        check(stripped.message().equals(chat.message()), "聊天正文被改写");
        check(stripped.timeStamp().equals(time) && stripped.salt() == 713L, "聊天时间或盐丢失");
        check(stripped.lastSeenMessages() == seen, "最后已见消息确认丢失");
        check(chat.signature().isPresent(), "剔除操作修改了原包");
        check(ChatPrivacyPackets.strip(stripped) == stripped, "无签名包重复创建");
        @SuppressWarnings("null")
        ArgumentSignatures signatures = new ArgumentSignatures(
                List.of(new ArgumentSignatures.Entry("message", signature)));
        @SuppressWarnings("null")
        ServerboundChatCommandSignedPacket command = new ServerboundChatCommandSignedPacket("msg 玩家 你好", time, 914L,
                signatures, seen);
        ServerboundChatCommandSignedPacket unsignedCommand = ChatPrivacyPackets.strip(command);
        check(unsignedCommand.argumentSignatures().entries().isEmpty(), "聊天命令参数签名未剔除");
        check(unsignedCommand.command().equals(command.command()), "聊天命令被改写");
        check(unsignedCommand.timeStamp().equals(time) && unsignedCommand.salt() == 914L, "命令时间或盐丢失");
        check(unsignedCommand.lastSeenMessages() == seen, "命令已见确认丢失");
        check(command.argumentSignatures() == signatures, "原命令签名被修改");
        check(ChatPrivacyPackets.strip(unsignedCommand) == unsignedCommand, "无签名命令重复创建");
        ServerboundChatCommandPacket plain = new ServerboundChatCommandPacket("yzwc help");
        check(ChatPrivacyPackets.strip(plain) == plain, "普通命令受到影响");
        for (boolean protectedChat : List.of(true, false)) {
            @SuppressWarnings("null")
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                ChatPrivacyPayload expected = new ChatPrivacyPayload(ChatPrivacyPayload.PROTOCOL, Long.MIN_VALUE + 91L,
                        protectedChat);
                ChatPrivacyPayload.STREAM_CODEC.encode(buffer, expected);
                ChatPrivacyPayload actual = ChatPrivacyPayload.STREAM_CODEC.decode(buffer);
                check(actual.equals(expected), "握手字段编解码不一致");
                check(!buffer.isReadable(), "握手编解码遗留数据");
                check(actual.type() == ChatPrivacyPayload.ID, "握手消息类型错误");
            } finally {
                buffer.release();
            }
        }
        System.out.println("聊天保护真实数据包检查通过：" + checks + " 项断言。");
    }
}
