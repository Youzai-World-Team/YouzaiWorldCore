package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 原版及复用原版控件的 YZUI 聊天设置中禁用安全聊天过滤按钮。 */
@Mixin(ChatOptionsScreen.class)
public abstract class ChatPrivacyChatOptionsMixin extends OptionsSubScreen {
    protected ChatPrivacyChatOptionsMixin(Screen parent, Options options, Component title) {
        super(parent, options, title);
    }

    @SuppressWarnings("null")
    @Inject(method = "addOptions", at = @At("RETURN"))
    private void youzaiworldcore$disableSecureChat(CallbackInfo ci) {
        if (!ChatPrivacyClientSettings.enabled())
            return;
        var widget = list.findOption(options.onlyShowSecureChat());
        if (widget != null)
            widget.active = false;
    }
}
