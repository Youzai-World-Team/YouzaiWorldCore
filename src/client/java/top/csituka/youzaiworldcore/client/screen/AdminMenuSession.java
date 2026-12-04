package top.csituka.youzaiworldcore.client.screen;

import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;
import top.csituka.youzaiworldcore.network.AdminMenuStatePayload;

/** 管理入口的权限和等待状态，只在发起请求的菜单与连接中有效。 */
public final class AdminMenuSession {
    public static final String TEXT = "screen.youzaiworldcore.admin_menu.";
    private static final long REFRESH_MILLIS = 5000;
    private static final long TIMEOUT_MILLIS = 15000;

    private Object connection;
    private Request refresh;
    private Request pending;
    private long refreshAfter;
    private int actions;
    private int onlinePlayers;
    private boolean checked;
    private String notice;

    private record Request(UUID id, Action action, long deadline) {
    }

    int actions() {
        return actions;
    }

    public boolean allows(Action action) {
        return connection != null && connection == Minecraft.getInstance().getConnection()
                && (actions & action.bit()) != 0;
    }

    public boolean checked() {
        return checked;
    }

    public int onlinePlayers() {
        return onlinePlayers;
    }

    public boolean busy() {
        return pending != null;
    }

    public String statusText() {
        String key = busy() ? "requesting" : notice;
        return key == null ? null : I18n.get(TEXT + key);
    }

    @SuppressWarnings("null")
    void tick() {
        var current = Minecraft.getInstance().getConnection();
        if (connection != current) {
            reset();
            connection = current;
        }
        if (current == null || !ClientPlayNetworking.canSend(AdminMenuRequestPayload.ID)) {
            reset();
            checked = true;
            return;
        }
        long now = System.currentTimeMillis();
        if (pending != null && now >= pending.deadline()) {
            pending = null;
            notice = "timeout";
        }
        if (refresh != null && now >= refresh.deadline()) {
            refresh = null;
            actions = 0;
            onlinePlayers = 0;
            checked = true;
        }
        if (refresh == null && now >= refreshAfter) {
            refresh = send(Action.STATUS, now);
            refreshAfter = now + REFRESH_MILLIS;
        }
    }

    @SuppressWarnings("null")
    void request(Action action) {
        if (allows(action) && !busy() && ClientPlayNetworking.canSend(AdminMenuRequestPayload.ID)) {
            notice = null;
            pending = send(action, System.currentTimeMillis());
        }
    }

    private static Request send(Action action, long now) {
        UUID id = UUID.randomUUID();
        ClientPlayNetworking.send(new AdminMenuRequestPayload(id, action));
        return new Request(id, action, now + TIMEOUT_MILLIS);
    }

    Action accept(AdminMenuStatePayload state) {
        if (connection == null || connection != Minecraft.getInstance().getConnection()) {
            return null;
        }
        Request request;
        long now = System.currentTimeMillis();
        if (matches(refresh, state, now)) {
            request = refresh;
            refresh = null;
        } else if (matches(pending, state, now)) {
            request = pending;
            pending = null;
            notice = switch (state.result()) {
                case SUCCESS -> null;
                case DENIED -> "denied";
                case FAILED -> "failed";
            };
        } else {
            return null;
        }
        actions = state.actions();
        onlinePlayers = state.onlinePlayers();
        checked = true;
        return request.action();
    }

    private static boolean matches(Request request, AdminMenuStatePayload state, long now) {
        return request != null && now < request.deadline() && request.id().equals(state.requestId());
    }

    void cancelAction() {
        pending = null;
        notice = null;
    }

    void reset() {
        cancelAction();
        connection = null;
        refresh = null;
        refreshAfter = 0;
        actions = 0;
        onlinePlayers = 0;
        checked = false;
    }
}
