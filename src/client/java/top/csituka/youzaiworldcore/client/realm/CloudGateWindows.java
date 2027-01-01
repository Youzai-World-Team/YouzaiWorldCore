package top.csituka.youzaiworldcore.client.realm;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import top.csituka.youzaiworldcore.block.CloudGateBlock;
import top.csituka.youzaiworldcore.network.CloudGatePackets;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 只在本地完整门进入视野时订阅实景。切换世界后，迟到的旧令牌不再匹配。 */
@SuppressWarnings("null")
public final class CloudGateWindows {
    static final RenderStateDataKey<List<Window>> FRAME = RenderStateDataKey.create(() -> "youzaiworldcore:cloud_gate");
    private static final Map<BlockPos, Subscription> ACTIVE = new HashMap<>();
    private static final List<BlockPos> NEARBY = new ArrayList<>();
    private static ClientLevel level;
    private static int sequence;
    private static int ticks;
    private static int nextScan;

    /** 单帧不可变输入，渲染阶段不再访问客户端世界。 */
    record Window(BlockPos source, Direction facing, CloudGatePackets.View view, GateRegion region, boolean visible) {}

    private static final class Subscription {
        final int token = ++sequence;
        int renew;
        int lastVisible;
        int received;
        CloudGatePackets.View view;
        GateRegion region;
    }

    private CloudGateWindows() {}

    /** 使用主渲染通道开始前的事件，离屏渲染与原版地形绘制不能嵌套。 */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != level) reset(client.level);
            ticks++;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(null));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> reset(null));
        LevelExtractionEvents.END_EXTRACTION.register(CloudGateWindows::extract);
        LevelRenderEvents.BEFORE_RENDER_PASS.register(GateRenderer::draw);
        DebugLogger.CLIENT.debug("CloudGateWindows", "已注册云渡门实景渲染");
    }

    private static void reset(ClientLevel next) {
        level = next;
        nextScan = ticks;
        NEARBY.clear();
        ACTIVE.clear();
        if (RenderSystem.isOnRenderThread()) GateRenderer.clear();
    }

    private static void extract(LevelExtractionContext context) {
        var state = (FabricRenderState) context.levelState();
        state.setData(FRAME, List.of());
        if (level != context.level() || level == null
                || (level.dimension() != Level.OVERWORLD && level.dimension() != YouzaiTravel.WORLD)) return;
        var camera = context.camera();
        if (ticks >= nextScan) {
            nextScan = ticks + 10;
            scan(camera);
        }
        if (NEARBY.isEmpty() && ACTIVE.isEmpty()) return;
        var windows = new ArrayList<Window>();
        ACTIVE.entrySet().removeIf(entry -> {
            var base = entry.getKey();
            var sub = entry.getValue();
            if (!base.closerToCenterThan(camera.position(), CloudGatePackets.DISTANCE)
                    || !CloudGateBlock.complete(level, base) || ticks - sub.lastVisible > 40) {
                ClientPlayNetworking.send(new CloudGatePackets.Watch(base, sub.token, false));
                return true;
            }
            return false;
        });
        for (var base : NEARBY) {
            boolean visible = camera.getCullFrustum().isVisible(new AABB(base).inflate(1, 0, 1).expandTowards(0, 3, 0));
            var sub = ACTIVE.get(base);
            if (visible && base.closerToCenterThan(camera.position(), CloudGatePackets.DISTANCE)
                    && (sub != null || CloudGateBlock.complete(level, base))) {
                if (sub == null && ACTIVE.size() < CloudGatePackets.MAX_VIEWS) {
                    sub = new Subscription();
                    ACTIVE.put(base, sub);
                }
                if (sub != null) {
                    sub.lastVisible = ticks;
                    if (ticks >= sub.renew) {
                        ClientPlayNetworking.send(new CloudGatePackets.Watch(base, sub.token, true));
                        sub.renew = ticks + 40;
                    }
                }
            }
            if (sub != null && sub.region != null && ticks - sub.received < 65) {
                windows.add(new Window(base, level.getBlockState(base).getValue(CloudGateBlock.FACING),
                        sub.view, sub.region, visible));
            }
        }
        state.setData(FRAME, List.copyOf(windows));
    }

    private static void scan(Camera camera) {
        NEARBY.clear();
        if (!ClientPlayNetworking.canSend(CloudGatePackets.Watch.ID)) return;
        var center = ChunkPos.containing(camera.blockPosition());
        int range = CloudGatePackets.DISTANCE / 16;
        for (int x = center.x() - range; x <= center.x() + range; x++) {
            for (int z = center.z() - range; z <= center.z() + range; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                chunk.findBlocks(CloudGateBlock::isAnchor, (pos, state) -> {
                    if (pos.closerToCenterThan(camera.position(), CloudGatePackets.DISTANCE)) NEARBY.add(pos.immutable());
                });
            }
        }
        NEARBY.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(camera.position())));
    }

    /** 服务端重新配对时，先撤下旧门后的世界，再等待新地形。 */
    public static void receive(CloudGatePackets.View view) {
        for (var sub : ACTIVE.values()) {
            if (sub.token != view.token() || !view.facing().getAxis().isHorizontal()) continue;
            if (sub.view == null || !sub.view.exit().equals(view.exit())) sub.region = null;
            sub.view = view;
            sub.received = ticks;
            return;
        }
    }

    /** 只解析有效订阅的邻近列，断线和切换世界后直接丢弃旧包。 */
    public static void receive(CloudGatePackets.Column column) {
        for (var sub : ACTIVE.values()) {
            if (sub.token != column.token() || sub.view == null || level == null) continue;
            var region = sub.region;
            if (region == null) region = new GateRegion(sub.view.exit(), column.bottom());
            if (region.bottom != column.bottom() || region.index(column.pos().x(), column.pos().z()) < 0) return;
            sub.region = region.with(column.pos(), column.decode(level.palettedContainerFactory()));
            return;
        }
    }
}
