package top.csituka.youzaiworldcore.mixin.pool;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ScoreHolderArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 通配符与补全均读取命令来源所在维度池的记分板。 */
@Mixin(ScoreHolderArgument.class)
public abstract class ScoreHolderArgumentPoolMixin {
    @ModifyVariable(method = {"getNames(Lnet/minecraft/server/MinecraftServer;Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;Lnet/minecraft/commands/arguments/ScoreHolderArgument$WildcardSupplier;)Ljava/util/Collection;", "getSuggestedNames(Lnet/minecraft/server/MinecraftServer;Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;Lnet/minecraft/commands/arguments/ScoreHolderArgument$WildcardSupplier;)Ljava/util/stream/Stream;"}, at = @At("HEAD"), argsOnly = true, require = 2)
    private static ScoreHolderArgument.WildcardSupplier youzaiworldcore$poolWildcard(
            ScoreHolderArgument.WildcardSupplier original, @Local(argsOnly = true) CommandContext<?> context) {
        if (original != ScoreHolderArgument.TRACKED_PLAYERS_WILDCARD) return original;
        Object source = context.getSource();
        var level = source instanceof CommandSourceStack stack ? stack.getLevel()
                : source instanceof SuggestionContext suggestions && suggestions.level() instanceof ServerLevel serverLevel
                        ? serverLevel : null;
        return level == null ? original : server -> new java.util.ArrayList<>(level.getScoreboard().getTrackedPlayers());
    }
}
