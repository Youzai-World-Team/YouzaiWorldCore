package top.csituka.youzaiworldcore.client.skill;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.network.AttributeUpgradePayload;
import top.csituka.youzaiworldcore.network.AttributeUpgradeResultPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 单次加点/降点等待服务端确认；请求序号与连接共同隔离超时、迟到和重连响应。 */
public final class AttributeUpgradeRequests {
    private static long sequence, pending, deadline;
    private static Object connection;
    private static Component status = Component.empty();
    private static boolean pendingDowngrade;

    private AttributeUpgradeRequests() { }

    public static boolean waiting() {
        if (connection != Minecraft.getInstance().getConnection()) {
            pending = 0; connection = null; status = Component.empty(); pendingDowngrade = false;
        } else if (pending != 0 && System.currentTimeMillis() >= deadline) {
            pending = 0; pendingDowngrade = false;
            status = text("timeout");
        }
        return pending != 0;
    }

    public static Component status() { waiting(); return status; }

    public static void submit(String key) {
        submit(key, false);
    }

    public static void submitDowngrade(String key) {
        submit(key, true);
    }

    private static void submit(String key, boolean downgrade) {
        if (waiting() || Minecraft.getInstance().getConnection() == null) return;
        connection = Minecraft.getInstance().getConnection();
        pending = ++sequence;
        pendingDowngrade = downgrade;
        deadline = System.currentTimeMillis() + 15000;
        status = text("waiting");
        ClientPlayNetworking.send(new AttributeUpgradePayload(key, downgrade, pending));
        DebugLogger.CLIENT.debug("AttributeUpgrade", "已提交{}请求 {}：{}", downgrade ? "降点" : "加点", pending, key);
    }

    public static void receive(AttributeUpgradeResultPayload result, Object sourceConnection) {
        if (!waiting() || sourceConnection != connection || result.requestId() != pending) return;
        boolean downgrade = pendingDowngrade;
        pending = 0;
        pendingDowngrade = false;
        status = text(result.success() ? (downgrade ? "downgrade_success" : "success")
                : (downgrade ? "downgrade_rejected" : "rejected"));
        DebugLogger.CLIENT.debug("AttributeUpgrade", "{}结果 {}：{}", downgrade ? "降点" : "加点",
                result.requestId(), result.success());
    }

    private static Component text(String key) {
        return Component.translatable("screen.youzaiworldcore.upgrade." + key);
    }
}
