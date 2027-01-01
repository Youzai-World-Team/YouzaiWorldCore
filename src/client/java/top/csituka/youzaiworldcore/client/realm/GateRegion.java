package top.csituka.youzaiworldcore.client.realm;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import top.csituka.youzaiworldcore.block.YouzaiBlocks;
import top.csituka.youzaiworldcore.network.CloudGatePackets.Section;

import static top.csituka.youzaiworldcore.network.CloudGatePackets.RADIUS;
import static top.csituka.youzaiworldcore.network.CloudGatePackets.SIDE;

/** 门后区块的只读快照。每次收包仅替换一列，后台烘焙中的分节永不原地修改。 */
@SuppressWarnings("null")
final class GateRegion implements BlockAndTintGetter {
    final int minX;
    final int minZ;
    final int bottom;
    final Section[][] columns;

    GateRegion(BlockPos exit, int bottom) {
        this((exit.getX() >> 4) - RADIUS, (exit.getZ() >> 4) - RADIUS, bottom, new Section[SIDE * SIDE][]);
    }

    private GateRegion(int minX, int minZ, int bottom, Section[][] columns) {
        this.minX = minX;
        this.minZ = minZ;
        this.bottom = bottom;
        this.columns = columns;
    }

    GateRegion with(ChunkPos pos, Section[] column) {
        int index = index(pos.x(), pos.z());
        if (index < 0) return this;
        var snapshot = columns.clone();
        snapshot[index] = column;
        return new GateRegion(minX, minZ, bottom, snapshot);
    }

    int index(int chunkX, int chunkZ) {
        int x = chunkX - minX;
        int z = chunkZ - minZ;
        return x < 0 || x >= SIDE || z < 0 || z >= SIDE ? -1 : z * SIDE + x;
    }

    private Section section(BlockPos pos) {
        int i = index(pos.getX() >> 4, pos.getZ() >> 4);
        int y = (pos.getY() >> 4) - bottom;
        return i < 0 || columns[i] == null || y < 0 || y >= columns[i].length ? null : columns[i][y];
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        var section = section(pos);
        if (section == null) return Blocks.AIR.defaultBlockState();
        var state = section.blocks().getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        // 门框参与遮挡，门面本身不能再遮住对面的景物。
        return state.is(YouzaiBlocks.CLOUD_GATE) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        var section = section(pos);
        if (section == null) return -1;
        var biome = section.blocks().getNoiseBiome((pos.getX() & 15) >> 2, (pos.getY() & 15) >> 2, (pos.getZ() & 15) >> 2);
        return resolver.getColor(biome.value(), pos.getX(), pos.getZ());
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        var section = section(pos);
        if (section == null) return layer == LightLayer.SKY ? 15 : 0;
        return (layer == LightLayer.SKY ? section.sky() : section.block())
                .get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darkness) {
        return Math.max(getBrightness(LightLayer.BLOCK, pos), getBrightness(LightLayer.SKY, pos) - darkness);
    }

    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public CardinalLighting cardinalLighting() { return CardinalLighting.DEFAULT; }
    @Override public LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }
    @Override public int getMinY() { return bottom * 16; }
    @Override public int getHeight() {
        for (var column : columns) if (column != null) return column.length * 16;
        return 0;
    }
}
