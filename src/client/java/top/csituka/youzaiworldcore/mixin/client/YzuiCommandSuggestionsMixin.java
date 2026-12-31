package top.csituka.youzaiworldcore.mixin.client;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.chat.CommandBranchHelp;
import top.csituka.youzaiworldcore.client.chat.ChatCompletionMotion;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMotion;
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
    private ParseResults<ClientSuggestionProvider> currentParse;
    @Shadow
    private CommandSuggestions.SuggestionsList suggestions;
    @Shadow @Final private EditBox input;
    @Unique private final ChatCompletionMotion youzaiworldcore$listMotion = new ChatCompletionMotion();
    @Unique private final ChatCompletionMotion youzaiworldcore$usageMotion = new ChatCompletionMotion();
    @Unique private CommandSuggestions.SuggestionsList youzaiworldcore$lastList;
    @Unique private List<FormattedCharSequence> youzaiworldcore$lastUsage = List.of();

    /** 原版继续决定当前补全的绘制、输入和选择，退场快照只绘制，不回写候选或接收鼠标。 */
    @WrapMethod(method = "extractRenderState")
    private void youzaiworldcore$animate(GuiGraphicsExtractor g, int mx, int my, Operation<Void> original) {
        if (!YzuiTheme.enabled() || !(screen instanceof ChatScreen)) {
            original.call(g, mx, my);
            return;
        }
        boolean list = input.isFocused() && suggestions != null;
        boolean usage = input.isFocused() && !list && !commandUsage.isEmpty();
        long now = System.nanoTime();
        boolean animated = GuiAnimationController.isEnabled();
        float listAlpha = youzaiworldcore$listMotion.sample(list, animated, now);
        float usageAlpha = youzaiworldcore$usageMotion.sample(usage, animated, now);
        if (list) youzaiworldcore$lastList = suggestions;
        else if (listAlpha == 0f) youzaiworldcore$lastList = null;
        if (usage) {
            if (!youzaiworldcore$lastUsage.equals(commandUsage))
                youzaiworldcore$lastUsage = List.copyOf(commandUsage);
        } else if (usageAlpha == 0f) youzaiworldcore$lastUsage = List.of();

        if (!list && youzaiworldcore$lastList != null) {
            var previous = GuiAnimationController.pushContent(new YzuiMotion.Frame(listAlpha, 1, 0));
            try {
                youzaiworldcore$lastList.extractRenderState(g, -1, -1);
            } finally {
                GuiAnimationController.restoreContent(previous);
            }
        }
        if (!usage && !youzaiworldcore$lastUsage.isEmpty()) {
            var previous = GuiAnimationController.pushContent(new YzuiMotion.Frame(usageAlpha, 1, 0));
            try {
                youzaiworldcore$drawUsage(g, youzaiworldcore$lastUsage);
            } finally {
                GuiAnimationController.restoreContent(previous);
            }
        }
        if (!list && !usage) return;
        var previous = GuiAnimationController.pushContent(new YzuiMotion.Frame(list ? listAlpha : usageAlpha, 1, 0));
        try {
            boolean exiting = GuiAnimationController.isExiting(screen);
            original.call(g, exiting ? -1 : mx, exiting ? -1 : my);
        } finally {
            GuiAnimationController.restoreContent(previous);
        }
    }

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
            cir.setReturnValue(CommandBranchHelp.enrich(currentParse, cir.getReturnValue()));
    }

    @SuppressWarnings("null")
    @Inject(method = "extractUsage", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$usageCard(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!YzuiTheme.enabled() || !(screen instanceof ChatScreen))
            return;
        ci.cancel();
        if (!commandUsage.isEmpty()) youzaiworldcore$drawUsage(g, commandUsage);
    }

    @Unique
    @SuppressWarnings("null")
    private void youzaiworldcore$drawUsage(GuiGraphicsExtractor g, List<FormattedCharSequence> lines) {
        var l = YzuiChatRenderer.layout();
        var dock = l.dock(0);
        int height = Math.min(l.fieldY() - dock.y() - 10, 26 + lines.size() * 12);
        if (height < 26)
            return;
        int top = l.fieldY() - height - 10;
        YzuiTheme.card(g, dock.x() - 4, top - 4, dock.width() + 8, height + 8);
        g.text(font, Component.translatable("chat.youzaiworldcore.usage"), dock.x() + 4, top + 4,
                YzuiTheme.primary(), false);
        g.enableScissor(dock.x(), top + 18, dock.x() + dock.width(), top + height);
        try {
            int y = top + 20;
            for (var line : lines) {
                g.text(font, YzuiChatRenderer.text(line), dock.x() + 4, y, YzuiTheme.text(), false);
                y += 12;
            }
        } finally {
            g.disableScissor();
        }
    }
}
