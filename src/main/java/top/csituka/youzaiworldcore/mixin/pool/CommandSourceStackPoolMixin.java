package top.csituka.youzaiworldcore.mixin.pool;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerSuggestionContext.class)
public abstract class CommandSourceStackPoolMixin {
    @Shadow public abstract ServerLevel level();

    @ModifyExpressionValue(method = {"allTeams", "suggestObjectiveNames"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getScoreboard()Lnet/minecraft/server/ServerScoreboard;"))
    private ServerScoreboard youzaiworldcore$teamSuggestions(ServerScoreboard original) {
        return level().getScoreboard();
    }
}
