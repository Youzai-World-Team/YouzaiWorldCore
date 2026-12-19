package top.csituka.youzaiworldcore.dimension;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.io.IOException;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;

/** 管理员 /yzwc md 命令树；权限节点 youzaiworldcore.command.md，缺少 LuckPerms 时回退 OP 4。 */
@SuppressWarnings("null")
public final class DimensionCommand {
    private static final String MESSAGE = "dimension.youzaiworldcore.";
    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.SERVER.module("DimensionCommand");
    private DimensionCommand() { }
    @FunctionalInterface private interface Action { Component run(DimensionManager manager) throws IOException; }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("yzwc").then(Commands.literal("md")
                .requires(source -> LuckPermsHelper.checkPermission(source, LuckPermsHelper.PERMISSION_DIMENSION_MANAGEMENT, Commands.LEVEL_ADMINS))
                .then(Commands.literal("create").then(Commands.argument("dimension", IdentifierArgument.id())
                    .then(Commands.argument("template", IdentifierArgument.id()).suggests((context, builder) -> {
                        try { DimensionTemplates.all().forEach((id, template) -> builder.suggest(id.toString(), Component.literal(template.name()))); }
                        catch (IllegalArgumentException ignored) { /* 创建时报告完整配置错误；补全不修改配置。 */ }
                        return builder.buildFuture();
                    }).then(Commands.argument("seed", StringArgumentType.greedyString()).suggests((context, builder) -> {
                        builder.suggest("random"); builder.suggest("world_default"); return builder.buildFuture();
                    }).executes(context -> execute(context, manager -> {
                        var definition = manager.create(id(context, "dimension"), id(context, "template"), text(context, "seed"));
                        var templateName = DimensionTemplates.all().get(id(context, "template")).name();
                        return message("created", definition.nick, definition.id, templateName + " [" + definition.template + "]", definition.seed);
                    }))))))
                .then(Commands.literal("list").executes(DimensionCommand::list))
                .then(Commands.literal("set").then(managed("dimension")
                    .then(Commands.literal("nick").then(Commands.argument("nick", StringArgumentType.greedyString()).executes(context -> execute(context, manager -> {
                        manager.nickname(id(context, "dimension"), text(context, "nick"));
                        return message("nick", id(context, "dimension"), text(context, "nick"));
                    }))))
                    .then(Commands.literal("as_nether").then(managed("parent").executes(context -> bind(context, ManagedDimension.Kind.NETHER))))
                    .then(Commands.literal("as_end").then(managed("parent").executes(context -> bind(context, ManagedDimension.Kind.END))))
                    .then(Commands.literal("as_twilight_forest").then(managed("parent").executes(context -> bind(context, ManagedDimension.Kind.TWILIGHT_FOREST))))))
                .then(Commands.literal("unset").then(managed("dimension").executes(context -> execute(context, manager -> {
                    manager.unbind(id(context, "dimension")); return message("unset", id(context, "dimension"));
                }))))
                .then(Commands.literal("reset").then(managed("dimension")
                    .executes(context -> reset(context, ""))
                    .then(Commands.argument("reason", StringArgumentType.greedyString()).executes(context -> reset(context, text(context, "reason"))))))
                .then(Commands.literal("delete").then(managed("dimension").executes(context -> execute(context, manager -> {
                    manager.delete(id(context, "dimension")); return message("delete", id(context, "dimension"));
                }))))
                .then(Commands.literal("import").then(Commands.argument("save", StringArgumentType.string())
                    .then(Commands.argument("source", IdentifierArgument.id())
                    .then(Commands.argument("target", IdentifierArgument.id())
                        .executes(context -> startImport(context, false))
                        .then(Commands.argument("importEntity", BoolArgumentType.bool())
                            .executes(context -> startImport(context, BoolArgumentType.getBool(context, "importEntity"))))))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> managed(String name) {
        return Commands.argument(name, IdentifierArgument.id()).suggests((context, builder) -> {
            DimensionManager.get(context.getSource().getServer()).definitions().forEach(definition ->
                    builder.suggest(definition.id.toString(), Component.literal(definition.nick)));
            return builder.buildFuture();
        });
    }

    private static int bind(CommandContext<CommandSourceStack> context, ManagedDimension.Kind kind) {
        return execute(context, manager -> {
            manager.bind(id(context, "dimension"), id(context, "parent"), kind);
            return message("bind", id(context, "dimension"), id(context, "parent"), kind.displayName());
        });
    }

    private static int reset(CommandContext<CommandSourceStack> context, String reason) {
        return execute(context, manager -> {
            if (!reason.isEmpty() && !reason.startsWith("reason=")) throw new IllegalArgumentException("备注格式应为 reason=<备注>");
            manager.reset(id(context, "dimension"), reason.isEmpty() ? "" : reason.substring(7));
            return message("reset", id(context, "dimension"));
        });
    }

    private static int execute(CommandContext<CommandSourceStack> context, Action action) {
        var source = context.getSource();
        try {
            var result = action.run(DimensionManager.get(source.getServer()));
            source.sendSuccess(() -> result, true);
            LOGGER.notice("管理员 {} 执行维度操作：{}", source.getTextName(), context.getInput());
            return 1;
        } catch (IOException | RuntimeException error) {
            source.sendFailure(message("failed", error.getMessage()));
            if (!(error instanceof IllegalArgumentException)) LOGGER.error("维度操作失败：{}", context.getInput(), error);
            return 0;
        }
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        var server = source.getServer();
        var manager = DimensionManager.get(server);
        source.sendSuccess(() -> message("list", server.levelKeys().size()), false);
        server.levelKeys().stream().sorted(Comparator.comparing(key -> key.identifier().toString())).forEach(key -> {
            var definition = manager.definition(key.identifier());
            var level = server.getLevel(key);
            source.sendSuccess(() -> message("entry", key.identifier(), definition == null ? "—" : definition.nick,
                    definition == null ? "非本功能管理" : definition.template,
                    definition == null ? "—" : Long.toString(definition.seed),
                    definition == null || definition.nether == null ? "—" : definition.nether,
                    definition == null || definition.end == null ? "—" : definition.end,
                    definition == null || definition.twilightForest == null ? "—" : definition.twilightForest,
                    definition == null || definition.parent == null ? "—" : definition.parent,
                    level == null ? 0 : level.players().size()), false);
        });
        return server.levelKeys().size();
    }

    private static int startImport(CommandContext<CommandSourceStack> context, boolean entities) {
        var source = context.getSource();
        var server = source.getServer();
        var manager = DimensionManager.get(server);
        Identifier target;
        Identifier original;
        try {
            target = id(context, "target"); original = id(context, "source"); manager.reserve(target);
        } catch (RuntimeException error) { source.sendFailure(message("failed", error.getMessage())); return 0; }
        String folder = text(context, "save");
        source.sendSuccess(() -> message("import_started", folder, original, target), false);
        CompletableFuture.supplyAsync(() -> {
            try { return DimensionImporter.prepare(server, folder, original, target, entities); }
            catch (IOException error) { throw new java.io.UncheckedIOException(error); }
        }).whenComplete((prepared, error) -> {
            if (!server.isRunning()) {
                closePrepared(prepared);
                return;
            }
            server.execute(() -> {
                try {
                    if (error != null) {
                        Throwable cause = error.getCause() == null ? error : error.getCause();
                        if (canReply(source)) source.sendFailure(message("failed", cause.getMessage()));
                        LOGGER.error("从 {} 导入维度 {} 失败", folder, original, cause);
                    } else {
                        manager.importPrepared(target, prepared);
                        if (canReply(source)) source.sendSuccess(() -> message("imported", original, target, entities), true);
                        LOGGER.notice("管理员 {} 从 {} 导入 {} 为 {}，导入实体：{}", source.getTextName(), folder, original, target, entities);
                    }
                } catch (IOException | RuntimeException failure) {
                    if (canReply(source)) source.sendFailure(message("failed", failure.getMessage()));
                    LOGGER.error("提交维度 {} 的导入失败", target, failure);
                } finally {
                    manager.release(target);
                    closePrepared(prepared);
                }
            });
        });
        return 1;
    }

    private static void closePrepared(DimensionImporter.Prepared prepared) {
        if (prepared == null) return;
        CompletableFuture.runAsync(() -> {
            try { prepared.close(); } catch (IOException error) { LOGGER.warn("导入临时目录清理失败：{}", prepared.temporary(), error); }
        });
    }

    private static boolean canReply(CommandSourceStack source) {
        return !(source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) || !player.hasDisconnected();
    }

    private static Identifier id(CommandContext<CommandSourceStack> context, String name) {
        // 原版 IdentifierArgument 支持冒号和路径；额外要求操作者显式给出命名空间。
        var node = context.getNodes().stream().filter(parsed -> parsed.getNode().getName().equals(name)).findFirst().orElseThrow();
        var range = node.getRange();
        return DimensionManager.parseId(context.getInput().substring(range.getStart(), range.getEnd()));
    }
    private static String text(CommandContext<CommandSourceStack> context, String name) { return StringArgumentType.getString(context, name); }
    private static Component message(String key, Object... args) { return Component.translatableEscape(MESSAGE + key, args); }
}
