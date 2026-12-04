package top.csituka.youzaiworldcore.client.netmusic;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerReply;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Reply;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.Invite;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.InviteReply;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.QueuePart;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.State;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 连接生命周期、客户端音乐命令的异步任务与播放状态。 */
@SuppressWarnings("null")
public final class NetMusicClient {
    static final ExecutorService IO = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("yzwc-netmusic-", 0).factory());
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.CLIENT.module("NetMusic");
    private static final NetMusicAudio AUDIO = new NetMusicAudio();
    private static final Queue<Invite> INVITES = new ArrayDeque<>();

    private static State current;
    private static long receivedAt;
    private static InviteScreen invitation;
    private static OutboundBatch batch;
    private static Object pendingAdd;
    private static boolean openLogin;
    private static boolean loggingOut;

    private NetMusicClient() {
    }

    private static final class OutboundBatch {
        final UUID id = UUID.randomUUID();
        final String target;
        final List<MusicTrack> tracks;
        int offset;

        OutboundBatch(String target, List<MusicTrack> tracks) {
            this.target = target;
            this.tracks = tracks;
        }

        void send() {
            for (int i = 0; i < 16 && offset < tracks.size(); i++) {
                int end = Math.min(offset + QueuePart.PART_SIZE, tracks.size());
                ClientPlayNetworking.send(new QueuePart(id, target, offset / QueuePart.PART_SIZE,
                        end == tracks.size(), tracks.subList(offset, end)));
                offset = end;
            }
        }
    }

    @FunctionalInterface
    interface Work<T extends @Nullable Object> {
        T run() throws Exception;
    }

    /** 注册命令与客户端生命周期。接收器由 ClientNetworking 注册。 */
    public static void initialize() {
        NetMusicClientConfig.load();
        NetMusicClientCommand.register();
        ClientTickEvents.END_CLIENT_TICK.register(NetMusicClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((_, minecraft) -> {
            current = null;
            AUDIO.clear();
            MusicHudPresentation.clear(minecraft);
            INVITES.clear();
            invitation = null;
            pendingAdd = null;
            batch = null;
            openLogin = false;
            if (minecraft.gui.screen() instanceof MusicLoginScreen screen) screen.cancelWork();
        });
        LOG.info("已注册音乐模块客户端");
    }

    static State state() { return current; }

    static long displayPosition() {
        if (current == null || current.track() == null) return 0;
        if (!current.playing()) return current.positionMs();
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - receivedAt);
        return Math.min(current.track().durationMs(), current.positionMs() + elapsed);
    }

    public static void receiveMenu(Minecraft minecraft, Reply reply) {
        if (minecraft.gui.screen() instanceof MusicMenuScreen screen) screen.reply(reply);
    }

    /** 将玩家名单交给当前打开的选择器。 */
    public static void receivePlayerPicker(Minecraft minecraft, PlayerPickerReply reply) {
        if (minecraft.gui.screen() instanceof MusicPlayerPickerScreen screen) screen.reply(reply);
    }

    public static void receive(Minecraft minecraft, State state) {
        State previous = current;
        current = state;
        receivedAt = System.nanoTime();
        AUDIO.accept(minecraft, state);
        MusicHudPresentation.update(minecraft);
        if (!state.listening()) {
            INVITES.clear();
            if (invitation != null) invitation.dismiss();
            openLogin = false;
            if (minecraft.gui.screen() instanceof MusicLoginScreen screen) screen.onClose();
        }
        if (batch != null && (!state.canAdd() || !batch.target.equals(state.target()))) {
            batch = null;
            message(minecraft, "作用域或权限已变更，已取消正在发送的加歌请求");
        }
        if (pendingAdd != null && previous != null
                && (!state.canAdd() || !previous.target().equals(state.target()))) {
            pendingAdd = null;
            message(minecraft, "作用域或权限已变更，请重新加歌");
        }
    }

    public static void receiveInvite(Minecraft minecraft, Invite invite) {
        if (!invite.active()) {
            INVITES.removeIf(i -> i.token().equals(invite.token()));
            if (invitation != null && invitation.data.token().equals(invite.token())) invitation.dismiss();
            return;
        }
        if (current != null && current.listening()) {
            INVITES.add(invite);
            showInvite(minecraft);
        }
    }

    private static void tick(Minecraft minecraft) {
        MusicHudPresentation.update(minecraft);
        if (openLogin) {
            openLogin = false;
            minecraft.gui.setScreen(new MusicLoginScreen(minecraft.gui.screen()));
        }
        showInvite(minecraft);
        if (batch != null) {
            if (validTarget(batch.target) && ClientPlayNetworking.canSend(QueuePart.ID)) {
                batch.send();
                if (batch.offset >= batch.tracks.size()) batch = null;
            } else {
                batch = null;
            }
        }
    }

    private static void showInvite(Minecraft minecraft) {
        if (invitation != null && minecraft.gui.screen() != invitation) invitation = null;
        Screen parent = minecraft.gui.screen();
        if (invitation == null && (parent == null || parent instanceof MusicMenuScreen)
                && minecraft.player != null && !INVITES.isEmpty()) {
            invitation = new InviteScreen(minecraft, INVITES.remove(), parent);
            minecraft.gui.setScreen(invitation);
        }
    }

    static void login(Minecraft minecraft) {
        if (!NetMusicClientConfig.cookie().isEmpty()) {
            message(minecraft, "本机已有网易云登录 Cookie，请先登出再扫码");
            return;
        }
        if (loggingOut) {
            message(minecraft, "正在登出，请稍后再扫码");
            return;
        }
        openLogin = true;
    }

    static void logout(Minecraft minecraft) {
        String cookie = NetMusicClientConfig.cookie();
        if (cookie.isEmpty()) {
            message(minecraft, "网易云账户未登录");
            return;
        }
        NetMusicClientConfig.setCookie("");
        loggingOut = true;
        IO.submit(() -> {
            String result;
            try {
                NeteaseMusicApi.logout(cookie);
                result = "已登出网易云并清除本机 Cookie";
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                result = "已清除本机 Cookie，网易云远程会话注销未确认";
            }
            String status = result;
            minecraft.execute(() -> {
                loggingOut = false;
                message(minecraft, status);
            });
        });
    }

    static <T extends @Nullable Object> void run(Minecraft minecraft, Work<T> work,
            BiConsumer<@Nullable T, @Nullable String> complete) {
        @Nullable ClientPacketListener origin = minecraft.getConnection();
        IO.submit(() -> {
            @Nullable T value = null;
            @Nullable String error = null;
            try {
                value = work.run();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (MusicHttp.Failure e) {
                @Nullable String detail = e.getMessage();
                error = detail == null ? "音乐服务请求失败" : detail;
            } catch (Exception e) {
                LOG.debug("音乐请求未能完成：{}", e.getClass().getSimpleName());
                error = "音乐服务返回异常，请稍后重试";
            }
            @Nullable T result = value;
            @Nullable String problem = error;
            minecraft.execute(() -> {
                if (minecraft.getConnection() != origin || current == null || !current.listening()) return;
                complete.accept(result, problem);
            });
        });
    }

    static void add(Minecraft minecraft, Work<List<MusicTrack>> work) {
        if (current == null || !current.canAdd()) {
            message(minecraft, "当前作用域不允许你加歌");
            return;
        }
        if (pendingAdd != null || batch != null) {
            message(minecraft, "上一条加歌请求仍在处理");
            return;
        }
        String target = current.target();
        Object request = new Object();
        pendingAdd = request;
        run(minecraft, work, (tracks, error) -> {
            if (pendingAdd != request) return;
            pendingAdd = null;
            if (error != null) {
                message(minecraft, error);
            } else if (tracks == null || tracks.isEmpty()) {
                message(minecraft, "歌单没有歌曲");
            } else if (!validTarget(target) || !ClientPlayNetworking.canSend(QueuePart.ID)) {
                message(minecraft, "作用域已切换或服务器不支持加歌");
            } else {
                batch = new OutboundBatch(target, tracks);
            }
        });
    }

    private static boolean validTarget(String target) {
        return current != null && current.canAdd() && target.equals(current.target());
    }

    static void message(Minecraft minecraft, String text) {
        if (minecraft.gui.screen() instanceof MusicMenuScreen menu) menu.feedback(text, false);
        message(minecraft, Component.literal(text));
    }

    static void message(Minecraft minecraft, Component text) {
        if (minecraft.player != null) {
            minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("[网易云音乐] ").append(text));
        }
    }

    private static final class InviteScreen extends ConfirmScreen {
        private final Minecraft client;
        private final Invite data;
        private final Screen parent;

        InviteScreen(Minecraft minecraft, Invite invite, Screen parent) {
            super(reply -> {
                if (ClientPlayNetworking.canSend(InviteReply.ID)) {
                    ClientPlayNetworking.send(new InviteReply(invite.token(), reply));
                }
                minecraft.gui.setScreen(parent);
            }, Component.literal("音乐房间邀请"),
                    Component.literal(invite.inviter() + " 邀请你加入房间「" + invite.room() + "」"),
                    Component.literal("接受"), Component.literal("拒绝"));
            client = minecraft;
            data = invite;
            this.parent = parent;
        }

        @Override
        public void onClose() {
            if (ClientPlayNetworking.canSend(InviteReply.ID)) {
                ClientPlayNetworking.send(new InviteReply(data.token(), false));
            }
            dismiss();
        }

        @Override
        public boolean isPauseScreen() { return false; }

        void dismiss() {
            if (client.gui.screen() == this) client.gui.setScreen(parent);
            if (invitation == this) invitation = null;
        }
    }
}
