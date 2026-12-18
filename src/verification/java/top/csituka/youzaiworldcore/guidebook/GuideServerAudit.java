package top.csituka.youzaiworldcore.guidebook;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.csituka.youzaiworldcore.network.GuideBookPackets;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import java.net.*;
import java.nio.file.Files;
import java.util.*;

/** 在独立 Fabric 服务端执行生产指令、奖励和世界数据重载；测试世界与网络连接均隔离。 */
@SuppressWarnings("null")
public final class GuideServerAudit implements ModInitializer {
    private static final UUID FIRST = UUID.fromString("f9e4f920-3a26-4c01-9000-000000000001");
    private static final UUID SECOND = UUID.fromString("f9e4f920-3a26-4c01-9000-000000000002");
    private static int checks;
    @Override public void onInitialize() {
        GuideDefinitions.register(); GuideBookManager.initialize();
        PayloadTypeRegistry.serverboundPlay().register(GuideBookPackets.Action.ID, GuideBookPackets.Action.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GuideBookPackets.Snapshot.ID, GuideBookPackets.Snapshot.STREAM_CODEC);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> GuideBookCommand.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                if (System.getProperty("yzwc.guide.audit", "write").equals("write")) write(server); else reload(server);
                System.out.println("GUIDE SERVER AUDIT PASSED " + checks);
            } catch (Throwable error) { error.printStackTrace(); System.out.println("GUIDE SERVER AUDIT FAILED"); }
            finally {
                for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
                    server.getPlayerList().getPlayers().remove(player); server.getPlayerList().getPlayersByUUID().remove(player.getUUID());
                }
                server.halt(false);
            }
        });
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static int command(MinecraftServer server, String command) throws Exception {
        return server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
    }
    private static ServerPlayer player(MinecraftServer server) {
        GameProfile profile = new GameProfile(FIRST, "GuideAudit");
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, new TestConnection(), player, CommonListenerCookie.createInitial(profile, false));
        server.getPlayerList().getPlayers().add(player); server.getPlayerList().getPlayersByUUID().put(FIRST, player); return player;
    }
    private static void write(MinecraftServer server) throws Exception {
        check(GuideDefinitions.get().nodes.containsKey("audit:merge"), "原版数据包加载四节点测试网络");
        check(GuideDefinitions.get().nodes.keySet().stream().anyMatch(id -> id.startsWith("youzaiworldcore:vanilla/")), "正式原版路线通过真实资源重载加载");
        check(GuideDefinitions.get().nodes.keySet().stream().noneMatch(id -> id.startsWith("youzaiworldcore:create/")), "未安装目标模组时正确跳过对应路线");
        GuideBookManager.progress(FIRST); GuideBookManager.progress(SECOND);
        GuideBookManager.recordCriterion(FIRST, "audit:root", "ready");
        check(GuideBookManager.progress(FIRST).node("audit:root").completed(), "MCFUNCTION 接口提交条件并完成节点");
        ServerPlayer player = player(server);
        check(server.getCommands().getDispatcher().execute("yzwc guide_book", player.createCommandSourceStack()) == 1, "普通玩家可使用根指令");
        try {
            server.getCommands().getDispatcher().execute("yzwc guide_book reset all", player.createCommandSourceStack());
            throw new AssertionError("普通玩家不应能执行管理指令");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { check(true, "真实 Brigadier 拒绝普通玩家管理分支"); }
        command(server, "yzwc guide_book reset only " + FIRST);
        server.getFunctions().execute(server.getFunctions().get(net.minecraft.resources.Identifier.parse("audit:complete")).orElseThrow(), server.createCommandSourceStack());
        check(GuideBookManager.progress(FIRST).node("audit:root").completed() && player.totalExperience == 5, "原版 MCFUNCTION 实际提交条件并自动发放经验");
        check(command(server, "yzwc guide_book set all audit:merge true") == 2, "真实 Brigadier all 指令影响在线和离线玩家");
        check(List.of("root", "left", "right", "merge").stream().allMatch(id -> GuideBookManager.progress(FIRST).node("audit:" + id).completed()), "设为完成递归全部父节点");
        check(player.totalExperience == 20, "四节点自动发放原版经验");
        check(server.getAdvancements().get(net.minecraft.resources.Identifier.parse("audit:merge")) == null, "指引节点没有注册为原版进度");
        GuideBookManager.receive(player, new GuideBookPackets.Action("reset", ""));
        check(GuideBookManager.progress(FIRST).node("audit:merge").completed(), "客户端伪造管理请求不能修改进度");
        Thread.sleep(110);
        GuideBookManager.receive(player, new GuideBookPackets.Action("claim", "audit:root"));
        check(GuideBookManager.progress(FIRST).node("audit:root").rewards().manualClaimed(), "服务端登记手动领奖");
        check(bread(player) == 2, "手动发放物品");
        check(player.experienceLevel >= 1, "手动发放原版等级");
        check(player.getActiveEffects().size() == 1, "手动发放限时效果");
        Thread.sleep(110); GuideBookManager.receive(player, new GuideBookPackets.Action("claim", "audit:root"));
        check(bread(player) == 2, "重放领奖请求不重复发放");
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        Thread.sleep(110); GuideBookManager.receive(player, new GuideBookPackets.Action("claim", "audit:left"));
        check(!GuideBookManager.progress(FIRST).node("audit:left").rewards().manualClaimed(), "背包不足不消耗领奖资格");
        player.getInventory().setItem(0, ItemStack.EMPTY);
        Thread.sleep(110); GuideBookManager.receive(player, new GuideBookPackets.Action("claim", "audit:left"));
        check(bread(player) == 2 && GuideBookManager.progress(FIRST).node("audit:left").rewards().manualClaimed(), "腾出空间后正常领奖");
        var vanilla = server.getAdvancements().get(net.minecraft.resources.Identifier.parse("minecraft:story/root"));
        for (String criterion : vanilla.value().criteria().keySet()) player.getAdvancements().award(vanilla, criterion);
        check(player.getAdvancements().getOrStartProgress(vanilla).isDone(), "进度 Mixin 保留原版完成行为");
        command(server, "yzwc guide_book set only " + FIRST + " audit:left false");
        check(!GuideBookManager.progress(FIRST).node("audit:merge").completed(), "真实指令取消节点递归全部子节点");
        check(GuideBookManager.progress(SECOND).node("audit:merge").completed(), "only 不修改其他玩家");
        for (int i = 0; i < 40; i++) net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(server);
        check(!GuideBookManager.progress(FIRST).node("audit:left").completed(), "实际轮询不会利用未变化的旧持物覆盖取消指令");
        player.getInventory().setItem(0, new ItemStack(Items.BREAD, 1));
        for (int i = 0; i < 20; i++) net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(server);
        check(GuideBookManager.progress(FIRST).node("audit:left").completed(), "新的持物变化可以重新达成条件");
        command(server, "yzwc guide_book undo");
        check(GuideBookManager.progress(FIRST).node("audit:merge").completed(), "撤销恢复指令影响的玩家进度");
        check(command(server, "yzwc guide_book undo") == 0, "真实撤销指令只能执行一次");
        command(server, "yzwc guide_book set only " + FIRST + " audit:right false");
        player.inventoryMenu.getSlot(0).onQuickCraft(ItemStack.EMPTY, new ItemStack(Items.BREAD, 2));
        check(GuideBookManager.progress(FIRST).node("audit:right").completed(), "实际结果槽快捷合成回调记录指引条件");
        check(player.totalExperience == 20, "快捷合成重新完成仍不重复经验");
        command(server, "yzwc guide_book set only " + FIRST + " audit:left false");
        command(server, "yzwc guide_book set only " + FIRST + " audit:merge true");
        check(player.totalExperience == 20, "取消后重做不重复经验");
        command(server, "yzwc guide_book set reward only " + FIRST + " audit:left false");
        check(!GuideBookManager.progress(FIRST).node("audit:left").rewards().manualEnabled(), "真实奖励指令 false 禁止手动领取");
        command(server, "yzwc guide_book reset only " + FIRST);
        check(!GuideBookManager.progress(FIRST).node("audit:root").rewards().experienceIssued(), "reset 明确清除经验历史");
        command(server, "yzwc guide_book set only " + FIRST + " audit:merge true");
        check(player.totalExperience == 40, "reset 后重新完成可再次获得经验");
        check(!GuideBookManager.progress(FIRST).node("audit:left").rewards().manualEnabled(), "重置后仍尊重管理员的手动奖励禁用设置");
        command(server, "yzwc guide_book undo");
        check(!GuideBookManager.progress(FIRST).node("audit:root").completed(), "撤销上条完成指令恢复重置后的进度");
        check(GuideBookManager.progress(FIRST).node("audit:root").rewards().experienceIssued(), "撤销不退回或重复开放已经发放的经验");
        check(Files.isRegularFile(ModPaths.worldData(server, GlobalSettings.GUIDE_BOOK_MODULE).resolve(FIRST + ".json")), "实际写入世界 yzwc 模块目录");
    }
    private static void reload(MinecraftServer server) {
        check(!GuideBookManager.progress(FIRST).node("audit:root").completed(), "重启保留节点未完成状态");
        check(GuideBookManager.progress(FIRST).node("audit:root").rewards().experienceIssued(), "重启保留已发放经验历史");
        check(!GuideBookManager.progress(FIRST).node("audit:left").rewards().manualEnabled(), "重启保留手动奖励禁用状态");
        check(GuideBookManager.progress(SECOND).node("audit:merge").completed(), "重启读取离线玩家进度");
    }
    private static int bread(ServerPlayer player) {
        int count = 0; for (int i = 0; i < 36; i++) if (player.getInventory().getItem(i).is(Items.BREAD)) count += player.getInventory().getItem(i).getCount(); return count;
    }
    private static final class TestConnection extends Connection {
        TestConnection() { super(PacketFlow.SERVERBOUND); }
        @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}
        @Override public boolean isConnected() { return true; }
        @Override public void flushChannel() {}
        @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 12345); }
    }
}
