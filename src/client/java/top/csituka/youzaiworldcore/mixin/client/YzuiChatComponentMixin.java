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

/** 聊天侧栏外观与布局；不接管原版消息历史、签名或点击处理。 */
@Mixin(ChatComponent.class)
public abstract class YzuiChatComponentMixin implements YzuiChatHistoryView {
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;
    @Shadow public abstract boolean isChatFocused();
    @Shadow public abstract int getLinesPerPage();

    @Override
    public boolean youzaiworldcore$hasVisibleMessages() { return !trimmedMessages.isEmpty(); }

    @Inject(method = "getWidth()I", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$sideWidth(CallbackInfoReturnable<Integer> cir) {
        if (YzuiTheme.enabled()) cir.setReturnValue(YzuiChatRenderer.layout().textWidth());
    }

    @Inject(method = "getHeight()I", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$sideHeight(CallbackInfoReturnable<Integer> cir) {
        if (!YzuiTheme.enabled()) return;
        float scale = YzuiChatRenderer.scale();
        int available = isChatFocused() ? YzuiChatRenderer.layout().messageHeight()
                : Math.max(9, YzuiChatRenderer.backgroundBottom() - 8);
        int height = Math.max(9, (int) (available / scale));
        cir.setReturnValue(isChatFocused() ? height : Math.min(height, cir.getReturnValue()));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"))
    private void youzaiworldcore$compactSurface(GuiGraphicsExtractor g, Font font, int ticks, int mx, int my,
            ChatComponent.DisplayMode mode, boolean insertions, CallbackInfo ci) {
        if (YzuiTheme.enabled() && !mode.foreground)
            YzuiChatRenderer.compact(g, trimmedMessages, chatScrollbarPos, getLinesPerPage(), ticks);
    }

    @ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V", at = @At("HEAD"), argsOnly = true)
    private ChatComponent.ChatGraphicsAccess youzaiworldcore$themeAccess(ChatComponent.ChatGraphicsAccess graphics) {
        return YzuiTheme.enabled() ? YzuiChatRenderer.access(graphics) : graphics;
    }

    @ModifyArg(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(F)I"), index = 0)
    private float youzaiworldcore$sideBottom(float original) {
        return YzuiTheme.enabled() && isChatFocused()
                ? YzuiChatRenderer.layout().messageBottom() / YzuiChatRenderer.scale() : original;
    }
}
