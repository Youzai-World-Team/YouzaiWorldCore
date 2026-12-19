package top.csituka.youzaiworldcore.dimension;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import io.netty.buffer.ByteBufUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.ApiModuleSettings;
import top.csituka.youzaiworldcore.api.ApiServiceClient;
import top.csituka.youzaiworldcore.status.StatsManager;
import top.csituka.youzaiworldcore.mail.MailManager;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.dimensionalinventories.DimensionPoolSettings;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 真正的 Fabric 服务端验收：动态加载、绑定、种子、删除重置、单维度导入及重启恢复。 */
@SuppressWarnings({"null", "deprecation"})
public final class DimensionRuntimeAudit implements DedicatedServerModInitializer {
    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.SERVER.module("DimensionAudit");
    private static final BlockPos MARKER = new BlockPos(16, 6, 16);
    private static final UUID PIG = UUID.fromString("3687d57a-6235-4bfa-8500-c4ed98d712e5");
    private static int ticks;
    private static boolean waiting;
    @FunctionalInterface private interface Checked { void run() throws Exception; }

    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                String phase = System.getProperty("yzwc.dimension.audit", "create");
                switch (phase) {
                    case "create" -> create(server);
                    case "import" -> imports(server);
                    case "player" -> players(server);
                    case "restart" -> restart(server);
                    default -> throw new AssertionError(phase);
                }
                if (!waiting) passed(phase);
            } catch (Throwable error) { failed(error); }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!waiting || ++ticks < 20) return;
            if (!DimensionManager.get(server).manages(id("command_import")) && ticks < 120) return;
            waiting = false;
            try {
                var manager = DimensionManager.get(server);
                check(manager.level(id("without_entities")).getEntity(PIG) == null, "默认导入不保留实体");
                check(manager.level(id("with_entities")).getEntity(PIG) != null, "显式导入保留实体");
                check(manager.level(id("command_import")).getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "管理员异步导入命令");
                check(manager.level(id("command_import")).getEntity(PIG) == null, "异步指令默认不导入实体");
                passed("import");
            } catch (Throwable error) { failed(error); }
        });
    }

    private static void create(MinecraftServer server) throws Exception {
        var manager = DimensionManager.get(server);
        for (String[] pair : new String[][]{
                {"main", "minecraft:grass_flat"}, {"child", "youzaiworldcore:glass_flat"},
                {"end", "youzaiworldcore:water_flat"}, {"void", "youzaiworldcore:void"},
                {"noise", "minecraft:overworld"}, {"nether", "youzaiworldcore:nether"}, {"native_end", "youzaiworldcore:end"}})
            manager.create(id(pair[0]), Identifier.parse(pair[1]), pair[0].equals("main") ? "world_default" : "123456789");
        check(manager.level(id("main")).getSeed() == server.getWorldGenSettings().options().seed(), "主存档种子");
        var voidLevel = manager.level(id("void"));
        check(voidLevel.getBlockState(new BlockPos(0, 0, 0)).is(Blocks.BEDROCK), "虚空出生基岩");
        check(voidLevel.getBlockState(new BlockPos(1, 0, 0)).isAir(), "虚空不生成其他地形");
        check(manager.level(id("child")).getBlockState(new BlockPos(3, 0, 3)).is(Blocks.STAINED_GLASS.white()), "玻璃层绝对 Y=0");
        check(manager.level(id("end")).getBlockState(new BlockPos(10, 0, 10)).is(Blocks.BEDROCK), "水世界基岩");
        check(manager.level(id("end")).getBlockState(new BlockPos(10, 5, 10)).is(Blocks.WATER), "水世界水层");
        check(manager.level(id("native_end")).getDragonFight() == null, "不启动末影龙战斗");
        check(manager.definition(id("native_end")).exit != null, "末地模板默认出口");
        var noise = manager.level(id("noise"));
        check(noise.getSeed() == 123456789L, "独立种子");
        check(noise.getChunkSource().randomState().seed() == 123456789L, "原版地形随机状态使用独立种子");
        manager.create(id("text_seed"), Identifier.parse("youzaiworldcore:void"), "文字 seed");
        check(manager.level(id("text_seed")).getSeed() == WorldOptions.parseSeed("文字 seed").orElseThrow(), "原版文字种子");
        reject(() -> manager.create(id("main"), Identifier.parse("youzaiworldcore:void"), "0"), "重复 ID");
        reject(() -> manager.create(Identifier.parse("minecraft:overworld"), Identifier.parse("youzaiworldcore:void"), "0"), "原版维度保护");
        reject(() -> manager.delete(Identifier.parse("youzaiworldcore:login_hall")), "未接管登录大厅");
        reject(() -> DimensionManager.parseId("audit:../escape"), "目录穿越");

        var entry = new JsonObject(); entry.addProperty("name", "非法模板");
        var namespace = new JsonArray(); namespace.add("audit"); namespace.add("bad_template"); entry.add("namespace", namespace);
        var bad = new JsonObject(); bad.addProperty("type", "minecraft:overworld"); bad.add("generator", new JsonObject()); entry.add("context", bad);
        var templates = new JsonArray(); templates.add(entry);
        GlobalSettings.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE).set("template", templates);
        reject(() -> manager.create(id("bad"), id("bad_template"), "0"), "非法模板拦截");
        check(!Files.exists(ModPaths.dimensionStorage(server, id("bad"))), "非法模板不创建目录");
        GlobalSettings.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE).set("template", new JsonArray()); GlobalSettings.save();
        var dispatcher = server.getCommands().getDispatcher();
        var source = packetSource(server);
        check(dispatcher.execute("yzwc md create audit:command youzaiworldcore:void 8167424644189872915", source) == 1, "管理员创建命令及大种子聊天包");
        check(manager.manages(id("command")), "命令注册动态维度");
        check(dispatcher.execute("yzwc md set audit:command nick 指令名称", source) == 1, "显示名称命令");
        check(dispatcher.execute("yzwc md delete audit:command", source) == 1, "管理员删除命令");
        check(dispatcher.execute("yzwc md create short_id youzaiworldcore:void 0", source) == 0, "必须显式提供命名空间");
        inlineType(server, manager);

        String originalPool = DimensionPoolSettings.statePoolId(DimensionManager.key(id("child")));
        check(dispatcher.execute("yzwc md set audit:child as_nether audit:main", source) == 1, "下界绑定命令及聊天包");
        check(dispatcher.execute("yzwc md set audit:end as_end audit:main", source) == 1, "末地绑定命令及聊天包");
        check(dispatcher.execute("yzwc md list", source) == server.levelKeys().size(), "所有维度列表聊天包均可编码");
        check(originalPool.equals(DimensionPoolSettings.statePoolId(DimensionManager.key(id("child")))), "绑定不修改维度池");
        reject(() -> manager.bind(id("void"), id("main"), ManagedDimension.Kind.NETHER), "拒绝覆盖绑定");
        reject(() -> manager.bind(id("child"), id("void"), ManagedDimension.Kind.END), "子维度唯一父维度");
        reject(() -> manager.bind(id("main"), id("child"), ManagedDimension.Kind.END), "循环和多层绑定");
        reject(() -> manager.delete(id("main")), "删除前要求手动解绑");
        check(manager.definition(id("end")).exit.getY() == 6, "出口贴合水世界地形");
        portals(server, manager);
        ignition(server, manager);
        endPortalActivation(server, manager);

        var main = manager.level(id("main"));
        var player = new ServerPlayer(server, main, new GameProfile(UUID.randomUUID(), "DimensionAudit"), ClientInformation.createDefault());
        main.players().add(player);
        try {
            manager.nickname(id("main"), "测试主维度");
            reject(() -> manager.reset(id("main"), ""), "在线玩家拒绝重置");
            reject(() -> manager.unbind(id("main")), "在线玩家拒绝解绑");
            reject(() -> manager.delete(id("main")), "在线玩家拒绝删除");
        } finally { main.players().remove(player); }

        main.setBlock(MARKER, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
        main.setBlock(MARKER.east(), Blocks.CHEST.defaultBlockState(), 3);
        ((ChestBlockEntity) main.getBlockEntity(MARKER.east())).setItem(0, new ItemStack(Items.DIAMOND, 5));
        var pig = EntityTypes.PIG.create(main, EntitySpawnReason.COMMAND);
        pig.setUUID(PIG); pig.snapTo(16.5, 8, 16.5, 0, 0); check(main.addFreshEntity(pig), "测试实体生成");
        main.save(null, true, false); server.saveAllChunks(false, true, true);
        currentFixture(server);
        oldFixture(server);
        manager.level(id("child")).setBlock(MARKER, Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
        check(dispatcher.execute("yzwc md reset audit:main reason=原生重置验收", source) == 1, "重置命令及聊天包");
        check(!manager.level(id("main")).getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "重置清除区块");
        check(manager.level(id("main")).getEntity(PIG) == null, "重置清除实体");
        check(manager.definition(id("main")).nick.equals("测试主维度") && manager.definition(id("main")).nether.equals(id("child")), "重置保留名称和绑定");
        check(manager.level(id("child")).getBlockState(MARKER).is(Blocks.EMERALD_BLOCK), "重置只影响指定维度");
        check(dispatcher.execute("yzwc md unset audit:main", source) == 1, "解绑命令及聊天包");
        ignitionAt(manager.level(id("main")), new BlockPos(50, 10, 50), Direction.Axis.X, Items.FLINT_AND_STEEL, false);
        ignitionAt(manager.level(id("child")), new BlockPos(50, 10, 50), Direction.Axis.Z, Items.FIRE_CHARGE, false);
        check(manager.definition(id("child")).parent == null && manager.definition(id("end")).parent == null, "父维度一次解除所有绑定");
        manager.bind(id("child"), id("main"), ManagedDimension.Kind.NETHER);
        manager.unbind(id("child"));
        check(manager.definition(id("main")).nether == null, "子维度可主动解绑");
        manager.bind(id("child"), id("main"), ManagedDimension.Kind.NETHER);
        manager.bind(id("end"), id("main"), ManagedDimension.Kind.END);
        manager.delete(id("text_seed"));
        check(server.getLevel(DimensionManager.key(id("text_seed"))) == null && !Files.exists(ModPaths.dimensionStorage(server, id("text_seed"))), "运行时删除维度");
        var pearls = top.csituka.youzaiworldcore.item.preset.PresetItems.createPreset08(server.registryAccess());
        var contents = pearls.get(net.minecraft.core.component.DataComponents.CONTAINER);
        check(contents != null && contents.size() == 27 && contents.itemCopies().allMatch(stack -> stack.getCount() == Items.ENDER_PEARL.getDefaultMaxStackSize()),
                "珍珠预设遵循原版堆叠上限");
        var pearlBuffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        try {
            ItemStack.STREAM_CODEC.encode(pearlBuffer, pearls);
            check(ItemStack.STREAM_CODEC.decode(pearlBuffer).get(net.minecraft.core.component.DataComponents.CONTAINER)
                    .itemCopies().mapToInt(ItemStack::getCount).sum() == 27 * Items.ENDER_PEARL.getDefaultMaxStackSize(),
                    "珍珠预设物品网络编解码不丢失内容");
        } finally { pearlBuffer.release(); }
        offlineServices(server);
    }

    private static void portals(MinecraftServer server, DimensionManager manager) {
        var main = manager.level(id("main")); var child = manager.level(id("child")); var end = manager.level(id("end"));
        var entry = new BlockPos(80, 1, 40); var exit = new BlockPos(10, 1, 5);
        portal(main, entry); portal(child, exit);
        var entity = new ItemEntity(main, 80.5, 1.0, 40.5, new ItemStack(Items.DIAMOND));
        var nether = (NetherPortalBlock) Blocks.NETHER_PORTAL;
        var transition = nether.getPortalDestination(main, entity, entry);
        check(transition != null && transition.newLevel() == child && transition.position().x() < 30, "非下界模板按 8:1 传送非玩家实体");
        var returning = nether.getPortalDestination(child, new ItemEntity(child, 10.5, 1, 5.5, new ItemStack(Items.DIAMOND)), exit);
        check(returning != null && returning.newLevel() == main && returning.position().x() > 50, "下界返回父维度");
        var unbound = manager.level(id("void"));
        check(nether.getPortalDestination(unbound, new ItemEntity(unbound, 0, 1, 0, new ItemStack(Items.DIAMOND)), BlockPos.ZERO) == null, "未绑定下界禁止传送");
        var endPortal = (EndPortalBlock) Blocks.END_PORTAL;
        check(endPortal.getPortalDestination(unbound, entity, BlockPos.ZERO) == null, "未绑定末地禁止传送");
        check(endPortal.getPortalDestination(main, entity, BlockPos.ZERO).newLevel() == end, "自定义末地路由");
        var player = new ServerPlayer(server, end, new GameProfile(UUID.randomUUID(), "EndReturnAudit"), ClientInformation.createDefault());
        var spawn = new BlockPos(21, 10, 21);
        main.setBlock(spawn, Blocks.AIR.defaultBlockState(), 3); main.setBlock(spawn.above(), Blocks.AIR.defaultBlockState(), 3);
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(main.dimension(), spawn, 25, 0), true), false);
        var home = endPortal.getPortalDestination(end, player, manager.definition(id("end")).exit);
        check(home != null && home.newLevel() == main && Math.abs(home.position().x() - 21.5) < 0.01, "末地返回父维度有效重生点");
    }

    private static void portal(ServerLevel level, BlockPos pos) {
        for (int dx = -1; dx <= 2; dx++) for (int y = -1; y <= 3; y++)
            level.setBlock(pos.offset(dx, y, 0), dx == -1 || dx == 2 || y == -1 || y == 3
                    ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.NETHER_PORTAL.defaultBlockState(), 3);
    }

    /** 真正使用原版点火物品生成传送门，避免直接摆放门方块绕过点火检查。 */
    private static void ignition(MinecraftServer server, DimensionManager manager) {
        ignitionAt(manager.level(id("main")), new BlockPos(40, 10, 40), Direction.Axis.X, Items.FLINT_AND_STEEL, true);
        ignitionAt(manager.level(id("child")), new BlockPos(40, 10, 40), Direction.Axis.Z, Items.FIRE_CHARGE, true);
        ignitionAt(manager.level(id("void")), new BlockPos(40, 10, 40), Direction.Axis.X, Items.FLINT_AND_STEEL, false);
        ignitionAt(manager.level(id("end")), new BlockPos(40, 10, 40), Direction.Axis.Z, Items.FIRE_CHARGE, false);
        ignitionAt(server.overworld(), new BlockPos(40, 100, 40), Direction.Axis.X, Items.FLINT_AND_STEEL, true);
        ignitionAt(server.getLevel(net.minecraft.world.level.Level.NETHER), new BlockPos(40, 100, 40), Direction.Axis.Z, Items.FIRE_CHARGE, true);
        var level = manager.level(id("main"));
        var broken = new BlockPos(60, 10, 60);
        frame(level, broken, Direction.Axis.X);
        level.setBlock(broken.offset(-1, 1, 0), Blocks.AIR.defaultBlockState(), 3);
        light(level, broken, Items.FLINT_AND_STEEL);
        check(!level.getBlockState(broken).is(Blocks.NETHER_PORTAL), "损坏门框不能点亮");
    }

    private static void frame(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        for (int width = -1; width <= 2; width++) for (int height = -1; height <= 3; height++) {
            var block = axis == Direction.Axis.X ? pos.offset(width, height, 0) : pos.offset(0, height, width);
            level.setBlock(block, width == -1 || width == 2 || height == -1 || height == 3
                    ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static void ignitionAt(ServerLevel level, BlockPos pos, Direction.Axis axis,
            net.minecraft.world.item.Item item, boolean expected) {
        frame(level, pos, axis);
        // 门框内悬空处只因门框有效才能点火，检查 canBePlacedAt 的维度条件。
        check(BaseFireBlock.canBePlacedAt(level, pos.above(), axis == Direction.Axis.X ? Direction.NORTH : Direction.EAST)
                == expected, "悬空门框点火判定：" + level.dimension());
        light(level, pos, item);
        for (int width = 0; width < 2; width++) for (int height = 0; height < 3; height++) {
            var block = axis == Direction.Axis.X ? pos.offset(width, height, 0) : pos.offset(0, height, width);
            check(level.getBlockState(block).is(Blocks.NETHER_PORTAL) == expected,
                    "原版点火填充整面门框：" + level.dimension());
        }
    }

    private static void light(ServerLevel level, BlockPos pos, net.minecraft.world.item.Item item) {
        var stack = new ItemStack(item);
        var floor = pos.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false);
        var context = new UseOnContext(level, null, InteractionHand.MAIN_HAND, stack, hit) { };
        item.useOn(context);
    }

    /** 填入真实末影之眼激活门框，检查维度、缺眼、朝向和受管理末地的双向路由。 */
    private static void endPortalActivation(MinecraftServer server, DimensionManager manager) {
        var main = manager.level(id("main"));
        var end = manager.level(id("end"));
        var center = new BlockPos(96, 10, 64);
        activateEndPortal(main, center, true);
        var block = (EndPortalBlock) Blocks.END_PORTAL;
        var entering = block.getPortalDestination(main,
                new ItemEntity(main, 96.5, 10, 64.5, new ItemStack(Items.DIAMOND)), center);
        check(entering != null && entering.newLevel() == end, "末影之眼激活的门通往绑定的非末地模板");
        var exit = manager.definition(id("end")).exit;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            check(end.getBlockState(exit.offset(x, 0, z)).is(Blocks.END_PORTAL), "绑定自动生成完整 3×3 返回门面");
        }
        var returning = block.getPortalDestination(end,
                new ItemEntity(end, exit.getX(), exit.getY(), exit.getZ(), new ItemStack(Items.DIAMOND)), exit);
        check(returning != null && returning.newLevel() == main, "自动生成的末地出口返回父维度");
        activateEndPortal(main, center.offset(16, 0, 0), false);
        var unbound = manager.level(id("void"));
        activateEndPortal(unbound, center, true);
        check(block.getPortalDestination(unbound,
                new ItemEntity(unbound, 96.5, 10, 64.5, new ItemStack(Items.DIAMOND)), center) == null,
                "未绑定维度按原版激活门面，但不能传送");
        activateEndPortal(server.overworld(), center, true);
        check(block.getPortalDestination(server.overworld(),
                new ItemEntity(server.overworld(), 96.5, 10, 64.5, new ItemStack(Items.DIAMOND)), center).newLevel()
                == server.getLevel(net.minecraft.world.level.Level.END), "原版主世界仍通往原版末地");
        LOGGER.notice("末地门真实 12 眼激活、缺眼、朝向、自动出口及绑定路由检查通过");
    }

    private static void activateEndPortal(ServerLevel level, BlockPos center, boolean inward) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            level.setBlock(center.offset(x, 0, z), Blocks.AIR.defaultBlockState(), 3);
        var frames = new ArrayList<BlockPos>();
        for (int offset = -1; offset <= 1; offset++) {
            for (var facing : List.of(Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST)) {
                var pos = switch (facing) {
                    case SOUTH -> center.offset(offset, 0, -2);
                    case WEST -> center.offset(2, 0, offset);
                    case NORTH -> center.offset(offset, 0, 2);
                    case EAST -> center.offset(-2, 0, offset);
                    default -> throw new AssertionError(facing);
                };
                level.setBlock(pos, Blocks.END_PORTAL_FRAME.defaultBlockState()
                        .setValue(EndPortalFrameBlock.FACING, !inward && frames.isEmpty() ? facing.getOpposite() : facing)
                        .setValue(EndPortalFrameBlock.HAS_EYE, false), 3);
                frames.add(pos);
            }
        }
        var eyes = new ItemStack(Items.ENDER_EYE, 12);
        for (int index = 0; index < frames.size(); index++) {
            var pos = frames.get(index);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            var context = new UseOnContext(level, null, InteractionHand.MAIN_HAND, eyes, hit) { };
            Items.ENDER_EYE.useOn(context);
            check(level.getBlockState(pos).getValue(EndPortalFrameBlock.HAS_EYE), "原版物品将末影之眼填入门框");
            if (index < 11) check(!level.getBlockState(center).is(Blocks.END_PORTAL), "未填满 12 眼时不会激活末地门");
        }
        check(eyes.isEmpty(), "激活流程消耗 12 只末影之眼");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            check(level.getBlockState(center.offset(x, 0, z)).is(Blocks.END_PORTAL) == inward,
                    "正确朝向激活完整 3×3 门面，错误朝向不激活：" + level.dimension());
    }

    /** 捕获真实指令回复并走原版 system_chat 编解码，包含模组前缀与全部翻译参数。 */
    private static CommandSourceStack packetSource(MinecraftServer server) {
        return server.createCommandSourceStack().withSource(new CommandSource() {
            @Override public void sendSystemMessage(Component message) {
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
                try {
                    var packet = new ClientboundSystemChatPacket(message, false);
                    ClientboundSystemChatPacket.STREAM_CODEC.encode(buf, packet);
                    check(ClientboundSystemChatPacket.STREAM_CODEC.decode(buf).content().getString().equals(message.getString()),
                            "维度指令回复网络往返保留文字与完整种子");
                } finally { buf.release(); }
            }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        });
    }

    /** API 关闭时保留批次；模拟本机无密钥的失败，验证自动重试间隔而不访问网络。 */
    private static void offlineServices(MinecraftServer server) throws Exception {
        check(!ApiModuleSettings.isEnabled() && ApiModuleSettings.getServerKey().isEmpty(), "离线服务测试不访问网络");
        var enabled = ApiModuleSettings.class.getDeclaredField("enabled"); enabled.setAccessible(true);
        var pending = StatsManager.class.getDeclaredField("pendingMonthlyReset"); pending.setAccessible(true);
        var retry = StatsManager.class.getDeclaredField("monthlyResetRetryTicks"); retry.setAccessible(true);
        var flight = StatsManager.class.getDeclaredField("MONTHLY_RESET_UPLOAD_IN_FLIGHT"); flight.setAccessible(true);
        var busy = (java.util.concurrent.atomic.AtomicBoolean) flight.get(null);
        var method = StatsManager.class.getDeclaredMethod("checkMonthlyReset", MinecraftServer.class); method.setAccessible(true);
        var save = StatsManager.class.getDeclaredMethod("save", MinecraftServer.class); save.setAccessible(true);
        var constructor = pending.getType().getDeclaredConstructors()[0]; constructor.setAccessible(true);
        Object original = pending.get(null);
        int originalRetry = retry.getInt(null);
        var batch = constructor.newInstance("offline-audit", java.time.YearMonth.now().toString(), List.of(
                new ApiServiceClient.StatsUploadEntry(UUID.randomUUID(), "OfflineAudit", 1L, Map.of("play_time", 40L))));
        try {
            pending.set(null, batch); retry.setInt(null, 0);
            for (int tick = 0; tick < 2000; tick++) method.invoke(null, server);
            check(!busy.get() && retry.getInt(null) == 0 && pending.get(null) == batch, "API 关闭不启动上传或消耗批次");
            save.invoke(null, server);
            check(Files.readString(ModPaths.worldDataFile(server, GlobalSettings.STATUS_MODULE)).contains("offline-audit"), "待上传月度批次仍持久化");
            check(server.getCommands().getDispatcher().execute("yzwc status upload", packetSource(server)) == 0,
                    "关闭 API 时手动上传明确失败");
            MailManager.purgeOnServerStart(server); MailManager.purgeAsync(server);
            MailManager.refreshUnreadForOnline(server);
            var player = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), "OfflineMail"), ClientInformation.createDefault());
            MailManager.refreshUnread(player);
            enabled.setBoolean(null, true);
            method.invoke(null, server);
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
            while (busy.get() && System.nanoTime() < deadline) Thread.sleep(1);
            check(!busy.get() && retry.getInt(null) == 1200 && pending.get(null) == batch, "失败保留批次并设置一分钟重试间隔");
            for (int tick = 0; tick < 2000; tick++) method.invoke(null, server);
            check(!busy.get() && retry.getInt(null) == 1200 && pending.get(null) == batch, "等待期内不重复启动上传");
        } finally {
            enabled.setBoolean(null, false);
            pending.set(null, original); retry.setInt(null, originalRetry);
            save.invoke(null, server);
        }
    }

    private static void inlineType(MinecraftServer server, DimensionManager manager) throws Exception {
        var context = DimensionTemplates.all().get(Identifier.parse("minecraft:grass_flat")).context().deepCopy();
        context.add("type", DimensionType.DIRECT_CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), server.overworld().dimensionType()).getOrThrow());
        var entry = new JsonObject(); entry.addProperty("name", "内联维度类型"); entry.add("context", context);
        var namespace = new JsonArray(); namespace.add("audit"); namespace.add("inline_template"); entry.add("namespace", namespace);
        var templates = new JsonArray(); templates.add(entry);
        GlobalSettings.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE).set("template", templates); GlobalSettings.save();
        manager.create(id("inline"), id("inline_template"), "234");
        var level = manager.level(id("inline"));
        var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "InlineAudit"), ClientInformation.createDefault());
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        try {
            CommonPlayerSpawnInfo.STREAM_CODEC.encode(buf, player.createCommonSpawnInfo(level));
            var decoded = CommonPlayerSpawnInfo.STREAM_CODEC.decode(buf);
            check(decoded.dimension().equals(level.dimension()) && decoded.dimensionType().value().minY() == level.getMinY(), "内联类型原版重生包往返");
        } finally { buf.release(); }
        var normal = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        var original = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        try {
            var type = player.createCommonSpawnInfo(server.overworld()).dimensionType();
            DimensionType.STREAM_CODEC.encode(normal, type);
            ByteBufCodecs.holderRegistry(Registries.DIMENSION_TYPE).encode(original, type);
            check(ByteBufUtil.equals(normal, original), "注册类型保持原版协议");
        } finally { normal.release(); original.release(); }
    }

    private static void currentFixture(MinecraftServer server) throws Exception {
        Path source = ModPaths.dimensionImportRoot().resolve("current"); Files.createDirectories(source);
        Files.copy(server.getWorldPath(LevelResource.ROOT).resolve("level.dat"), source.resolve("level.dat"));
        Path metadata = source.resolve("data/yzwc/data/" + GlobalSettings.DIMENSION_MANAGEMENT_MODULE + "/data.json");
        Files.createDirectories(metadata.getParent()); Files.copy(ModPaths.worldDataFile(server, GlobalSettings.DIMENSION_MANAGEMENT_MODULE), metadata);
        DimensionFiles.copyTree(ModPaths.dimensionStorage(server, id("main")), source.resolve("dimensions/audit/main"));
    }

    private static void oldFixture(MinecraftServer server) throws Exception {
        Path source = ModPaths.dimensionImportRoot().resolve("old"); Files.createDirectories(source);
        var dimensions = new LinkedHashMap<net.minecraft.resources.ResourceKey<LevelStem>, LevelStem>();
        for (var key : List.of(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END))
            dimensions.put(key, server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(key));
        dimensions.put(LevelStem.OVERWORLD, DimensionTemplates.decode(server, DimensionManager.get(server).definition(id("main")).context));
        var generation = new WorldGenSettings(new WorldOptions(998877L, true, false), new WorldDimensions(dimensions));
        var data = new CompoundTag(); data.putInt("DataVersion", 4189); data.putString("LevelName", "旧存档升级验收");
        data.putInt("GameType", 0); data.putByte("Difficulty", (byte) 2); data.putBoolean("initialized", true);
        data.putInt("SpawnX", 0); data.putInt("SpawnY", 1); data.putInt("SpawnZ", 0);
        data.put("WorldGenSettings", WorldGenSettings.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, server.registryAccess()), generation).getOrThrow());
        var root = new CompoundTag(); root.put("Data", data); NbtIo.writeCompressed(root, source.resolve("level.dat"));
        DimensionFiles.copyTree(ModPaths.dimensionStorage(server, id("main")).resolve("region"), source.resolve("region"));
    }

    private static void imports(MinecraftServer server) throws Exception {
        var manager = DimensionManager.get(server);
        var dispatcher = server.getCommands().getDispatcher();
        var sourceSnapshot = digest(ModPaths.dimensionImportRoot());
        check(dispatcher.execute("yzwc backup list", server.createCommandSourceStack()) > 0, "新增模块前的全局备份仍可列出");
        check(dispatcher.execute("yzwc backup restore all", server.createCommandSourceStack()) == 1, "旧全局备份可还原，缺失维度模块时不覆盖当前配置");
        for (String name : List.of("without_entities", "with_entities")) {
            var target = id(name); manager.reserve(target);
            try (var prepared = DimensionImporter.prepare(server, "current", id("main"), target, name.equals("with_entities"))) {
                manager.importPrepared(target, prepared);
            } finally { manager.release(target); }
            check(manager.definition(target).parent == null && manager.definition(target).nether == null && manager.definition(target).end == null, "导入不复制绑定");
            var level = manager.level(target);
            check(level.getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "指定维度区块导入");
            check(((ChestBlockEntity) level.getBlockEntity(MARKER.east())).getItem(0).getCount() == 5, "不导入实体时仍保留箱子内容");
            level.getChunk(MARKER);
            server.getCommands().getDispatcher().execute("execute in " + target + " run forceload add 16 16", server.createCommandSourceStack());
        }
        var target = id("upgraded"); manager.reserve(target);
        try (var prepared = DimensionImporter.prepare(server, "old", Identifier.parse("minecraft:overworld"), target, false)) {
            manager.importPrepared(target, prepared);
        } finally { manager.release(target); }
        check(manager.level(target).getSeed() == 998877L && manager.level(target).getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "原版文件升级保留种子和区块");
        check(Files.exists(ModPaths.dimensionImportRoot().resolve("old/region")), "旧源存档保留原目录");
        reject(() -> manager.reserve(id("main")), "导入拒绝覆盖目标");
        reject(() -> DimensionImporter.prepare(server, "../escape", id("main"), id("escaped"), false), "导入目录穿越");
        check(sourceSnapshot.equals(digest(ModPaths.dimensionImportRoot())), "导入及原版升级不改变任何源文件内容");
        failedImports(server, manager);
        check(dispatcher.execute("yzwc md import current audit:main audit:command_import", server.createCommandSourceStack()) == 1, "异步导入命令解析");
        waiting = true;
    }

    /** 使用真实 ServerPlayer 和原版换维度流程，验证往返位置、网络包以及跨池背包。 */
    private static void players(MinecraftServer server) throws Exception {
        var manager = DimensionManager.get(server);
        var main = manager.level(id("main")); var child = manager.level(id("child")); var end = manager.level(id("end"));
        var entry = new BlockPos(80, 1, 40); var exit = new BlockPos(10, 1, 5);
        portal(main, entry); portal(child, exit);
        var endEntry = new BlockPos(96, 10, 64);
        activateEndPortal(main, endEntry, true);
        var profile = new GameProfile(UUID.randomUUID(), "ManagedPortalPlayer");
        var connection = new TestConnection();
        var player = new ServerPlayer(server, main, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        AuthPlayerHelper.setAuthenticated(player, true);
        server.getPlayerList().getPlayers().add(player); server.getPlayerList().getPlayersByUUID().put(player.getUUID(), player);
        main.addNewPlayer(player);
        try {
            try {
                server.getCommands().getDispatcher().execute("yzwc md create audit:unauthorized youzaiworldcore:void 0", player.createCommandSourceStack());
                throw new AssertionError("普通玩家执行了管理员命令");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { }
            player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
            player.snapTo(80.5, 1, 40.5, 0, 0);
            var nether = (NetherPortalBlock) Blocks.NETHER_PORTAL;
            travel(player, nether.getPortalDestination(main, player, entry), child);
            check(player.getX() < 30, "真实玩家进入任意模板下界仍使用 8:1");
            check(player.getInventory().getItem(0).isEmpty(), "进入其他池不携带父池背包");
            check(player.gameMode.getGameModeForPlayer() == GameType.CREATIVE, "绑定保持独立的目标池模式");
            manager.nickname(id("child"), "现场下界名称");
            reject(() -> manager.reset(id("child"), ""), "真实在线玩家拒绝重置");
            reject(() -> manager.delete(id("child")), "真实在线玩家拒绝删除");
            reject(() -> manager.unbind(id("main")), "父维度解绑检查在线子维度");
            reject(() -> manager.bind(id("child"), id("void"), ManagedDimension.Kind.END), "绑定检查在线子维度");
            player.getInventory().setItem(0, new ItemStack(Items.EMERALD, 7));
            player.snapTo(10.5, 1, 5.5, 0, 0);
            travel(player, nether.getPortalDestination(child, player, exit), main);
            check(player.getX() > 50 && player.getInventory().getItem(0).is(Items.DIAMOND)
                    && player.getInventory().getItem(0).getCount() == 3, "返回父池恢复背包和 8:1 位置");
            check(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "返回父池恢复游戏模式");
            var point = new BlockPos(21, 10, 21);
            main.setBlock(point, Blocks.AIR.defaultBlockState(), 3); main.setBlock(point.above(), Blocks.AIR.defaultBlockState(), 3);
            player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(main.dimension(), point, 25, 0), true), false);
            var endPortal = (EndPortalBlock) Blocks.END_PORTAL;
            travel(player, endPortal.getPortalDestination(main, player, endEntry), end);
            check(player.getInventory().getItem(0).is(Items.EMERALD) && player.getInventory().getItem(0).getCount() == 7,
                    "同一子维度池的下界和末地共享该池背包");
            travel(player, endPortal.getPortalDestination(end, player, manager.definition(id("end")).exit), main);
            check(Math.abs(player.getX() - 21.5) < 0.01, "真实末地返回父维度有效重生点");
            main.setBlock(point, Blocks.STONE.defaultBlockState(), 3);
            travel(player, endPortal.getPortalDestination(main, player, endEntry), end);
            travel(player, endPortal.getPortalDestination(end, player, manager.definition(id("end")).exit), main);
            check(player.blockPosition().distSqr(manager.definition(id("main")).spawn) < 1024,
                    "无效重生点回退父维度出生区");
            var inline = manager.level(id("inline"));
            travel(player, new TeleportTransition(inline, Vec3.atBottomCenterOf(manager.definition(id("inline")).spawn), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING), inline);
            travel(player, new TeleportTransition(main, Vec3.atBottomCenterOf(manager.definition(id("main")).spawn), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING), main);
            int respawns = 0;
            for (var packet : connection.packets) if (packet instanceof ClientboundRespawnPacket respawn) {
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
                try {
                    ClientboundRespawnPacket.STREAM_CODEC.encode(buf, respawn);
                    check(ClientboundRespawnPacket.STREAM_CODEC.decode(buf).commonPlayerSpawnInfo().dimension()
                            .equals(respawn.commonPlayerSpawnInfo().dimension()), "实际重生包序列化包括内联维度类型");
                } finally { buf.release(); }
                respawns++;
            }
            check(respawns >= 8, "所有真实玩家维度往返均发出原版重生包");
        } finally {
            var list = server.getPlayerList(); list.getPlayers().remove(player); list.getPlayersByUUID().remove(player.getUUID());
            player.level().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        }
    }

    private static void travel(ServerPlayer player, TeleportTransition transition, ServerLevel expected) {
        check(transition != null && player.teleport(transition) == player && player.level() == expected, "原版玩家换维度成功：" + expected.dimension());
        player.hasChangedDimension();
    }

    private static final class TestConnection extends Connection {
        final List<Packet<?>> packets = new ArrayList<>();
        TestConnection() { super(PacketFlow.SERVERBOUND); }
        @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) { packets.add(packet); }
        @Override public boolean isConnected() { return true; }
        @Override public void flushChannel() { }
        @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 12345); }
    }

    private static void failedImports(MinecraftServer server, DimensionManager manager) throws Exception {
        Path source = ModPaths.dimensionImportRoot().resolve("current");
        Path unknown = ModPaths.dimensionImportRoot().resolve("unknown-entity");
        DimensionFiles.copyTree(source, unknown);
        Path entities = unknown.resolve("dimensions/audit/main/entities");
        var pos = ChunkPos.containing(MARKER);
        try (var storage = new RegionFileStorage(new RegionStorageInfo("audit", DimensionManager.key(id("main")), "entities"), entities, false)) {
            var chunk = storage.read(pos); check(chunk != null, "实体导入测试数据存在");
            for (var entity : chunk.getListOrEmpty("Entities")) ((CompoundTag) entity).putString("id", "missing:uninstalled_entity");
            storage.write(pos, chunk); storage.flush();
        }
        expectFailedImport(server, manager, "unknown-entity", "unknown_entity_rejected", true);
        try (var ignored = DimensionImporter.prepare(server, "unknown-entity", id("main"), id("unknown_entity_discarded"), false)) {
            check(!Files.exists(ignored.directory().resolve("entities")), "不导入实体时无需源实体模组");
        }
        Path corrupt = ModPaths.dimensionImportRoot().resolve("corrupt-region");
        DimensionFiles.copyTree(source, corrupt);
        Path region = corrupt.resolve("dimensions/audit/main/region/r.0.0.mca");
        try (var channel = java.nio.channels.FileChannel.open(region, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            var header = ByteBuffer.allocate(4); channel.read(header, ((pos.x() & 31) + (pos.z() & 31) * 32) * 4L); header.flip();
            long offset = (header.getInt() >>> 8) * 4096L; check(offset >= 8192, "区块扇区存在");
            channel.write(ByteBuffer.wrap(new byte[]{0, 0, 0, 2, 3, 99}), offset);
        }
        expectFailedImport(server, manager, "corrupt-region", "corrupt_rejected", false);
        var target = id("reserved_collision"); manager.reserve(target);
        var destination = ModPaths.dimensionStorage(server, target);
        try (var prepared = DimensionImporter.prepare(server, "current", id("main"), target, false)) {
            Files.createDirectories(destination); Files.writeString(destination.resolve("keep.txt"), "existing data");
            reject(() -> manager.importPrepared(target, prepared), "导入期间目标目录被占用时拒绝覆盖");
            check(Files.readString(destination.resolve("keep.txt")).equals("existing data") && !manager.manages(target), "提交冲突保留既有文件");
        } finally { manager.release(target); DimensionFiles.deleteTree(destination); }
    }

    private static void expectFailedImport(MinecraftServer server, DimensionManager manager, String folder, String targetName, boolean entities) throws Exception {
        var target = id(targetName); var snapshot = digest(ModPaths.dimensionImportRoot().resolve(folder)); manager.reserve(target);
        try {
            try (var prepared = DimensionImporter.prepare(server, folder, id("main"), target, entities)) {
                throw new AssertionError("非法导入被接受：" + folder + "，暂存于 " + prepared.directory());
            } catch (IOException | IllegalArgumentException expected) { }
            check(!manager.manages(target) && !Files.exists(ModPaths.dimensionStorage(server, target)), "导入失败不产生目标维度");
            check(snapshot.equals(digest(ModPaths.dimensionImportRoot().resolve(folder))), "导入失败保留源文件逐字节内容");
        } finally { manager.release(target); }
    }

    private static Map<String, String> digest(Path root) throws Exception {
        var files = new TreeMap<String, String>();
        try (var paths = Files.walk(root)) {
            for (var file : paths.filter(Files::isRegularFile).toList()) {
                var hash = MessageDigest.getInstance("SHA-256");
                try (var input = Files.newInputStream(file)) {
                    var buffer = new byte[8192]; int read;
                    while ((read = input.read(buffer)) != -1) hash.update(buffer, 0, read);
                }
                files.put(root.relativize(file).toString(), java.util.HexFormat.of().formatHex(hash.digest()));
            }
        }
        return files;
    }

    private static void restart(MinecraftServer server) {
        var manager = DimensionManager.get(server);
        check(manager.level(id("noise")).getSeed() == 123456789L, "重启恢复独立种子");
        check(manager.definition(id("main")).nick.equals("测试主维度"), "重启恢复显示名称");
        check(manager.definition(id("main")).nether.equals(id("child")) && manager.definition(id("end")).parent.equals(id("main")), "重启恢复绑定");
        check(manager.level(id("without_entities")).getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "重启恢复导入区块");
        check(manager.level(id("command_import")).getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "旧全局备份还原后保留异步导入维度配置");
        check(manager.level(id("native_end")).getDragonFight() == null, "重启不启动龙战斗");
        check(!manager.manages(id("text_seed")), "删除后不重新注册");
    }

    private static Identifier id(String name) { return Identifier.fromNamespaceAndPath("audit", name); }
    private static void reject(Checked operation, String label) throws Exception {
        try { operation.run(); } catch (IllegalArgumentException error) { return; }
        throw new AssertionError("未拦截：" + label);
    }
    private static void check(boolean condition, String label) { if (!condition) throw new AssertionError(label); }
    private static void passed(String phase) { LOGGER.notice("DIMENSION AUDIT PASSED {}", phase); }
    private static void failed(Throwable error) { LOGGER.error("DIMENSION AUDIT FAILED", error); }
}
