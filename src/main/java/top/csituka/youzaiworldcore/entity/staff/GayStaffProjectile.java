package top.csituka.youzaiworldcore.entity.staff;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.NonNull;

/** 沿瞄准方向飞行的文字弹。复用原版投掷物逐段碰撞检测，碰墙或命中后消失。 */
@SuppressWarnings("null")
public final class GayStaffProjectile extends ThrowableProjectile {
    private static final int LIFETIME_TICKS = 48;

    /** 实体工厂用，客户端通过原版实体生成包接收位置、速度与投掷者。 */
    public GayStaffProjectile(EntityType<? extends GayStaffProjectile> type, Level level) {
        super(type, level);
    }

    /** 原版发射工厂用，从施法者眼前发射，不携带法杖物品栈。 */
    public GayStaffProjectile(ServerLevel level, LivingEntity owner, ItemStack stack) {
        super(ModStaffEntities.GAY_STAFF_PROJECTILE, owner.getX(), owner.getEyeY() - 0.1, owner.getZ(), level);
        setOwner(owner);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.@NonNull Builder builder) { }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    protected float getAirDrag() {
        return 1.0F;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSquared) {
        // 近距离也要看得见文字，只在弹体贴近镜头时隐藏。
        return distanceSquared > 0.16 && distanceSquared < 64.0 * 64.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount >= LIFETIME_TICKS && !level().isClientSide()) {
            discard();
        }
    }

    @Override
    protected void onHit(@NonNull HitResult hit) {
        if (!(level() instanceof ServerLevel server)) return;
        if (hit instanceof EntityHitResult entityHit) {
            Entity entity = entityHit.getEntity();
            if (entity instanceof EnderDragonPart part) entity = part.parentMob;
            if (entity instanceof LivingEntity target && (target instanceof Mob || target instanceof Player)
                    && target != getOwner() && target.isAlive() && !target.isSpectator()) {
                ModStaffEntities.dress(server, target);
                server.playSound(null, target, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.4F);
                server.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 8, 0.15, 0.15, 0.15, 0.03);
            }
        }
        // 不调用原版方块投射物回调，避免触发靶子、按钮等机关。
        discard();
    }
}
