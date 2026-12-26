package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.social.PlayerEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 隐藏并禁用聊天举报按钮，保留屏蔽和显示玩家按钮；参考 No Chat Reports。 */
@Mixin(PlayerEntry.class)
public abstract class ChatPrivacyReportMixin {
    @Shadow private Button reportButton;

    @Inject(method = {"<init>", "updateHideAndShowButton"}, at = @At("RETURN"))
    private void youzaiworldcore$hideReport(CallbackInfo ci) {
        if (ChatPrivacyClientSettings.enabled() && reportButton != null) {
            reportButton.active = false;
            reportButton.visible = false;
        }
    }
}
