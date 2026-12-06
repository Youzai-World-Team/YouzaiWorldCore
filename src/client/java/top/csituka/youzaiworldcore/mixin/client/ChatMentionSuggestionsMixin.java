package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** 普通聊天中补全 @在线玩家，沿用原版 Tab、滚动与建议选择链路。 */
@Mixin(CommandSuggestions.class)
@SuppressWarnings("null")
public abstract class ChatMentionSuggestionsMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private EditBox input;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow private boolean keepSuggestions, allowSuggestions;
    @Inject(method = "updateCommandInfo", at = @At("RETURN"))
    private void youzaiworldcore$mentions(CallbackInfo ci) {
        if (!YzuiTheme.enabled() || !(minecraft.gui.screen() instanceof ChatScreen) || keepSuggestions || minecraft.getConnection() == null) return;
        String text = input.getValue(); int cursor = input.getCursorPosition();
        if (text.startsWith("/") || cursor == 0) return;
        int start = text.lastIndexOf('@', cursor - 1);
        if (start < 0 || start > 0 && (Character.isLetterOrDigit(text.charAt(start - 1)) || text.charAt(start - 1) == '_')) return;
        String prefix = text.substring(start + 1, cursor);
        if (!prefix.matches("[\\p{L}\\p{N}_]*")) return;
        var range = StringRange.between(start, cursor);
        var players = minecraft.getConnection().getOnlinePlayers().stream().map(player -> player.getProfile().name())
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).sorted(String.CASE_INSENSITIVE_ORDER)
                .map(name -> new Suggestion(range, "@" + name, Component.translatable("chat.youzaiworldcore.hud.mention_suggest", name))).toList();
        pendingSuggestions = CompletableFuture.completedFuture(new Suggestions(range, players));
        if (allowSuggestions && minecraft.options.autoSuggestions().get()) ((CommandSuggestions) (Object) this).showSuggestions(false);
    }
}
