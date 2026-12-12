package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 只屏蔽真实退出广播；关闭连接和保存玩家仍完整执行。 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class InvisibilityDisconnectMixin {
    @Shadow public ServerPlayer player;

    @WrapOperation(method = "removePlayerFromWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void youzaiworldcore$hideRealLeave(PlayerList players, Component message, boolean overlay,
            Operation<Void> original) {
        if (!InvisibilityManager.isInvisible(player)) original.call(players, message, overlay);
    }
}
