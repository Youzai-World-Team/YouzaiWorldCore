package top.csituka.youzaiworldcore.client.guidebook;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.util.DebugLogger;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.nio.ByteBuffer;
import java.io.IOException;
import java.util.concurrent.*;

/** 描述中的 Wiki 图片异步加载到有界内存纹理缓存，离开服务器后释放全部资源。 */
public final class GuideBookImages {
    public record Image(Identifier texture, int width, int height) {
    }

    private static final Map<String, Optional<Image>> CACHE = new HashMap<>();
    private static final Map<String, CompletableFuture<?>> REQUESTS = new ConcurrentHashMap<>();
    private static final int MAX_BYTES = 2_000_000;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static volatile int epoch;
    private static int sequence;

    private GuideBookImages() {
    }

    @SuppressWarnings("null")
    public static Image get(String url) {
        if (CACHE.containsKey(url))
            return CACHE.get(url).orElse(null);
        if (url == null || CACHE.size() >= 64 || url.length() > 2048)
            return null;
        URI uri;
        try {
            uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null)
                return null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        CACHE.put(url, Optional.empty());
        int requestedEpoch = epoch;
        var request = HTTP.sendAsync(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).GET().build(),
                info -> new ImageSubscriber());
        REQUESTS.put(url, request);
        // 超时包含完整响应体；原请求独立保留，超时或离服时可以真正取消传输。
        request.copy().orTimeout(12, TimeUnit.SECONDS).whenComplete((response, error) -> {
            REQUESTS.remove(url, request);
            if (error != null) {
                boolean cancelled = request.isCancelled();
                request.cancel(true);
                if (epoch == requestedEpoch && !cancelled)
                    DebugLogger.CLIENT.exception("GuideBook", "请求指引图片", error);
                return;
            }
            if (response.statusCode() != 200 || epoch != requestedEpoch)
                return;
            Minecraft.getInstance().execute(() -> load(url, response.body(), requestedEpoch));
        });
        return null;
    }

    @SuppressWarnings("null")
    private static void load(String url, byte[] bytes, int requestedEpoch) {
        if (epoch != requestedEpoch)
            return;
        NativeImage image = null;
        DynamicTexture texture = null;
        try {
            try (var header = new javax.imageio.stream.MemoryCacheImageInputStream(
                    new java.io.ByteArrayInputStream(bytes))) {
                var readers = javax.imageio.ImageIO.getImageReaders(header);
                if (!readers.hasNext())
                    return;
                var reader = readers.next();
                try {
                    reader.setInput(header);
                    if (reader.getWidth(0) > 2048 || reader.getHeight(0) > 2048)
                        return;
                } finally {
                    reader.dispose();
                }
            }
            image = NativeImage.read(bytes);
            if (image.getWidth() > 2048 || image.getHeight() > 2048)
                return;
            Image value = new Image(Identifier.fromNamespaceAndPath("youzaiworldcore",
                    "guide_book/image_" + ++sequence), image.getWidth(), image.getHeight());
            texture = new DynamicTexture(() -> "指引手册图片", image);
            image = null; // 纹理接管像素资源，成功注册后再移交给 TextureManager。
            Minecraft.getInstance().getTextureManager().register(value.texture(), texture);
            texture = null;
            CACHE.put(url, Optional.of(value));
        } catch (Exception error) {
            DebugLogger.CLIENT.exception("GuideBook", "加载指引图片", error);
        } finally {
            if (texture != null)
                texture.close();
            if (image != null)
                image.close();
        }
    }

    /** 完整收取有界响应，超过上限立即取消，不让图片流占住后台线程。 */
    static final class ImageSubscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private long received;
        private boolean done;

        public CompletionStage<byte[]> getBody() {
            return delegate.getBody();
        }

        public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            delegate.onSubscribe(value);
        }

        public void onNext(List<ByteBuffer> buffers) {
            if (done)
                return;
            for (ByteBuffer buffer : buffers)
                received += buffer.remaining();
            if (received > MAX_BYTES) {
                done = true;
                subscription.cancel();
                delegate.onError(new IOException("指引图片超过大小限制"));
            } else
                delegate.onNext(buffers);
        }

        public void onError(Throwable error) {
            if (!done) {
                done = true;
                delegate.onError(error);
            }
        }

        public void onComplete() {
            if (!done) {
                done = true;
                delegate.onComplete();
            }
        }
    }

    @SuppressWarnings("null")
    public static void clear() {
        epoch++;
        REQUESTS.values().forEach(request -> request.cancel(true));
        REQUESTS.clear();
        CACHE.values().forEach(image -> image
                .ifPresent(value -> Minecraft.getInstance().getTextureManager().release(value.texture())));
        CACHE.clear();
    }
}
