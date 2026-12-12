package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 保留隐身标记直到原版退出广播与移除包完成，避免二次退服暴露。 */
@Mixin(PlayerList.class)
public abstract class InvisibilityPlayerListMixin {
    @Inject(method = "remove", at = @At("RETURN"))
    private void youzaiworldcore$finishHiddenDisconnect(ServerPlayer player, CallbackInfo ci) {
        InvisibilityManager.onPlayerDisconnect(player);
    }

    @Inject(method = "respawn", at = @At("RETURN"))
    private void youzaiworldcore$rebindHiddenPlayer(CallbackInfoReturnable<ServerPlayer> cir) {
        InvisibilityManager.onPlayerRespawn(cir.getReturnValue());
    }
}
