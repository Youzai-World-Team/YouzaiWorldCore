package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.ListPlayersCommand;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** /list 与 /list uuids 的名单、人数和命令返回值一起过滤。 */
@Mixin(ListPlayersCommand.class)
public abstract class InvisibilityListCommandMixin {
    @ModifyExpressionValue(method = "format", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private static List<ServerPlayer> youzaiworldcore$visibleList(List<ServerPlayer> original,
            @Local(argsOnly = true) CommandSourceStack source) {
        return source.isPlayer() ? original.stream()
                .filter(player -> InvisibilityManager.canSee(source.getPlayer(), player.getUUID())).toList() : original;
    }
}
