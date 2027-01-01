package top.csituka.youzaiworldcore.mixin.client;

import io.netty.channel.ChannelFuture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import top.csituka.youzaiworldcore.client.feedback.ConnectionLogs;
import top.csituka.youzaiworldcore.config.ModPaths;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.accessor.ConnectScreenCancelAccess;
import top.csituka.youzaiworldcore.client.render.YzuiLoadingIndicator;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 将连接服务器时的等待提示也统一为左下角几何加载指示器与状态文字。 */
@Mixin(ConnectScreen.class)
public class ConnectScreenMixin implements ConnectScreenCancelAccess {

    @Shadow
    private Component status;
    @Shadow
    private volatile Connection connection;
    @Shadow
    private ChannelFuture channelFuture;
    @Shadow
    private boolean aborted;

    @Inject(method = "connect", at = @At("HEAD"))
    private void youzaiworldcore$beginConnection(Minecraft client, ServerAddress address,
            ServerData server, TransferState transfer, CallbackInfo ci) {
        ConnectionLogs.begin(address.toString(), ModPaths.latestLogFile());
    }

    /** 移除原版居中的取消按钮，连接状态改由 ESC 操作。 */
    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$removeCancelButton(CallbackInfo ci) {
        if (ClientExternalSettings.usesNewLayout()) ci.cancel();
    }

    /** 标记连接界面允许使用 ESC 取消。 */
    @Inject(method = "shouldCloseOnEsc", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$allowEscapeCancel(CallbackInfoReturnable<Boolean> cir) {
        if (ClientExternalSettings.usesNewLayout()) cir.setReturnValue(true);
    }

    /** 屏蔽连接界面原版的居中状态文字。 */
    @SuppressWarnings("null")
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
    private void youzaiworldcore$suppressCenteredStatus(GuiGraphicsExtractor graphics,
            Font font, Component text,
            int x, int y, int color) {
        if (!ClientExternalSettings.usesNewLayout())
            graphics.centeredText(font, text, x, y, color);
    }

    /** 在连接等待界面左下角绘制几何加载指示器与实时状态。 */
    @SuppressWarnings("null")
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void youzaiworldcore$drawLoadingStatus(GuiGraphicsExtractor graphics,
            int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (!ClientExternalSettings.usesNewLayout()) return;
        int centerY = YzuiLoadingIndicator.draw(graphics);

        if (this.status != null) {
            int textX = YzuiLoadingIndicator.TEXT_X;
            int textY = centerY - Minecraft.getInstance().font.lineHeight / 2;
            graphics.text(Minecraft.getInstance().font, this.status, textX, textY,
                    ARGB.white(255), true);
        }
    }

    /** 执行原版取消按钮的完整连接中止流程，由 Screen 的 ESC 处理器调用。 */
    @Override
    public void youzaiworldcore$cancelConnection() {
        ConnectionLogs.clear();
        synchronized (this) {
            this.aborted = true;
            if (this.channelFuture != null) {
                this.channelFuture.cancel(true);
                this.channelFuture = null;
            }
            if (this.connection != null) {
                this.connection.disconnect(ConnectScreen.ABORT_CONNECTION);
            }
        }

        DebugLogger.CLIENT.debug("ConnectScreen", "已通过 ESC 取消服务器连接");
    }
}
