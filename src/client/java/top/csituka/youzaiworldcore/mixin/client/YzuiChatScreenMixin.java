package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.util.DebugLogger;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.chat.ChatHudController;

/** 沿用原版 ChatScreen，布局与皮肤随 YZUI 总开关回退。 */
@Mixin(ChatScreen.class)
@SuppressWarnings("null")
public abstract class YzuiChatScreenMixin extends Screen
        implements top.csituka.youzaiworldcore.client.accessor.YzuiChatDraftAccess {
    @Shadow
    protected EditBox input;
    @Shadow
    private CommandSuggestions commandSuggestions;
    @Unique
    private ChatHudController youzaiworldcore$controller;
    @Unique
    private boolean youzaiworldcore$submitted;

    protected YzuiChatScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void youzaiworldcore$layoutInput(CallbackInfo ci) {
        if (!YzuiTheme.enabled())
            return;
        youzaiworldcore$submitted = false;
        var l = YzuiChatRenderer.layout();
        // 使用原版有边框的内边距与完整命中区域；边框精灵由聊天 EditBox Mixin 放行主题底板。
        input.setBordered(true);
        input.setRectangle(l.textWidth() + 8, 22, l.textX() - 4, l.fieldY());
        input.setTextColor(YzuiTheme.text());
        input.setTextColorUneditable(YzuiTheme.textMuted());
        input.setTextShadow(true);
        youzaiworldcore$controller = new ChatHudController((ChatScreen) (Object) this, input, commandSuggestions, font);
        for (var widget : youzaiworldcore$controller.widgets())
            addRenderableWidget(widget);
        // 窗口大小变化会改变换行宽度；只刷新显示副本，保留历史和签名。
        Minecraft.getInstance().gui.hud.getChat().rescaleChat();
        DebugLogger.CLIENT.debug("YzuiChat", "聊天侧栏布局：{}×{}", l.width(), l.height());
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 10))
    private int youzaiworldcore$visibleSuggestions(int original) {
        return YzuiTheme.enabled() ? YzuiChatRenderer.layout().suggestionLimit() : original;
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void youzaiworldcore$sidePanel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color,
            Operation<Void> original) {
        if (!YzuiTheme.enabled()) {
            original.call(g, x0, y0, x1, y1, color);
            return;
        }
        if (youzaiworldcore$controller != null)
            youzaiworldcore$controller.background(g);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hudKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null && youzaiworldcore$controller.key(event))
            cir.setReturnValue(true);
    }

    @WrapOperation(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean youzaiworldcore$focusedCompletion(CommandSuggestions suggestions, KeyEvent event,
            Operation<Boolean> original) {
        return youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused()
                ? original.call(suggestions, event)
                : false;
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void youzaiworldcore$visibleCompletion(CommandSuggestions suggestions, GuiGraphicsExtractor g, int mx,
            int my, Operation<Void> original) {
        if (youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused())
            original.call(suggestions, g, mx, my);
    }

    @WrapOperation(method = "mouseScrolled", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseScrolled(D)Z"))
    private boolean youzaiworldcore$focusedCompletionScroll(CommandSuggestions suggestions, double amount,
            Operation<Boolean> original) {
        return (youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused())
                && original.call(suggestions, amount);
    }

    @WrapOperation(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean youzaiworldcore$focusedCompletionClick(CommandSuggestions suggestions, MouseButtonEvent event,
            Operation<Boolean> original) {
        return (youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused())
                && original.call(suggestions, event);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void youzaiworldcore$commitDrag(CallbackInfo ci) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null && !youzaiworldcore$submitted)
            top.csituka.youzaiworldcore.client.chat.ChatHudState.draft(input.getValue());
    }

    @Inject(method = "resize", at = @At("HEAD"))
    private void youzaiworldcore$resizeDraft(int w, int h, CallbackInfo ci) {
        if (YzuiTheme.enabled() && input != null)
            top.csituka.youzaiworldcore.client.chat.ChatHudState.draft(input.getValue());
    }

    @Override
    public void youzaiworldcore$closeForDamage() {
        if (input == null)
            return;
        top.csituka.youzaiworldcore.client.chat.ChatHudState.draft(input.getValue());
        Minecraft.getInstance().gui.setScreen(null);
    }

    @WrapOperation(method = "handleChatInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;sendChat(Ljava/lang/String;)V"))
    private void youzaiworldcore$sendChannel(net.minecraft.client.multiplayer.ClientPacketListener connection,
            String text, Operation<Void> original) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null) {
            var channel = top.csituka.youzaiworldcore.client.chat.ChatHudState.channel();
            if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
                    .canSend(top.csituka.youzaiworldcore.network.ChatChannelPayload.ID))
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
                        .send(new top.csituka.youzaiworldcore.network.ChatChannelPayload(
                                channel == top.csituka.youzaiworldcore.chat.ChatConversation.Channel.COMMAND
                                        ? top.csituka.youzaiworldcore.chat.ChatConversation.Channel.ALL
                                        : channel,
                                top.csituka.youzaiworldcore.client.chat.ChatHudState.target(), text));
            else if (channel != top.csituka.youzaiworldcore.chat.ChatConversation.Channel.ALL) {
                top.csituka.youzaiworldcore.client.chat.ChatHudState.draft(text);
                top.csituka.youzaiworldcore.client.chat.ChatHudState.feedback("当前服务器不支持此聊天频道。");
                return;
            }
            youzaiworldcore$submitted = true;
            top.csituka.youzaiworldcore.client.chat.ChatHudState.sent(text);
        }
        original.call(connection, text);
    }

    @WrapOperation(method = "handleChatInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;sendCommand(Ljava/lang/String;)V"))
    private void youzaiworldcore$sendCommand(net.minecraft.client.multiplayer.ClientPacketListener connection,
            String text, Operation<Void> original) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null) {
            youzaiworldcore$submitted = true;
            top.csituka.youzaiworldcore.client.chat.ChatHudState.sent("/" + text);
        }
        original.call(connection, text);
    }

    @WrapOperation(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ChatScreen;moveInHistory(I)V"))
    private void youzaiworldcore$emptyHistory(ChatScreen screen, int direction, Operation<Void> original) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null)
            youzaiworldcore$controller.history(direction);
        else
            original.call(screen, direction);
    }

    @WrapOperation(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;captureClickableText(Lnet/minecraft/client/gui/ActiveTextCollector;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V"))
    private void youzaiworldcore$bubbleClick(net.minecraft.client.gui.components.ChatComponent chat,
            net.minecraft.client.gui.ActiveTextCollector collector, int height, int ticks,
            net.minecraft.client.gui.components.ChatComponent.DisplayMode mode, Operation<Void> original) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null)
            youzaiworldcore$controller.capture(collector);
        else
            original.call(chat, collector, height, ticks, mode);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$historyScroll(double x, double y, double horizontal, double vertical,
            CallbackInfoReturnable<Boolean> cir) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null
                && youzaiworldcore$controller.scroll(x, y, vertical))
            cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hudClick(MouseButtonEvent event, boolean actuallyClick,
            CallbackInfoReturnable<Boolean> cir) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null && youzaiworldcore$controller.click(event))
            cir.setReturnValue(true);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double x, double y) {
        return youzaiworldcore$controller != null && youzaiworldcore$controller.drag(event)
                || super.mouseDragged(event, x, y);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return youzaiworldcore$controller != null && youzaiworldcore$controller.release() || super.mouseReleased(event);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void youzaiworldcore$hudOverlay(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null)
            youzaiworldcore$controller.overlay(g, mx, my);
    }
}
