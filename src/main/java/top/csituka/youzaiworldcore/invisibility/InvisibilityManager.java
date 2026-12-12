package top.csituka.youzaiworldcore.invisibility;

import eu.pb4.placeholders.api.Placeholders;
import eu.pb4.placeholders.api.PlaceholderResult;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.chat.ChatFormatHelper;
import top.csituka.youzaiworldcore.config.ChatFormatSettings;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.mixin.invisibility.InvisibilityChunkMapAccessor;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 服务端管理员隐身；状态仅属于当前连接，不修改或保存玩家的药水效果。 */
@SuppressWarnings("null")
public final class InvisibilityManager {
    public static final String PERMISSION_INVISIBILITY = "youzaiworldcore.command.function.invisibility";
    private static final InvisibilityState STATE = new InvisibilityState();
    private static final Map<UUID, ServerBossEvent> BOSS_BARS = new HashMap<>();
    private static final ThreadLocal<ServerPlayer> ACTOR = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> HIDING_PLAYER_INFO = new ThreadLocal<>();
    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.SERVER.module("InvisibilityManager");

    private InvisibilityManager() { }

    /** 抬头和侧边栏解析前注册，处理器按当前上下文读取人数，不捕获旧服务器。 */
    public static void registerPlaceholders() {
        Placeholders.registerServer(Identifier.fromNamespaceAndPath("youzaiworldcore", "visible_online"),
                (context, argument) -> PlaceholderResult.value(String.valueOf(
                        visiblePlayers(context.server().getPlayerList(), null).size())));
    }

    public static boolean isInvisible(ServerPlayer player) { return isInvisible(player.getUUID()); }
    public static boolean isInvisible(UUID uuid) { return STATE.isHidden(uuid); }
    public static boolean isInvisible(Entity entity) {
        return entity instanceof ServerPlayer player && isInvisible(player);
    }
    public static boolean hasInvisiblePlayers() { return !STATE.isEmpty(); }
    public static Set<UUID> getInvisiblePlayers() { return STATE.snapshot(); }

    /** 本人保留自己的信息；其他玩家均不能查看隐身者。 */
    public static boolean canSee(@Nullable ServerPlayer viewer, UUID target) {
        return !STATE.isHiddenTo(viewer == null ? null : viewer.getUUID(), target);
    }

    public static List<ServerPlayer> visiblePlayers(PlayerList players, @Nullable ServerPlayer viewer) {
        return players.getPlayers().stream().filter(player -> canSee(viewer, player.getUUID())).toList();
    }

    /** 与其他命令保持一致：LuckPerms 的显式拒绝优先，未设置时回退 OP 4。 */
    public static boolean hasPermission(ServerPlayer player) {
        return LuckPermsHelper.checkPermission(player.createCommandSourceStack(), PERMISSION_INVISIBILITY,
                Commands.LEVEL_ADMINS);
    }

    public static void enable(ServerPlayer player) {
        if (isInvisible(player)) return;
        // 先结束原来的公开容器交互，避免其开启人数无法正确递减。
        player.closeContainer();
        STATE.hide(player.getUUID());
        player.level().updateSleepingPlayerList();
        var server = player.level().getServer();
        server.invalidateStatus();
        HIDING_PLAYER_INFO.set(true);
        try {
            var packet = new ClientboundPlayerInfoRemovePacket(List.of(player.getUUID()));
            for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                if (other != player) other.connection.send(packet);
            }
        } finally {
            HIDING_PLAYER_INFO.remove();
        }
        refreshTracking(player);
        broadcastPresence(player, false);
        var bar = new ServerBossEvent(UUID.randomUUID(), Component.literal("§f隐身中"),
                BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        bar.setProgress(1.0f);
        bar.addPlayer(player);
        BOSS_BARS.put(player.getUUID(), bar);
        LOGGER.notice("玩家 {} 已开启隐身", player.getScoreboardName());
    }

    public static void disable(ServerPlayer player) { disable(player, true); }
    public static void forceDisable(ServerPlayer player) { disable(player, false); }

    private static void disable(ServerPlayer player, boolean announce) {
        if (!isInvisible(player)) {
            // 用户主动关闭时允许清理旧版已经存档的管理效果，有限时长的药水不受影响。
            if (announce && isLegacyEffect(player.getEffect(MobEffects.INVISIBILITY))) {
                player.removeEffect(MobEffects.INVISIBILITY);
            }
            return;
        }
        // 隐身容器的 stopOpen 必须在显形前执行，不能误减普通玩家的开启人数。
        player.closeContainer();
        STATE.show(player.getUUID());
        player.level().updateSleepingPlayerList();
        removeBossBar(player.getUUID());
        var server = player.level().getServer();
        server.invalidateStatus();
        var packet = ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player));
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other != player) other.connection.send(packet);
        }
        // 原版 updatePlayer 决定维度、距离和区块是否可见，并完整发送装备、属性及乘客。
        refreshTracking(player);
        if (announce) broadcastPresence(player, true);
        LOGGER.notice("玩家 {} 已关闭隐身（主动={}）", player.getScoreboardName(), announce);
    }

    /** 在 PlayerList.remove 完成后清理，确保真正的退出消息和移除包仍能识别隐身者。 */
    public static void onPlayerDisconnect(ServerPlayer player) {
        STATE.show(player.getUUID());
        removeBossBar(player.getUUID());
    }

    /** 重生时 Boss 栏跟随新的玩家对象，隐身仍由 UUID 决定。 */
    public static void onPlayerRespawn(ServerPlayer player) {
        var bar = BOSS_BARS.get(player.getUUID());
        if (bar != null) {
            bar.removeAllPlayers();
            bar.addPlayer(player);
        }
    }

    public static void clear() {
        BOSS_BARS.values().forEach(ServerBossEvent::removeAllPlayers);
        BOSS_BARS.clear();
        STATE.clear();
        ACTOR.remove();
        HIDING_PLAYER_INFO.remove();
    }

    public static boolean isHidingPlayerInfo() { return Boolean.TRUE.equals(HIDING_PLAYER_INFO.get()); }

    /** 旧版管理效果的完整特征；仅在用户主动执行 false 时清理。 */
    public static boolean isLegacyEffect(@Nullable MobEffectInstance effect) {
        return effect != null && effect.getEffect().equals(MobEffects.INVISIBILITY) && effect.isInfiniteDuration()
                && effect.getAmplifier() == 0 && !effect.isAmbient() && !effect.isVisible() && !effect.showIcon();
    }

    /** 用真实调用者关联声音、粒子和块事件；嵌套调用及异常均恢复上层上下文。 */
    public static <T> T withActor(ServerPlayer player, Supplier<T> action) {
        ServerPlayer previous = ACTOR.get();
        ACTOR.set(player);
        try { return action.get(); }
        finally {
            if (previous == null) ACTOR.remove();
            else ACTOR.set(previous);
        }
    }

    public static @Nullable ServerPlayer invisibleActor() {
        ServerPlayer player = ACTOR.get();
        return player != null && isInvisible(player) ? player : null;
    }

    private static void refreshTracking(ServerPlayer player) {
        Object tracked = ((InvisibilityChunkMapAccessor) player.level().getChunkSource().chunkMap)
                .youzaiworldcore$invisibilityEntityMap().get(player.getId());
        if (tracked instanceof InvisibilityTrackedEntity visibility) {
            visibility.youzaiworldcore$refreshVisibility(player.level().getPlayers(p -> true));
        }
    }

    private static void removeBossBar(UUID uuid) {
        var bar = BOSS_BARS.remove(uuid);
        if (bar != null) bar.removeAllPlayers();
    }

    private static void broadcastPresence(ServerPlayer player, boolean joined) {
        Component message = ChatFormatSettings.isEnabled()
                ? joined ? ChatFormatHelper.formatJoin(player) : ChatFormatHelper.formatLeft(player)
                : Component.translatable(joined ? "multiplayer.player.joined" : "multiplayer.player.left", player.getDisplayName());
        for (ServerPlayer other : player.level().getServer().getPlayerList().getPlayers()) {
            if (other != player) other.sendSystemMessage(message);
        }
    }
}
