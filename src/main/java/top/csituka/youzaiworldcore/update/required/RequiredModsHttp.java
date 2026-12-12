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
import java.util.concurrent.TimeoutException;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.ArrayDeque;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;

/** 无密钥公开传输，限制 JSON/文件大小与来源；文件持续收取数据时不限制总时长。 */
public final class RequiredModsHttp implements RequiredModsUpdater.Transport {
    private static final Set<String> DOWNLOAD_HOSTS = Set.of("cdn.modrinth.com", "edge.forgecdn.net", "mediafilez.forgecdn.net");
    private static final int MAX_REDIRECTS = 5;
    private static final Set<Integer> REDIRECT_STATUSES = Set.of(301, 302, 303, 307, 308);
    private final RequiredModsSettings settings;
    private final HttpClient client;

    /** 使用既有 API 连接超时创建公开客户端，禁止自动重定向。 */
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
        transfer(uri, target, size, progress, 120);
    }

    /** 传输边界供本机 HTTP 回归使用；生产路径逐次验证重定向目标的 CDN 白名单。 */
    void transfer(URI uri, Path target, long size, LongConsumer progress, int idleTimeoutSeconds) throws Exception {
        transfer(uri, target, size, progress, idleTimeoutSeconds, RequiredModsHttp::validateDownload);
    }

    /** 隔离测试可替换目标约束；公开下载路径固定使用 {@link #validateDownload}。 */
    void transfer(URI uri, Path target, long size, LongConsumer progress, int idleTimeoutSeconds,
            RedirectValidator validator) throws Exception {
        if (size <= 0 || size > 256L * 1024 * 1024) throw new IOException("更新文件大小非法");
        if (Files.exists(target)) throw new IOException("暂存文件已存在：" + target);
        TransferProgress transfer = new TransferProgress(System::nanoTime);
        StartupLoadingStatus.setDownloadProgress(0, size, 0);
        URI current = uri;
        try {
            for (int redirects = 0; ; redirects++) {
                URI source = current;
                // 保留文件的停滞超时语义；禁止 JDK 自动跳转，先校验下一跳再发请求。
                HttpRequest request = HttpRequest.newBuilder(source)
                        .header("User-Agent", "YouzaiWorldCore/required-mods (https://mcyzw.top)").GET().build();
                var future = client.sendAsync(request, info -> info.statusCode() == 200
                        ? new LimitedSubscriber<>(HttpResponse.BodySubscribers.ofFile(target), size,
                            bytes -> { transfer.record(bytes); progress.accept(bytes); })
                        : new LimitedSubscriber<Path>(HttpResponse.BodySubscribers.replacing(null), 64 * 1024, ignored -> { }));
                HttpResponse<Path> response;
                try {
                    for (;;) {
                        try { response = future.get(250, TimeUnit.MILLISECONDS); break; }
                        catch (TimeoutException waiting) {
                            StartupLoadingStatus.setDownloadProgress(transfer.received(), size, transfer.speed());
                            if (transfer.idleNanos() >= TimeUnit.SECONDS.toNanos(idleTimeoutSeconds))
                                throw new IOException("下载停滞：" + target.getFileName() + "，连续 " + idleTimeoutSeconds
                                        + " 秒未收到数据，已下载 " + transfer.received() + "/" + size + " 字节，来源 " + source, waiting);
                        }
                    }
                } finally { if (!future.isDone()) future.cancel(true); }
                if (REDIRECT_STATUSES.contains(response.statusCode())) {
                    if (redirects >= MAX_REDIRECTS) throw new IOException("模组下载重定向次数超过限制");
                    String location = response.headers().firstValue("location")
                            .orElseThrow(() -> new IOException("模组下载重定向缺少目标地址"));
                    URI next;
                    try { next = source.resolve(location); }
                    catch (IllegalArgumentException invalid) { throw new IOException("模组下载重定向地址无效", invalid); }
                    validator.validate(next);
                    current = next;
                    continue;
                }
                requireSuccess(response.statusCode());
                if (Files.size(target) != size) throw new IOException("下载文件大小不符：" + target);
                return;
            }
        } finally { StartupLoadingStatus.setDownloadStatus(""); }
    }

    @FunctionalInterface
    interface RedirectValidator { void validate(URI uri) throws IOException; }

    /** 只在收到新字节时重置停滞计时，速度使用最近两秒的采样窗口。 */
    static final class TransferProgress {
        private record Sample(long time, long bytes) { }
        private final LongSupplier clock;
        private final ArrayDeque<Sample> samples = new ArrayDeque<>();
        private long received, lastAdvance;
        TransferProgress(LongSupplier clock) {
            this.clock = clock; lastAdvance = clock.getAsLong(); samples.addLast(new Sample(lastAdvance, 0));
        }
        synchronized void record(long bytes) {
            if (bytes > received) { received = bytes; lastAdvance = clock.getAsLong(); }
        }
        synchronized long received() { return received; }
        synchronized long idleNanos() { return clock.getAsLong() - lastAdvance; }
        synchronized long speed() {
            long now = clock.getAsLong();
            while (samples.size() > 1 && samples.getFirst().time() < now - TimeUnit.SECONDS.toNanos(2)) samples.removeFirst();
            Sample base = samples.getFirst();
            long elapsed = now - base.time();
            long result = elapsed > 0 ? (long) ((received - base.bytes()) * 1_000_000_000.0 / elapsed) : 0;
            if (now > samples.getLast().time()) samples.addLast(new Sample(now, received));
            return Math.max(0, result);
        }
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
