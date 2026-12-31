package top.csituka.youzaiworldcore.item.tool;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.mana.ManaManager;
import top.csituka.youzaiworldcore.util.LoadedChunks;

import java.util.function.Consumer;

/** 短暂蓄力后松手发射烈焰光束，每个命中的目标只受一次伤害。 */
@SuppressWarnings("null")
public class FlameStaffItem extends Item {

    public static final int MANA_COST = 10;

    /** 发射所需的蓄力时间（tick），蓄满后可以继续瞄准。 */
    public static final int CHARGE_TICKS = 3;

    /** 单次命中的基础伤害，不随蓄力时间增加。 */
    public static final int BASE_DAMAGE = 2;

    /** 火焰激光最大射程 */
    public static final double LASER_RANGE = 30.0;

    /** 激光宽度（用于碰撞检测） */
    public static final double LASER_WIDTH = 0.5;

    public FlameStaffItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public int getUseDuration(@NonNull ItemStack stack, @NonNull LivingEntity entity) {
        return 72000; // 极大值，让蓄力可以无限保持，直到玩家松手
    }

    @Override
    @NonNull
    public InteractionResult use(@NonNull Level level, @NonNull Player player, @NonNull InteractionHand usedHand) {
        if (level.isClientSide()) {
            if (ManaManager.getClientMana() < MANA_COST) {
                ManaManager.markInsufficientMana();
            }
            return InteractionResult.CONSUME;
        }

        int mana = ManaManager.getInstance().getMana((ServerLevel) level, player.getUUID());
        if (mana < MANA_COST) {
            return InteractionResult.FAIL;
        }

        player.startUsingItem(usedHand);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean releaseUsing(@NonNull ItemStack stack, @NonNull Level level, @NonNull LivingEntity livingEntity, int remainingTicks) {
        if (!(level instanceof ServerLevel serverLevel) || !(livingEntity instanceof Player player)) {
            return false;
        }

        if (getUseDuration(stack, livingEntity) - remainingTicks < CHARGE_TICKS) {
            return false;
        }

        if (!ManaManager.getInstance().consumeMana(serverLevel, player.getUUID(), MANA_COST)) {
            return false;
        }

        fireFlameLaser(serverLevel, player);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.BLAZE_SHOOT,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    /** 光束穿透生物，在碰到方块或未加载的区块时停止。 */
    private void fireFlameLaser(ServerLevel level, Player player) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 aim = eyePos.add(player.getViewVector(1.0f).scale(LASER_RANGE));
        Vec3 endPos = LoadedChunks.collisionView(level).clip(new ClipContext(
                eyePos, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();

        // 整条光束只查询一次实体，避免相邻采样点对同一目标重复结算。
        AABB bounds = new AABB(eyePos, endPos).inflate(LASER_WIDTH);
        var source = level.damageSources().playerAttack(player);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds, entity -> entity != player)) {
            AABB hitbox = target.getBoundingBox().inflate(LASER_WIDTH);
            if (hitbox.contains(eyePos) || hitbox.clip(eyePos, endPos).isPresent()) {
                target.hurtServer(level, source, BASE_DAMAGE);
            }
        }

        // 在服务器端生成粒子效果（发送给所有玩家）
        spawnLaserParticles(level, eyePos, endPos);
    }

    private void spawnLaserParticles(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 dir = end.subtract(start).normalize();
        double dist = start.distanceTo(end);
        int particles = (int) (dist * 2);

        for (int i = 0; i < particles; i++) {
            double t = i / (double) particles;
            Vec3 pos = start.add(dir.x * dist * t, dir.y * dist * t, dir.z * dist * t);
            level.sendParticles(
                    net.minecraft.core.particles.ParticleTypes.FLAME,
                    pos.x, pos.y, pos.z,
                    1, 0.02, 0.02, 0.02, 0.01
            );
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void appendHoverText(@NonNull ItemStack stack, @NonNull TooltipContext context, @NonNull TooltipDisplay display, Consumer<Component> tooltip, @NonNull TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.youzaiworldcore.flame_staff.tooltip", BASE_DAMAGE, MANA_COST)
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, tooltip, flag);
    }
}
