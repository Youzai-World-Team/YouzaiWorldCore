package top.csituka.youzaiworldcore.client.netmusic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpHeaders;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** 客户端个人 VIP 音频回退与最近一次请求的额度缓存。 */
final class ChkszMusicApi {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")
            .withZone(ZoneOffset.ofHours(8));
    private static Quota quota;
    private static Instant retryAfter = Instant.EPOCH;

    private record Quota(Instant when, int http, String free, String paid) {
    }

    private ChkszMusicApi() {
    }

    static boolean validKey(String key) {
        return key.length() <= 256 && key.matches("chksz_[a-zA-Z0-9_-]+");
    }

    static synchronized void reset() {
        quota = null;
        retryAfter = Instant.EPOCH;
    }

    static synchronized String status() {
        if (NetMusicClientConfig.key().isEmpty()) return "ChKSz API 尚未配置";
        if (quota == null) return "ChKSz API 已配置，尚无请求记录。剩余额度与今日总消耗未知";
        return "ChKSz API 最近请求 " + TIME.format(quota.when) + "（UTC+8，HTTP " + quota.http + "）"
                + "，免费剩余 " + quota.free + "，付费剩余 " + quota.paid + "，今日总消耗未知";
    }

    static URI audioUrl(long id, String key) throws IOException, InterruptedException {
        synchronized (ChkszMusicApi.class) {
            if (!key.equals(NetMusicClientConfig.key())) throw new MusicHttp.Failure("ChKSz API 密钥已变更");
            if (Instant.now().isBefore(retryAfter)) throw new MusicHttp.Failure("ChKSz 请求过于频繁，请稍后再试");
        }
        URI endpoint = URI.create("https://api.chksz.com/api/163_music?id=" + id
                + "&level=standard&type=text&apikey=" + NeteaseMusicApi.form(key));
        var response = MusicHttp.send(MusicHttp.request(endpoint, 20).GET().build(), 64 * 1024, "ChKSz");
        int code = response.statusCode();
        String body = new String(response.body(), StandardCharsets.UTF_8).strip();
        synchronized (ChkszMusicApi.class) {
            if (key.equals(NetMusicClientConfig.key())) {
                Instant now = Instant.now();
                quota = new Quota(now, code, header(response.headers(), "X-Quota-Free-Remaining"),
                        header(response.headers(), "X-Quota-Paid-Remaining"));
                if (code == 429) retryAfter = now.plusSeconds(retryDelay(response.headers()));
            }
        }
        if (code != 200) throw new MusicHttp.Failure(failure(code, body, key));
        URI uri = NeteaseMusicApi.mediaUri(body);
        if (uri == null || body.contains(key)) throw new MusicHttp.Failure("ChKSz 未返回可播放的音频地址");
        return uri;
    }

    private static long retryDelay(HttpHeaders headers) {
        try {
            return Math.clamp(headers.firstValueAsLong("Retry-After").orElse(60L), 1, 86400);
        } catch (NumberFormatException e) {
            return 60;
        }
    }

    private static String header(HttpHeaders headers, String key) {
        return headers.firstValue(key).filter(value -> value.matches("[0-9]+")).orElse("未知");
    }

    private static String failure(int code, String body, String key) {
        String detail = "";
        try {
            if (JsonParser.parseString(body) instanceof JsonObject object) {
                detail = NeteaseMusicApi.str(object, "msg").replace(key, "[已隐藏]")
                        .replaceAll("https?://\\S+", "[已隐藏]")
                        .replaceAll("[\\p{Cntrl}§]", "").strip();
            }
        } catch (RuntimeException ignored) {
            // 文本可能不是 JSON，只显示已知状态。
        }
        String message = switch (code) {
            case 401 -> "请检查 ChKSz API 密钥";
            case 402 -> "ChKSz API 免费与付费额度均已用尽";
            case 403 -> "ChKSz API 拒绝访问";
            case 429 -> "ChKSz 请求过于频繁，请稍后再试";
            case 503 -> "ChKSz API 暂不可用";
            default -> "ChKSz API 请求失败，HTTP " + code;
        };
        return detail.isEmpty() ? message : message + "：" + detail.substring(0, Math.min(detail.length(), 160));
    }
}
