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
import top.csituka.youzaiworldcore.client.accessor.YzuiChatHistoryView;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.util.DebugLogger;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.chat.ChatHudController;

/** 沿用原版 ChatScreen，布局与皮肤随 YZUI 总开关回退。 */
@Mixin(ChatScreen.class)
@SuppressWarnings("null")
public abstract class YzuiChatScreenMixin extends Screen {
    @Shadow protected EditBox input;
    @Shadow private CommandSuggestions commandSuggestions;
    @Unique private ChatHudController youzaiworldcore$controller;
    protected YzuiChatScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void youzaiworldcore$layoutInput(CallbackInfo ci) {
        if (!YzuiTheme.enabled()) return;
        var l = YzuiChatRenderer.layout();
        // 使用原版有边框的内边距与完整命中区域；边框精灵由聊天 EditBox Mixin 放行主题底板。
        input.setBordered(true);
        input.setRectangle(l.textWidth() + 8, 22, l.textX() - 4, l.fieldY());
        input.setTextColor(YzuiTheme.text());
        input.setTextColorUneditable(YzuiTheme.textMuted());
        input.setTextShadow(true);
        youzaiworldcore$controller = new ChatHudController((ChatScreen) (Object) this, input, commandSuggestions, font);
        for (var widget : youzaiworldcore$controller.widgets()) addRenderableWidget(widget);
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
        var mc = Minecraft.getInstance();
        if (youzaiworldcore$controller != null) youzaiworldcore$controller.update();
        input.setTextColor(YzuiTheme.text());
        input.setTextColorUneditable(YzuiTheme.textMuted());
        YzuiChatRenderer.panel(g, mc.font, !((YzuiChatHistoryView) mc.gui.hud.getChat()).youzaiworldcore$hasVisibleMessages(),
                input.getValue().startsWith("/"));
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hudKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null && youzaiworldcore$controller.key(event)) cir.setReturnValue(true);
    }
    @WrapOperation(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean youzaiworldcore$focusedCompletion(CommandSuggestions suggestions, KeyEvent event, Operation<Boolean> original) {
        return youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused() ? original.call(suggestions, event) : false;
    }
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void youzaiworldcore$visibleCompletion(CommandSuggestions suggestions, GuiGraphicsExtractor g, Operation<Void> original) {
        if (youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused()) original.call(suggestions, g);
    }
    @WrapOperation(method = "mouseScrolled", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseScrolled(D)Z"))
    private boolean youzaiworldcore$focusedCompletionScroll(CommandSuggestions suggestions, double amount, Operation<Boolean> original) {
        return (youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused()) && original.call(suggestions, amount);
    }
    @WrapOperation(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean youzaiworldcore$focusedCompletionClick(CommandSuggestions suggestions, MouseButtonEvent event, Operation<Boolean> original) {
        return (youzaiworldcore$controller == null || youzaiworldcore$controller.inputFocused()) && original.call(suggestions, event);
    }
    @Inject(method = "removed", at = @At("HEAD"))
    private void youzaiworldcore$commitDrag(CallbackInfo ci) {
        if (youzaiworldcore$controller != null) youzaiworldcore$controller.release();
    }
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$hudClick(MouseButtonEvent event, boolean actuallyClick, CallbackInfoReturnable<Boolean> cir) {
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null && youzaiworldcore$controller.click(event)) cir.setReturnValue(true);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double x, double y) {
        return youzaiworldcore$controller != null && youzaiworldcore$controller.drag(event) || super.mouseDragged(event, x, y);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        return youzaiworldcore$controller != null && youzaiworldcore$controller.release() || super.mouseReleased(event);
    }
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void youzaiworldcore$hudOverlay(GuiGraphicsExtractor g, CallbackInfo ci) {
        int mx = g.mouseX();
        int my = g.mouseY();
        float delta = g.partialTicks();
        if (YzuiTheme.enabled() && youzaiworldcore$controller != null) youzaiworldcore$controller.overlay(g, mx, my);
    }
}
