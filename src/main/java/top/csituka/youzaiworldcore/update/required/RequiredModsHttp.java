package top.csituka.youzaiworldcore.update.required;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;

/** 无密钥公开传输，严格限制 JSON/文件大小、下载来源、重定向和完整响应超时。 */
public final class RequiredModsHttp implements RequiredModsUpdater.Transport {
    private static final Set<String> DOWNLOAD_HOSTS = Set.of("cdn.modrinth.com", "edge.forgecdn.net", "mediafilez.forgecdn.net");
    private final RequiredModsSettings settings;
    private final HttpClient client;

    /** 使用既有 API 超时创建无重定向公开客户端。 */
    public RequiredModsHttp(RequiredModsSettings settings) {
        this.settings = settings;
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(settings.timeoutSeconds()))
                .followRedirects(HttpClient.Redirect.NEVER).version(HttpClient.Version.HTTP_1_1).build();
    }

    /** 获取有大小上限的公开 JSON，超时覆盖完整响应。 */
    public JsonObject json(String path) throws Exception {
        HttpRequest request = request(URI.create(settings.baseUrl() + path));
        var future = client.sendAsync(request, info -> new LimitedSubscriber<>(HttpResponse.BodySubscribers.ofByteArray(), 2 * 1024 * 1024, ignored -> { }));
        try {
            HttpResponse<byte[]> response = future.get(settings.timeoutSeconds(), TimeUnit.SECONDS);
            requireSuccess(response.statusCode());
            return JsonParser.parseString(new String(response.body(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } finally { if (!future.isDone()) future.cancel(true); }
    }

    /** 下载白名单 jar 到暂存区，并按收到的字节上报进度。 */
    public void download(URI uri, Path target, long size, LongConsumer progress) throws Exception {
        validateDownload(uri);
        if (size <= 0 || size > 256L * 1024 * 1024) throw new IOException("更新文件大小非法");
        if (Files.exists(target)) throw new IOException("暂存文件已存在：" + target);
        var future = client.sendAsync(request(uri), info -> new LimitedSubscriber<>(HttpResponse.BodySubscribers.ofFile(target), size, progress));
        try {
            HttpResponse<Path> response = future.get(settings.timeoutSeconds(), TimeUnit.SECONDS);
            requireSuccess(response.statusCode());
            if (Files.size(target) != size) throw new IOException("下载文件大小不符：" + target);
        } finally { if (!future.isDone()) future.cancel(true); }
    }

    /** 统一验证下载来源，拒绝地址注入。 */
    public static void validateDownload(URI uri) throws IOException {
        if (!"https".equals(uri.getScheme()) || !DOWNLOAD_HOSTS.contains(uri.getHost()) || uri.getPort() != -1
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) throw new IOException("下载地址不在模组平台白名单");
    }

    private HttpRequest request(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(settings.timeoutSeconds()))
                .header("User-Agent", "YouzaiWorldCore/required-mods (https://mcyzw.top)").GET().build();
    }
    private static void requireSuccess(int status) throws IOException {
        if (status != 200) throw new IOException("必需模组 API/下载请求失败（HTTP " + status + "）");
    }

    private static final class LimitedSubscriber<T> implements HttpResponse.BodySubscriber<T> {
        private final HttpResponse.BodySubscriber<T> delegate;
        private final long maximum;
        private final LongConsumer progress;
        private Flow.Subscription subscription;
        private long received;
        private boolean failed;
        LimitedSubscriber(HttpResponse.BodySubscriber<T> delegate, long maximum, LongConsumer progress) {
            this.delegate = delegate; this.maximum = maximum; this.progress = progress;
        }
        public CompletionStage<T> getBody() { return delegate.getBody(); }
        public void onSubscribe(Flow.Subscription subscription) { this.subscription = subscription; delegate.onSubscribe(subscription); }
        public void onNext(List<ByteBuffer> item) {
            if (failed) return;
            for (ByteBuffer buffer : item) received += buffer.remaining();
            if (received > maximum) { failed = true; subscription.cancel(); delegate.onError(new IOException("响应超过大小限制")); return; }
            delegate.onNext(item); progress.accept(received);
        }
        public void onError(Throwable error) { delegate.onError(error); }
        public void onComplete() { delegate.onComplete(); }
    }
}
