package top.csituka.youzaiworldcore.invisibility;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** 隐身者的容器动画只发给本人，不改变服务器的公开开启人数或方块状态。 */
public final class InvisibilityContainers {
    private InvisibilityContainers() {
    }

    @SuppressWarnings("null")
    public static void show(ServerPlayer player, BlockEntity container, boolean open, int publicCount) {
        var pos = container.getBlockPos();
        var state = container.getBlockState();
        int count = open ? Math.max(1, publicCount) : publicCount;
        SoundEvent sound;
        if (container instanceof BarrelBlockEntity) {
            player.connection.send(new ClientboundBlockUpdatePacket(pos,
                    open ? state.setValue(BarrelBlock.OPEN, true) : state));
            sound = open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE;
        } else {
            player.connection.send(new ClientboundBlockEventPacket(pos, state.getBlock(), 1, count));
            if (container instanceof EnderChestBlockEntity) {
                sound = open ? SoundEvents.ENDER_CHEST_OPEN : SoundEvents.ENDER_CHEST_CLOSE;
            } else if (container instanceof ShulkerBoxBlockEntity) {
                sound = open ? SoundEvents.SHULKER_BOX_OPEN : SoundEvents.SHULKER_BOX_CLOSE;
            } else {
                sound = open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE;
            }
        }
        player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.BLOCKS,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.5f, 1.0f,
                player.level().getRandom().nextLong()));
    }
}
