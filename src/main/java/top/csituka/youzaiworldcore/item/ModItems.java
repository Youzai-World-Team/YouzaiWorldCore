package top.csituka.youzaiworldcore.item;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.block.YouzaiBlocks;
import top.csituka.youzaiworldcore.entity.staff.ModStaffEntities;
import top.csituka.youzaiworldcore.entity.staff.TextStaffProjectile;
import top.csituka.youzaiworldcore.entity.youzai.ModYouzaiMobs;
import top.csituka.youzaiworldcore.item.tool.*;
import top.csituka.youzaiworldcore.util.DebugLogger;

import net.minecraft.world.entity.decoration.painting.PaintingVariant;

@SuppressWarnings("null")
public class ModItems {

    public static final TagKey<Item> REPAIRS_YZ_TOOL = TagKey.create(
            Registries.ITEM,
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "repairs_yz_tool")
    );

    public static final ToolMaterial YZ_TOOL_MATERIAL = new ToolMaterial(
            BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            1800,
            8.0F,
            1.5F,
            10,
            REPAIRS_YZ_TOOL
    );

    public static final Item RAW_YZ = register(
            "raw_yz",
            new Item.Properties()
    );

    public static final Item YZ_INGOT = register(
            "yz_ingot",
            new Item.Properties()
    );

    public static final Item YZ_NUGGET = register(
            "yz_nugget",
            new Item.Properties()
    );

    /** 由烈焰矿烧炼而成，用于制作烈焰法杖。 */
    public static final Item FLAME_INGOT = register(
            "flame_ingot",
            new Item.Properties()
    );

    /** 从悠哉世界的云层中采得，可直接合成云浮灯和云浮块。 */
    public static final Item YUNFU = register("yunfu", new Item.Properties());

    // ===== 陨石装备 =====
    private static final TagKey<Item> REPAIRS_METEORITE = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "repairs_meteorite_equipment"));
    private static final ToolMaterial METEORITE_TOOL = new ToolMaterial(
            BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1850, 8.5F, 3.5F, 12, REPAIRS_METEORITE);
    private static final ArmorMaterial METEORITE_ARMOR = new ArmorMaterial(
            35, ArmorMaterials.DIAMOND.defense(), 12, SoundEvents.ARMOR_EQUIP_NETHERITE,
            2.5F, 0.05F, REPAIRS_METEORITE, ResourceKey.create(EquipmentAssets.ROOT_ID,
                    Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "meteorite")));

    public static final Item METEORITE_INGOT = register("meteorite_ingot", new Item.Properties());
    public static final Item METEORITE_HELMET = register("meteorite_helmet",
            new Item.Properties().humanoidArmor(METEORITE_ARMOR, ArmorType.HELMET));
    public static final Item METEORITE_CHESTPLATE = register("meteorite_chestplate",
            new Item.Properties().humanoidArmor(METEORITE_ARMOR, ArmorType.CHESTPLATE));
    public static final Item METEORITE_LEGGINGS = register("meteorite_leggings",
            new Item.Properties().humanoidArmor(METEORITE_ARMOR, ArmorType.LEGGINGS));
    public static final Item METEORITE_BOOTS = register("meteorite_boots",
            new Item.Properties().humanoidArmor(METEORITE_ARMOR, ArmorType.BOOTS));
    public static final Item METEORITE_SWORD = register("meteorite_sword",
            new Item.Properties().sword(METEORITE_TOOL, 3.0F, -2.4F));
    public static final Item METEORITE_PICKAXE = register("meteorite_pickaxe",
            new Item.Properties().pickaxe(METEORITE_TOOL, 1.0F, -2.8F));
    public static final Item METEORITE_AXE = register("meteorite_axe",
            new Item.Properties().axe(METEORITE_TOOL, 5.0F, -3.0F));
    public static final Item METEORITE_SHOVEL = register("meteorite_shovel",
            new Item.Properties().shovel(METEORITE_TOOL, 1.5F, -3.0F));
    public static final Item METEORITE_HOE = register("meteorite_hoe",
            new Item.Properties().hoe(METEORITE_TOOL, -3.5F, 0.0F));

    /** 闪烁墨囊：使告示牌与大字牌文字按 20 tick 周期闪烁。 */
    public static final Item FLASHING_INK_SAC = registerFlashingInkSac(
            "glow_ink_sac",
            new Item.Properties()
    );

    public static final Item YZ_SHOVEL = registerShovel(
            "yz_shovel",
            YZ_TOOL_MATERIAL, 1.5F, -3.0F
    );

    public static final Item YZ_PICKAXE = registerPickaxe(
            "yz_pickaxe",
            YZ_TOOL_MATERIAL, 1.0F, -2.8F
    );

    public static final Item YZ_HOE = registerHoe(
            "yz_hoe",
            YZ_TOOL_MATERIAL, 0.0F, -3.0F
    );

    public static final Item YZ_SWORD = registerSword(
            "yz_sword",
            YZ_TOOL_MATERIAL, 7.5F, -2.4F
    );

    public static final Item YZ_AXE = registerAxe(
            "yz_axe",
            YZ_TOOL_MATERIAL, 10.5F, -3.0F
    );

    public static final Item HEART_OF_GUARDIANSHIP = registerHeartOfGuardianship(
            "heart_of_guardianship",
            new Item.Properties().stacksTo(99).rarity(Rarity.RARE)
    );

    public static final Item LOGO = registerLogo(
            "logo",
            new Item.Properties()
    );

    public static final Item VOID_STAFF = registerVoidStaff(
            "void_staff",
            new Item.Properties()
    );

    public static final Item FLAME_STAFF = registerFlameStaff(
            "flame_staff",
            new Item.Properties()
    );

    public static final Item SKY_STAR_STAFF = registerSkyStarStaff(
            "sky_star_staff",
            new Item.Properties()
    );

    public static final Item GAY_STAFF = registerTextStaff("gay_staff",
            ModStaffEntities.OUTFIT_TICKS, () -> ModStaffEntities.GAY_STAFF_PROJECTILE);

    public static final Item SIX_SEVEN_STAFF = registerTextStaff("67_staff",
            ModStaffEntities.GESTURE_TICKS, () -> ModStaffEntities.SIX_SEVEN_STAFF_PROJECTILE);

    public static final Item INVISIBLE_ITEM_FRAME = registerInvisibleItemFrame(
            "invisible_item_frame",
            new Item.Properties()
    );

    public static final Item INVISIBLE_GLOW_ITEM_FRAME = registerInvisibleGlowItemFrame(
            "invisible_glow_item_frame",
            new Item.Properties()
    );

    public static final Item TELEPORT_STONE = registerTeleportStone(
            "teleport_stone",
            new Item.Properties()
    );

    public static final Item WARP_SCROLL = registerWarpScroll(
            "warp_scroll",
            new Item.Properties()
    );

    public static final Item RETURN_SCROLL = registerReturnScroll(
            "return_scroll",
            new Item.Properties()
    );

    /** 通过云渡罗盘往返悠哉世界。 */
    public static final Item CLOUD_COMPASS = registerCloudCompass();

    /** 悠哉世界的鲜果，直接使用原版进食组件。 */
    public static final Item CLOUD_PEACH = registerFruit("cloud_peach", 5, 0.3F);
    public static final Item JADE_PEAR = registerFruit("jade_pear", 4, 0.5F);
    public static final Item SUN_ORANGE = registerFruit("sun_orange", 4, 0.4F);
    public static final Item DUSK_PLUM = registerFruit("dusk_plum", 3, 0.6F);
    public static final List<Item> YOUZAI_FRUITS = List.of(CLOUD_PEACH, JADE_PEAR, SUN_ORANGE, DUSK_PLUM);

    /** 野草采得的种子和成熟作物收获的谷粒分开注册，避免进食时误用留种。 */
    public static final Item STAR_MILLET_SEEDS = registerStarMilletSeeds();
    public static final Item STAR_MILLET = register("star_millet", new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.4F).build())
            .compostable(ContextIntProviders.COMPOSTABLE_MEDIUM));

    /** 原版刷怪蛋页和悠哉世界分组共用此顺序，先精灵，后夜行生物。 */
    public static final List<SpawnEggItem> YOUZAI_SPAWN_EGGS = List.of(
            registerSpawnEgg(ModYouzaiMobs.STARBELL_BUD),
            registerSpawnEgg(ModYouzaiMobs.PEARL_SNAIL),
            registerSpawnEgg(ModYouzaiMobs.CLOUD_RAY),
            registerSpawnEgg(ModYouzaiMobs.MASK_SENTINEL),
            registerSpawnEgg(ModYouzaiMobs.DUSK_BLOOM),
            registerSpawnEgg(ModYouzaiMobs.WICK_WRAITH));

    /**
     * 《云·原神》音乐唱片。
     * <p>
     * 26.2 起，原版 {@code MusicDiscItem} 子类被移除，唱片统一通过
     * {@code Item.Properties.jukeboxPlayable(ResourceKey&lt;JukeboxSong&gt;)} 注入。
     * {@code JukeboxSong} 本体由 datapack 提供（见
     * {@code data/youzaiworldcore/jukebox_song/cloud_genshin.json}），而其内部持有的
     * {@code Holder&lt;SoundEvent&gt;} 又依赖 {@code BuiltInRegistries.SOUND_EVENT}
     * 中已注册的 {@link top.csituka.youzaiworldcore.sound.ModSoundEvents#MUSIC_DISC_CLOUD_GENSHIN}。
     * </p>
     * <p>
     * 稀有度设为 {@link Rarity#EPIC}，按照《我的世界》原版唱片的标准为不可堆叠（{@code stacksTo(1)}）。
     * 物品名称读取 {@code item.youzaiworldcore.music_disc_cloud_genshin}，
     * hover 描述则由 JukeboxSong 的 description 提供，会读取
     * {@code item.youzaiworldcore.music_disc_cloud_genshin.desc}（在 datapack JSON 中显式覆盖）。
     * </p>
     */
    public static final Item MUSIC_DISC_CLOUD_GENSHIN = registerMusicDiscCloudGenshin(
            "music_disc_cloud_genshin",
            new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)
                    .jukeboxPlayable(
                            net.minecraft.resources.ResourceKey.create(
                                    net.minecraft.core.registries.Registries.JUKEBOX_SONG,
                                    Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "cloud_genshin")
                            )
                    )
    );

    public static final Item MEME_PAINTING_01 = registerMemePainting("meme_01");
    public static final Item MEME_PAINTING_02 = registerMemePainting("meme_02");
    public static final Item MEME_PAINTING_03 = registerMemePainting("meme_03");
    public static final Item MEME_PAINTING_04 = registerMemePainting("meme_04");
    public static final Item MEME_PAINTING_05 = registerMemePainting("meme_05");
    public static final Item MEME_PAINTING_06 = registerMemePainting("meme_06");
    public static final Item MEME_PAINTING_07 = registerMemePainting("meme_07");
    public static final Item MEME_PAINTING_08 = registerMemePainting("meme_08");
    public static final Item MEME_PAINTING_09 = registerMemePainting("meme_09");
    public static final Item MEME_PAINTING_10 = registerMemePainting("meme_10");
    public static final Item MEME_PAINTING_11 = registerMemePainting("meme_11");
    public static final Item MEME_PAINTING_12 = registerMemePainting("meme_12");

    // ── Genshin 主题物品 ──

    /**
     * 「原石」原材料——悠哉世界货币体系的基础资源之一，Epic 紫色稀有度，
     * 普通玩家无法在创造模式以外直接获得（仅创造模式 + 模组发放）。
     */
    public static final Item PRIMOGEM = registerPrimogem("primogem");

    /**
     * 「甜甜玛德琳」食物——效果等同原版熟鸡肉：
     * nutrition=6（恢复 6 点饥饿值）、saturation=0.6。
     */
    public static final Item SWEET_MADAME = registerSweetMadame("sweet_madame");

    private static Item registerStarMilletSeeds() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "star_millet_seeds"));
        return Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(YouzaiBlocks.STAR_MILLET_CROP,
                new Item.Properties().setId(key).useItemDescriptionPrefix().compostable(ContextIntProviders.COMPOSTABLE_LOW)));
    }

    private static Item registerFruit(String name, int nutrition, float saturation) {
        FoodProperties food = new FoodProperties.Builder()
                .nutrition(nutrition).saturationModifier(saturation).build();
        return register(name, new Item.Properties().food(food));
    }

    private static Item register(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new Item(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerFlashingInkSac(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new FlashingInkSacItem(settings.setId(itemKey));
        DebugLogger.bootstrap().debug("ModItems", "注册物品 {} (FlashingInkSac)", itemKey.identifier());
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerHeartOfGuardianship(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new HeartOfGuardianshipItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerShovel(String name, ToolMaterial material, float attackDamageBaseline, float attackSpeedBaseline) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new YzShovelItem(material, attackDamageBaseline, attackSpeedBaseline, new Item.Properties().setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerPickaxe(String name, ToolMaterial material, float attackDamageBaseline, float attackSpeedBaseline) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new YzPickaxeItem(material, attackDamageBaseline, attackSpeedBaseline, new Item.Properties().setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerHoe(String name, ToolMaterial material, float attackDamageBaseline, float attackSpeedBaseline) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new YzHoeItem(material, attackDamageBaseline, attackSpeedBaseline, new Item.Properties().setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerSword(String name, ToolMaterial material, float attackDamageBaseline, float attackSpeedBaseline) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new YzSwordItem(material, attackDamageBaseline, attackSpeedBaseline, new Item.Properties().setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerAxe(String name, ToolMaterial material, float attackDamageBaseline, float attackSpeedBaseline) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new YzAxeItem(material, attackDamageBaseline, attackSpeedBaseline, new Item.Properties().setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerVoidStaff(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new VoidStaffItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerLogo(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new LogoItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerFlameStaff(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new FlameStaffItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerSkyStarStaff(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new SkyStarStaffItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerTextStaff(String name, int durationTicks, Supplier<EntityType<TextStaffProjectile>> type) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new TextStaffItem(new Item.Properties().setId(itemKey), durationTicks, type);
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerInvisibleItemFrame(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new InvisibleItemFrameItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerInvisibleGlowItemFrame(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new InvisibleGlowItemFrameItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerTeleportStone(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new TeleportStoneItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerWarpScroll(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new WarpScrollItem(settings.setId(itemKey));
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    private static Item registerCloudCompass() {
        var key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "cloud_compass"));
        return Registry.register(BuiltInRegistries.ITEM, key, new CloudCompassItem(new Item.Properties().setId(key)));
    }

    private static SpawnEggItem registerSpawnEgg(EntityType<? extends Mob> type) {
        var key = ResourceKey.create(Registries.ITEM, EntityType.getKey(type).withSuffix("_spawn_egg"));
        var egg = new SpawnEggItem(new Item.Properties().spawnEgg(type).setId(key));
        return Registry.register(BuiltInRegistries.ITEM, key, egg);
    }

    private static Item registerReturnScroll(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new ReturnScrollItem(settings.setId(itemKey));
        DebugLogger.bootstrap().debug("ModItems", "注册物品 {} (ReturnScroll)", itemKey.identifier());
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    /**
     * 《云·原神》唱片的注册器——保持与原版唱片一致的「Items#registerItem」路径，
     * 使用最朴素的 {@link Item} 构造以让 {@code Item.Properties.jukeboxPlayable(...)}
     * 已经注入的 {@code JUKEBOX_PLAYABLE} 数据组件生效。
     */
    private static Item registerMusicDiscCloudGenshin(String name, Item.Properties settings) {
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new Item(settings.setId(itemKey));
        DebugLogger.bootstrap().debug("ModItems", "注册物品 {} (MusicDisc<CloudGenshin>, stacksTo=1, rarity=EPIC)", itemKey.identifier());
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    public static void initialize() {
    }

    // ===== Meme 画作注册帮助器 =====

    /**
     * 注册一张自定义 meme 画物品。
     * <p>
     * {@link MemePaintingItem} 构造器会自动将变体→物品映射存入
     * {@link MemePaintingItem#VARIANT_ITEM_MAP}，供 Mixin 使用。
     * </p>
     *
     * @param id 画作 ID（不含命名空间，如 {@code meme_01}）
     */
    private static Item registerMemePainting(String id) {
        ResourceKey<PaintingVariant> variantKey = ResourceKey.create(
                Registries.PAINTING_VARIANT,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, id));
        ResourceKey<Item> itemKey = ResourceKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, id));
        Item item = new MemePaintingItem(variantKey, new Item.Properties().setId(itemKey).rarity(Rarity.UNCOMMON));
        DebugLogger.bootstrap().debug("ModItems", "注册物品 {} (MemePainting)", itemKey.identifier());
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    /**
     * 「原石」注册：纯原材料物品，Epic 紫色稀有度，无功能属性。
     * <p>
     * 纹理文件应放在 {@code assets/youzaiworldcore/textures/item/primogem.png}，
     * 模型 JSON 已由 {@code items/primogem.json} + {@code models/item/primogem.json} 提供。
     * </p>
     */
    private static Item registerPrimogem(String name) {
        ResourceKey<Item> itemKey = ResourceKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        Item item = new Item(new Item.Properties().setId(itemKey).rarity(Rarity.EPIC));
        DebugLogger.bootstrap().debug("ModItems", "注册物品 {} (Primogem raw material, rarity=EPIC)", itemKey.identifier());
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    /**
     * 「甜甜玛德琳」注册：食物物品，营养与饱食度等同原版熟鸡肉
     * （nutrition=6, saturation=0.6）。
     * <p>
     * 通过 {@code Item.Properties.food(FoodProperties)} 注入 {@link FoodProperties}
     * 数据组件，无需自定义 Item 类。
     * </p>
     */
    private static Item registerSweetMadame(String name) {
        ResourceKey<Item> itemKey = ResourceKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name));
        FoodProperties food = new FoodProperties.Builder()
                .nutrition(6)
                .saturationModifier(0.6f)
                .build();
        Item item = new SweetMadameItem(new Item.Properties().setId(itemKey).rarity(Rarity.EPIC).food(food));
        DebugLogger.bootstrap().debug("ModItems", "注册物品 {} (SweetMadame food: nutrition=6, sat=0.6, rarity=EPIC)", itemKey.identifier());
        return Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }
}
