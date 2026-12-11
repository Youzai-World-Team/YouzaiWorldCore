package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在游戏 HUD 上显示提及/关键词提醒；聊天打开时由聊天屏幕绘制最上层提醒。 */
@Mixin(Hud.class)
public abstract class ChatHudAlertMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void youzaiworldcore$alerts(GuiGraphicsExtractor g, CallbackInfo ci) {
        DeltaTracker delta = g.deltaTracker();
        var mc = Minecraft.getInstance();
        if (mc.player != null && !(mc.gui.screen() instanceof ChatScreen))
            top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer.alerts(g, mc.font);
    }
}
