package top.csituka.youzaiworldcore.entity.staff;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 法杖投射物与目标的临时外观标记。两端在公共注册阶段建立相同的类型。 */
@SuppressWarnings("null")
public final class ModStaffEntities {
    public static final int DURATION_SECONDS = 30;
    private static final ResourceKey<EntityType<?>> PROJECTILE_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "gay_staff_projectile"));
    public static final EntityType<GayStaffProjectile> GAY_STAFF_PROJECTILE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, PROJECTILE_KEY,
            EntityType.Builder.<GayStaffProjectile>of(GayStaffProjectile::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).noSave().noSummon().clientTrackingRange(6).updateInterval(2)
                    .build(PROJECTILE_KEY));

    // 只同步一个游戏时间截止值。中途开始追踪的玩家也能看见剩余效果，不写入存档或随死亡复制。
    private static final AttachmentType<Long> RAINBOW_UNTIL = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "rainbow_until"),
            builder -> builder.syncWith(ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all()));

    private ModStaffEntities() { }

    /** 在物品和实体注册表冻结前完成注册。 */
    public static void initialize() {
        DebugLogger.bootstrap().debug("ModStaffEntities", "已注册变GAY法杖文字弹和彩虹装扮同步");
    }

    static void dress(ServerLevel level, LivingEntity target) {
        ((AttachmentTarget) target).setAttached(RAINBOW_UNTIL, level.getGameTime() + DURATION_SECONDS * 20L);
        if (DebugLogger.SERVER.isEnabled(DebugLogger.LEVEL_DETAILED)) {
            DebugLogger.SERVER.debug("ModStaffEntities", "实体 {} 获得彩虹装扮，持续 {} 秒", target.getId(), DURATION_SECONDS);
        }
    }

    /** 重复命中覆盖原截止时间。到期即失效，不需要扫描世界或保留实体引用。 */
    public static boolean hasOutfit(LivingEntity target) {
        Long until = ((AttachmentTarget) target).getAttached(RAINBOW_UNTIL);
        return until != null && target.level().getGameTime() < until;
    }
}
