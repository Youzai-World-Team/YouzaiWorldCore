package top.csituka.youzaiworldcore.mixin.client.chat.privacy;

import java.util.List;
import com.mojang.serialization.Codec;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;

/** 聊天保护开启时，安全聊天过滤固定关闭；保留原始选项供保护关闭后使用。 */
@Mixin(Options.class)
public abstract class ChatPrivacyOptionsMixin {
    @Unique
    private OptionInstance<Boolean> youzaiworldcore$unsignedChatOption;

    @SuppressWarnings("null")
    @Inject(method = "onlyShowSecureChat", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$allowUnsigned(CallbackInfoReturnable<OptionInstance<Boolean>> cir) {
        if (!ChatPrivacyClientSettings.enabled())
            return;
        if (youzaiworldcore$unsignedChatOption == null) {
            youzaiworldcore$unsignedChatOption = new OptionInstance<>("options.onlyShowSecureChat",
                    OptionInstance.cachedConstantTooltip(
                            Component.translatable("chat.youzaiworldcore.privacy.secure_chat_disabled")),
                    OptionInstance.BOOLEAN_TO_STRING, new OptionInstance.Enum<>(List.of(false), Codec.BOOL), false,
                    value -> {
                    });
        }
        cir.setReturnValue(youzaiworldcore$unsignedChatOption);
    }
}
