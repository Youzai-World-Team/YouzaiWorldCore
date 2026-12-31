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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 法杖投射物与目标的临时装扮、手势。两端在公共注册阶段建立相同的类型。 */
@SuppressWarnings("null")
public final class ModStaffEntities {
    public static final int OUTFIT_TICKS = 30 * 20;
    public static final int GESTURE_TICKS = 134; // 6.7 秒
    public static final EntityType<TextStaffProjectile> GAY_STAFF_PROJECTILE = projectile("gay_staff_projectile");
    public static final EntityType<TextStaffProjectile> SIX_SEVEN_STAFF_PROJECTILE = projectile("67_staff_projectile");

    // 两种效果可同时存在。只同步截止刻，中途开始追踪的玩家也能看到剩余效果，不写入存档或随死亡复制。
    private static final AttachmentType<Long> RAINBOW_UNTIL = deadline("rainbow_until");
    private static final AttachmentType<Long> GESTURE_UNTIL = deadline("67_gesture_until");

    private ModStaffEntities() { }

    private static EntityType<TextStaffProjectile> projectile(String path) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, path));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
                EntityType.Builder.<TextStaffProjectile>of(TextStaffProjectile::new, MobCategory.MISC)
                        .sized(0.25F, 0.25F).noSave().noSummon().clientTrackingRange(6).updateInterval(2).build(key));
    }

    private static AttachmentType<Long> deadline(String path) {
        return AttachmentRegistry.create(Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, path),
                builder -> builder.syncWith(ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all()));
    }

    /** 在物品和实体注册表冻结前完成注册。 */
    public static void initialize() {
        DebugLogger.bootstrap().debug("ModStaffEntities", "已注册文字弹、彩虹装扮和 67 手势同步");
    }

    static boolean apply(ServerLevel level, Entity target, EntityType<?> projectile) {
        if (projectile == SIX_SEVEN_STAFF_PROJECTILE) {
            ((AttachmentTarget) target).setAttached(GESTURE_UNTIL, level.getGameTime() + GESTURE_TICKS);
        } else if (projectile == GAY_STAFF_PROJECTILE && (target instanceof Mob || target instanceof Player)) {
            ((AttachmentTarget) target).setAttached(RAINBOW_UNTIL, level.getGameTime() + OUTFIT_TICKS);
        } else {
            return false;
        }
        if (DebugLogger.SERVER.isEnabled(DebugLogger.LEVEL_DETAILED)) {
            DebugLogger.SERVER.debug("ModStaffEntities", "文字弹 {} 命中实体 {}", projectile, target.getId());
        }
        return true;
    }

    /** 返回 67 手势剩余刻数，重复命中刷新截止时间。 */
    public static int gestureTicksLeft(Entity target) {
        Long until = ((AttachmentTarget) target).getAttached(GESTURE_UNTIL);
        return until == null ? 0 : Math.clamp(until - target.level().getGameTime(), 0, GESTURE_TICKS);
    }

    /** 重复命中覆盖原截止时间。到期即失效，不需要扫描世界或保留实体引用。 */
    public static boolean hasOutfit(LivingEntity target) {
        Long until = ((AttachmentTarget) target).getAttached(RAINBOW_UNTIL);
        return until != null && target.level().getGameTime() < until;
    }
}
