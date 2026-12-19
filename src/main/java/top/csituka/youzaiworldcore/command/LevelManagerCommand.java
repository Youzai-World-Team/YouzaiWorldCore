package top.csituka.youzaiworldcore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.skill.AdventureLevelManager;
import top.csituka.youzaiworldcore.skill.AttributeManager;
import top.csituka.youzaiworldcore.skill.PlayerAttributeData;
import top.csituka.youzaiworldcore.skill.PlayerAttributeStorage;
import top.csituka.youzaiworldcore.skill.PlayerLevelData;
import top.csituka.youzaiworldcore.skill.PlayerLevelStorage;
import top.csituka.youzaiworldcore.util.DebugLogger;

@SuppressWarnings("null")
public final class LevelManagerCommand {

    private static final String MODULE = "LevelManagerCommand";

    private LevelManagerCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        DebugLogger.SERVER.entering(MODULE, "register");
        dispatcher.register(Commands.literal("yzwc")
                .then(Commands.literal("levelmgr")
                        .requires(source -> LuckPermsHelper.checkPermission(
                                source, LuckPermsHelper.PERMISSION_LEVEL_MANAGER, Commands.LEVEL_ADMINS))
                        .then(Commands.literal("add")
                                .then(numberNode("add", "exp"))
                                .then(numberNode("add", "level"))
                                .then(numberNode("add", "point")))
                        .then(Commands.literal("set")
                                .then(numberNode("set", "exp"))
                                .then(numberNode("set", "level"))
                                .then(numberNode("set", "point")))
                        .then(Commands.literal("reset")
                                .executes(ctx -> reset(ctx, false))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> reset(ctx, true))))));
        DebugLogger.SERVER.exiting(MODULE, "register");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> numberNode(String mode, String kind) {
        return Commands.literal(kind)
                .then(Commands.argument("value", LongArgumentType.longArg(0))
                        .executes(ctx -> executeNumber(ctx, mode, kind, false))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> executeNumber(ctx, mode, kind, true))));
    }

    private static int executeNumber(CommandContext<CommandSourceStack> ctx, String mode, String kind, boolean hasTarget)
            throws CommandSyntaxException {
        ServerPlayer target = hasTarget
                ? EntityArgument.getPlayer(ctx, "player")
                : ctx.getSource().getPlayerOrException();
        long value = LongArgumentType.getLong(ctx, "value");
        boolean add = "add".equals(mode);
        switch (kind) {
            case "exp" -> {
                if (add) AdventureLevelManager.addExp(target, value);
                else AdventureLevelManager.setExp(target, value);
            }
            case "level" -> {
                if (add) AdventureLevelManager.addLevel(target, value);
                else AdventureLevelManager.setLevel(target, value);
            }
            case "point" -> {
                if (add) AttributeManager.addPoints(target, value);
                else AttributeManager.setPoints(target, value);
            }
            default -> {
            }
        }
        PlayerLevelStorage.forceSave();
        PlayerAttributeStorage.forceSave();
        PlayerLevelData level = PlayerLevelStorage.getOrCreate(target.getUUID(), target.getName().getString());
        PlayerAttributeData attr = PlayerAttributeStorage.getOrCreate(target.getUUID(), target.getName().getString());
        Component message = Component.translatable("youzaiworldcore.message.command.levelmgr." + mode + "_" + kind,
                target.getDisplayName(), value, level.getLevel(), level.totalExp, attr.skillPointsAvailable);
        ctx.getSource().sendSuccess(() -> message, false);
        if (target != ctx.getSource().getPlayer()) {
            target.sendSystemMessage(message);
        }
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx, boolean hasTarget) throws CommandSyntaxException {
        ServerPlayer target = hasTarget
                ? EntityArgument.getPlayer(ctx, "player")
                : ctx.getSource().getPlayerOrException();
        AdventureLevelManager.reset(target);
        PlayerLevelStorage.forceSave();
        PlayerAttributeStorage.forceSave();
        Component message = Component.translatable("youzaiworldcore.message.command.levelmgr.reset",
                target.getDisplayName());
        ctx.getSource().sendSuccess(() -> message, false);
        if (target != ctx.getSource().getPlayer()) {
            target.sendSystemMessage(message);
        }
        return 1;
    }
}
