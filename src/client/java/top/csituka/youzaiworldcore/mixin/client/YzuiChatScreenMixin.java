package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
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

/** 沿用原版 ChatScreen，布局与皮肤随 YZUI 总开关回退。 */
@Mixin(ChatScreen.class)
@SuppressWarnings("null")
public abstract class YzuiChatScreenMixin {
    @Shadow protected EditBox input;

    @Inject(method = "init", at = @At("RETURN"))
    private void youzaiworldcore$layoutInput(CallbackInfo ci) {
        if (!YzuiTheme.enabled()) return;
        var l = YzuiChatRenderer.layout();
        // 使用原版有边框的内边距与完整命中区域；边框精灵由聊天 EditBox Mixin 放行主题底板。
        input.setBordered(true);
        input.setRectangle(l.textWidth() + 8, 22, l.textX() - 4, l.fieldY());
        input.setTextColor(YzuiTheme.text());
        input.setTextColorUneditable(YzuiTheme.textMuted());
        input.setTextShadow(false);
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
        input.setTextColor(YzuiTheme.text());
        input.setTextColorUneditable(YzuiTheme.textMuted());
        YzuiChatRenderer.panel(g, mc.font, !((YzuiChatHistoryView) mc.gui.hud.getChat()).youzaiworldcore$hasVisibleMessages(),
                input.getValue().startsWith("/"));
    }
}
