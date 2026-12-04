package top.csituka.youzaiworldcore.client.netmusic;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** 两个音乐服务共用的客户端 HTTP 传输。认证请求不跟随重定向。 */
final class MusicHttp {
    static final int JSON_LIMIT = 16 * 1024 * 1024;
    private static final int AUDIO_LIMIT = 64 * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();

    private MusicHttp() {
    }

    static final class Failure extends IOException {
        private static final long serialVersionUID = 1L;

        Failure(String message) { super(message); }
    }

    static HttpRequest.Builder request(URI uri, int seconds) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(seconds));
    }

    static HttpResponse<byte[]> send(HttpRequest request, int limit, String service) throws IOException, InterruptedException {
        try {
            return HTTP.send(request, _ -> new LimitedBody(limit));
        } catch (IOException e) {
            // HTTP 异常可能包含完整请求地址。不能显示或记录含密钥的地址。
            throw new Failure(service + "请求失败，请检查网络连接");
        }
    }

    static byte[] audio(URI uri) throws IOException, InterruptedException {
        for (int redirects = 0; redirects <= 4; redirects++) {
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getRawFragment() != null
                    || uri.getRawQuery() != null && uri.getRawQuery().toLowerCase(java.util.Locale.ROOT).contains("apikey=")) {
                break;
            }
            var response = send(request(uri, 45).GET().build(), AUDIO_LIMIT, "音频下载");
            if (response.statusCode() == 200 && response.body().length > 0) return response.body();
            String location = response.headers().firstValue("location").orElse("");
            if (response.statusCode() < 300 || response.statusCode() >= 400 || location.isEmpty()) break;
            try {
                uri = uri.resolve(location);
            } catch (IllegalArgumentException e) {
                break;
            }
        }
        throw new Failure("无法下载此歌曲的音频");
    }

    private static final class LimitedBody implements BodySubscriber<byte[]> {
        private final BodySubscriber<byte[]> delegate = BodySubscribers.ofByteArray();
        private final long limit;
        private Flow.Subscription subscription;
        private long received;
        private boolean finished;

        LimitedBody(long limit) {
            this.limit = limit;
        }

        @Override
        public CompletionStage<byte[]> getBody() { return delegate.getBody(); }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            delegate.onSubscribe(subscription);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (finished) return;
            for (ByteBuffer buffer : buffers) received += buffer.remaining();
            if (received > limit) {
                subscription.cancel();
                onError(new IOException("音乐响应超过大小限制"));
                return;
            }
            delegate.onNext(buffers);
        }

        @Override
        public void onError(Throwable failure) {
            if (finished) return;
            finished = true;
            delegate.onError(failure);
        }

        @Override
        public void onComplete() {
            if (finished) return;
            finished = true;
            delegate.onComplete();
        }
    }
}
