package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer;
import top.csituka.youzaiworldcore.client.accessor.YzuiChatHistoryView;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import java.util.List;
import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.client.chat.ChatHudState;
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** 聊天侧栏外观与布局；不接管原版消息历史、签名或点击处理。 */
@Mixin(ChatComponent.class)
public abstract class YzuiChatComponentMixin implements YzuiChatHistoryView {
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;
    @Shadow public abstract boolean isChatFocused();
    @Shadow public abstract int getLinesPerPage();

    @Override
    public boolean youzaiworldcore$hasVisibleMessages() { return !trimmedMessages.isEmpty(); }
    @Override public boolean youzaiworldcore$isAtBottom() { return chatScrollbarPos == 0; }
    @Override public List<GuiMessage.Line> youzaiworldcore$visibleLines() { return List.copyOf(trimmedMessages.subList(Math.min(chatScrollbarPos, trimmedMessages.size()), Math.min(trimmedMessages.size(), chatScrollbarPos + getLinesPerPage()))); }

    @Inject(method = "addMessageToQueue", at = @At("HEAD"))
    private void youzaiworldcore$observe(GuiMessage message, CallbackInfo ci) { ChatHudState.observe(message); }

    @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$filter(GuiMessage message, CallbackInfo ci) {
        ChatHudState.observe(message);
        if (YzuiTheme.enabled() && !ChatHudState.accepts(message)) ci.cancel();
    }

    @ModifyConstant(method = "addMessageToQueue", constant = @Constant(intValue = 100))
    private int youzaiworldcore$historyLimit(int original) { return ChatHudSettings.HISTORY_LIMIT; }
    @ModifyConstant(method = "addMessageToDisplayQueue", constant = @Constant(intValue = 100))
    private int youzaiworldcore$lineLimit(int original) { return ChatHudSettings.HISTORY_LIMIT * 32; }
    @Inject(method = "clearMessages", at = @At("RETURN"))
    private void youzaiworldcore$clear(boolean inputs, CallbackInfo ci) { ChatHudState.clear(); }
    @Inject(method = "getScale", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$scale(CallbackInfoReturnable<Double> cir) {
        if (YzuiTheme.enabled()) cir.setReturnValue(Math.max(.01, cir.getReturnValue()) * YzHudSettings.getScale(YzHudComponent.CHAT));
    }

    @Inject(method = "getWidth()I", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$sideWidth(CallbackInfoReturnable<Integer> cir) {
        if (YzuiTheme.enabled()) cir.setReturnValue(YzuiChatRenderer.layout().textWidth());
    }

    @Inject(method = "getHeight()I", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$sideHeight(CallbackInfoReturnable<Integer> cir) {
        if (!YzuiTheme.enabled()) return;
        float scale = YzuiChatRenderer.scale();
        int available = YzuiChatRenderer.layout().messageHeight();
        var mc = Minecraft.getInstance();
        if (isChatFocused() && mc.player != null && mc.player.chatAbilities().hasAnyRestrictions())
            available -= Math.round((float) (9 * (1 + mc.options.chatLineSpacing().get())) * scale);
        cir.setReturnValue(Math.max(0, (int) (available / scale)));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$compactSurface(GuiGraphicsExtractor g, Font font, int ticks, int mx, int my,
            ChatComponent.DisplayMode mode, boolean insertions, CallbackInfo ci) {
        if (!YzuiTheme.enabled()) return;
        if (!mode.foreground && !YzHudSettings.isEnabled(YzHudComponent.CHAT)) { ci.cancel(); return; }
        if (!mode.foreground)
            YzuiChatRenderer.compact(g, trimmedMessages, chatScrollbarPos, getLinesPerPage(), ticks);
        var l = YzuiChatRenderer.layout();
        g.enableScissor(l.textX() - 4, l.y() + l.headerHeight(), l.x() + l.width() - 4, l.messageBottom() + 10);
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("RETURN"))
    private void youzaiworldcore$readVisible(GuiGraphicsExtractor g, Font font, int ticks, int mx, int my,
            ChatComponent.DisplayMode mode, boolean insertions, CallbackInfo ci) {
        if (!YzuiTheme.enabled()) return;
        g.disableScissor();
        if (mode.foreground) youzaiworldcore$visibleLines().forEach(line -> ChatHudState.seen(line.parent()));
    }

    @ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V", at = @At("HEAD"), argsOnly = true)
    private ChatComponent.DisplayMode youzaiworldcore$pin(ChatComponent.DisplayMode mode) {
        return YzuiTheme.enabled() && ChatHudSettings.pinned() && !mode.foreground ? ChatComponent.DisplayMode.FOREGROUND : mode;
    }

    @ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V", at = @At("HEAD"), argsOnly = true)
    private ChatComponent.ChatGraphicsAccess youzaiworldcore$themeAccess(ChatComponent.ChatGraphicsAccess graphics) {
        return YzuiTheme.enabled() ? YzuiChatRenderer.access(graphics) : graphics;
    }

    @ModifyArg(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(F)I"), index = 0)
    private float youzaiworldcore$sideBottom(float original) {
        return YzuiTheme.enabled()
                ? YzuiChatRenderer.layout().messageBottom() / YzuiChatRenderer.scale() : original;
    }
}
