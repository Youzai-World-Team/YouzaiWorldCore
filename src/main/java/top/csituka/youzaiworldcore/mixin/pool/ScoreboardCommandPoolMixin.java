package top.csituka.youzaiworldcore.mixin.pool;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.commands.ScoreboardCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ScoreboardCommand.class)
public abstract class ScoreboardCommandPoolMixin {
    @ModifyExpressionValue(method = {"getScore", "performOperation",
            "enableTrigger", "resetScores", "resetScore", "setScore", "setScoreDisplay", "setScoreNumberFormat", "addScore", "removeScore",
            "listTrackedPlayers", "listTrackedPlayerScores", "clearDisplaySlot", "setDisplaySlot", "removeObjective", "addObjective", "listObjectives"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getScoreboard()Lnet/minecraft/server/ServerScoreboard;"), require = 17)
    private static ServerScoreboard youzaiworldcore$sourceScoreboard(ServerScoreboard original,
            @Local(argsOnly = true) CommandSourceStack source) {
        return source.getLevel().getScoreboard();
    }
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "lambda$suggestTargetTriggers$0",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/ScoreboardCommand;suggestTriggers(Lnet/minecraft/server/MinecraftServer;Ljava/util/stream/Stream;Lcom/mojang/brigadier/suggestion/SuggestionsBuilder;)Ljava/util/concurrent/CompletableFuture;"))
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> youzaiworldcore$triggerSuggestions(
            net.minecraft.server.MinecraftServer server, java.util.stream.Stream<? extends net.minecraft.world.scores.ScoreHolder> targets,
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>> original,
            @Local(argsOnly = true) com.mojang.brigadier.context.CommandContext<? extends net.minecraft.commands.suggestions.SuggestionContext> context) {
        if (!(context.getSource().level() instanceof net.minecraft.server.level.ServerLevel level))
            return original.call(server, targets, builder);
        var scoreboard = level.getScoreboard();
        var holders = targets.toList();
        var names = new java.util.ArrayList<String>();
        for (var objective : scoreboard.getObjectives()) {
            if (objective.getCriteria() != net.minecraft.world.scores.criteria.ObjectiveCriteria.TRIGGER) continue;
            if (holders.stream().anyMatch(holder -> {
                var score = scoreboard.getPlayerScoreInfo(holder, objective);
                return score == null || score.isLocked();
            })) names.add(objective.getName());
        }
        return net.minecraft.commands.suggestions.SuggestionContext.suggest(names, builder);
    }
}
