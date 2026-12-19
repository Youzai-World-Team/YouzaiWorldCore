import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;
import top.csituka.youzaiworldcore.invisibility.InvisibilityPackets;
import top.csituka.youzaiworldcore.invisibility.InvisibilityState;
import top.csituka.youzaiworldcore.mixin.invisibility.InvisibilityPlayerInfoAccessor;

/** 使用真实包类与已变换访问器，验证多人状态、逐接收者过滤及上下文恢复。 */
public final class InvisibilityChecks {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value)
            throw new AssertionError(message);
    }

    private static ServerPlayer player(UUID uuid) throws Exception {
        // 不启动世界；这些检查只读取 UUID，不调用未初始化的游戏行为。
        @SuppressWarnings("null")
        var player = net.lenni0451.reflect.Objects.allocate(ServerPlayer.class);
        Field identity = Entity.class.getDeclaredField("uuid");
        identity.setAccessible(true);
        identity.set(player, uuid);
        return player;
    }

    @SuppressWarnings("null")
    private static ClientboundPlayerInfoUpdatePacket packet(UUID... uuids) {
        var entries = new ArrayList<ClientboundPlayerInfoUpdatePacket.Entry>();
        for (UUID uuid : uuids)
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(uuid,
                    new GameProfile(uuid, "Player"), true, 317, GameType.CREATIVE,
                    Component.literal("自定义显示名称"), false, 29, null));
        @SuppressWarnings("null")
        var packet = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.allOf(ClientboundPlayerInfoUpdatePacket.Action.class),
                List.of());
        ((InvisibilityPlayerInfoAccessor) packet).youzaiworldcore$setVisibleEntries(List.copyOf(entries));
        return packet;
    }

    @SuppressWarnings("null")
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var legacy = new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.INVISIBILITY,
                net.minecraft.world.effect.MobEffectInstance.INFINITE_DURATION, 0, false, false, false);
        check(InvisibilityManager.isLegacyEffect(legacy), "识别旧版残留的无限管理效果");
        check(!InvisibilityManager.isLegacyEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.INVISIBILITY, 1200, 0, false, false, false)), "保留普通隐身药水");
        check(!InvisibilityManager.isLegacyEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.INVISIBILITY, -1, 0, false, true, true)), "保留其他无限效果");
        check(!InvisibilityManager.isLegacyEffect(null), "无效果时可重复关闭");
        InvisibilityManager.registerPlaceholders();
        check(eu.pb4.placeholders.api.parsers.NodeParser.builder().serverPlaceholders().build()
                .parseNode("%youzaiworldcore:visible_online%").isDynamic(), "人数占位符必须在静态抬头解析前注册");
        var state = new InvisibilityState();
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 256; i++) {
            UUID uuid = UUID.randomUUID();
            ids.add(uuid);
            state.hide(uuid);
        }
        var snapshot = state.snapshot();
        for (UUID uuid : snapshot)
            check(state.show(uuid), "遍历时多人显形不能失效");
        check(state.isEmpty() && snapshot.size() == 256, "快照不可被原状态清理改变");
        try {
            snapshot.clear();
            throw new AssertionError("快照可以修改");
        } catch (UnsupportedOperationException expected) {
            checks++;
        }

        UUID hidden = ids.getFirst(), visible = UUID.randomUUID(), joined = UUID.randomUUID();
        check(state.hide(hidden) && !state.hide(hidden), "重复开启应保持幂等");
        check(state.isHiddenTo(joined, hidden), "后来入服也不能看到隐身者");
        check(!state.isHiddenTo(hidden, hidden), "本人能查看自己");
        check(state.isHiddenTo(null, hidden), "公开人数和状态查询不能包含隐身者");
        check(!state.isHiddenTo(joined, visible), "普通玩家保持可见");

        Field registry = InvisibilityManager.class.getDeclaredField("STATE");
        registry.setAccessible(true);
        var actual = (InvisibilityState) registry.get(null);
        actual.hide(hidden);
        var stranger = player(joined);
        var owner = player(hidden);
        var original = packet(hidden, visible);
        var filtered = (ClientboundPlayerInfoUpdatePacket) InvisibilityPackets.filter(original, stranger);
        check(filtered != original && filtered.entries().size() == 1, "为接收者创建独立过滤包");
        check(original.entries().size() == 2, "广播原包不被修改");
        check(filtered.entries().getFirst() == original.entries().get(1), "完整保留显示名称、延迟和其他字段");
        check(filtered.actions().equals(original.actions()), "保留全部更新动作");
        check(InvisibilityPackets.filter(original, owner) == original, "本人保留自己的信息");
        check(InvisibilityPackets.filter(packet(hidden), stranger) == null, "不发送仅含隐身者的初始化和更新包");

        var remove = new ClientboundPlayerInfoRemovePacket(List.of(hidden, visible));
        var filteredRemove = (ClientboundPlayerInfoRemovePacket) InvisibilityPackets.filter(remove, stranger);
        check(filteredRemove.profileIds().equals(List.of(visible)), "真正断线时也不泄露隐身 UUID");
        check(remove.profileIds().size() == 2, "移除包原件保持不变");
        var ordinary = new ClientboundPlayerInfoRemovePacket(List.of(visible));
        @SuppressWarnings("null")
        var bundle = new ClientboundBundlePacket(List.of(packet(hidden), ordinary));
        var filteredBundle = (ClientboundBundlePacket) InvisibilityPackets.filter(bundle, stranger);
        var children = new ArrayList<Packet<?>>();
        filteredBundle.subPackets().forEach(children::add);
        check(children.equals(List.of(ordinary)), "Bundle 内也过滤且保持其他包顺序");
        check(InvisibilityPackets.filter(new ClientboundBundlePacket(List.of(packet(hidden))), stranger) == null,
                "不发送完全被过滤的 Bundle");

        check(InvisibilityManager.invisibleActor() == null, "调用上下文初始为空");
        InvisibilityManager.withActor(owner, () -> {
            check(InvisibilityManager.invisibleActor() == owner, "关联真实隐身调用者");
            InvisibilityManager.withActor(stranger, () -> {
                check(InvisibilityManager.invisibleActor() == null, "普通玩家操作不被上层隐身者误伤");
                return null;
            });
            check(InvisibilityManager.invisibleActor() == owner, "嵌套调用恢复原调用者");
            try {
                InvisibilityManager.withActor(stranger, () -> {
                    throw new IllegalStateException("test");
                });
            } catch (IllegalStateException expected) {
                checks++;
            }
            check(InvisibilityManager.invisibleActor() == owner, "异常也恢复原调用者");
            return null;
        });
        check(InvisibilityManager.invisibleActor() == null, "操作结束无上下文残留");
        InvisibilityManager.clear();
        check(!InvisibilityManager.isInvisible(hidden), "停服清空状态");
        check(InvisibilityPackets.filter(original, stranger) == original, "重连和显形后恢复正常信息");
        System.out.println("隐身状态与真实数据包回归通过：" + checks + " 项断言。");
        System.exit(0);
    }
}
