package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientSuggestionContext;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.chat.CommandBranchHelp;
import top.csituka.youzaiworldcore.client.accessor.YzuiSuggestionDescriptionBounds;
import top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import java.util.List;

/** 聊天补全的用途 tooltip 与语法/错误提示；其他命令输入页面继续沿用原实现。 */
@Mixin(CommandSuggestions.class)
public abstract class YzuiCommandSuggestionsMixin {
    @Shadow
    @Final
    private Screen screen;
    @Shadow
    @Final
    private Font font;
    @Shadow
    @Final
    private List<FormattedCharSequence> commandUsage;
    @Shadow
    private net.minecraft.commands.SuggestionBox.Result currentParse;
    @Shadow
    private CommandSuggestions.SuggestionsList suggestions;

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$blockDescriptionClick(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (YzuiTheme.enabled() && screen instanceof ChatScreen && suggestions != null
                && ((YzuiSuggestionDescriptionBounds) suggestions).youzaiworldcore$containsDescription(event.x(),
                        event.y()))
            cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$blockDescriptionScroll(double amount, CallbackInfoReturnable<Boolean> cir) {
        if (!YzuiTheme.enabled() || !(screen instanceof ChatScreen) || suggestions == null)
            return;
        var mc = Minecraft.getInstance();
        if (((YzuiSuggestionDescriptionBounds) suggestions).youzaiworldcore$containsDescription(
                mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow())))
            cir.setReturnValue(true);
    }

    @Inject(method = "sortSuggestions", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$branchHelp(Suggestions suggestions, CallbackInfoReturnable<List<Suggestion>> cir) {
        if (YzuiTheme.enabled() && screen instanceof ChatScreen)
            cir.setReturnValue(CommandBranchHelp.enrich(currentParse == null ? null : currentParse.parseResults(), cir.getReturnValue()));
    }

    @SuppressWarnings("null")
    @Inject(method = "extractUsage", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$usageCard(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!YzuiTheme.enabled() || !(screen instanceof ChatScreen))
            return;
        ci.cancel();
        if (commandUsage.isEmpty())
            return;
        var l = YzuiChatRenderer.layout();
        var dock = l.dock(0);
        int height = Math.min(l.fieldY() - dock.y() - 6, 26 + commandUsage.size() * 12);
        if (height < 26)
            return;
        YzuiTheme.card(g, dock.x() - 4, dock.y() - 4, dock.width() + 8, height + 8);
        g.text(font, Component.translatable("chat.youzaiworldcore.usage"), dock.x() + 4, dock.y() + 4,
                YzuiTheme.textMuted(), false);
        g.enableScissor(dock.x(), dock.y() + 18, dock.x() + dock.width(), dock.y() + height);
        try {
            int y = dock.y() + 20;
            for (var line : commandUsage) {
                g.text(font, YzuiChatRenderer.text(line), dock.x() + 4, y, YzuiTheme.text(), false);
                y += 12;
            }
        } finally {
            g.disableScissor();
        }
    }
}
