package top.csituka.youzaiworldcore.client.feedback;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;

/** 仅在内存中保留本次连接的日志边界。文件轮转、缺失时仍提供时间和断线原因。 */
public final class ConnectionLogs {
    private static final int LIMIT = 1024 * 1024;
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(?:token|authorization|bearer |session[ _-]?(?:id|token)|"
            + "password|passwd|api[_ -]?key|server[_ -]?key|cookie|secret|client[_ -]?key|密码|验证码|/(?:login|l|register|reg)\\s)");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]{1,64}@[^\\s@]{1,255}");
    private static Attempt current;

    private ConnectionLogs() {}

    private record Attempt(String address, Instant started, long offset) {}

    /** 在原版写入 Connecting to 之前记录文件位置，不读取历史日志。 */
    public static void begin(String address, Path latest) {
        current = new Attempt(address, Instant.now(), length(latest));
    }

    /** 手动取消或正常返回菜单时不沿用旧服务器。 */
    public static void clear() {
        current = null;
    }

    /** 冻结边界，用户之后查看或提交时不混入新日志。 */
    public static Snapshot capture(Path latest, Path module, String reason, boolean disconnected) {
        Attempt attempt = current;
        if (disconnected) clear();
        return new Snapshot(attempt == null ? "" : attempt.address,
                attempt == null ? "" : attempt.started + " — " + Instant.now(),
                attempt == null ? -1 : attempt.offset, latest, length(latest), module, length(module),
                safeReason(reason));
    }

    /** 读取固定区间，并按文件名提供脱敏后的 UTF-8 内容。 */
    public record Snapshot(String address, String period, long start, Path latest, long end,
                           Path module, long moduleEnd, String reason) {
        public Map<String, String> read() {
            Map<String, String> logs = new LinkedHashMap<>();
            String recent = readRange(latest, 0, end);
            String client = readRange(module, 0, moduleEnd);
            String segment = "";
            if (start >= 0) {
                if (end - start <= LIMIT) {
                    segment = readRange(latest, start, end);
                } else {
                    // 保留握手与最后异常两端，截断处的半行不参与脱敏和预览。
                    String first = readRange(latest, start, start + LIMIT / 4);
                    String last = readRange(latest, end - LIMIT * 3 / 4, end);
                    segment = first.substring(0, Math.max(0, first.lastIndexOf('\n'))) + "\n…（中间日志过长，已省略）…\n"
                            + (last.contains("\n") ? last.substring(last.indexOf('\n') + 1) : "");
                }
            }
            if (!period.isEmpty() || !reason.isEmpty()) {
                logs.put("connection.log", period + "\n" + segment + "\n" + reason);
            }
            if (!recent.isBlank()) logs.put("latest.log", recent);
            if (!client.isBlank()) logs.put("youzaiworldcore-client.log", client);
            return Collections.unmodifiableMap(logs);
        }
    }

    private static String safeReason(String reason) {
        String filtered = redact(reason);
        return filtered.substring(0, Math.min(4096, filtered.length()));
    }

    private static long length(Path file) {
        try {
            return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) ? Files.size(file) : 0;
        } catch (IOException | SecurityException ignored) {
            return 0;
        }
    }

    private static String readRange(Path file, long start, long end) {
        if (end <= start) return "";
        try (SeekableByteChannel in = Files.newByteChannel(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            if (in.size() < end) return "";
            long from = Math.max(start, end - LIMIT);
            in.position(from);
            ByteBuffer bytes = ByteBuffer.allocate((int) (end - from));
            while (bytes.hasRemaining() && in.read(bytes) > 0) { }
            String text = new String(bytes.array(), 0, bytes.position(), UTF_8);
            if (from > start) {
                int first = text.indexOf('\n');
                text = "…（仅保留最近 1 MiB）\n" + (first < 0 ? "" : text.substring(first + 1));
            }
            return redact(text);
        } catch (IOException | SecurityException ignored) {
            return "";
        }
    }

    static String redact(String text) {
        String home = System.getProperty("user.home", "");
        StringBuilder output = new StringBuilder();
        text.lines().forEach(line -> {
            if (SENSITIVE.matcher(line).find()) output.append("[已隐藏敏感行]");
            else {
                if (!home.isEmpty()) line = line.replace(home, "~").replace(home.replace('\\', '/'), "~");
                if (line.contains("@")) line = EMAIL.matcher(line).replaceAll("[邮箱]");
                output.append(line.replace('\0', ' '));
            }
            output.append('\n');
        });
        return output.toString().strip();
    }

    /** 优先匹配明确的拒绝原因，未知原因避免武断认定为停服。 */
    public static String advice(String raw) {
        String cause = raw.toLowerCase(Locale.ROOT);
        if (has(cause, "unknownhost", "unknown host", "unknown_host", "未知的主机", "未知主机", "无法解析", "找不到主机"))
            return "无法解析服务器地址。请核对域名拼写和端口，确认能打开其他网站，再切换网络或检查 DNS 设置。此时请求可能还没到达服务器。";
        if (has(cause, "refused", "拒绝连接", "积极拒绝"))
            return "目标端口拒绝了连接。请核对服务器地址和端口，查看维护公告，稍后重试。也可能是防火墙拦截或该端口暂未提供服务。";
        if (has(cause, "timed out", "timeout", "超时"))
            return "等待服务器响应超时。网络丢包、跨网延迟或服务器繁忙都可能造成超时。暂停下载、切换网络再检查连接；若其他玩家也超时，请查看维护公告。";
        if (has(cause, "incompatible", "outdated", "version", "protocol", "版本", "不兼容", "mod mismatch", "registry", "模组"))
            return "客户端与服务器的游戏版本、模组或协议可能不同。核对整合包版本，更新到服务器要求的版本，恢复缺少或已自行更换的模组后重启。";
        if (has(cause, "invalid session", "invalid_session", "unverified", "verify username", "authenticat", "登录失败", "会话", "验证用户名", "身份验证"))
            return "登录会话可能已过期，或认证服务暂时不可达。退出游戏，在启动器中重新登录正确的账户，核对系统时间后重试。请勿向任何人提供密码或令牌。";
        if (has(cause, "whitelist", "white-listed", "white_list", "banned", "封禁", "白名单", "被禁止"))
            return "服务器限制了该账户的访问。核对玩家代号和账户，查看准入规则或处罚记录。若有疑问，可附上断线提示向管理团队反馈。";
        if (has(cause, "server_full", "server is full", "已满", "满员"))
            return "服务器人数已达上限。请等待有空位后再加入，无需修改网络设置。";
        if (has(cause, "duplicate_login", "logged in from another", "重复登录", "其他位置"))
            return "同一账户可能在其他设备登录。关闭其他客户端后重试。如非本人操作，请检查账户安全。";
        if (has(cause, "reset", "closed", "endofstream", "强迫关闭", "重置", "中断"))
            return "已建立的连接被中途关闭。网络切换、代理中断、服务器重启都可能导致此情况。请检查网络和维护公告，稍后重新连接。";
        return "仅凭断线提示无法确定服务器是否停机。请核对地址和整合包，检查连接并尝试切换网络。若仍失败，请查看本次日志，并在反馈中说明出错时间和操作步骤。";
    }

    private static boolean has(String value, String... keys) {
        for (String key : keys) if (value.contains(key)) return true;
        return false;
    }
}
