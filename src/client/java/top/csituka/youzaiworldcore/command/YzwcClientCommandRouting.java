package top.csituka.youzaiworldcore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import org.jspecify.annotations.Nullable;

/** 按实际客户端执行器分流 /yzwc，服务端分支仍由服务端验证权限和参数。 */
public final class YzwcClientCommandRouting {
    private YzwcClientCommandRouting() {
    }

    /**
     * 判断 Fabric 是否应将原始命令交给服务端；只解析命令，不执行或重新发送数据包。
     * 本机可执行命令及其明确的参数错误继续使用 Fabric 的执行、报错和确认流程。
     */
    public static boolean shouldForward(String command,
            @Nullable CommandDispatcher<FabricClientCommandSource> dispatcher, FabricClientCommandSource source) {
        var reader = new StringReader(command);
        if (!reader.readUnquotedString().equals("yzwc") || (reader.canRead() && reader.peek() != ' ')) {
            return false;
        }
        if (dispatcher == null) {
            return true;
        }
        var parsed = dispatcher.parse(command, source);
        if (parsed.getContext().getLastChild().getCommand() != null) {
            return false;
        }
        var builtIn = CommandSyntaxException.BUILT_IN_EXCEPTIONS;
        for (var entry : parsed.getExceptions().entrySet()) {
            var type = entry.getValue().getType();
            if (type != builtIn.dispatcherUnknownCommand() && type != builtIn.dispatcherParseException()
                    && hasExecution(entry.getKey())) {
                return false;
            }
        }
        // 客户端没有执行器时，包括镜像遗漏的新分支，由服务端权威命令树解析。
        return true;
    }

    private static boolean hasExecution(CommandNode<FabricClientCommandSource> node) {
        return node.getCommand() != null || node.getChildren().stream().anyMatch(YzwcClientCommandRouting::hasExecution);
    }
}
