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

/** 描述中的 Wiki 图片异步加载到有界内存纹理缓存，离开服务器后释放全部资源。 */
public final class GuideBookImages {
    public record Image(Identifier texture, int width, int height) {
    }

    private static final Map<String, Optional<Image>> CACHE = new HashMap<>();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static int epoch, sequence;

    private GuideBookImages() {
    }

    @SuppressWarnings("null")
    public static Image get(String url) {
        if (CACHE.containsKey(url))
            return CACHE.get(url).orElse(null);
        if (CACHE.size() >= 64 || url.length() > 2048)
            return null;
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme()))
            return null;
        CACHE.put(url, Optional.empty());
        int requestedEpoch = epoch;
        HTTP.sendAsync(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).GET().build(),
                HttpResponse.BodyHandlers.ofInputStream())
                .thenAcceptAsync(response -> {
                    try (var input = response.body()) {
                        byte[] bytes = input.readNBytes(2_000_001);
                        if (response.statusCode() != 200 || bytes.length > 2_000_000)
                            return;
                        Minecraft.getInstance().execute(() -> {
                            if (epoch != requestedEpoch)
                                return;
                            try {
                                try (var header = javax.imageio.ImageIO
                                        .createImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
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
                                NativeImage image = NativeImage.read(bytes);
                                if (image.getWidth() > 2048 || image.getHeight() > 2048) {
                                    image.close();
                                    return;
                                }
                                Identifier id = Identifier.fromNamespaceAndPath("youzaiworldcore",
                                        "guide_book/image_" + ++sequence);
                                Minecraft.getInstance().getTextureManager().register(id,
                                        new DynamicTexture(() -> "指引手册图片", image));
                                CACHE.put(url, Optional.of(new Image(id, image.getWidth(), image.getHeight())));
                            } catch (Exception error) {
                                DebugLogger.CLIENT.exception("GuideBook", "加载指引图片", error);
                            }
                        });
                    } catch (Exception error) {
                        DebugLogger.CLIENT.exception("GuideBook", "下载指引图片", error);
                    }
                }).exceptionally(error -> {
                    DebugLogger.CLIENT.exception("GuideBook", "请求指引图片", error);
                    return null;
                });
        return null;
    }

    @SuppressWarnings("null")
    public static void clear() {
        epoch++;
        CACHE.values().forEach(image -> image
                .ifPresent(value -> Minecraft.getInstance().getTextureManager().release(value.texture())));
        CACHE.clear();
    }
}
