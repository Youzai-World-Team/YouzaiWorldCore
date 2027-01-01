package top.csituka.youzaiworldcore.item.tool;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;

import java.util.List;

/** 云渡罗盘，可重复用于主世界与悠哉世界之间的往返。 */
@SuppressWarnings("null")
public final class CloudCompassItem extends Item {
    /** 注册为不可堆叠的稀有工具。 */
    public CloudCompassItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.RARE).component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.youzaiworldcore.cloud_compass.tooltip").withStyle(ChatFormatting.AQUA),
                Component.translatable("item.youzaiworldcore.cloud_compass.homeward").withStyle(ChatFormatting.GRAY)))));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            YouzaiTravel.request(serverPlayer, null);
        }
        return InteractionResult.SUCCESS;
    }
}
