package top.csituka.youzaiworldcore.item.tool;

import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.entity.staff.TextStaffProjectile;

/** 娱乐法杖。右键发射一枚只改变目标外观或动作的文字弹。 */
@SuppressWarnings("null")
public final class TextStaffItem extends Item {
    private final Projectile.ProjectileFactory<TextStaffProjectile> projectile;
    private final String durationSeconds;

    /** 不消耗弹药或魔力，由原版使用冷却组件限制连续发射。 */
    public TextStaffItem(Properties properties, int durationTicks, Supplier<EntityType<TextStaffProjectile>> type) {
        super(properties.stacksTo(1).rarity(Rarity.RARE).useCooldown(0.5F));
        // 物品先于实体注册，发射时才读取对应类型。
        projectile = (level, owner, stack) -> new TextStaffProjectile(type.get(), level, owner);
        durationSeconds = durationTicks % 20 == 0 ? Integer.toString(durationTicks / 20) : Float.toString(durationTicks / 20.0F);
    }

    @Override
    public @NonNull InteractionResult use(@NonNull Level level, @NonNull Player player, @NonNull InteractionHand hand) {
        if (level instanceof ServerLevel server) {
            Projectile.spawnProjectileFromRotation(projectile, server, player.getItemInHand(hand),
                    player, 0.0F, 1.0F, 0.0F);
            server.playSound(null, player, SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6F, 1.3F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(@NonNull ItemStack stack, @NonNull TooltipContext context, @NonNull TooltipDisplay display,
            Consumer<Component> tooltip, @NonNull TooltipFlag flag) {
        tooltip.accept(Component.translatable(getDescriptionId() + ".tooltip", durationSeconds)
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, tooltip, flag);
    }
}
