package top.csituka.youzaiworldcore.client.realm;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.RenderShape;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static top.csituka.youzaiworldcore.network.CloudGatePackets.COLUMN_ORDER;
import static top.csituka.youzaiworldcore.network.CloudGatePackets.SIDE;

/** 门内地形缓存。用原版方块与流体模型在后台编译，显卡缓冲区只在渲染线程创建、替换和释放。 */
@SuppressWarnings("null")
final class GateTerrain implements AutoCloseable {
    private final Map<Integer, List<Mesh>> columns = new HashMap<>();
    private final Map<Integer, CompletableFuture<Batch>> pending = new HashMap<>();
    private final BitSet dirty = new BitSet();
    private final BlockStateModelSet models;
    private final FluidStateModelSet fluids;
    private final BlockColors colors;
    final BlockPos exit;
    private GateRegion previous;
    private long revealed = -1;

    record Mesh(ChunkSectionLayer layer, Vector3f offset, int indices, GpuBuffer buffer) {
        void close() { buffer.close(); }
    }

    GateTerrain(ModelManager manager, BlockColors colors, BlockPos exit) {
        this.exit = exit;
        models = manager.getBlockStateModelSet();
        fluids = manager.getFluidStateModelSet();
        this.colors = colors;
    }

    boolean matches(Minecraft client, BlockPos anchor) {
        return exit.equals(anchor) && client.getModelManager().getBlockStateModelSet() == models;
    }

    /** 相邻列会改变面剔除、流体高度和环境光遮蔽，收到更新时一起重算。 */
    private void changes(GateRegion region) {
        if (region == previous) return;
        for (int i = 0; i < COLUMN_ORDER.size(); i++) {
            if (region.columns[i] == null || previous != null && region.columns[i] == previous.columns[i]) continue;
            for (int z = Math.max(0, i / SIDE - 1); z <= Math.min(SIDE - 1, i / SIDE + 1); z++) {
                for (int x = Math.max(0, i % SIDE - 1); x <= Math.min(SIDE - 1, i % SIDE + 1); x++) {
                    int index = z * SIDE + x;
                    if (region.columns[index] != null) dirty.set(index);
                }
            }
        }
        previous = region;
    }

    float prepare(GateRegion region, long time, float partial) {
        changes(region);
        var tasks = pending.entrySet().iterator();
        while (tasks.hasNext()) {
            var task = tasks.next();
            if (!task.getValue().isDone()) continue;
            tasks.remove();
            try (var batch = task.getValue().join()) {
                var old = columns.put(task.getKey(), batch.upload());
                if (old != null) old.forEach(Mesh::close);
            }
        }
        for (int index : COLUMN_ORDER) {
            if (pending.size() >= 2) break;
            if (!dirty.get(index) || pending.containsKey(index)) continue;
            dirty.clear(index);
            pending.put(index, CompletableFuture.supplyAsync(() -> compile(region, index), Util.backgroundExecutor()));
        }
        if (revealed < 0) {
            for (int i = 0; i < 9; i++) if (!columns.containsKey(COLUMN_ORDER.get(i))) return 0;
            revealed = time;
        }
        return Math.clamp((time - revealed + partial) / 24, 0, 1);
    }

    /** 剔除出口背后以及雾外的分节，半透明层从远到近。 */
    List<Mesh> visible(Matrix4f projection, Vector3f eye) {
        var frustum = new FrustumIntersection(projection);
        var visible = new ArrayList<Mesh>();
        for (var meshes : columns.values()) {
            for (var mesh : meshes) {
                var p = mesh.offset;
                if (p.distanceSquared(-8, -8, -8) < 74 * 74
                        && frustum.testAab(p.x - 1, p.y - 1, p.z - 1, p.x + 17, p.y + 17, p.z + 17)) {
                    visible.add(mesh);
                }
            }
        }
        visible.sort(Comparator.comparing(Mesh::layer).thenComparingDouble(m -> {
            if (!m.layer.translucent()) return 0;
            return -m.offset.distanceSquared(eye.x - 8, eye.y - 8, eye.z - 8);
        }));
        return visible;
    }

    private Batch compile(GateRegion region, int index) {
        var batch = new Batch();
        var blocks = new ModelBlockRenderer(true, true, colors);
        var liquid = new FluidRenderer(fluids);
        BlockQuadOutput output = (x, y, z, quad, instance) ->
                batch.builder(quad.materialInfo().layer()).putBlockBakedQuad(x, y, z, quad, instance);
        int x = (region.minX + index % SIDE) * 16;
        int z = (region.minZ + index / SIDE) * 16;
        var column = region.columns[index];
        BlockModelLighter.enableCaching();
        try {
            for (int i = 0; i < column.length; i++) {
                if (column[i].blocks().hasOnlyAir()) continue;
                int y = (region.bottom + i) * 16;
                var min = new BlockPos(x, y, z);
                for (var pos : BlockPos.betweenClosed(min, min.offset(15, 15, 15))) {
                    var state = region.getBlockState(pos);
                    if (state.isAir()) continue;
                    var fluid = state.getFluidState();
                    if (!fluid.isEmpty()) liquid.tesselate(region, pos, batch::builder, state, fluid);
                    if (state.getRenderShape() == RenderShape.MODEL) {
                        blocks.tesselateBlock(output, pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15,
                                region, pos, state, models.get(state), state.getSeed(pos));
                    }
                }
                batch.finish(new Vector3f(x - exit.getX() - 0.5F, y - exit.getY() - 2, z - exit.getZ() - 0.5F));
            }
            return batch;
        } catch (Throwable error) {
            batch.close();
            throw error;
        } finally {
            BlockModelLighter.clearCache();
        }
    }

    /** 同一列分节共享原生内存；门被提前关闭也会等后台写完后再释放。 */
    private static final class Batch implements AutoCloseable {
        private record Part(ChunkSectionLayer layer, Vector3f offset, MeshData data) {}
        private final List<Part> parts = new ArrayList<>();
        private final EnumMap<ChunkSectionLayer, ByteBufferBuilder> storage = new EnumMap<>(ChunkSectionLayer.class);
        private final EnumMap<ChunkSectionLayer, BufferBuilder> builders = new EnumMap<>(ChunkSectionLayer.class);

        BufferBuilder builder(ChunkSectionLayer layer) {
            return builders.computeIfAbsent(layer, key -> new BufferBuilder(
                    storage.computeIfAbsent(key, ignored -> new ByteBufferBuilder(65536)), PrimitiveTopology.QUADS,
                    DefaultVertexFormat.BLOCK));
        }

        void finish(Vector3f offset) {
            builders.forEach((layer, builder) -> {
                var mesh = builder.build();
                if (mesh != null) parts.add(new Part(layer, offset, mesh));
            });
            builders.clear();
        }

        List<Mesh> upload() {
            var meshes = new ArrayList<Mesh>();
            try {
                for (var part : parts) {
                    var buffer = RenderSystem.getDevice().createBuffer(() -> "云渡门地形", GpuBuffer.USAGE_VERTEX,
                            part.data.vertexBuffer());
                    meshes.add(new Mesh(part.layer, part.offset, part.data.drawState().indexCount(), buffer));
                }
                return meshes;
            } catch (Throwable error) {
                meshes.forEach(Mesh::close);
                throw error;
            }
        }

        @Override public void close() {
            parts.forEach(part -> part.data.close());
            storage.values().forEach(ByteBufferBuilder::close);
        }
    }

    @Override public void close() {
        pending.values().forEach(task -> task.thenAccept(Batch::close));
        pending.clear();
        columns.values().forEach(meshes -> meshes.forEach(Mesh::close));
        columns.clear();
    }
}
