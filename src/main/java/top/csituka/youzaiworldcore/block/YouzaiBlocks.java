package top.csituka.youzaiworldcore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.sounds.AmbientLeavesBlockSoundPlayer;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.item.ModItems;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** 悠哉世界的地表、建筑材料、灯饰和可再生植被，按创造物品栏顺序注册。 */
@SuppressWarnings("null")
public final class YouzaiBlocks {
    private static final List<Block> BLOCKS = new ArrayList<>();
    /** 遗迹门面由结构模板放置，无物品形式。 */
    public static final CloudGateBlock CLOUD_GATE = ModBlocks.register("cloud_gate", CloudGateBlock::new,
            Properties.of().mapColor(MapColor.DIAMOND).noCollision().noOcclusion().noLootTable()
                    .strength(3.0F, 1200.0F).pushReaction(PushReaction.IMMOVEABLE).sound(SoundType.AMETHYST)
                    .lightLevel(state -> 13).emissiveRendering(state -> true), false);
    public static final Block HOMEWARD_STONE = add("homeward_stone", HomewardStoneBlock::new,
            stone(MapColor.DIAMOND).lightLevel(state -> 15).sound(SoundType.AMETHYST));
    /** 云块保留整格碰撞和顶面支撑，让天光穿过云层照到下方的植被。 */
    public static final Block CLOUD_BLOCK = add("cloud_block", p -> new TransparentBlock(p) {},
            Properties.of().mapColor(MapColor.SNOW).strength(0.4F).sound(SoundType.POWDER_SNOW).noOcclusion());
    /** 云浮矿石可用石镐采集，直接掉落云浮。 */
    public static final Block YUNFU_ORE = add("yunfu_ore", p -> new DropExperienceBlock(UniformInt.of(1, 3), p),
            stone(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.AMETHYST).lightLevel(state -> 5));
    /** 野生星粟草可用剪刀整株采集，普通采集获得种子。 */
    public static final Block WILD_STAR_MILLET;
    /** 耕地上的星粟由种子放置，沿用原版作物的八个生长阶段。 */
    public static final CropBlock STAR_MILLET_CROP = ModBlocks.register("star_millet_crop",
            p -> new CropBlock(p) {
                @Override
                protected ItemLike getBaseSeedId() {
                    // 方块对应的物品就是星粟种子，覆盖原版默认的小麦种子。
                    return this;
                }
            }, Properties.ofFullCopy(Blocks.WHEAT), false);

    private YouzaiBlocks() {}

    /** 首次加载时一次性注册所有方块及其物品。 */
    public static void initialize() {
        DebugLogger.bootstrap().debug("YouzaiBlocks", "悠哉世界已注册 {} 种方块", BLOCKS.size());
    }

    /** 返回有序的只读清单，供创造标签页使用。 */
    public static List<Block> all() {
        return List.copyOf(BLOCKS);
    }

    static {
        add("yunfu_block", Block::new, stone(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.AMETHYST));
        lamp("yunfu_lantern", MapColor.COLOR_LIGHT_BLUE);

        soil("jade_sod", MapColor.COLOR_LIGHT_GREEN);
        soil("apricot_sod", MapColor.COLOR_PINK);
        soil("mist_sod", MapColor.COLOR_LIGHT_BLUE);
        soil("sun_sod", MapColor.COLOR_YELLOW);
        soil("violet_sod", MapColor.COLOR_PURPLE);
        soil("cloud_sod", MapColor.SNOW);
        add("loam", Block::new, Properties.ofFullCopy(Blocks.DIRT));
        add("pearl_sand", Block::new, Properties.of().mapColor(MapColor.SAND).strength(0.5F).sound(SoundType.SAND));
        add("tide_clay", Block::new, Properties.ofFullCopy(Blocks.CLAY).mapColor(MapColor.COLOR_CYAN));

        masonry("cloudstone", MapColor.QUARTZ);
        masonry("inkstone", MapColor.DEEPSLATE);
        masonry("rose_shale", MapColor.TERRACOTTA_PINK);
        masonry("tidal_slate", MapColor.TERRACOTTA_CYAN);
        masonry("sky_chalk", MapColor.SNOW);
        masonry("ochre_stone", MapColor.TERRACOTTA_YELLOW);
        tiles("verdigris", MapColor.COLOR_CYAN);
        tiles("coral", MapColor.COLOR_RED);
        tiles("indigo", MapColor.COLOR_BLUE);
        lamp("moon_lantern", MapColor.COLOR_LIGHT_BLUE);
        lamp("honey_lantern", MapColor.GOLD);
        lamp("lotus_lantern", MapColor.COLOR_PINK);
        lamp("jade_lantern", MapColor.DIAMOND);

        tree("jade", MapColor.TERRACOTTA_CYAN, MapColor.COLOR_GREEN);
        tree("apricot", MapColor.TERRACOTTA_PINK, MapColor.COLOR_PINK);
        tree("saffron", MapColor.TERRACOTTA_ORANGE, MapColor.COLOR_YELLOW);
        tree("mistpine", MapColor.TERRACOTTA_BLUE, MapColor.COLOR_LIGHT_BLUE);
        fruitTree("cloud_peach", MapColor.COLOR_PINK, () -> ModItems.CLOUD_PEACH);
        fruitTree("jade_pear", MapColor.COLOR_LIGHT_GREEN, () -> ModItems.JADE_PEAR);
        fruitTree("sun_orange", MapColor.COLOR_ORANGE, () -> ModItems.SUN_ORANGE);
        fruitTree("dusk_plum", MapColor.COLOR_PURPLE, () -> ModItems.DUSK_PLUM);
        herb("starbell", MapColor.COLOR_LIGHT_BLUE, 6);
        herb("dawn_lily", MapColor.COLOR_PINK, 0);
        herb("golden_reed", MapColor.COLOR_YELLOW, 0);
        herb("moon_fern", MapColor.COLOR_CYAN, 4);
        herb("snowdrop", MapColor.SNOW, 0);
        herb("dusk_orchid", MapColor.COLOR_PURPLE, 7);
        herb("silk_grass", MapColor.COLOR_LIGHT_GREEN, 0);
        WILD_STAR_MILLET = herb("wild_star_millet", MapColor.COLOR_CYAN, 0);
        herb("sea_thistle", MapColor.COLOR_BLUE, 0);
        // 云藤从岩棚底部倒挂，只有藤尖发光。悬挂、断裂和骨粉续长沿用原版垂苔。
        add("cloud_vine", HangingMossBlock::new, Properties.ofFullCopy(Blocks.PALE_HANGING_MOSS)
                .mapColor(MapColor.DIAMOND).lightLevel(state -> state.getValue(HangingMossBlock.TIP) ? 8 : 0));
    }

    private static Block add(String name, Function<Properties, Block> factory, Properties properties) {
        Block block = ModBlocks.register(name, factory, properties, true);
        BLOCKS.add(block);
        return block;
    }

    private static void soil(String name, MapColor color) {
        add(name, Block::new, Properties.of().mapColor(color).strength(0.6F).sound(SoundType.GRASS));
    }

    private static Properties stone(MapColor color) {
        return Properties.of().mapColor(color).requiresCorrectToolForDrops().strength(1.6F, 6.0F);
    }

    private static void masonry(String name, MapColor color) {
        add(name, Block::new, stone(color));
        add(name + "_bricks", Block::new, stone(color));
        add(name + "_pillar", RotatedPillarBlock::new, stone(color));
        add("chiseled_" + name, Block::new, stone(color));
        add(name + "_brick_slab", SlabBlock::new, stone(color));
    }

    private static void tiles(String name, MapColor color) {
        add(name + "_tiles", Block::new, stone(color).sound(SoundType.DEEPSLATE_TILES));
        add(name + "_tile_slab", SlabBlock::new, stone(color).sound(SoundType.DEEPSLATE_TILES));
    }

    private static void lamp(String name, MapColor color) {
        add(name, Block::new, Properties.of().mapColor(color).strength(0.5F).sound(SoundType.GLASS)
                .lightLevel(state -> 14));
    }

    private static void tree(String name, MapColor wood, MapColor leaf) {
        add(name + "_log", RotatedPillarBlock::new, Properties.ofFullCopy(Blocks.OAK_LOG).mapColor(wood));
        add(name + "_planks", Block::new, Properties.ofFullCopy(Blocks.OAK_PLANKS).mapColor(wood));
        canopy(name, leaf);
    }

    // 果树沿用本地木材。采摘时再取物品，避免在实体类型注册前初始化含刷怪蛋的 ModItems。
    private static void fruitTree(String name, MapColor color, Supplier<Item> fruit) {
        Block leaves = canopy(name, color);
        ModBlocks.register("hanging_" + name, p -> new HangingFruitBlock(p, leaves, fruit),
                Properties.of().mapColor(color).noCollision().noOcclusion().instabreak().randomTicks()
                        .pushReaction(PushReaction.POPPED).sound(SoundType.SWEET_BERRY_BUSH), false);
    }

    private static Block canopy(String name, MapColor leaf) {
        var key = ResourceKey.create(Registries.FEATURE,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "youzai/" + name));
        var grower = new TreeGrower(key.identifier().toString(), WeightedList.of(key),
                WeightedList.of(), WeightedList.of(), key);
        Block leaves = add(name + "_leaves", p -> new LeavesBlock(AmbientLeavesBlockSoundPlayer.noAmbientSound(), p),
                Properties.ofFullCopy(Blocks.CHERRY_LEAVES).mapColor(leaf));
        add(name + "_sapling", p -> new SaplingBlock(grower, p) {},
                Properties.ofFullCopy(Blocks.OAK_SAPLING).mapColor(leaf));
        return leaves;
    }

    private static Block herb(String name, MapColor color, int light) {
        return add(name, MeadowPlant::new, Properties.of().mapColor(color).noCollision().instabreak()
                .sound(SoundType.GRASS).lightLevel(state -> light));
    }

    /** 生长基质及失去支撑时的掉落沿用原版植被规则。 */
    private static final class MeadowPlant extends VegetationBlock {
        private static final VoxelShape SHAPE = Block.column(10, 0, 13);

        private MeadowPlant(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }
    }
}
