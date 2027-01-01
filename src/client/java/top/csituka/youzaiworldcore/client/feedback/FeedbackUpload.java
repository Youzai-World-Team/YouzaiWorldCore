package top.csituka.youzaiworldcore.client.feedback;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;

/** 无游戏会话也可提交的独立 HTTPS 入口。只发送明确列出的字段，不附加认证头或本机文件路径。 */
final class FeedbackUpload {
    private static final URI ENDPOINT = URI.create("https://api.mcyzw.top/api/feedback");
    private static final int MAX_FILE = 10 * 1024 * 1024;
    private static final Set<String> RESERVED = Set.of("latest.log", "connection.log", "youzaiworldcore-client.log");
    private static final Set<String> TYPES = Set.of("png", "jpg", "jpeg", "gif", "webp", "mp4", "mov", "m4v",
            "avi", "webm", "mkv", "txt", "log", "md", "json", "csv");
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private FeedbackUpload() {}

    record Manifest(int version, UUID requestId, String username, UUID uuid, boolean online,
                    String description, @SerializedName("notify") boolean notifyPlayer, String reason, Map<String, String> environment,
                    List<String> logs, List<String> attachments) {}

    record Result(String ticket, String error) {}

    static void validate(List<Path> paths) throws IOException {
        if (paths.size() > 5) throw new IOException("最多可添加 5 个附件");
        Set<String> names = new HashSet<>(RESERVED);
        for (Path path : paths) {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("请选择本机普通文件");
            String name = path.getFileName().toString();
            String lower = name.toLowerCase(Locale.ROOT);
            int dot = lower.lastIndexOf('.');
            if (dot < 1 || !TYPES.contains(lower.substring(dot + 1))) throw new IOException("请选择图片、视频或文本文件");
            if (!names.add(lower)) throw new IOException("文件重名，请先重命名");
            if (name.length() > 128 || !name.equals(name.strip()) || name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069].*"))
                throw new IOException("文件名过长或包含特殊字符");
            long size = Files.size(path);
            if (size < 1 || size > MAX_FILE) throw new IOException("附件不能为空，每个文件最多 10 MB");
        }
    }

    // 清单和每个文件独立计长，解压时不需要信任客户端提供的目录或偏移。
    static byte[] pack(Manifest report, Map<String, String> logs, List<Path> paths) throws IOException {
        validate(paths);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(buffer))) {
            writePart(out, new Gson().toJson(report).getBytes(UTF_8));
            for (String name : report.logs) writePart(out, logs.get(name).getBytes(UTF_8));
            for (Path path : paths) {
                try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                    byte[] bytes = in.readNBytes(MAX_FILE + 1);
                    if (bytes.length == 0 || bytes.length > MAX_FILE) throw new IOException("附件大小已改变");
                    writePart(out, bytes);
                }
            }
        }
        return buffer.toByteArray();
    }

    private static void writePart(DataOutputStream out, byte[] data) throws IOException {
        out.writeInt(data.length);
        out.write(data);
    }

    static Result submit(Manifest report, Map<String, String> logs, List<Path> paths) {
        byte[] body;
        try {
            body = pack(report, logs, paths);
        } catch (IOException | RuntimeException error) {
            return new Result("", "打包失败，请检查附件是否可读、大小是否符合要求");
        }
        HttpRequest request = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofMinutes(2))
                .header("Content-Type", "application/gzip").POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
        try {
            var response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
            switch (response.statusCode()) {
                case 200 -> {
                    String ticket = JsonParser.parseString(response.body()).getAsJsonObject().get("ticket").getAsString();
                    if (ticket.matches("YZ-[A-F0-9]{16}")) return new Result(ticket, "");
                }
                case 400 -> { return new Result("", "请检查玩家代号、附件格式和文本编码（UTF-8）"); }
                case 413 -> { return new Result("", "反馈包过大，请减少附件后重试"); }
                case 429 -> { return new Result("", "提交频繁或服务繁忙，请稍后再试"); }
                default -> { }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ignored) {
            // 不将响应正文、玩家标识或文件路径写入日志。
        }
        return new Result("", "未收到工单号，请检查网络后重试");
    }
}
