package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 行走、进入维度等触发的成就仅通知本人，完成判定和奖励照常执行。 */
@Mixin(PlayerAdvancements.class)
public abstract class InvisibilityAdvancementsMixin {
    @Shadow
    private ServerPlayer player;

    @SuppressWarnings("null")
    @WrapOperation(method = "lambda$award$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void youzaiworldcore$privateAdvancement(PlayerList players, Component message, boolean overlay,
            Operation<Void> original) {
        if (InvisibilityManager.isInvisible(player))
            player.sendSystemMessage(message);
        else
            original.call(players, message, overlay);
    }
}
