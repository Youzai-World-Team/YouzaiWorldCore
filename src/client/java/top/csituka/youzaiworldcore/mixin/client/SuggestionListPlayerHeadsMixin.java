package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.suggestion.Suggestion;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.accessor.CommandSuggestionPlayerLookup;
import top.csituka.youzaiworldcore.client.chat.YzuiChatLayout;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 聊天补全沿用频道分组行，玩家建议附带皮肤头像。 */
@Mixin(CommandSuggestions.SuggestionsList.class)
public abstract class SuggestionListPlayerHeadsMixin {
    @Shadow @Final private Rect2i rect;
    @Unique
    private static final int PLAYER_ICON_SIZE = PlayerFaceExtractor.SKIN_HEAD_WIDTH;
    @Unique
    private Map<String, PlayerInfo> youzaiworldcore$players = Map.of();
    @Unique private int youzaiworldcore$rowStep;

    // 原版在构造列表、绘制和鼠标命中时分别使用固定行距。窗口重排时会重新创建列表。
    @ModifyConstant(method = {"<init>", "extractRenderState", "mouseClicked"}, constant = @Constant(intValue = 12))
    private int youzaiworldcore$lineHeight(int original) {
        if (youzaiworldcore$rowStep == 0) {
            boolean themed = YzuiTheme.enabled() && Minecraft.getInstance().gui.screen() instanceof ChatScreen;
            youzaiworldcore$rowStep = themed ? YzuiChatLayout.SUGGESTION_STEP : original;
        }
        return youzaiworldcore$rowStep;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void youzaiworldcore$collectPlayers(CommandSuggestions owner, int x, int y, int width,
            List<Suggestion> suggestions, boolean narrate, CallbackInfo ci) {
        var lookup = (CommandSuggestionPlayerLookup) owner;
        var players = new HashMap<String, PlayerInfo>();
        for (Suggestion suggestion : suggestions) {
            String text = suggestion.getText();
            var player = lookup.youzaiworldcore$findSuggestionPlayer(text);
            if (player != null) {
                players.put(text, player);
            }
        }
        youzaiworldcore$players = players;
    }

    @SuppressWarnings("null")
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
    private void youzaiworldcore$drawPlayerSuggestion(GuiGraphicsExtractor graphics, Font font, String text,
            int x, int y, int color, Operation<Void> original) {
        var player = youzaiworldcore$players.get(text);
        boolean themed = YzuiTheme.enabled() && Minecraft.getInstance().gui.screen() instanceof ChatScreen;
        if (themed) {
            int top = y - 2; // 原版文字距行顶两个 GUI 单位。
            int height = youzaiworldcore$rowStep - YzuiListRow.GAP;
            boolean selected = color == -256;
            YzuiListRow.vertical(top == rect.getY(), top + youzaiworldcore$rowStep == rect.getY() + rect.getHeight())
                    .draw(graphics, rect.getX(), top, rect.getWidth(), height, 0, false, selected, 1);
            x = rect.getX() + YzuiListRow.PADDING;
            y = top + (height - font.lineHeight) / 2;
            color = selected ? YzuiTheme.onPrimaryContainer() : YzuiTheme.text();
        }
        if (player != null) {
            PlayerFaceExtractor.extractRenderState(graphics, player.getSkin(), x, y, PLAYER_ICON_SIZE);
            x += CommandSuggestionPlayerLookup.PLAYER_ICON_INSET;
        }
        if (themed) {
            YzuiTheme.label(graphics, font, Component.literal(text), x, y,
                    rect.getX() + rect.getWidth() - x - YzuiListRow.PADDING, color, false);
        } else {
            original.call(graphics, font, text, x, y, color);
        }
    }
}
