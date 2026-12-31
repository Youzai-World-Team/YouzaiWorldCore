package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.suggestion.Suggestion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.chat.CommandBranchHelp;
import top.csituka.youzaiworldcore.client.accessor.YzuiSuggestionDescriptionBounds;
import top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import java.util.List;

/** 补全皮肤与固定用途区；保留原版选中、Tab、滚动、朗读及玩家头像绘制链路。 */
@Mixin(CommandSuggestions.SuggestionsList.class)
@SuppressWarnings("null")
public abstract class YzuiSuggestionListMixin implements YzuiSuggestionDescriptionBounds {
    @Shadow @Final private Rect2i rect;
    @Shadow @Final private List<Suggestion> suggestionList;
    @Shadow private int current;

    @Override
    public boolean youzaiworldcore$containsDescription(double x, double y) {
        var dock = YzuiChatRenderer.layout().dock(rect.getHeight());
        return dock.descriptionHeight() >= 12 && x >= dock.x() - 4 && x < dock.x() + dock.width() + 4
                && y >= dock.descriptionY() && y < dock.descriptionY() + dock.descriptionHeight();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void youzaiworldcore$dock(CommandSuggestions owner, int x, int y, int width,
            List<Suggestion> suggestions, boolean narrate, CallbackInfo ci) {
        if (!youzaiworldcore$enabled()) return;
        var dock = YzuiChatRenderer.layout().dock(rect.getHeight());
        rect.setX(dock.x());
        rect.setY(dock.y());
        rect.setWidth(dock.width());
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void youzaiworldcore$listCard(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        if (!youzaiworldcore$enabled()) return;
        var dock = YzuiChatRenderer.layout().dock(rect.getHeight());
        int bottom = dock.descriptionHeight() >= 12 ? dock.descriptionY() + dock.descriptionHeight()
                : rect.getY() + rect.getHeight() + 4;
        RoundedRect.fill(g, rect.getX() - 4, rect.getY() - 4, rect.getWidth() + 8,
                bottom - rect.getY() + 4, 9, YzuiTheme.palette().surface());
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void youzaiworldcore$vanillaFills(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color,
            Operation<Void> original) {
        // 省去上下滚动标记和矩形行底。分组行在原版更新鼠标选中后随文字绘制。
        if (!youzaiworldcore$enabled())
            original.call(g, x0, y0, x1, y1, color);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;II)V"))
    private void youzaiworldcore$tooltip(GuiGraphicsExtractor g, Font font, Component text, int x, int y,
            Operation<Void> original) {
        if (!youzaiworldcore$enabled() || YzuiChatRenderer.layout().dock(rect.getHeight()).descriptionHeight() < 12)
            original.call(g, font, text, x, y);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void youzaiworldcore$description(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        if (!youzaiworldcore$enabled() || suggestionList.isEmpty()) return;
        var dock = YzuiChatRenderer.layout().dock(rect.getHeight());
        if (dock.descriptionHeight() < 12) return;
        Font font = Minecraft.getInstance().font;
        Component description = CommandBranchHelp.tooltip(suggestionList.get(current));
        int height = dock.descriptionHeight();
        int y = dock.descriptionY() + (height >= 18 ? 5 : 1);
        RoundedRect.pill(g, dock.x() + 4, dock.descriptionY() - 2, dock.width() - 8, 1, YzuiTheme.outlineVariant());
        g.enableScissor(dock.x(), y, dock.x() + dock.width(), dock.descriptionY() + height - 3);
        try {
            if (height >= 28) {
                g.text(font, Component.translatable("chat.youzaiworldcore.description"), dock.x() + 4, y,
                        YzuiTheme.primary(), false);
                y += 12;
            }
            for (var line : font.split(description, Math.max(4, dock.width() - 8))) {
                g.text(font, YzuiChatRenderer.text(line), dock.x() + 4, y, YzuiTheme.text(), false);
                y += 10;
            }
        } finally {
            g.disableScissor();
        }
        if (mx >= dock.x() && mx <= dock.x() + dock.width()
                && my >= dock.descriptionY() && my <= dock.descriptionY() + height)
            g.setTooltipForNextFrame(font, description, mx, my);
    }

    private static boolean youzaiworldcore$enabled() {
        return YzuiTheme.enabled() && Minecraft.getInstance().gui.screen() instanceof ChatScreen;
    }
}
