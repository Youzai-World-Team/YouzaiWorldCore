package top.csituka.youzaiworldcore.dimension;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 使用实际暮色 JAR、Fabric Mixin 和临时服务端验收激活、往返、绑定限制及持久化。 */
@SuppressWarnings("null")
public final class TwilightDimensionRuntimeAudit implements DedicatedServerModInitializer {
    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.SERVER.module("TwilightDimensionAudit");
    private static final BlockPos PORTAL = new BlockPos(20, 10, 20);
    private static int checks;
    @FunctionalInterface private interface Checked { void run() throws Exception; }

    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                String phase = System.getProperty("yzwc.twilight.audit", "present");
                switch (phase) {
                    case "absent" -> absent(server);
                    case "present" -> present(server);
                    case "restart" -> restart(server);
                    default -> throw new AssertionError(phase);
                }
                LOGGER.notice("TWILIGHT AUDIT PASSED {}，{} 项断言", phase, checks);
            } catch (Throwable error) { LOGGER.error("TWILIGHT AUDIT FAILED", error); }
        });
    }

    private static void absent(MinecraftServer server) throws Exception {
        check(!FabricLoader.getInstance().isModLoaded("twilightforest"), "暮色缺失验证环境");
        var manager = DimensionManager.get(server);
        manager.create(id("main"), Identifier.parse("minecraft:grass_flat"), "0");
        manager.create(id("child"), Identifier.parse("youzaiworldcore:glass_flat"), "0");
        check(command(server, "yzwc md set audit:tf_child as_twilight_forest audit:tf_main") == 0,
                "未安装暮色时指令明确拒绝设置绑定");
        check(manager.definition(id("child")).parent == null && manager.definition(id("main")).twilightForest == null,
                "缺失模组不修改任何绑定");
        manager.bind(id("child"), id("main"), ManagedDimension.Kind.NETHER);
        check(manager.definition(id("main")).nether.equals(id("child")), "暮色缺失不影响原有下界绑定");
    }

    private static void present(MinecraftServer server) throws Exception {
        check(FabricLoader.getInstance().isModLoaded("twilightforest"), "使用真实暮色模组");
        var manager = DimensionManager.get(server);
        for (String name : List.of("main", "child", "unbound", "nether", "end"))
            manager.create(id(name), Identifier.parse(name.equals("main") ? "minecraft:grass_flat" : "youzaiworldcore:glass_flat"), "234");
        check(command(server, "yzwc md set audit:tf_child as_twilight_forest audit:tf_main") == 1, "新增管理员绑定命令");
        check(manager.definition(id("main")).twilightForest.equals(id("child"))
                && manager.definition(id("child")).kind == ManagedDimension.Kind.TWILIGHT_FOREST, "双向绑定状态");
        reject(() -> manager.bind(id("unbound"), id("main"), ManagedDimension.Kind.TWILIGHT_FOREST), "拒绝覆盖暮色绑定");
        reject(() -> manager.bind(id("child"), id("unbound"), ManagedDimension.Kind.END), "子维度不能重复绑定");
        reject(() -> manager.bind(id("main"), id("child"), ManagedDimension.Kind.NETHER), "拒绝循环及多层绑定");
        manager.bind(id("nether"), id("main"), ManagedDimension.Kind.NETHER);
        manager.bind(id("end"), id("main"), ManagedDimension.Kind.END);
        check(command(server, "yzwc md list") == server.levelKeys().size(), "列表包含三种绑定");
        var main = manager.level(id("main"));
        var child = manager.level(id("child"));
        var unbound = manager.level(id("unbound"));
        Block portal = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:twilight_portal"));
        check(portal != Blocks.AIR, "真实暮色传送门已注册");
        var type = Class.forName("twilightforest.block.TFPortalBlock");
        var create = type.getMethod("tryToCreatePortal", ServerLevel.class, BlockPos.class, ItemEntity.class,
                net.minecraft.world.entity.player.Player.class);
        var route = type.getMethod("getPortalDestination", ServerLevel.class, Entity.class, BlockPos.class);
        var cfg = Class.forName("twilightforest.config.TFConfig");
        var allow = cfg.getField("allowPortalsInOtherDimensions");
        boolean previousAllow = allow.getBoolean(null);
        String origin = (String) cfg.getField("originDimension").get(null);
        allow.setBoolean(null, false);
        var profile = new GameProfile(UUID.randomUUID(), "TwilightPortalAudit");
        var connection = new TestConnection();
        var player = new ServerPlayer(server, main, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        AuthPlayerHelper.setAuthenticated(player, true);
        server.getPlayerList().getPlayers().add(player); server.getPlayerList().getPlayersByUUID().put(player.getUUID(), player);
        main.addNewPlayer(player);
        try {
            player.setGameMode(GameType.CREATIVE);
            player.snapTo(20.5, 10, 20.5, 0, 0);
            pool(main, PORTAL);
            var catalyst = catalyst(main, PORTAL, Items.DIAMOND);
            catalyst.setThrower(player);
            check(main.addFreshEntity(catalyst), "真实激活材料实体加入世界");
            // 新建隔离维度尚无玩家区块票据，将检测区块交给原版实体管理器跟踪。
            var entities = ServerLevel.class.getDeclaredField("entityManager"); entities.setAccessible(true);
            var entityManager = (net.minecraft.world.level.entity.PersistentEntitySectionManager<?>) entities.get(main);
            entityManager.updateChunkStatus(net.minecraft.world.level.ChunkPos.containing(PORTAL),
                    net.minecraft.world.level.entity.Visibility.TRACKED);
            check(main.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4.0)).contains(catalyst),
                    "激活材料进入原版附近实体检测");
            var detect = Class.forName("twilightforest.events.ProgressionEvents").getDeclaredMethod(
                    "checkForPortalCreation", ServerPlayer.class, ServerLevel.class, float.class);
            detect.setAccessible(true);
            detect.invoke(null, player, main, 4.0f);
            check(main.getBlockState(PORTAL).is(portal) && catalyst.getItem().getCount() == 1,
                    "实际玩家检测在禁止其他维度开关下仍激活绑定水池并仅消耗一个材料");
            for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++)
                check(main.getBlockState(PORTAL.offset(x, 0, z)).is(portal), "暮色原生水池填充完整");
            pool(child, PORTAL);
            check((boolean) create.invoke(portal, child, PORTAL, catalyst(child, PORTAL, Items.DIAMOND), null),
                    "任意模板暮色子维度可创建返回水池");
            var scale = Class.forName("twilightforest.world.TFTeleporter").getDeclaredMethod("getHorizontalScale", ServerLevel.class);
            scale.setAccessible(true);
            check((double) scale.invoke(null, main) == 1.0 && (double) scale.invoke(null, child) == 1.0,
                    "备用建门使用绑定维度类型比例，不误用原版暮色比例");
            var entity = new ItemEntity(main, 20.5, 10, 20.5, new ItemStack(Items.EMERALD));
            check(((TeleportTransition) route.invoke(portal, main, entity, PORTAL)).newLevel() == child,
                    "非玩家实体进入自定义暮色子维度");
            check(((TeleportTransition) route.invoke(portal, child,
                    new ItemEntity(child, 20.5, 10, 20.5, new ItemStack(Items.EMERALD)), PORTAL)).newLevel() == main,
                    "非玩家实体返回父维度");
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
            travel(player, (TeleportTransition) route.invoke(portal, main, player, PORTAL), child);
            check(player.getInventory().getItem(0).isEmpty() && player.gameMode.getGameModeForPlayer() == GameType.CREATIVE,
                    "暮色往返仍切换独立维度池的背包与模式");
            reject(() -> manager.unbind(id("main")), "暮色子维度有玩家时拒绝父维度解绑");
            reject(() -> manager.reset(id("child"), ""), "在线暮色子维度拒绝重置");
            player.getInventory().setItem(0, new ItemStack(Items.EMERALD, 7));
            travel(player, (TeleportTransition) route.invoke(portal, child, player, PORTAL), main);
            check(player.getInventory().getItem(0).is(Items.DIAMOND) && player.getInventory().getItem(0).getCount() == 3
                    && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "返回父池恢复原背包和模式");
            check(connection.packets.stream().filter(packet -> packet instanceof ClientboundRespawnPacket).count() >= 2,
                    "真实玩家往返发出原版重生包");
            pool(unbound, PORTAL);
            var unused = catalyst(unbound, PORTAL, Items.DIAMOND);
            check(!(boolean) create.invoke(portal, unbound, PORTAL, unused, null) && unused.getItem().getCount() == 2,
                    "未绑定的受管理维度拒绝激活且不消耗材料");
            check(route.invoke(portal, unbound, new ItemEntity(unbound, 20.5, 10, 20.5, new ItemStack(Items.DIAMOND)), PORTAL) == null,
                    "未绑定受管理维度禁止暮色传送");
            check(cfg.getField("originDimension").get(null).equals(origin) && !allow.getBoolean(null),
                    "绑定不改写暮色全局原点与其他维度开关");
        } finally {
            allow.setBoolean(null, previousAllow);
            var list = server.getPlayerList(); list.getPlayers().remove(player); list.getPlayersByUUID().remove(player.getUUID());
            player.level().removePlayerImmediately(player, Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        }
        manager.unbind(id("main"));
        check(!manager.definition(id("main")).hasBindings() && manager.definition(id("child")).parent == null
                && manager.definition(id("nether")).parent == null && manager.definition(id("end")).parent == null,
                "父维度解绑一次清除三种子维度关系");
        check(route.invoke(portal, child, new ItemEntity(child, 20.5, 10, 20.5, new ItemStack(Items.DIAMOND)), PORTAL) == null,
                "解绑后原有暮色门失效");
        manager.bind(id("child"), id("main"), ManagedDimension.Kind.TWILIGHT_FOREST);
        manager.reset(id("child"), "暮色绑定验收");
        check(manager.definition(id("child")).kind == ManagedDimension.Kind.TWILIGHT_FOREST
                && manager.definition(id("main")).twilightForest.equals(id("child")), "重置保留暮色绑定");
        reject(() -> manager.delete(id("child")), "存在暮色绑定时拒绝删除");
    }

    private static void restart(MinecraftServer server) throws Exception {
        var manager = DimensionManager.get(server);
        check(manager.definition(id("main")).twilightForest.equals(id("child"))
                && manager.definition(id("child")).kind == ManagedDimension.Kind.TWILIGHT_FOREST
                && manager.definition(id("child")).parent.equals(id("main")), "重启恢复暮色绑定");
        check(TwilightDimensionPortals.hasDestination(manager.level(id("main")))
                && TwilightDimensionPortals.hasDestination(manager.level(id("child"))), "重启后两端可激活暮色传送门");
        var main = manager.level(id("main"));
        var child = manager.level(id("child"));
        var transition = TwilightDimensionPortals.destination(main,
                new ItemEntity(main, 20.5, 10, 20.5, new ItemStack(Items.DIAMOND)), PORTAL);
        check(transition != null && transition.newLevel() == child, "重启后首次进入无门目标仍能创建传送目的地");
        var landing = BlockPos.containing(transition.position());
        var portal = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:twilight_portal"));
        check(BlockPos.betweenClosedStream(landing.offset(-6, -4, -6), landing.offset(6, 4, 6))
                .filter(pos -> child.getBlockState(pos).is(portal)).count() >= 4, "原生暮色传送器自动生成完整返回水池");
        check(Math.abs(transition.position().x() - 20.5) < 64, "首次建门不误用原版暮色的固定比例");
    }

    private static void pool(ServerLevel level, BlockPos pos) {
        for (int x = -1; x <= 2; x++) for (int z = -1; z <= 2; z++) {
            var block = pos.offset(x, 0, z);
            level.setBlock(block.below(), Blocks.DIRT.defaultBlockState(), 3);
            boolean inside = x >= 0 && x < 2 && z >= 0 && z < 2;
            level.setBlock(block, inside ? Blocks.WATER.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 3);
            level.setBlock(block.above(), inside ? Blocks.AIR.defaultBlockState() : Blocks.DANDELION.defaultBlockState(), 3);
        }
    }

    private static ItemEntity catalyst(ServerLevel level, BlockPos pos, net.minecraft.world.item.Item item) {
        return new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, new ItemStack(item, 2));
    }

    private static void travel(ServerPlayer player, TeleportTransition transition, ServerLevel expected) {
        check(transition != null && transition.newLevel() == expected && player.teleport(transition) == player
                && player.level() == expected, "原版玩家暮色换维度成功");
        player.hasChangedDimension();
    }

    private static int command(MinecraftServer server, String command) throws Exception {
        return server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
    }
    private static Identifier id(String value) { return Identifier.parse("audit:tf_" + value); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void reject(Checked action, String message) throws Exception {
        try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException expected) { checks++; }
    }

    private static final class TestConnection extends Connection {
        final List<Packet<?>> packets = new ArrayList<>();
        TestConnection() { super(PacketFlow.SERVERBOUND); }
        @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) { packets.add(packet); }
        @Override public boolean isConnected() { return true; }
        @Override public void flushChannel() { }
        @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 12345); }
    }
}
