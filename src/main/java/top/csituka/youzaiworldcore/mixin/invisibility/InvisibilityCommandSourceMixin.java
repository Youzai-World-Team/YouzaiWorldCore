package top.csituka.youzaiworldcore.mixin.invisibility;

import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 玩家命令补全隐藏其他隐身者；控制台仍可管理真实在线玩家。 */
@Mixin(CommandSourceStack.class)
public abstract class InvisibilityCommandSourceMixin {
    @SuppressWarnings("null")
    @Inject(method = "getOnlinePlayerNames", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$visibleSuggestions(CallbackInfoReturnable<Collection<String>> cir) {
        var source = (CommandSourceStack) (Object) this;
        if (source.isPlayer()) {
            cir.setReturnValue(
                    InvisibilityManager.visiblePlayers(source.getServer().getPlayerList(), source.getPlayer())
                            .stream().map(player -> player.getScoreboardName()).toList());
        }
    }
}
