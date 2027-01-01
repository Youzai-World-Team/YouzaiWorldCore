package top.csituka.youzaiworldcore.client.feedback;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 使用合成数据检查连接边界与打包协议，可把输出交给 API 的隔离验证。 */
public final class FeedbackChecks {
    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args[0]);
        Path latest = Files.writeString(dir.resolve("latest.log"), "历史消息\n");
        ConnectionLogs.begin("example.invalid:25565", latest);
        Files.writeString(latest, "本次连接\n/login secret\naccessToken=secret\n邮箱 test@example.invalid\n", StandardOpenOption.APPEND);
        var snapshot = ConnectionLogs.capture(latest, dir.resolve("missing"), "Timed out", true);
        Files.writeString(latest, "之后的消息\n", StandardOpenOption.APPEND);
        var logs = snapshot.read();
        assert logs.size() == 2;
        String segment = logs.get("connection.log");
        assert segment.contains("本次连接") && segment.endsWith("Timed out");
        assert !segment.contains("历史消息") && !segment.contains("之后的消息");
        assert logs.get("latest.log").contains("历史消息");
        assert !logs.toString().contains("secret") && !logs.toString().contains("test@example");
        assert ConnectionLogs.advice("Timed out").contains("超时");
        assert ConnectionLogs.advice("UnknownHostException").contains("DNS");
        assert ConnectionLogs.advice("Connection refused").contains("端口");
        assert ConnectionLogs.advice("invalid session").contains("启动器");
        assert ConnectionLogs.advice("multiplayer.disconnect.not_whitelisted").contains("限制");
        ConnectionLogs.begin("next.invalid", latest);
        Files.writeString(latest, "第二次握手\n" + "运行中\n".repeat(150000) + "断线异常\n", StandardOpenOption.APPEND);
        var longLog = ConnectionLogs.capture(latest, dir.resolve("missing"), "reset", true).read().get("connection.log");
        assert longLog.contains("第二次握手") && longLog.contains("断线异常") && longLog.contains("已省略");
        assert !longLog.contains("本次连接");
        assert ConnectionLogs.capture(latest, dir.resolve("missing"), "", false).address().isEmpty();
        Path file = Files.writeString(dir.resolve("操作.txt"), "步骤");
        var files = List.of(file);
        var manifest = new FeedbackUpload.Manifest(1, UUID.randomUUID(), "Alex", UUID.randomUUID(), true,
                "问题描述", true, snapshot.reason(), Map.of("cpu", "CPU", "gpu", "GPU", "os", "Linux", "memory", "4096 MiB",
                "java", "25", "launcher", "测试", "minecraft", "26.3", "core", "test"), List.copyOf(logs.keySet()), List.of("操作.txt"));
        Files.write(dir.resolve("sample.gz"), FeedbackUpload.pack(manifest, logs, files));
        invalid(List.of(file, file));
        invalid(List.of(latest));
        invalid(List.of(file, file, file, file, file, file));
        Files.write(file, new byte[10 * 1024 * 1024]);
        FeedbackUpload.validate(files);
        Files.write(file, new byte[1], StandardOpenOption.APPEND);
        invalid(files);
    }

    private static void invalid(List<Path> files) {
        try { FeedbackUpload.validate(files); }
        catch (IOException expected) { return; }
        throw new AssertionError("无效附件被接受");
    }
}
