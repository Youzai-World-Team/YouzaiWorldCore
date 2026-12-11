package top.csituka.youzaiworldcore.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;

/** 在 26.4 命令执行管线中保留菜单需要的执行结果，不绕过权限与解析校验。 */
public final class CommandExecution {
    private final MinecraftServer server;

    private CommandExecution(MinecraftServer server) { this.server = server; }

    public static CommandExecution forServer(MinecraftServer server) {
        return new CommandExecution(server);
    }

    public int execute(String command, CommandSourceStack source) {
        int[] result = {0};
        server.getCommands().performPrefixedCommand(source.withCallback((success, value) -> {
            if (success) result[0] = value;
        }, net.minecraft.commands.CommandResultCallback::chain), command);
        return result[0];
    }
}
