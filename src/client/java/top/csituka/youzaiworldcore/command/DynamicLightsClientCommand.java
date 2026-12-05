package top.csituka.youzaiworldcore.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.DynamicLightsConfig;
import top.csituka.youzaiworldcore.util.DebugLogger;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** 本机动态光源开关：/yzwc function dynamic_lights [true|false]；无需服务端权限或新数据包。 */
@SuppressWarnings("null")
public final class DynamicLightsClientCommand {
    private static final String MODULE = "DynamicLightsClientCommand";
    private DynamicLightsClientCommand() {
    }

    /** 沿用功能命令的布尔参数；省略参数查询自身状态，关闭 YZUI 后仍可使用。 */
    public static void register() {
        DebugLogger.CLIENT.entering(MODULE, "register");
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                literal("yzwc").then(literal("function").then(node(command -> report(command.getSource(), false),
                        command -> set(command.getSource(), BoolArgumentType.getBool(command, "enabled")))))));
        DebugLogger.CLIENT.debug(MODULE, "客户端命令 /yzwc function dynamic_lights 已注册");
        DebugLogger.CLIENT.exiting(MODULE, "register");
    }

    /** 补齐 Fabric 合并同名根命令后的原版展示树。 */
    public static void addCompletionNodes(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        Command<FabricClientCommandSource> displayOnly = command -> 0;
        dispatcher.register(literal("yzwc").then(literal("function").then(node(displayOnly, displayOnly))));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> node(Command<FabricClientCommandSource> query,
            Command<FabricClientCommandSource> set) {
        return literal("dynamic_lights").executes(query)
                .then(argument("enabled", BoolArgumentType.bool()).executes(set));
    }

    private static int set(FabricClientCommandSource source, boolean enabled) {
        DynamicLightsConfig.setEnabled(enabled);
        return report(source, true);
    }

    private static int report(FabricClientCommandSource source, boolean setting) {
        String action = setting ? "set" : "query";
        String state = DynamicLightsConfig.isEnabled() ? "enabled" : "disabled";
        source.sendFeedback(Component.translatable("youzaiworldcore.message.command.function." + action + "_" + state,
                Component.translatable("youzaiworldcore.message.command.function.dynamic_lights.label")));
        return Command.SINGLE_SUCCESS;
    }
}
