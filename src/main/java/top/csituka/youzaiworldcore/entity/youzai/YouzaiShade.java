package top.csituka.youzaiworldcore.entity.youzai;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** 悠哉世界的夜行生物。共用原版仇恨、视线、和平难度和距离清除规则。 */
@SuppressWarnings("null")
public abstract class YouzaiShade extends Monster {
    private YouzaiShade(EntityType<? extends YouzaiShade> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, this instanceof DuskBloom bloom ? new RangedAttackGoal(bloom, 1.05, 55, 14)
                : new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(4, this instanceof WickWraith ? new WaterAvoidingRandomFlyingGoal(this, 0.8)
                : new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** 裂面卫以悬臂重击，靠攻击击退和抗击退属性守住狭窄通道。 */
    public static final class MaskSentinel extends YouzaiShade {
        MaskSentinel(EntityType<MaskSentinel> type, Level level) { super(type, level); }

        @Override
        public boolean doHurtTarget(ServerLevel level, Entity target) {
            if (!super.doHurtTarget(level, target)) return false;
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.5), target.getZ(), 9, 0.3, 0.32, 0.3, 0.1);
            playSound(SoundEvents.BASALT_HIT, 1, 0.65F);
            return true;
        }

        @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.BASALT_HIT; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.STONE_BREAK; }
    }

    /** 暮棘花朝可见目标扇射三枚棘刺。只有中间一枚带减速，棘刺不可捡取。 */
    public static final class DuskBloom extends YouzaiShade implements RangedAttackMob {
        DuskBloom(EntityType<DuskBloom> type, Level level) { super(type, level); }

        @Override
        public void performRangedAttack(LivingEntity target, float power) {
            if (!(level() instanceof ServerLevel level) || !hasLineOfSight(target)) return;
            double dx = target.getX() - getX(), dz = target.getZ() - getZ();
            double dy = target.getY(0.45) - getEyeY() + Math.hypot(dx, dz) * 0.15;
            swingForAttack(InteractionHand.MAIN_HAND);
            playSound(SoundEvents.WIND_CHARGE_THROW, 0.7F, 1.55F);
            for (int i = -1; i <= 1; ++i) {
                var stack = new ItemStack(Items.ARROW);
                var thorn = new Arrow(level, this, stack, null);
                thorn.pickup = AbstractArrow.Pickup.DISALLOWED;
                thorn.setBaseDamage(1.6);
                if (i == 0) thorn.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50));
                double sin = Math.sin(i * 0.18), cos = Math.cos(i * 0.18);
                Projectile.spawnProjectileUsingShoot(thorn, level, stack, dx * cos - dz * sin, dy,
                        dz * cos + dx * sin, 1.35F, 2F);
            }
        }

        @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AZALEA_LEAVES_HIT; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.AZALEA_LEAVES_BREAK; }
    }

    /** 蚀灯魇悬空追击。命中后吸取两点生命，短暂令目标虚弱。 */
    public static final class WickWraith extends YouzaiShade {
        WickWraith(EntityType<WickWraith> type, Level level) {
            super(type, level);
            moveControl = new FlyingMoveControl<>(this, 24, true);
            setNoGravity(true);
        }

        @Override
        public boolean doHurtTarget(ServerLevel level, Entity target) {
            if (!super.doHurtTarget(level, target)) return false;
            if (target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 70), this);
                heal(2);
                level.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getY(0.55), getZ(), 5, 0.2, 0.3, 0.2, 0.02);
            }
            return true;
        }

        @Override protected PathNavigation createNavigation(Level level) { return ModYouzaiMobs.airNavigation(this, level); }
        @Override protected boolean omnidirectionalAirMover() { return true; }
        @Override public boolean causeFallDamage(double distance, float scale, DamageSource source) { return false; }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SCULK_BLOCK_HIT; }
        @Override protected SoundEvent getDeathSound() { return SoundEvents.SCULK_BLOCK_BREAK; }
    }
}
