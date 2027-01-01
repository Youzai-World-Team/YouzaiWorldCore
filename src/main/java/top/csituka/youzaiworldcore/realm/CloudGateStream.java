package top.csituka.youzaiworldcore.realm;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.block.CloudGateBlock;
import top.csituka.youzaiworldcore.network.CloudGatePackets;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.util.LoadedChunks;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static top.csituka.youzaiworldcore.network.CloudGatePackets.COLUMN_ORDER;
import static top.csituka.youzaiworldcore.network.CloudGatePackets.RADIUS;
import static top.csituka.youzaiworldcore.network.CloudGatePackets.SIDE;

/** 按入口共享对面场景。服务端主线程分批读取已加载的列，旁观者只收到变化的版本。 */
@SuppressWarnings("null")
public final class CloudGateStream {
    private static final TicketType TICKET = new TicketType(140, TicketType.FLAG_LOADING | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);
    private static final Map<Entrance, CloudGateStream> STREAMS = new HashMap<>();
    private static final Map<ServerPlayer, Integer> REQUESTS = new HashMap<>();

    private record Entrance(ServerLevel level, BlockPos base) {}

    private static final class Viewer {
        final int token;
        final int[] sent = new int[COLUMN_ORDER.size()];
        int expires;
        boolean needsView = true;

        Viewer(int token) {
            this.token = token;
        }
    }

    private final Entrance source;
    private final ServerLevel target;
    private final Map<ServerPlayer, Viewer> viewers = new HashMap<>();
    private final byte[][] columns = new byte[COLUMN_ORDER.size()][];
    private final int[] versions = new int[COLUMN_ORDER.size()];
    private CloudGates.Destination destination;
    private ChunkPos center;
    private int bottom;
    private int cursor;
    private int nextCheck;

    private CloudGateStream(Entrance source, ServerLevel target) {
        this.source = source;
        this.target = target;
        // 先只申请配对所需的九个区块，不同步等待生成。
        target.getChunkSource().addTicketWithRadius(TICKET, ChunkPos.containing(source.base), 1);
    }

    /** 仅加载地形，预览不会让对面区块参与实体模拟。相邻门的共享票由原版自动回收。 */
    public static void registerTicket() {
        Registry.register(BuiltInRegistries.TICKET_TYPE,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "cloud_gate_view"), TICKET);
    }

    /** 服务端按刻续票和发送，离线、换维度或失去观看资格时丢弃缓存。 */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int now = server.getTickCount();
            if (now % 20 == 0) REQUESTS.clear();
            if (!STREAMS.isEmpty()) STREAMS.values().removeIf(stream -> !stream.tick(now));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            REQUESTS.remove(handler.getPlayer());
            STREAMS.values().forEach(stream -> stream.viewers.remove(handler.getPlayer()));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            REQUESTS.clear();
            STREAMS.clear();
        });
        DebugLogger.SERVER.debug("CloudGateStream", "已注册云渡门实景同步");
    }

    /** 接受本地门底坐标，拒绝越界、残缺、未加载和超额的订阅。 */
    public static void watch(ServerPlayer player, CloudGatePackets.Watch request) {
        if (REQUESTS.merge(player, 1, Integer::sum) > 12) return;
        var level = player.level();
        var key = new Entrance(level, request.source());
        var stream = STREAMS.get(key);
        var viewer = stream == null ? null : stream.viewers.get(player);
        if (!request.active()) {
            if (viewer != null && viewer.token == request.token()) stream.viewers.remove(player);
            return;
        }
        if (level.dimension() != Level.OVERWORLD && level.dimension() != YouzaiTravel.WORLD) return;
        if (!eligible(player, key) || !LoadedChunks.covers(level, key.base, key.base, 1)
                || !CloudGateBlock.complete(level, key.base)) return;
        if (viewer == null && STREAMS.values().stream().filter(s -> s.viewers.containsKey(player)).count()
                >= CloudGatePackets.MAX_VIEWS) return;
        var server = level.getServer();
        var target = level.dimension() == Level.OVERWORLD ? server.getLevel(YouzaiTravel.WORLD) : server.overworld();
        if (target == null || !target.getWorldBorder().isWithinBounds(key.base)) return;
        if (viewer == null || viewer.token != request.token()) {
            viewer = new Viewer(request.token());
            STREAMS.computeIfAbsent(key, k -> new CloudGateStream(k, target)).viewers.put(player, viewer);
        }
        viewer.expires = server.getTickCount() + 100;
    }

    private static boolean eligible(ServerPlayer player, Entrance source) {
        return player.level() == source.level && !player.hasDisconnected() && player.isAlive()
                && !player.isRemoved() && !player.isChangingDimension() && !AuthPlayerHelper.shouldBlockActions(player)
                && source.base.closerToCenterThan(player.position(), CloudGatePackets.DISTANCE)
                && source.level.getWorldBorder().isWithinBounds(source.base);
    }

    private boolean tick(int now) {
        viewers.entrySet().removeIf(e -> e.getValue().expires < now || !eligible(e.getKey(), source));
        if (viewers.isEmpty() || target.getServer().getLevel(target.dimension()) != target
                || !target.getWorldBorder().isWithinBounds(source.base)
                || !LoadedChunks.covers(source.level, source.base, source.base, 1)
                || !CloudGateBlock.complete(source.level, source.base)) return false;

        if (now >= nextCheck) {
            nextCheck = now + 40;
            var chunks = target.getChunkSource();
            var origin = ChunkPos.containing(source.base);
            chunks.addTicketWithRadius(TICKET, origin, 1);
            if (!LoadedChunks.covers(target, source.base, source.base, 15)) {
                nextCheck = now + 2;
                return true;
            }
            var exit = CloudGates.resolve(viewers.keySet().iterator().next(), target, source.base, false);
            if (exit == null) return false;
            if (!exit.equals(destination)) {
                destination = exit;
                center = ChunkPos.containing(exit.anchor());
                bottom = Math.max(target.getMinSectionY(), (exit.anchor().getY() >> 4) - RADIUS);
                cursor = 0;
                Arrays.fill(columns, null);
                viewers.values().forEach(viewer -> viewer.needsView = true);
            }
            chunks.addTicketWithRadius(TICKET, center, RADIUS);
        }
        if (destination == null) return true;
        // 首轮中心优先，之后轮询变化，复用每列的编码结果给同门所有观察者。
        int budget = cursor < COLUMN_ORDER.size() ? 5 : 2;
        for (int n = 0; n < budget; n++) refresh(COLUMN_ORDER.get(cursor++ % COLUMN_ORDER.size()));
        viewers.forEach((player, viewer) -> send(player, viewer, now));
        return true;
    }

    private ChunkPos position(int index) {
        return new ChunkPos(center.x() + index % SIDE - RADIUS, center.z() + index / SIDE - RADIUS);
    }

    private void refresh(int index) {
        var pos = position(index);
        var chunk = target.getChunkSource().getChunkNow(pos.x(), pos.z());
        if (chunk == null) return;
        int top = Math.min(target.getMaxSectionY(), (destination.anchor().getY() >> 4) + RADIUS);
        var bytes = encode(chunk, bottom, top);
        if (bytes.length <= CloudGatePackets.MAX_COLUMN_BYTES && !Arrays.equals(bytes, columns[index])) {
            columns[index] = bytes;
            versions[index]++;
        }
    }

    private void send(ServerPlayer player, Viewer viewer, int now) {
        if (viewer.needsView || now % 20 == 0) {
            var attrs = target.environmentAttributes();
            var pos = destination.anchor();
            ServerPlayNetworking.send(player, new CloudGatePackets.View(viewer.token, pos, destination.facing(),
                    attrs.getValue(EnvironmentAttributes.SKY_COLOR, pos), attrs.getValue(EnvironmentAttributes.FOG_COLOR, pos),
                    attrs.getValue(EnvironmentAttributes.SUN_ANGLE, pos), attrs.getValue(EnvironmentAttributes.MOON_PHASE, pos),
                    target.getRainLevel(1), attrs.getValue(EnvironmentAttributes.CLOUD_HEIGHT, pos)));
            viewer.needsView = false;
        }
        int count = 0;
        int bytes = 0;
        for (int i : COLUMN_ORDER) {
            if (columns[i] == null || viewer.sent[i] == versions[i]) continue;
            ServerPlayNetworking.send(player, new CloudGatePackets.Column(viewer.token, position(i), bottom, columns[i]));
            viewer.sent[i] = versions[i];
            bytes += columns[i].length;
            if (++count == 5 || bytes >= 256 * 1024) break;
        }
    }

    private static byte[] encode(LevelChunk chunk, int bottom, int top) {
        var light = chunk.getLevel().getLightEngine();
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeByte(top - bottom + 1);
            for (int y = bottom; y <= top; y++) {
                var pos = SectionPos.of(chunk.getPos(), y);
                chunk.getSection(chunk.getSectionIndexFromSectionY(y)).write(buf);
                writeLight(buf, light, LightLayer.SKY, pos);
                writeLight(buf, light, LightLayer.BLOCK, pos);
            }
            return ByteBufUtil.getBytes(buf);
        } finally {
            buf.release();
        }
    }

    private static void writeLight(FriendlyByteBuf buf, LevelLightEngine engine, LightLayer type, SectionPos pos) {
        var light = engine.getLayerListener(type);
        var data = light.getDataLayerData(pos);
        boolean inherit = type == LightLayer.SKY && data == null;
        if (inherit) {
            // 无独立天光数组时，沿用上方最近一个分节底面的光照。
            for (int y = pos.y() + 1; data == null && y < engine.getMaxLightSection(); y++) {
                data = light.getDataLayerData(SectionPos.of(pos.x(), y, pos.z()));
            }
        }
        if (data == null) {
            buf.writeByte(light.getLightValue(pos.origin()));
        } else if (data.isDefinitelyHomogenous()) {
            buf.writeByte(data.get(0, 0, 0));
        } else {
            buf.writeByte(16);
            if (inherit) {
                for (int i = 0; i < DataLayer.LAYER_COUNT; i++) buf.writeBytes(data.getData(), 0, DataLayer.LAYER_SIZE);
            } else {
                buf.writeBytes(data.getData());
            }
        }
    }
}
