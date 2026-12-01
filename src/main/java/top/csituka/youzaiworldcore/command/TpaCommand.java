package top.csituka.youzaiworldcore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.tpa.TpaManager;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * {@code /tpa <玩家>}：向在线玩家发起传送请求。
 * <p>
 * 被请求玩家的客户端会在界面顶部弹出确认条，按 Y 同意、按 N 拒绝；
 * 同意后发起者被传送到对方所在位置。结果通过聊天栏告知双方。
 * </p>
 */
@SuppressWarnings("null")
public final class TpaCommand {

    private TpaCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        DebugLogger.SERVER.entering("TpaCommand", "register");

        dispatcher.register(Commands.literal("tpa")
                .requires(source -> source.getEntity() instanceof ServerPlayer
                        && LuckPermsHelper.checkPermission(source, LuckPermsHelper.PERMISSION_TPA,
                                Commands.LEVEL_ALL))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> execute(context.getSource(),
                                EntityArgument.getPlayer(context, "player")))));

        DebugLogger.SERVER.exiting("TpaCommand", "register");
    }

    private static int execute(CommandSourceStack source, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer requester = source.getPlayerOrException();
        return switch (TpaManager.request(requester, target)) {
            case SENT -> {
                source.sendSuccess(() -> Component.translatable(
                        "youzaiworldcore.message.command.tpa.sent", target.getDisplayName()), false);
                yield 1;
            }
            case SELF -> {
                source.sendFailure(Component.translatable("youzaiworldcore.message.command.tpa.self"));
                yield 0;
            }
            case COOLDOWN -> {
                source.sendFailure(Component.translatable("youzaiworldcore.message.command.tpa.cooldown"));
                yield 0;
            }
        };
    }
}
