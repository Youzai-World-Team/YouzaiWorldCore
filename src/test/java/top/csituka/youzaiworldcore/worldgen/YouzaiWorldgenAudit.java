package top.csituka.youzaiworldcore.worldgen;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 仅在隔离服务端注册，用固定种子检查真实区块和首次开箱。 */
@SuppressWarnings("null")
public final class YouzaiWorldgenAudit implements DedicatedServerModInitializer {
    private static final String MODULE = "YouzaiWorldgenAudit";

    /** 在原版维度及结构注册表就绪后验收，结束时关闭测试服。 */
    @Override
    public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                var realm = server.getLevel(YouzaiTravel.WORLD);
                check(realm != null, "缺少悠哉世界维度");
                checkSinkhole(realm);
                checkRuin(realm, "vine_cistern", "glowvine_grotto", BuiltInRegistries.BLOCK.getValue(id("moon_fern")));
                checkRuin(realm, "crystal_oratory", "rose_crystal_caves", Blocks.AMETHYST_CLUSTER);
                checkRuin(realm, "ember_forge", "inkstone_depths", Blocks.MAGMA_BLOCK);
                DebugLogger.SERVER.notice(MODULE, "悠哉世界地形验收通过");
            } catch (Throwable error) {
                DebugLogger.SERVER.exception(MODULE, "悠哉世界地形验收失败", error);
            } finally {
                server.halt(false);
            }
        });
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name);
    }

    private static void checkSinkhole(ServerLevel level) {
        var sinkholes = ResourceKey.create(Registries.BIOME, id("cloud_sinkholes"));
        var result = level.findClosestBiome3d(b -> b.is(sinkholes), new BlockPos(0, 80, 0), 1024, 12, 24);
        check(result != null, "无法定位落云天坑");
        var center = result.getFirst();
        var sky = ResourceKey.create(Registries.BIOME, id("drifting_isles"));
        check(level.getBiome(center.atY(180)).is(sky), "天坑侵入流云群岛");
        int openings = 0;
        for (var point : BlockPos.betweenClosed(center.offset(-16, 0, -16), center.offset(16, 0, 16))) {
            if (!level.getBiome(point).is(sinkholes)) continue;
            var pos = point.mutable();
            while (pos.getY() >= 0 && level.getBlockState(pos).isAir()) pos.move(Direction.DOWN);
            if (pos.getY() < 0) openings++;
        }
        check(openings > 16, "天坑没有贯通地面和洞厅");
        DebugLogger.SERVER.notice(MODULE, "天坑 {} 附近有 {} 列从 Y=80 直通 Y=0", center, openings);
    }

    private static void checkRuin(ServerLevel level, String name, String biome, Block decoration) {
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var target = structures.getOrThrow(ResourceKey.create(Registries.STRUCTURE, id("youzai/" + name)));
        var generator = level.getChunkSource().getGenerator();
        var found = generator.findNearestMapStructure(level, HolderSet.direct(target), BlockPos.ZERO, 64, false);
        check(found != null, "无法定位 " + name);
        var pos = found.getFirst();
        var start = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4).getStartForStructure(target.value());
        check(start != null && start.isValid(), "缺少结构起点 " + name);
        var box = start.getPieces().getFirst().getBoundingBox();
        var center = box.getCenter();
        var habitat = ResourceKey.create(Registries.BIOME, id(biome));
        check(box.maxY() < 0 && level.getBiome(center).is(habitat), "遗迹偏离地下群系 " + name);
        int exits = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            int span = side.getAxis() == Direction.Axis.X ? box.getXSpan() : box.getZSpan();
            var door = center.atY(box.minY() + 2).relative(side, span / 2);
            check(level.isEmptyBlock(door) && level.isEmptyBlock(door.above()), "入口被堵 " + door);
            var outside = door.relative(side);
            if (level.isEmptyBlock(outside) && level.isEmptyBlock(outside.above())) exits++;
        }
        check(exits > 0, "遗迹四面封闭 " + name);
        int chests = 0;
        for (var p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!level.getBlockState(p).is(Blocks.CHEST)) continue;
            check(level.isEmptyBlock(p.above()), "箱盖被挡 " + p);
            var chest = (ChestBlockEntity) level.getBlockEntity(p);
            check(chest.getLootTable() != null && chest.getLootTable().identifier().equals(id("chests/youzai/" + name)),
                    "战利品表错误 " + p);
            check(!chest.isEmpty(), "空箱 " + p);
            chests++;
        }
        check(chests == 2, "遗迹宝箱数量错误 " + name);
        check(hasDecoration(level, box, decoration), "遗迹附近缺少群系装饰 " + biome);
        DebugLogger.SERVER.notice(MODULE, "{} 中心 {}，{} 个入口接通洞穴，{} 个宝箱", name, center, exits, chests);
    }

    // 排除模板内部的花草、紫水晶和岩浆块，单独验证群系装饰生成。
    private static boolean hasDecoration(ServerLevel level, BoundingBox box, Block decoration) {
        var center = box.getCenter();
        var min = center.offset(-24, -10, -24);
        var max = center.offset(24, 10, 24);
        for (var pos : BlockPos.betweenClosed(min, max)) {
            if (!box.isInside(pos) && level.getBlockState(pos).is(decoration)) return true;
        }
        return false;
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
