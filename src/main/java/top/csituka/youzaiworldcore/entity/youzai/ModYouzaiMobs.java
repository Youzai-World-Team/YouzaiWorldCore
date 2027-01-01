package top.csituka.youzaiworldcore.entity.youzai;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 悠哉世界的原生生物。类型、默认属性和生成规则在两端的注册表冻结前一同登记。 */
@SuppressWarnings("null")
public final class ModYouzaiMobs {
    private static final TagKey<Block> HABITAT = TagKey.create(Registries.BLOCK, id("youzai_habitat"));

    public static final EntityType<YouzaiSpirit.StarbellBud> STARBELL_BUD = register("starbell_bud",
            YouzaiSpirit.StarbellBud::new, MobCategory.CREATURE, 0.65F, 1, 0.58F,
            () -> spirit(10, 0.24), ModYouzaiMobs::sunlit);
    public static final EntityType<YouzaiSpirit.PearlSnail> PEARL_SNAIL = register("pearl_snail",
            YouzaiSpirit.PearlSnail::new, MobCategory.CREATURE, 0.88F, 0.81F, 0.48F,
            () -> spirit(18, 0.13).add(Attributes.ARMOR, 8), ModYouzaiMobs::sunlit);
    public static final EntityType<YouzaiSpirit.CloudRay> CLOUD_RAY = register("cloud_ray",
            YouzaiSpirit.CloudRay::new, MobCategory.CREATURE, 1.12F, 0.66F, 0.33F,
            () -> spirit(14, 0.2).add(Attributes.FLYING_SPEED, 0.32), ModYouzaiMobs::sunlit);

    public static final EntityType<YouzaiShade.MaskSentinel> MASK_SENTINEL = register("mask_sentinel",
            YouzaiShade.MaskSentinel::new, MobCategory.MONSTER, 0.96F, 1.86F, 1.4F,
            () -> shade(32, 0.22, 6).add(Attributes.ARMOR, 6).add(Attributes.KNOCKBACK_RESISTANCE, 0.65)
                    .add(Attributes.ATTACK_KNOCKBACK, 1.2), ModYouzaiMobs::dark);
    public static final EntityType<YouzaiShade.DuskBloom> DUSK_BLOOM = register("dusk_bloom",
            YouzaiShade.DuskBloom::new, MobCategory.MONSTER, 0.86F, 1.45F, 1.02F,
            () -> shade(18, 0.18, 3), ModYouzaiMobs::dark);
    public static final EntityType<YouzaiShade.WickWraith> WICK_WRAITH = register("wick_wraith",
            YouzaiShade.WickWraith::new, MobCategory.MONSTER, 0.66F, 1.16F, 0.72F,
            () -> shade(14, 0.24, 3).add(Attributes.FLYING_SPEED, 0.34), ModYouzaiMobs::dark);

    private ModYouzaiMobs() {}

    /** 仅在公共初始化时调用，专用服务器和内置服务器使用同一组类型。 */
    public static void initialize() {
        DebugLogger.bootstrap().debug("ModYouzaiMobs", "已注册悠哉世界的三种精灵和三种夜行生物");
    }

    static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, name);
    }

    private static <T extends Mob> EntityType<T> register(String name, EntityType.EntityFactory<T> factory,
            MobCategory category, float width, float height, float eye, Supplier<AttributeSupplier.Builder> attributes,
            SpawnPlacements.SpawnPredicate<T> test) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(name));
        var builder = FabricEntityType.Builder.createMob(factory, category, mob -> mob.defaultAttributes(attributes)
                .spawnPlacement(SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, test));
        // 刷怪蛋和发射器直接检查实体类型，不经过自然生成判定。
        if (category == MobCategory.MONSTER) {
            builder.notInPeaceful();
        }
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
                builder.sized(width, height).eyeHeight(eye).clientTrackingRange(8).build(key));
    }

    private static AttributeSupplier.Builder spirit(double health, double speed) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.TEMPT_RANGE, 10);
    }

    private static AttributeSupplier.Builder shade(double health, double speed, double damage) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.FOLLOW_RANGE, 22);
    }

    private static boolean sunlit(EntityType<? extends Mob> type, ServerLevelAccessor level,
            EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        // 新区块生成时使用未扣除夜色的天光，与原版被动生物一致。
        return level.getLevel().dimension() == YouzaiTravel.WORLD && level.getBlockState(pos.below()).is(HABITAT)
                && level.getRawBrightness(pos, 0) > 8 && Mob.checkMobSpawnRules(type, level, reason, pos, random);
    }

    private static boolean dark(EntityType<? extends Mob> type, ServerLevelAccessor level,
            EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        // 让地牢刷怪笼也遵守光照限制。原版判定同时检查方块光和扣除夜色后的天光。
        return level.getLevel().dimension() == YouzaiTravel.WORLD && level.getDifficulty() != Difficulty.PEACEFUL
                && Monster.isDarkEnoughToSpawn(level, pos, random) && Mob.checkMobSpawnRules(type, level, reason, pos, random);
    }

    static FlyingPathNavigation airNavigation(Mob mob, Level level) {
        var navigation = new FlyingPathNavigation(mob, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }
}
