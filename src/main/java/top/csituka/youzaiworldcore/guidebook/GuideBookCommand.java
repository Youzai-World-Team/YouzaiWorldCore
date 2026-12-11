package top.csituka.youzaiworldcore.guidebook;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import java.util.*;

/** /yzwc guide_book；根命令所有玩家可用，管理分支使用独立管理员权限。 */
@SuppressWarnings("null")
public final class GuideBookCommand {
    private GuideBookCommand() {}
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var book = Commands.literal("guide_book").executes(context -> status(context.getSource(), context.getSource().getPlayerOrException().getUUID(), ""));
        book.then(Commands.literal("reset").requires(GuideBookCommand::admin)
                .then(Commands.literal("all").executes(context -> manage(context, "reset", true)))
                .then(Commands.literal("only").then(Commands.argument("player", StringArgumentType.word()).executes(context -> manage(context, "reset", false)))));
        var view = Commands.literal("view").requires(GuideBookCommand::admin);
        view.then(Commands.literal("node").then(Commands.argument("node", IdentifierArgument.id())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(GuideDefinitions.get().nodes.keySet(), builder))
                .executes(context -> guarded(context, () -> {
                    var node = GuideBookManager.requireNode(IdentifierArgument.getId(context, "node").toString());
                    context.getSource().sendSuccess(() -> Component.literal(node.json().toString()), false); return 1;
                }))));
        view.then(Commands.literal("player").then(Commands.argument("player", StringArgumentType.word())
                .executes(context -> guarded(context, () -> status(context.getSource(), GuideBookManager.resolvePlayer(StringArgumentType.getString(context, "player")), "")))
                .then(Commands.argument("node", IdentifierArgument.id())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(GuideDefinitions.get().nodes.keySet(), builder))
                        .executes(context -> guarded(context, () -> status(context.getSource(), GuideBookManager.resolvePlayer(StringArgumentType.getString(context, "player")), IdentifierArgument.getId(context, "node").toString()))))));
        book.then(view);
        var set = Commands.literal("set").requires(GuideBookCommand::admin);
        set.then(selection("all", "complete", true)); set.then(selection("only", "complete", false));
        set.then(Commands.literal("reward").then(selection("all", "reward", true)).then(selection("only", "reward", false)));
        book.then(set);
        book.then(Commands.literal("undo").requires(GuideBookCommand::admin).executes(context -> guarded(context, () -> {
            int count = GuideBookManager.undo(context.getSource());
            context.getSource().sendSuccess(() -> Component.translatable("guide_book.youzaiworldcore.undo_result", count), false); return count;
        })));
        // 原版 MCFUNCTION 可用 execute 条件和玩家选择器提交专用节点条件。
        book.then(Commands.literal("criterion").requires(GuideBookCommand::admin)
                .then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("node", IdentifierArgument.id())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(GuideDefinitions.get().nodes.keySet(), builder))
                                .then(Commands.argument("criterion", StringArgumentType.word()).executes(context -> {
                                    var players = EntityArgument.getPlayers(context, "players");
                                    return guarded(context, () -> {
                                        for (var player : players) GuideBookManager.recordCriterion(player.getUUID(), IdentifierArgument.getId(context, "node").toString(), StringArgumentType.getString(context, "criterion"));
                                        return players.size();
                                    });
                                })))));
        dispatcher.register(Commands.literal("yzwc").then(book));
    }
    private static boolean admin(CommandSourceStack source) {
        return LuckPermsHelper.checkPermission(source, LuckPermsHelper.PERMISSION_GUIDE_BOOK_ADMIN, Commands.LEVEL_ADMINS);
    }
    private static LiteralArgumentBuilder<CommandSourceStack> selection(String name, String action, boolean all) {
        var selector = Commands.literal(name);
        var node = Commands.argument("node", IdentifierArgument.id())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(GuideDefinitions.get().nodes.keySet(), builder))
                .then(Commands.argument("value", BoolArgumentType.bool()).executes(context -> manage(context, action, all)));
        if (all) selector.then(node);
        else selector.then(Commands.argument("player", StringArgumentType.word()).then(node));
        return selector;
    }
    private static int manage(CommandContext<CommandSourceStack> context, String action, boolean all) {
        return guarded(context, () -> {
            Collection<UUID> targets = all ? GuideBookManager.allPlayers() : List.of(GuideBookManager.resolvePlayer(StringArgumentType.getString(context, "player")));
            String node = action.equals("reset") ? "" : IdentifierArgument.getId(context, "node").toString();
            boolean value = !action.equals("reset") && BoolArgumentType.getBool(context, "value");
            int count = GuideBookManager.manage(context.getSource(), targets, action, node, value);
            context.getSource().sendSuccess(() -> Component.translatable("guide_book.youzaiworldcore.manage_result", count), false); return count;
        });
    }
    private static int status(CommandSourceStack source, UUID player, String node) {
        GuidePlayerProgress progress = GuideBookManager.progress(player);
        if (!node.isEmpty()) {
            GuideBookManager.requireNode(node); source.sendSuccess(() -> Component.literal(node + " " + progress.node(node)), false); return 1;
        }
        long completed = GuideDefinitions.get().nodes.keySet().stream().filter(id -> progress.node(id).completed()).count();
        long pending = GuideDefinitions.get().nodes.values().stream().filter(definition -> progress.node(definition.id()).rewards()
                .canClaimManual(progress.node(definition.id()).completed(), !definition.rewards().isEmpty())).count();
        source.sendSuccess(() -> Component.translatable("guide_book.youzaiworldcore.status", completed, GuideDefinitions.get().nodes.size(), pending), false); return 1;
    }
    private static int guarded(CommandContext<CommandSourceStack> context, java.util.function.IntSupplier work) {
        try { return work.getAsInt(); }
        catch (IllegalArgumentException error) {
            context.getSource().sendFailure(Component.translatable("guide_book.youzaiworldcore.error", error.getMessage())); return 0;
        }
    }
}
