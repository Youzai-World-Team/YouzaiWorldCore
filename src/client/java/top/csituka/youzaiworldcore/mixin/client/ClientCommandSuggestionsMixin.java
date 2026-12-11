package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.netmusic.NetMusicClientCommand;
import top.csituka.youzaiworldcore.command.ChatStyleClientCommand;
import top.csituka.youzaiworldcore.command.DynamicLightsClientCommand;

/** 补齐同名 /yzwc 根下的本机显示和音乐命令补全，覆盖单人游戏及远程服务端命令树。 */
@Mixin(value = ClientCommandInternals.class, remap = false)
public abstract class ClientCommandSuggestionsMixin {
    @Inject(method = "addCommands", at = @At("RETURN"), remap = false)
    private static void youzaiworldcore$restoreChatStyleSuggestions(
            net.minecraft.client.multiplayer.ClientPacketListener listener, CallbackInfo ci) {
        @SuppressWarnings("unchecked")
        CommandDispatcher<FabricClientCommandSource> dispatcher = (CommandDispatcher<FabricClientCommandSource>)
                (CommandDispatcher<?>) ((net.fabricmc.fabric.mixin.command.CommandBoxAccessor) listener.commandSuggestions())
                        .fabric_getDispatcher();
        ChatStyleClientCommand.addCompletionNodes(dispatcher);
        DynamicLightsClientCommand.addCompletionNodes(dispatcher);
        NetMusicClientCommand.addCompletionNodes(dispatcher);
    }

    @Inject(method = "executeCommand", at = @At("HEAD"), cancellable = true, remap = false)
    private static void youzaiworldcore$handleMusicCredential(String command, FabricClientCommandSource source,
            FabricClientCommandSource restrictedSource, CallbackInfoReturnable<Boolean> result) {
        if (NetMusicClientCommand.handleSecretCommand(command, source, restrictedSource == null)) {
            result.setReturnValue(true);
        }
    }
}
