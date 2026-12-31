package top.csituka.youzaiworldcore.client.netmusic;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;

/** 客户端直连网易云。请求封装参考 API Enhanced 的公开协议实现，见 NOTICE.txt。 */
final class NeteaseMusicApi {
    private static final String WEB = "https://music.163.com";
    private static final String DESKTOP = "https://interfacepc.music.163.com";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36";
    private static final String DEVICE = UUID.randomUUID().toString().replace("-", "");
    private static final String SEED = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String WEB_KEY = "0CoJUm6Qyw8W8jud";
    private static final String DESKTOP_KEY = "e82ckenh8dichen8";
    private static final IvParameterSpec WEB_IV = new IvParameterSpec("0102030405060708".getBytes(StandardCharsets.US_ASCII));
    private static final String PUBLIC_KEY = "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();
    private static final Gson GSON = new Gson();
    private static final Set<String> SESSION_COOKIES = Set.of("MUSIC_U", "__csrf", "NMTID");
    private static final int DETAIL_BATCH_SIZE = 500;

    private NeteaseMusicApi() {
    }

    record Account(long id, String name) {
    }

    record Page(List<MusicTrack> tracks, int firstIndex, boolean more) {
    }

    static final class QrSession {
        private final String key;
        private final Map<String, String> cookies;

        QrSession(String key, Map<String, String> cookies) {
            this.key = key;
            this.cookies = cookies;
        }

        String url() { return WEB + "/login?codekey=" + form(key); }
        String cookie() { return cookieHeader(cookies); }
    }

    static QrSession loginKey() throws IOException, InterruptedException {
        Map<String, String> cookies = new LinkedHashMap<>();
        JsonObject body = desktop("/api/login/qrcode/unikey", Map.of("type", 3), cookies);
        requireSuccess(body);
        String key = str(body, "unikey");
        if (key.isBlank()) throw new MusicHttp.Failure("网易云未返回登录二维码");
        return new QrSession(key, cookies);
    }

    static int checkLogin(QrSession session) throws IOException, InterruptedException {
        int code = number(desktop("/api/login/qrcode/client/login", Map.of("key", session.key, "type", 3),
                session.cookies), "code", 0);
        if (code == 803 && !session.cookies.containsKey("MUSIC_U")) {
            throw new MusicHttp.Failure("网易云未返回登录 Cookie");
        }
        return code;
    }

    static void logout(String cookie) throws IOException, InterruptedException {
        JsonObject body = desktop("/api/logout", Map.of(), cookieMap(cookie));
        requireSuccess(body);
    }

    static @Nullable Account account(String cookie) throws IOException, InterruptedException {
        if (cookie.isBlank()) return null;
        JsonObject body = web("/api/w/nuser/account/get", Map.of(), cookie);
        if (number(body, "code", 0) == 301) return null;
        requireSuccess(body);
        JsonObject profile = object(body, "profile");
        long id = number(profile, "userId", 0L);
        if (id <= 0) return null;
        String name = str(profile, "nickname");
        return new Account(id, name.isEmpty() ? Long.toString(id) : name);
    }

    private static JsonObject searchResult(String keyword, int type, String cookie) throws IOException, InterruptedException {
        JsonObject body = desktop("/api/cloudsearch/pc",
                Map.of("s", keyword, "type", type, "limit", 20, "offset", 0, "total", true), cookieMap(cookie));
        requireSuccess(body);
        return object(body, "result");
    }

    static List<MusicTrack> search(String keyword, String cookie) throws IOException, InterruptedException {
        return tracks(array(searchResult(keyword, 1, cookie), "songs"), 20);
    }

    private static List<MusicTrack> tracks(JsonArray songs, int limit) {
        List<MusicTrack> tracks = new ArrayList<>(limit);
        for (JsonElement value : songs) {
            if (value.isJsonObject()) {
                MusicTrack track = track(value.getAsJsonObject());
                if (track != null) tracks.add(track);
                if (tracks.size() == limit) break;
            }
        }
        return tracks;
    }

    /** 网易云云搜索的歌手分类，与单曲搜索使用同一关键词和分页大小。 */
    static List<MusicArtist> searchArtists(String keyword, String cookie) throws IOException, InterruptedException {
        var results = new LinkedHashMap<Long, MusicArtist>();
        for (JsonElement item : array(searchResult(keyword, 100, cookie), "artists")) {
            if (!(item instanceof JsonObject value)) continue;
            var artist = artist(value);
            if (artist.id() > 0 && !artist.name().isBlank()) results.putIfAbsent(artist.id(), artist);
            if (results.size() == 20) break;
        }
        return List.copyOf(results.values());
    }

    /** 仅有服务端署名时先按歌曲取真实歌手 ID，避免以搜索首项代替同名歌手。 */
    static MusicArtist.Profile artistProfile(MusicArtist selected, long songId, String cookie)
            throws IOException, InterruptedException {
        long id = selected.id();
        if (id <= 0 && songId > 0) {
            for (var entry : songDetails(List.of(songId), cookie)) {
                if (!(entry instanceof JsonObject song) || number(song, "id", 0L) != songId) continue;
                var credits = artists(song);
                var matches = credits.stream().filter(a -> a.name().equalsIgnoreCase(selected.name())).toList();
                if (matches.size() == 1) id = matches.getFirst().id();
                else if (credits.size() == 1) id = credits.getFirst().id();
                break;
            }
        }
        if (id <= 0) throw new MusicHttp.Failure("未找到该歌曲的歌手资料，请按歌手名搜索");
        JsonObject body = web("/api/v1/artist/" + id, Map.of("id", id), cookie);
        requireSuccess(body);
        JsonObject value = object(body, "artist");
        MusicArtist artist = artist(value);
        if (artist.id() != id || artist.name().isBlank()) throw new MusicHttp.Failure("歌手不存在或无法查看");
        return new MusicArtist.Profile(artist, clean(str(value, "briefDesc"), 600),
                tracks(array(body, "hotSongs"), 50));
    }

    private static String clean(String value, int limit) {
        return value.replaceAll("[\\p{Cntrl}§]+", " ").strip().codePoints().limit(limit)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }

    private static MusicArtist artist(JsonObject data) {
        String picture = str(data, "picUrl");
        if (picture.isBlank()) picture = str(data, "img1v1Url");
        return new MusicArtist(number(data, "id", 0L), clean(str(data, "name"), 80), picture,
                number(data, "musicSize", -1), number(data, "albumSize", -1));
    }

    private static List<MusicArtist> artists(JsonObject song) {
        JsonArray credits = array(song, "ar");
        if (credits.isEmpty()) credits = array(song, "artists");
        List<MusicArtist> result = new ArrayList<>();
        for (JsonElement element : credits) {
            if (!(element instanceof JsonObject value)) continue;
            MusicArtist artist = artist(value);
            if (!artist.name().isBlank()) result.add(artist);
        }
        MusicArtist.remember(number(song, "id", 0L), result);
        return result;
    }

    static MusicTrack song(long id, String cookie) throws IOException, InterruptedException {
        MusicTrack song = details(List.of(id), cookie).get(id);
        if (song == null) throw new MusicHttp.Failure("歌曲 " + id + " 不存在或无法查看");
        return song;
    }

    static List<MusicTrack> playlist(long id, int start, int end, String cookie)
            throws IOException, InterruptedException {
        JsonObject playlist = playlistData(id, cookie);
        List<Long> ids = trackIds(playlist);
        if (ids.isEmpty() && start == 0) return List.of();
        if (start < 0 || start >= ids.size() || end != Integer.MAX_VALUE && (end > ids.size() || end <= start)) {
            throw new MusicHttp.Failure("歌曲序号超出歌单范围，歌单共有 " + ids.size() + " 首");
        }
        return resolve(ids.subList(start, Math.min(end, ids.size())), playlist, cookie);
    }

    /** 未登录时返回空引用，和空歌单、请求失败分别处理。 */
    static @Nullable Page favorites(int page, String cookie) throws IOException, InterruptedException {
        Account account = account(cookie);
        if (account == null) return null;
        JsonObject body = web("/api/user/playlist",
                Map.of("uid", account.id(), "limit", 30, "offset", 0, "includeVideo", true), cookie);
        requireSuccess(body);
        for (JsonElement element : array(body, "playlist")) {
            if (!element.isJsonObject()) continue;
            JsonObject candidate = element.getAsJsonObject();
            long id = number(candidate, "id", 0L);
            if (id > 0 && number(candidate, "specialType", 0) == 5
                    && number(object(candidate, "creator"), "userId", account.id()) == account.id()) {
                JsonObject playlist = playlistData(id, cookie);
                return favoritePage(trackIds(playlist), playlist, page, cookie);
            }
        }
        JsonObject likes = desktop("/api/song/like/get", Map.of("uid", account.id()), cookieMap(cookie));
        requireSuccess(likes);
        List<Long> ids = new ArrayList<>();
        for (JsonElement item : array(likes, "ids")) {
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber() && item.getAsLong() > 0) {
                ids.add(item.getAsLong());
            }
        }
        return favoritePage(ids, new JsonObject(), page, cookie);
    }

    private static Page favoritePage(List<Long> ids, JsonObject playlist, int page, String cookie)
            throws IOException, InterruptedException {
        long offset = ((long) page - 1) * 20;
        if (offset >= ids.size()) return new Page(List.of(), 0, false);
        int start = (int) offset;
        int end = Math.min(start + 20, ids.size());
        return new Page(resolve(ids.subList(start, end), playlist, cookie), start + 1, end < ids.size());
    }

    private static JsonObject playlistData(long id, String cookie) throws IOException, InterruptedException {
        JsonObject body = desktop("/api/v6/playlist/detail", Map.of("id", id, "n", 100_000, "s", 0), cookieMap(cookie));
        if (number(body, "code", 0) != 200) throw new MusicHttp.Failure("歌单 " + id + " 不存在或无法查看");
        JsonObject playlist = object(body, "playlist");
        if (number(playlist, "id", 0L) != id) throw new MusicHttp.Failure("网易云未返回该歌单");
        return playlist;
    }

    private static List<Long> trackIds(JsonObject playlist) {
        List<Long> ids = new ArrayList<>();
        JsonArray entries = array(playlist, "trackIds");
        if (entries.isEmpty()) entries = array(playlist, "tracks");
        for (JsonElement value : entries) {
            if (!value.isJsonObject()) continue;
            long id = number(value.getAsJsonObject(), "id", 0L);
            if (id > 0) ids.add(id);
        }
        return ids;
    }

    private static List<MusicTrack> resolve(List<Long> ids, JsonObject playlist, String cookie)
            throws IOException, InterruptedException {
        Map<Long, MusicTrack> lookup = index(array(playlist, "tracks"));
        List<Long> missing = ids.stream().distinct().filter(id -> !lookup.containsKey(id)).toList();
        for (int offset = 0; offset < missing.size(); offset += DETAIL_BATCH_SIZE) {
            lookup.putAll(details(missing.subList(offset, Math.min(offset + DETAIL_BATCH_SIZE, missing.size())), cookie));
        }
        List<MusicTrack> result = new ArrayList<>(ids.size());
        for (long id : ids) {
            MusicTrack song = lookup.get(id);
            if (song == null) {
                throw new MusicHttp.Failure("无法取得歌曲 " + id + " 的资料，歌单未完整读取");
            }
            result.add(song);
        }
        return result;
    }

    private static Map<Long, MusicTrack> details(List<Long> ids, String cookie) throws IOException, InterruptedException {
        return index(songDetails(ids, cookie));
    }

    private static JsonArray songDetails(List<Long> ids, String cookie) throws IOException, InterruptedException {
        List<Map<String, Long>> selected = ids.stream().map(id -> Map.of("id", id)).toList();
        JsonObject body = web("/api/v3/song/detail", Map.of("c", GSON.toJson(selected)), cookie);
        requireSuccess(body);
        return array(body, "songs");
    }

    /** 合并可见行的资料查询，按歌曲 ID 匹配返回值，封面地址只留在本机。 */
    static Map<Long, String> albumCovers(List<Long> ids, String cookie) throws IOException, InterruptedException {
        Map<Long, String> covers = new HashMap<>();
        for (JsonElement value : songDetails(ids, cookie)) {
            if (value instanceof JsonObject song) {
                long id = number(song, "id", 0L);
                if (ids.contains(id)) {
                    artists(song);
                    covers.put(id, str(object(song, "al"), "picUrl"));
                }
            }
        }
        return covers;
    }

    static LyricTimeline lyrics(long id, String cookie) throws IOException, InterruptedException {
        try {
            var body = desktop("/api/song/lyric/v1",
                    Map.of("id", id, "cp", false, "tv", 0, "lv", 0, "rv", 0,
                            "kv", 0, "yv", 0, "ytv", 0, "yrv", 0), cookieMap(cookie));
            requireSuccess(body);
            return LyricTimeline.preferTimed(str(object(body, "yrc"), "lyric"), str(object(body, "lrc"), "lyric"),
                    str(object(body, "ytlrc"), "lyric"), str(object(body, "tlyric"), "lyric"));
        } catch (IOException e) {
            // 新版接口不可用时仍尝试取得普通 LRC 及其译文。
            var body = desktop("/api/song/lyric",
                    Map.of("id", id, "lv", -1, "tv", -1, "rv", -1, "kv", -1, "_nmclfl", 1), cookieMap(cookie));
            requireSuccess(body);
            return LyricTimeline.parse(str(object(body, "lrc"), "lyric"))
                    .withTranslation(str(object(body, "ytlrc"), "lyric"), str(object(body, "tlyric"), "lyric"));
        }
    }

    private static Map<Long, MusicTrack> index(JsonArray songs) {
        Map<Long, MusicTrack> byId = new HashMap<>();
        for (JsonElement element : songs) {
            if (element.isJsonObject()) {
                MusicTrack track = track(element.getAsJsonObject());
                if (track != null) byId.put(track.id(), track);
            }
        }
        return byId;
    }

    @SuppressWarnings("null") // Gson 的字符串提取和歌手署名 返回的文本不会为空。
    private static MusicTrack track(JsonObject song) {
        long id = number(song, "id", 0L);
        int duration = number(song, "dt", number(song, "duration", 0));
        if (id <= 0 || duration <= 0) return null;
        return new MusicTrack(id, str(song, "name"), MusicArtist.names(artists(song)), duration);
    }

    static URI audioUrl(long id, String cookie) throws IOException, InterruptedException {
        JsonObject body = desktop("/api/song/enhance/player/url",
                Map.of("ids", GSON.toJson(List.of(Long.toString(id))), "br", 128_000), cookieMap(cookie));
        requireSuccess(body);
        for (JsonElement entry : array(body, "data")) {
            if (!entry.isJsonObject()) continue;
            JsonObject song = entry.getAsJsonObject();
            if (number(song, "id", 0L) != id) continue;
            JsonElement trial = song.get("freeTrialInfo");
            if (trial != null && !trial.isJsonNull()) return null;
            return mediaUri(str(song, "url"));
        }
        return null;
    }

    static URI mediaUri(String value) {
        if (value.isBlank()) return null;
        try {
            URI uri = URI.create(value.strip());
            if (uri.getHost() == null || uri.getUserInfo() != null) return null;
            if ("http".equalsIgnoreCase(uri.getScheme()) && uri.getHost().endsWith(".126.net")) {
                uri = URI.create("https:" + value.strip().substring(5));
            }
            return "https".equalsIgnoreCase(uri.getScheme()) ? uri : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static JsonObject web(String path, Map<String, ?> data, String cookie)
            throws IOException, InterruptedException {
        return request(path, data, true, cookieMap(cookie));
    }

    private static JsonObject desktop(String path, Map<String, ?> data, Map<String, String> cookies)
            throws IOException, InterruptedException {
        return request(path, data, false, cookies);
    }

    private static JsonObject request(String path, Map<String, ?> values, boolean web, Map<String, String> cookies)
            throws IOException, InterruptedException {
        String csrf = cookies.getOrDefault("__csrf", "");
        Map<String, Object> data = new LinkedHashMap<>(values);
        Map<String, String> headers = new LinkedHashMap<>(cookies);
        data.put("e_r", false);
        if (web) {
            data.put("csrf_token", csrf);
        } else {
            headers.putAll(Map.of("os", "pc", "appver", "3.1.17.204416", "deviceId", DEVICE,
                    "osver", "Windows 10", "channel", "netease", "versioncode", "140",
                    "requestId", System.currentTimeMillis() + "_" + RANDOM.nextInt(1000), "__csrf", csrf));
            data.put("header", headers);
        }
        String form;
        try {
            form = web ? webForm(GSON.toJson(data)) : desktopForm(path, GSON.toJson(data));
        } catch (GeneralSecurityException e) {
            throw new MusicHttp.Failure("无法建立网易云请求");
        }
        URI endpoint = URI.create((web ? WEB + "/weapi" : DESKTOP + "/eapi") + path.substring(4));
        var builder = MusicHttp.request(endpoint, 18)
                .header("User-Agent", USER_AGENT).header("Referer", WEB + "/")
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        if (!headers.isEmpty()) builder.header("Cookie", cookieHeader(headers));
        var response = MusicHttp.send(builder.POST(BodyPublishers.ofString(form)).build(), MusicHttp.JSON_LIMIT, "网易云");
        if (response.statusCode() != 200) throw new MusicHttp.Failure("网易云请求失败，HTTP " + response.statusCode());
        for (String setCookie : response.headers().allValues("Set-Cookie")) {
            String pair = setCookie.split(";", 2)[0];
            int eq = pair.indexOf('=');
            if (eq > 0 && SESSION_COOKIES.contains(pair.substring(0, eq).strip())) {
                String key = pair.substring(0, eq).strip();
                String value = pair.substring(eq + 1);
                if (value.isEmpty()) cookies.remove(key);
                else if (validCookieValue(value)) cookies.put(key, value);
            }
        }
        try {
            return JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new MusicHttp.Failure("网易云返回了无法读取的数据");
        }
    }

    private static String webForm(String json) throws GeneralSecurityException {
        StringBuilder secret = new StringBuilder(16);
        for (int i = 0; i < 16; i++) secret.append(SEED.charAt(RANDOM.nextInt(SEED.length())));
        Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
        var publicKey = KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)));
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        String encryptedKey = HEX.formatHex(cipher.doFinal(new StringBuilder(secret).reverse().toString().getBytes(StandardCharsets.US_ASCII)));
        String encoded = Base64.getEncoder().encodeToString(aes("CBC", WEB_KEY, json));
        String parameters = Base64.getEncoder().encodeToString(aes("CBC", secret.toString(), encoded));
        return "params=" + form(parameters) + "&encSecKey=" + encryptedKey;
    }

    private static String desktopForm(String path, String json) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("MD5").digest(
                ("nobody" + path + "use" + json + "md5forencrypt").getBytes(StandardCharsets.UTF_8));
        String text = path + "-36cd479b6b5-" + json + "-36cd479b6b5-" + HEX.formatHex(digest);
        return "params=" + HEX.withUpperCase().formatHex(aes("ECB", DESKTOP_KEY, text));
    }

    private static byte[] aes(String mode, String key, String text) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/" + mode + "/PKCS5Padding");
        SecretKeySpec secret = new SecretKeySpec(key.getBytes(StandardCharsets.US_ASCII), "AES");
        if (mode.equals("CBC")) cipher.init(Cipher.ENCRYPT_MODE, secret, WEB_IV);
        else cipher.init(Cipher.ENCRYPT_MODE, secret);
        return cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
    }

    static String form(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static Map<String, String> cookieMap(String cookie) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String pair : cookie.split(";")) {
            int eq = pair.indexOf('=');
            if (eq < 1) continue;
            String key = pair.substring(0, eq).strip();
            String value = pair.substring(eq + 1).strip();
            if (SESSION_COOKIES.contains(key) && validCookieValue(value)) result.put(key, value);
        }
        return result;
    }

    private static boolean validCookieValue(String value) {
        return !value.isEmpty() && value.chars().allMatch(c -> c >= 33 && c <= 126 && c != ';');
    }

    private static String cookieHeader(Map<String, String> cookies) {
        return cookies.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("; "));
    }

    private static void requireSuccess(JsonObject body) throws MusicHttp.Failure {
        int code = number(body, "code", 0);
        if (code != 200) throw new MusicHttp.Failure("网易云请求未成功，状态 " + code);
    }

    private static JsonObject object(JsonObject source, String key) {
        JsonElement value = source.get(key);
        return value instanceof JsonObject object ? object : new JsonObject();
    }

    private static JsonArray array(JsonObject source, String key) {
        JsonElement value = source.get(key);
        return value instanceof JsonArray array ? array : new JsonArray();
    }

    static String str(JsonObject source, String key) {
        JsonElement value = source.get(key);
        return value instanceof JsonPrimitive primitive && primitive.isString() ? primitive.getAsString() : "";
    }

    private static int number(JsonObject source, String key, int fallback) {
        return (int) number(source, key, (long) fallback);
    }

    private static long number(JsonObject source, String key, long fallback) {
        JsonElement value = source.get(key);
        return value instanceof JsonPrimitive primitive && primitive.isNumber() ? primitive.getAsLong() : fallback;
    }
}
