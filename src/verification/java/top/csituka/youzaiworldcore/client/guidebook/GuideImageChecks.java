package top.csituka.youzaiworldcore.client.guidebook;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;

/** 验证真实图片加载器的响应边界和资源移交；图形设备边界由可计数替身提供。 */
public final class GuideImageChecks {
    private static int checks;
    /** 图形计数器与故障开关由验证脚本提供，避免将替身字段当成 Minecraft API。 */
    private static int live(Class<?> type) throws ReflectiveOperationException {
        return type.getField("live").getInt(null);
    }
    private static void failConstructor(boolean value) throws ReflectiveOperationException {
        DynamicTexture.class.getField("failConstructor").setBoolean(null, value);
    }
    private static void failRegister(boolean value) throws ReflectiveOperationException {
        var manager = Minecraft.getInstance().getTextureManager();
        manager.getClass().getField("failRegister").setBoolean(manager, value);
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static final class Subscription implements Flow.Subscription {
        boolean cancelled;
        public void request(long count) { }
        public void cancel() { cancelled = true; }
    }
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        for (String url : new String[] {null, "", "https://[", "https:///missing-host", "file:///tmp/a.png", "https://user@example.test/a.png"})
            check(GuideBookImages.get(url) == null, "无效图片地址不能中断界面绘制");
        var subscriber = new GuideBookImages.ImageSubscriber();
        var subscription = new Subscription(); subscriber.onSubscribe(subscription);
        subscriber.onNext(List.of(ByteBuffer.wrap(new byte[] {1, 2, 3}))); subscriber.onComplete();
        check(subscriber.getBody().toCompletableFuture().join().length == 3 && !subscription.cancelled, "正常图片响应完整保留");
        subscriber = new GuideBookImages.ImageSubscriber(); subscription = new Subscription(); subscriber.onSubscribe(subscription);
        subscriber.onNext(List.of(ByteBuffer.allocate(2_000_001))); subscriber.onComplete();
        check(subscription.cancelled && subscriber.getBody().toCompletableFuture().isCompletedExceptionally(), "超大响应立即取消且不发布图片");
        var field = GuideBookImages.class.getDeclaredField("REQUESTS"); field.setAccessible(true);
        var requests = (Map<String, CompletableFuture<?>>) field.get(null);
        var pending = new CompletableFuture<>(); requests.put("pending", pending); GuideBookImages.clear();
        check(pending.isCancelled() && requests.isEmpty(), "离服取消未完成下载");
        var pixels = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var bytes = new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(pixels, "png", bytes);
        var load = GuideBookImages.class.getDeclaredMethod("load", String.class, byte[].class, int.class); load.setAccessible(true);
        field = GuideBookImages.class.getDeclaredField("epoch"); field.setAccessible(true);
        int epoch = field.getInt(null);
        failConstructor(true);
        load.invoke(null, "constructor-failed", bytes.toByteArray(), epoch);
        check(live(NativeImage.class) == 0 && live(DynamicTexture.class) == 0, "创建纹理失败释放已解码像素");
        failConstructor(false); failRegister(true);
        load.invoke(null, "registration-failed", bytes.toByteArray(), epoch);
        check(live(NativeImage.class) == 0 && live(DynamicTexture.class) == 0, "注册纹理失败释放纹理及像素");
        failRegister(false);
        load.invoke(null, "success", bytes.toByteArray(), epoch);
        check(live(NativeImage.class) == 1 && live(DynamicTexture.class) == 1, "注册成功后纹理管理器拥有资源");
        GuideBookImages.clear();
        check(live(NativeImage.class) == 0 && live(DynamicTexture.class) == 0, "离服释放注册成功的资源");
        load.invoke(null, "stale", bytes.toByteArray(), epoch);
        check(live(NativeImage.class) == 0, "旧连接回调不创建纹理");
        System.out.println("手册图片边界与资源生命周期验证通过：" + checks + " 项。");
    }
}
