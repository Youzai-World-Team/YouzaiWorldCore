package top.csituka.youzaiworldcore.highlightitem;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

import top.csituka.youzaiworldcore.util.DebugLogger;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * 高亮物品客户端命令（纯指令控制，无 GUI）。
 * <p>
 * 命令根：{@code /yzwc settings highlight_item}，子命令：{@code toggle} / {@code color}
 * / {@code mode}。
 * 预设颜色参数只接受枚举名称，避免与 {@code custom} 字面量歧义；参数仅在客户端使用。
 */
public class HighLightCommands {
    private static final ArgumentType<String> PRESET_COLOR = new ArgumentType<>() {
        private final SimpleCommandExceptionType invalid = new SimpleCommandExceptionType(
                Component.translatable("youzaiworldcore.highlight.config.update.fail"));

        @Override public String parse(StringReader reader) throws CommandSyntaxException {
            int start = reader.getCursor();
            String name = reader.readUnquotedString();
            try {
                Colors.HighLightColor.valueOf(name.toUpperCase(Locale.ROOT));
                return name;
            } catch (IllegalArgumentException error) {
                reader.setCursor(start);
                throw invalid.createWithContext(reader);
            }
        }

        @Override public Collection<String> getExamples() {
            return Arrays.stream(Colors.HighLightColor.values()).map(color -> color.name().toLowerCase(Locale.ROOT)).toList();
        }

        @Override public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            for (String name : getExamples()) {
                if (name.startsWith(builder.getRemainingLowerCase())) builder.suggest(name);
            }
            return builder.buildFuture();
        }
    };

    @SuppressWarnings("null")
    public void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                literal("yzwc")
                        .then(literal("settings")
                                .then(literal("highlight_item")
                                        .then(literal("toggle").executes(cmdContext -> {
                                            HighlightItem.configurator.updateToggle(
                                                    cmdContext.getSource().getPlayer(),
                                                    Configurator.NotificationContext.SENDING_COMMAND);
                                            return Command.SINGLE_SUCCESS;
                                        }))
                                        .then(literal("color")
                                                .then(literal("custom")
                                                        .then(argument("red", IntegerArgumentType.integer(0, 255))
                                                                .then(argument("green", IntegerArgumentType.integer(0, 255))
                                                                        .then(argument("blue", IntegerArgumentType.integer(0, 255))
                                                                                .then(argument("alpha", FloatArgumentType.floatArg(0.0f, 1.0f))
                                                                                        .executes(cmdContext -> {
                                                                                            float[] rgba = new float[]{
                                                                                                    cmdContext.getArgument("red", Integer.class) / 255.0f,
                                                                                                    cmdContext.getArgument("green", Integer.class) / 255.0f,
                                                                                                    cmdContext.getArgument("blue", Integer.class) / 255.0f,
                                                                                                    cmdContext.getArgument("alpha", Float.class)
                                                                                            };
                                                                                            HighlightItem.configurator.updateColor(rgba, cmdContext.getSource().getPlayer());
                                                                                            return Command.SINGLE_SUCCESS;
                                                                                        }))))))
                                                .then(argument("color", PRESET_COLOR)
                                                        .executes(cmdContext -> {
                                                            String name = cmdContext.getArgument("color", String.class).toUpperCase(Locale.ROOT);
                                                            try {
                                                                Colors.HighLightColor color = Colors.HighLightColor.valueOf(name);
                                                                float[] colors = color.getShaderColor();
                                                                Configurator.COLOR = ARGB.color(
                                                                        (int) (colors[3] * 255),
                                                                        (int) (colors[0] * 255),
                                                                        (int) (colors[1] * 255),
                                                                        (int) (colors[2] * 255));
                                                                HighlightItem.configurator.updateConfig(Configurator.Config.COLOR, color.json().toString());
                                                                cmdContext.getSource().sendFeedback(
                                                                        Component.translatable("youzaiworldcore.highlight.color"));
                                                            } catch (IllegalArgumentException | IOException e) {
                                                                cmdContext.getSource().sendError(
                                                                        Component.translatable("youzaiworldcore.highlight.config.update.fail"));
                                                                DebugLogger.CLIENT.exception("HighlightItem", "命令 color 解析失败: " + name, e);
                                                            }
                                                            return Command.SINGLE_SUCCESS;
                                                        })))
                                        .then(literal("mode")
                                                .then(argument("mode", StringArgumentType.word())
                                                        .executes(cmdContext -> {
                                                            String name = cmdContext.getArgument("mode", String.class).toUpperCase();
                                                            try {
                                                                ItemComparator.Comparators mode = ItemComparator.Comparators.valueOf(name);
                                                                HighlightItem.configurator.updateMode(
                                                                        mode,
                                                                        cmdContext.getSource().getPlayer(),
                                                                        Configurator.NotificationContext.SENDING_COMMAND);
                                                            } catch (IllegalArgumentException e) {
                                                                cmdContext.getSource().sendError(
                                                                        Component.translatable("youzaiworldcore.highlight.config.update.fail"));
                                                                DebugLogger.CLIENT.exception("HighlightItem", "命令 mode 解析失败: " + name, e);
                                                            }
                                                            return Command.SINGLE_SUCCESS;
                                                        })))
                                )
                        )
        ));
    }
}
