package top.csituka.youzaiworldcore.netmusic;

import top.csituka.youzaiworldcore.luckperms.CommandPermissions;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Action;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** 两个命令入口共用同一套服务端权限检查。 */
@SuppressWarnings("null")
public final class NetMusicServerCommand {
    private static final String PLAYER = "玩家";

    private NetMusicServerCommand() {
    }

    @FunctionalInterface
    private interface PlayerAction<T> {
        T run(NetMusicServer music, ServerPlayer player) throws CommandSyntaxException;
    }

    @FunctionalInterface
    private interface AdminAction<T> {
        T run(NetMusicServer music) throws CommandSyntaxException;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(command());
        dispatcher.register(literal("yzwc").then(command()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        return literal("netmusic").executes(c -> usage(c.getSource(),
                        "account | scope | room | add | list | history | remove | search | status | play | pause | "
                                + "next | progress | volume | share | off | on | chkszapi | mgr"))
                .then(literal("scope").executes(c -> player(c.getSource(), NetMusicServer::currentScope))
                        .then(literal("server").executes(c -> scope(c.getSource(), NetMusicServer.Scope.SERVER)))
                        .then(literal("room").executes(c -> scope(c.getSource(), NetMusicServer.Scope.ROOM)))
                        .then(literal("person").executes(c -> scope(c.getSource(), NetMusicServer.Scope.PERSON))))
                .then(room())
                .then(literal("list").executes(c -> player(c.getSource(), (m, p) -> m.list(p, false))))
                .then(literal("history").executes(c -> player(c.getSource(), (m, p) -> m.list(p, true))))
                .then(literal("status").executes(c -> player(c.getSource(), NetMusicServer::status)))
                .then(control("play", MusicOperation.PLAY))
                .then(control("pause", MusicOperation.PAUSE))
                .then(control("next", MusicOperation.NEXT))
                .then(literal("progress").executes(c -> usage(c.getSource(), "progress set|begin|end <时长>"))
                        .then(progress("set", false)).then(progress("begin", false)).then(progress("end", true)))
                .then(remove())
                .then(literal("share").executes(c -> usage(c.getSource(), "share song|playlist <ID> <玩家>"))
                        .then(share("song", false)).then(share("playlist", true)))
                .then(literal("off").executes(c -> player(c.getSource(), (m, p) -> m.setListening(p, false))))
                .then(literal("on").executes(c -> player(c.getSource(), (m, p) -> m.setListening(p, true))))
                .then(admin());
    }

    private static int scope(CommandSourceStack source, NetMusicServer.Scope scope) throws CommandSyntaxException {
        return player(source, (m, p) -> m.switchScope(p, scope));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> room() {
        var mgr = literal("mgr").executes(c -> player(c.getSource(), NetMusicServer::roomPermissions))
                .then(literal("invite").executes(c -> usage(c.getSource(), "room mgr invite <玩家>"))
                        .then(playerArgument().executes(c -> player(c.getSource(),
                                (m, p) -> m.invite(p, target(c, m, false))))))
                .then(literal("remove").executes(c -> usage(c.getSource(), "room mgr remove <玩家>"))
                        .then(playerArgument(Action.KICK).executes(c -> player(c.getSource(),
                                (m, p) -> m.kick(p, target(c, m, true))))))
                .then(literal("rename").executes(c -> usage(c.getSource(), "room mgr rename <新名称>"))
                        .then(text("名称").executes(c -> player(c.getSource(),
                                (m, p) -> m.rename(p, StringArgumentType.getString(c, "名称"))))))
                .then(literal("transfer").executes(c -> usage(c.getSource(), "room mgr transfer <玩家>"))
                        .then(playerArgument(Action.TRANSFER).executes(c -> player(c.getSource(),
                                (m, p) -> m.transfer(p, target(c, m, true))))))
                .then(literal("delete").executes(c -> player(c.getSource(), NetMusicServer::deleteOwned)))
                .then(permission(true));
        return literal("room").executes(c -> player(c.getSource(), NetMusicServer::rooms))
                .then(literal("create").executes(c -> usage(c.getSource(), "room create <名称>"))
                        .then(text("名称").executes(c -> player(c.getSource(),
                                (m, p) -> m.create(p, StringArgumentType.getString(c, "名称"))))))
                .then(literal("join").executes(c -> usage(c.getSource(), "room join <房间ID>"))
                        .then(word("房间ID").executes(c -> player(c.getSource(),
                                (m, p) -> m.join(p, StringArgumentType.getString(c, "房间ID"))))))
                .then(literal("switch").executes(c -> usage(c.getSource(), "room switch <房间ID|null>"))
                        .then(word("房间ID").executes(c -> player(c.getSource(),
                                (m, p) -> m.select(p, StringArgumentType.getString(c, "房间ID"))))))
                .then(literal("list").executes(c -> player(c.getSource(), NetMusicServer::rooms)))
                .then(mgr);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> control(String name, MusicOperation operation) {
        return literal(name).executes(c -> player(c.getSource(), (m, p) -> m.control(p, operation, 0, false)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> progress(String name, boolean fromEnd) {
        return literal(name).executes(c -> usage(c.getSource(), "progress " + name + " <秒数或分:秒>"))
                .then(text("时长").executes(c -> player(c.getSource(), (m, p) ->
                        m.control(p, MusicOperation.PROGRESS, parseTime(StringArgumentType.getString(c, "时长")), fromEnd))));
    }

    static long parseTime(String argument) {
        String[] parts = argument.strip().split(":", -1);
        long seconds = 0;
        try {
            if (parts.length > 3) throw new NumberFormatException();
            for (int i = 0; i < parts.length; i++) {
                if (!parts[i].matches("[0-9]+")) throw new NumberFormatException();
                long value = Long.parseLong(parts[i]);
                if (i > 0 && value >= 60) throw new NumberFormatException();
                seconds = Math.addExact(Math.multiplyExact(seconds, 60), value);
            }
            return Math.multiplyExact(seconds, 1000);
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("时长应为秒数、分:秒或时:分:秒");
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> remove() {
        return literal("remove").executes(c -> usage(c.getSource(), "remove songid|number|area|all"))
                .then(literal("songid").executes(c -> usage(c.getSource(), "remove songid <歌曲ID>"))
                        .then(argument("歌曲ID", LongArgumentType.longArg(1))
                                .executes(c -> player(c.getSource(),
                                        (m, p) -> m.remove(p, LongArgumentType.getLong(c, "歌曲ID"), 0, 0)))))
                .then(literal("number").executes(c -> usage(c.getSource(), "remove number <序号>"))
                        .then(argument("序号", IntegerArgumentType.integer(1)).executes(c -> player(c.getSource(),
                                (m, p) -> {
                                    int n = IntegerArgumentType.getInteger(c, "序号");
                                    return m.remove(p, 0, n, n);
                                }))))
                .then(literal("area").executes(c -> usage(c.getSource(), "remove area <起始> <终止>"))
                        .then(argument("起始", IntegerArgumentType.integer(1))
                                .executes(c -> usage(c.getSource(), "remove area <起始> <终止>"))
                                .then(argument("终止", IntegerArgumentType.integer(1)).executes(c -> player(c.getSource(),
                                        (m, p) -> {
                                            int start = IntegerArgumentType.getInteger(c, "起始");
                                            int end = IntegerArgumentType.getInteger(c, "终止");
                                            if (end < start) throw new IllegalArgumentException("终止序号不能小于起始序号");
                                            return m.remove(p, 0, start, end);
                                        })))))
                .then(literal("all").executes(c -> player(c.getSource(),
                        (m, p) -> m.remove(p, 0, 1, Integer.MAX_VALUE))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> share(String name, boolean playlist) {
        return literal(name).executes(c -> usage(c.getSource(), "share " + name + " <ID> <玩家>"))
                .then(argument("ID", LongArgumentType.longArg(1))
                        .executes(c -> usage(c.getSource(), "share " + name + " <ID> <玩家>"))
                        .then(playerArgument().executes(c -> player(c.getSource(), (m, p) -> m.share(p,
                                target(c, m, false), LongArgumentType.getLong(c, "ID"), playlist)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin() {
        return literal("mgr").executes(c -> admin(c.getSource(), NetMusicServer::overview))
                .then(literal("power").executes(c -> admin(c.getSource(), _ -> "用法：/netmusic mgr power enable|disable"))
                        .then(literal("enable").executes(c -> admin(c.getSource(), m -> m.setEnabled(true))))
                        .then(literal("disable").executes(c -> admin(c.getSource(), m -> m.setEnabled(false)))))
                .then(permission(false))
                .then(literal("room").executes(c -> admin(c.getSource(), NetMusicServer::overview))
                        .then(literal("enable").executes(c -> admin(c.getSource(), m -> m.setRoomsEnabled(true))))
                        .then(literal("disable").executes(c -> admin(c.getSource(), m -> m.setRoomsEnabled(false))))
                        .then(literal("delete").executes(c -> admin(c.getSource(), _ -> "用法：/netmusic mgr room delete <房间ID>"))
                                .then(word("房间ID").executes(c -> admin(c.getSource(),
                                        m -> {
                                            ServerPlayer actor = c.getSource().getPlayer();
                                            return m.deleteRoom(StringArgumentType.getString(c, "房间ID"), true,
                                                    actor == null ? null : actor.getUUID());
                                        }))))
                        .then(literal("view").executes(c -> admin(c.getSource(), _ -> "用法：/netmusic mgr room view roomid|player <ID>"))
                                .then(literal("roomid").executes(c -> admin(c.getSource(), _ -> "用法：/netmusic mgr room view roomid <房间ID>"))
                                        .then(word("房间ID").executes(c -> admin(c.getSource(),
                                                m -> m.inspectRoom(StringArgumentType.getString(c, "房间ID"))))))
                                .then(literal("player").executes(c -> admin(c.getSource(), _ -> "用法：/netmusic mgr room view player <玩家>"))
                                        .then(playerArgument(Action.ADMIN_PLAYER).executes(c -> admin(c.getSource(),
                                                m -> m.roomsFor(target(c, m, true))))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> permission(boolean room) {
        String path = room ? "room mgr permission" : "mgr permission";
        var root = literal("permission").executes(c -> room
                ? player(c.getSource(), NetMusicServer::roomPermissions) : admin(c.getSource(), NetMusicServer::overview));
        for (MusicOperation op : MusicOperation.values()) {
            root.then(literal(op.command).executes(c -> usage(c.getSource(), path + " " + op.command + " allow|deny"))
                    .then(permissionOption(room, op, "allow", true))
                    .then(permissionOption(room, op, "deny", false)));
        }
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> permissionOption(
            boolean room, MusicOperation op, String word, boolean allow) {
        return literal(word).executes(c -> room
                ? player(c.getSource(), (m, p) -> m.setRoomPermission(p, op, allow))
                : admin(c.getSource(), m -> m.setPermission(op, allow)));
    }

    private static <T> int player(CommandSourceStack source, PlayerAction<T> action) throws CommandSyntaxException {
        try {
            ServerPlayer player = source.getPlayer();
            if (player == null) throw new IllegalStateException("该命令只能由玩家执行");
            return send(source, action.run(NetMusicServer.get(source.getServer()), player));
        } catch (IllegalArgumentException | IllegalStateException e) {
            source.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static <T> int admin(CommandSourceStack source, AdminAction<T> action) throws CommandSyntaxException {
        try {
            if (!canAdmin(source)) {
                throw new IllegalStateException("只有服务器管理员可以执行该命令");
            }
            return send(source, action.run(NetMusicServer.get(source.getServer())));
        } catch (IllegalArgumentException | IllegalStateException e) {
            source.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    static boolean canAdmin(CommandSourceStack source) {
        return LuckPermsHelper.checkPermission(source, LuckPermsHelper.PERMISSION_NET_MUSIC_ADMIN, CommandPermissions.LEVEL_ADMINS);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> playerArgument() {
        return argument(PLAYER, EntityArgument.player());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> playerArgument(Action action) {
        return playerArgument().suggests((context, builder) -> {
            var source = context.getSource();
            var reader = new StringReader(builder.getInput());
            reader.setCursor(builder.getStart());
            var parser = new EntitySelectorParser(reader, source.permissions().hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS));
            try {
                parser.parse();
            } catch (CommandSyntaxException ignored) {
                // 补全时输入可能不完整，沿用解析器已找到的建议。
            }
            return parser.fillSuggestions(builder, suggestions -> SuggestionContext.suggest(
                    NetMusicServer.get(source.getServer()).playerSuggestions(source, action), suggestions));
        });
    }

    private static UUID target(CommandContext<CommandSourceStack> context, NetMusicServer music, boolean allowOffline)
            throws CommandSyntaxException {
        if (allowOffline) {
            // 原版解析保留选择器语法，字面名称和 UUID 仍可查找离线成员。
            for (var node : context.getNodes()) {
                if (!node.getNode().getName().equals(PLAYER)) continue;
                String input = node.getRange().get(context.getInput());
                if (!input.startsWith("@")) return music.playerId(new StringReader(input).readString());
                break;
            }
        }
        return EntityArgument.getPlayer(context, PLAYER).getUUID();
    }

    private static int send(CommandSourceStack source, Object result) {
        if (result instanceof List<?> lines) {
            for (Object line : lines) source.sendSuccess(() -> Component.literal(String.valueOf(line)), false);
        } else {
            source.sendSuccess(() -> Component.literal(result.toString()), false);
        }
        return 1;
    }

    private static int usage(CommandSourceStack source, String command) {
        source.sendFailure(Component.literal("用法：/netmusic " + command));
        return 0;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(String name) {
        return argument(name, StringArgumentType.word());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> text(String name) {
        return argument(name, StringArgumentType.greedyString());
    }
}
