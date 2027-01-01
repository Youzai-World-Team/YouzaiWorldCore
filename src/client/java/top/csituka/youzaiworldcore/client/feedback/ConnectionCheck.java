package top.csituka.youzaiworldcore.client.feedback;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.server.network.EventLoopGroupHolder;

/** 只查询玩家刚连接的地址，沿用原版地址解析、拦截规则和状态协议。 */
public final class ConnectionCheck {
    private static final int TIMEOUT = 8;
    private static final String NO_REPLY = "未收到状态响应。网络波动、服务器维护或禁用状态查询都有可能，请换个网络或稍后重试。";

    private ConnectionCheck() {}

    /** 查询不触发登录，不占用客户端渲染线程。 */
    public static CompletableFuture<String> ping(String address) {
        return CompletableFuture.supplyAsync(() -> {
            ServerStatusPinger pinger = new ServerStatusPinger();
            ServerData target = new ServerData("", address, ServerData.Type.OTHER);
            CompletableFuture<Long> reply = new CompletableFuture<>();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT);
            try {
                pinger.pingServer(target, () -> {}, () -> reply.complete(target.ping), EventLoopGroupHolder.remote(false));
                while (!reply.isDone() && System.nanoTime() < deadline) {
                    pinger.tick();
                    Thread.sleep(50);
                }
                if (reply.isDone())
                    return "服务器已响应，延迟 " + reply.join() + " ms。当前线路可达，登录验证和模组兼容性仍需单独检查。";
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (Exception ignored) {
                return NO_REPLY;
            } finally {
                pinger.removeAll();
            }
            return NO_REPLY;
        }).completeOnTimeout(NO_REPLY, TIMEOUT, TimeUnit.SECONDS).exceptionally(error -> NO_REPLY);
    }
}
