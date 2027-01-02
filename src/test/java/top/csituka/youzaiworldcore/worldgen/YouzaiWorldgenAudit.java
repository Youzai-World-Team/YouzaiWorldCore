package top.csituka.youzaiworldcore.worldgen;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.item.ModCreativeModeTabs;
import top.csituka.youzaiworldcore.item.ModItems;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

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
                for (String name : List.of("sun_freighter", "twin_moon_airship", "canopy_lodge")) {
                    checkExploration(realm, name);
                }
                checkTemplates(realm);
                checkTrees(realm);
                checkCreativeTab(realm);
                checkFoundation(realm);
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

    private static void checkCreativeTab(ServerLevel level) {
        var tab = ModCreativeModeTabs.YOUZAI_WORLD;
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
        var groups = new HashMap<String, String>();
        check(ModCreativeModeTabs.getItemGroups().size() == 9, "创造物品栏分组数量错误");
        for (var group : ModCreativeModeTabs.getItemGroups()) {
            for (var item : group.itemIds()) {
                check(groups.put(item, group.groupName()) == null, "重复归类 " + item);
            }
        }
        var displayed = new HashSet<String>();
        for (var stack : tab.getDisplayItems()) {
            displayed.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        check(groups.keySet().equals(displayed), "分组与实际物品栏不一致");
        for (var key : BuiltInRegistries.ITEM.keySet()) {
            if (!key.getNamespace().equals(YouzaiworldCore.MOD_ID)) continue;
            var item = BuiltInRegistries.ITEM.getValue(key);
            if (item == ModItems.LOGO) continue;
            String group = groups.get(key.toString());
            check(group != null, "未收录 " + key);
            if (item instanceof BlockItem) check(group.equals("youzai_blocks"), "方块归类错误 " + key);
            if (item instanceof SpawnEggItem) check(group.equals("youzai_spawn_eggs"), "刷怪蛋归类错误 " + key);
            if (item == ModItems.CLOUD_COMPASS) check(group.equals("youzai_utilities"), "云渡罗盘归类错误");
            if (item.getDefaultInstance().has(DataComponents.FOOD)) {
                check(group.equals("youzai_food"), "食物归类错误 " + key);
            }
        }
        DebugLogger.SERVER.notice(MODULE, "创造栏九个分组覆盖 {} 种物品，含全部方块、食物与刷怪蛋", groups.size());
    }

    private static void checkTrees(ServerLevel level) {
        var base = new BlockPos(8, 270, 8);
        var features = level.registryAccess().lookupOrThrow(Registries.FEATURE);
        for (String name : List.of("mistpine", "jade", "apricot", "saffron", "cloud_peach", "jade_pear", "sun_orange", "dusk_plum")) {
            var tree = features.getOptional(id("youzai/" + name)).orElseThrow();
            int leaves = 0, decaying = 0;
            for (int seed = 0; seed < 128; seed++) {
                level.setBlock(base.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                check(tree.place(level, level.getChunkSource().getGenerator(), RandomSource.create(751L * seed), base),
                        "树木生成失败 " + name);
                for (var pos : BlockPos.betweenClosed(base.offset(-12, -1, -12), base.offset(12, 23, 12))) {
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    if (state.getBlock() instanceof LeavesBlock) {
                        leaves++;
                        if (state.getValue(LeavesBlock.DISTANCE) >= LeavesBlock.DECAY_DISTANCE
                                || state.getValue(LeavesBlock.PERSISTENT)) decaying++;
                    }
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
            check(leaves > 0 && decaying == 0, name + " 树叶距离或持久性异常 " + decaying);
            DebugLogger.SERVER.notice(MODULE, "{} 的 {} 片树叶均未达到腐烂距离", name, leaves);
        }
    }

    private static void checkFoundation(ServerLevel level) {
        var pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        for (String village : List.of("plains", "desert", "savanna", "snowy", "taiga")) {
            String path = "village/" + village + "/";
            var actual = pools.getOptional(Identifier.withDefaultNamespace(path + "town_centers")).orElseThrow();
            var source = pools.getOptional(id(path + "tp_anchor")).orElseThrow();
            check(actual.getTemplates().equals(source.getTemplates()), "村庄中心未替换 " + village);
        }
        var piece = pools.getOptional(id("the_end_teleport_anchor_ruins")).orElseThrow().getRandomTemplate(level.getRandom());
        var origin = new BlockPos(19, 290, 3);
        var box = piece.getBoundingBox(level.getStructureTemplateManager(), origin, Rotation.CLOCKWISE_90);
        for (var pos : BlockPos.betweenClosed(box.minX(), 290, box.minZ(), box.maxX(), 290, box.maxZ())) {
            if (pos.getX() != 14) level.setBlock(pos.below(pos.getX() - 9), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var chest = new BlockPos(13, 288, 5);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (int x : new int[]{0, 16}) {
            check(piece.place(level.getStructureTemplateManager(), level, level.structureManager(),
                    level.getChunkSource().getGenerator(), origin, origin, Rotation.CLOCKWISE_90,
                    new BoundingBox(x, level.getMinY(), 0, x + 15, level.getMaxY(), 15), level.getRandom(),
                    LiquidSettings.IGNORE_WATERLOGGING, false), "旋转锚点放置失败");
            if (x == 0) check(level.isEmptyBlock(origin.below()) && level.isEmptyBlock(origin), "地基越过区块边界");
        }
        check(level.getBlockEntity(chest) instanceof ChestBlockEntity && level.isEmptyBlock(chest.above()), "覆盖箱子");
        check(level.isEmptyBlock(new BlockPos(14, 289, 5)), "深坑上方出现断柱");
        for (int x : new int[]{11, 12, 15, 16, 19}) {
            for (int y = 290; y > 290 - (x - 9); y--) {
                check(level.getBlockState(new BlockPos(x, y, 5)).is(Blocks.END_STONE), "坡面地基断开 " + x + "/" + y);
            }
        }
        DebugLogger.SERVER.notice(MODULE, "五种村庄中心、跨区块旋转地基、深坑与箱子保护通过");
    }

    // 隔离世界上空依次放置真实拼图，避开地形，以免相邻岩壁掩盖模板自身的断开处。
    private static void checkTemplates(ServerLevel level) {
        var pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        var manager = level.getStructureTemplateManager();
        var origin = new BlockPos(-8, 287, -8);
        int count = 0;
        for (var poolId : pools.keySet()) {
            if (!poolId.getNamespace().equals(YouzaiworldCore.MOD_ID) || poolId.equals(id("cloud_genshin_ruins"))) continue;
            for (var entry : pools.getOptional(poolId).orElseThrow().getTemplates()) {
                var piece = entry.getFirst();
                var box = piece.getBoundingBox(manager, origin, Rotation.NONE);
                check(piece.place(manager, level, level.structureManager(), level.getChunkSource().getGenerator(),
                        origin, origin, Rotation.NONE, box, level.getRandom(), LiquidSettings.IGNORE_WATERLOGGING, false),
                        "模板放置失败 " + piece);
                checkConnections(level, box, piece.toString());
                count++;
            }
        }
        var gate = manager.get(id("cloud_gate/return_gate")).orElseThrow();
        var settings = new StructurePlaceSettings();
        check(gate.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS), "返程门放置失败");
        checkConnections(level, gate.getBoundingBox(settings, origin), "返程门");
        DebugLogger.SERVER.notice(MODULE, "{} 个拼图模板与返程门通过方块存活和接触面检查", count);
    }

    private static void checkConnections(ServerLevel level, BoundingBox box, String name) {
        var pending = new HashMap<BlockPos, BlockState>();
        var connected = new ArrayDeque<BlockPos>();
        var area = BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
        for (var pos : area) {
            var state = level.getBlockState(pos);
            if (state.isAir() || state.is(Blocks.WATER)) continue;
            check(state.canSurvive(level, pos), name + " 缺少支撑 " + pos);
            // 睡莲浮在水面，其支撑由原版存活条件确认。
            if (state.is(Blocks.LILY_PAD)) continue;
            if (pos.getY() == box.minY()) connected.add(pos.immutable());
            else pending.put(pos.immutable(), state);
        }
        check(!connected.isEmpty(), name + " 缺少底层");
        while (!connected.isEmpty()) {
            var pos = connected.remove();
            var shape = level.getBlockState(pos).getShape(level, pos);
            for (var direction : Direction.values()) {
                var next = pos.relative(direction);
                var other = pending.get(next);
                if (other == null) continue;
                // 灯笼的挂钩不在选框内，向下延伸时仍按真实悬挂状态判定。
                boolean hanging = direction == Direction.DOWN && other.getBlock() instanceof LanternBlock
                        && other.getValue(LanternBlock.HANGING);
                if (hanging || Shapes.joinIsNotEmpty(shape.getFaceShape(direction),
                        other.getShape(level, next).getFaceShape(direction.getOpposite()), BooleanOp.AND)) {
                    pending.remove(next);
                    connected.add(next);
                }
            }
        }
        if (!pending.isEmpty()) throw new AssertionError(name + " 存在悬空方块 " + pending.entrySet().iterator().next());
        for (var pos : area) {
            if (!level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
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

    private static BoundingBox locate(ServerLevel level, String name) {
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var target = structures.getOrThrow(ResourceKey.create(Registries.STRUCTURE, id("youzai/" + name)));
        var generator = level.getChunkSource().getGenerator();
        var found = generator.findNearestMapStructure(level, HolderSet.direct(target), BlockPos.ZERO, 64, false);
        check(found != null, "无法定位 " + name);
        var pos = found.getFirst();
        var start = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4).getStartForStructure(target.value());
        check(start != null && start.isValid(), "缺少结构起点 " + name);
        return start.getPieces().getFirst().getBoundingBox();
    }

    private static void checkExploration(ServerLevel level, String name) {
        var box = locate(level, name);
        boolean lodge = name.equals("canopy_lodge");
        if (!lodge) {
            check(box.minY() >= 246 && box.maxY() <= 285, "飞船高度异常 " + box);
            check(level.isEmptyBlock(box.getCenter().atY(box.minY() - 2)), "飞船下方出现地基");
        }
        int ladders = 0;
        int leaves = 0;
        for (var p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            var state = level.getBlockState(p);
            if (state.is(Blocks.LADDER)) {
                check(state.canSurvive(level, p), "梯子失去支撑 " + p);
                ladders++;
            }
            if (state.getBlock() instanceof LeavesBlock) {
                check(state.getValue(LeavesBlock.DISTANCE) < LeavesBlock.DECAY_DISTANCE, "树屋叶片脱落 " + p);
                leaves++;
            }
        }
        check(ladders == (lodge ? 12 : name.equals("sun_freighter") ? 4 : 6), "缺少梯子 " + name + " " + ladders);
        if (lodge) check(leaves > 800, "树屋缺少树冠");
        checkChests(level, name, box);
        DebugLogger.SERVER.notice(MODULE, "{} 中心 {}，{} 格梯子，两个战利品箱首次开箱通过", name, box.getCenter(), ladders);
    }

    private static void checkRuin(ServerLevel level, String name, String biome, Block decoration) {
        var box = locate(level, name);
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
        checkChests(level, name, box);
        check(hasDecoration(level, box, decoration), "遗迹附近缺少群系装饰 " + biome);
        DebugLogger.SERVER.notice(MODULE, "{} 中心 {}，{} 个入口接通洞穴，2 个宝箱", name, center, exits);
    }

    private static void checkChests(ServerLevel level, String name, BoundingBox box) {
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
