package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.netmusic.NetMusicClientCommand;

/** 输入本机音乐密钥时，即使服务端声明了远程补全，也不发送补全请求。 */
@Mixin(ClientSuggestionProvider.class)
abstract class NetMusicCommandCompletionMixin {
    @Inject(method = "customSuggestion", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$skipMusicCredential(CommandContext<?> context,
            CallbackInfoReturnable<CompletableFuture<Suggestions>> callback) {
        String input = context.getInput();
        if (NetMusicClientCommand.isSecretChat(input) || NetMusicClientCommand.isSecretCommand(input)) {
            callback.setReturnValue(Suggestions.empty());
        }
    }
}
