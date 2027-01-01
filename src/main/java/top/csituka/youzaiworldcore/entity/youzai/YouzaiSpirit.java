package top.csituka.youzaiworldcore.entity.youzai;

import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** 发光植物能引来精灵。每只精灵独立记录下次接受喂食的世界刻，卸载区块不会刷新冷却。 */
@SuppressWarnings("null")
public abstract class YouzaiSpirit extends PathfinderMob {
    private static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM, ModYouzaiMobs.id("glowing_plants"));
    private long nextGift;

    private YouzaiSpirit(EntityType<? extends YouzaiSpirit> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.45));
        goalSelector.addGoal(2, new TemptGoal(this, 1.12, stack -> stack.is(FOOD), false));
        goalSelector.addGoal(3, this instanceof CloudRay ? new WaterAvoidingRandomFlyingGoal(this, 0.9)
                : new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!stack.is(FOOD) || !isAlive()) return super.mobInteract(player, hand);
        if (level() instanceof ServerLevel level) {
            if (level.getGameTime() < nextGift) {
                level.sendParticles(ParticleTypes.SMOKE, getX(), getY(1.1), getZ(), 2, 0.08, 0.1, 0.08, 0);
                return InteractionResult.CONSUME;
            }
            nextGift = level.getGameTime() + 600;
            stack.consume(1, player);
            heal(4);
            giveGift(level, player);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.3F);
            level.sendParticles(ParticleTypes.GLOW, getX(), getY(0.7), getZ(), 12, 0.3, 0.28, 0.3, 0.04);
        }
        return InteractionResult.SUCCESS;
    }

    protected abstract void giveGift(ServerLevel level, Player player);

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("NextGift", nextGift);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        nextGift = input.getLongOr("NextGift", 0);
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AMETHYST_BLOCK_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SMALL_AMETHYST_BUD_BREAK; }

    /** 星铃芽把发光植物转化成可栽种的浆果，帮助空手进入维度的玩家建立食物来源。 */
    public static final class StarbellBud extends YouzaiSpirit {
        StarbellBud(EntityType<StarbellBud> type, Level level) { super(type, level); }

        @Override
        protected void giveGift(ServerLevel level, Player player) {
            spawnAtLocation(level, new ItemStack(Items.SWEET_BERRIES, 2 + random.nextInt(3)));
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120), this);
        }

        @Override protected SoundEvent getAmbientSound() { return SoundEvents.AZALEA_LEAVES_HIT; }
    }

    /** 潮珠螺能在水中呼吸，也能让喂食者短暂在水下探索。 */
    public static final class PearlSnail extends YouzaiSpirit {
        PearlSnail(EntityType<PearlSnail> type, Level level) { super(type, level); }

        @Override
        protected void giveGift(ServerLevel level, Player player) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 1200), this);
        }

        @Override public boolean canBreatheUnderwater() { return true; }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.BUBBLE_COLUMN_BUBBLE_POP; }
    }

    /** 云帆鳐在浮岛与草原上方滑翔，为喂食者提供缓降。 */
    public static final class CloudRay extends YouzaiSpirit {
        CloudRay(EntityType<CloudRay> type, Level level) {
            super(type, level);
            moveControl = new FlyingMoveControl<>(this, 18, true);
            setNoGravity(true);
        }

        @Override
        protected void giveGift(ServerLevel level, Player player) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 900), this);
        }

        @Override protected PathNavigation createNavigation(Level level) { return ModYouzaiMobs.airNavigation(this, level); }
        @Override protected boolean omnidirectionalAirMover() { return true; }
        @Override public boolean causeFallDamage(double distance, float scale, DamageSource source) { return false; }
        @Override protected SoundEvent getAmbientSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }
    }
}
