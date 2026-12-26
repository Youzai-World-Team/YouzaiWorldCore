package top.csituka.youzaiworldcore.mixin.chat;

import net.minecraft.network.chat.FilterMask;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.SignedMessageBody;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

import top.csituka.youzaiworldcore.chat.ChatFormatHelper;
import top.csituka.youzaiworldcore.chat.ExtPlayerChatMessage;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 为玩家消息附加 {@code chat_header} 等参数。
 * <p>
 * 由于 {@code withUnsignedContent} / {@code filter} /
 * {@code removeUnsignedContent}
 * 都会返回<b>新的</b> PlayerChatMessage，必须把附加参数同步拷贝到新对象，
 * 否则发送阶段会丢失来源前缀。
 * </p>
 */
@Mixin(PlayerChatMessage.class)
public abstract class PlayerChatMessageMixin implements ExtPlayerChatMessage {

    private static final String MODULE = "ChatMixin.PlayerChatMessage";

    @Shadow
    @Final
    private SignedMessageBody signedBody;

    @Unique
    @Nullable
    private Map<String, net.minecraft.network.chat.Component> youzaiworldcore_args;

    @Override
    public String youzaiworldcore_getOriginal() {
        return this.signedBody.content();
    }

    @SuppressWarnings("null")
    @Override
    public void youzaiworldcore_setArg(String name, net.minecraft.network.chat.Component arg) {
        if (this.youzaiworldcore_args == null) {
            this.youzaiworldcore_args = new HashMap<>();
        }
        this.youzaiworldcore_args.put(name, arg);
    }

    @Override
    public net.minecraft.network.chat.Component youzaiworldcore_getArg(String name) {
        return this.youzaiworldcore_args == null
                ? ChatFormatHelper.EMPTY_TEXT
                : this.youzaiworldcore_args.getOrDefault(name, ChatFormatHelper.EMPTY_TEXT);
    }

    @Inject(method = "withUnsignedContent", at = @At("RETURN"))
    private void youzaiworldcore$copyData1(net.minecraft.network.chat.Component unsignedContent,
            CallbackInfoReturnable<PlayerChatMessage> cir) {
        this.youzaiworldcore$copyData(cir.getReturnValue());
    }

    @Inject(method = "filter(Lnet/minecraft/network/chat/FilterMask;)Lnet/minecraft/network/chat/PlayerChatMessage;", at = @At("RETURN"))
    private void youzaiworldcore$copyData2(FilterMask filterMask, CallbackInfoReturnable<PlayerChatMessage> cir) {
        this.youzaiworldcore$copyData(cir.getReturnValue());
    }

    @Inject(method = "removeUnsignedContent", at = @At("RETURN"))
    private void youzaiworldcore$copyData3(CallbackInfoReturnable<PlayerChatMessage> cir) {
        this.youzaiworldcore$copyData(cir.getReturnValue());
    }

    /** 去签名也会创建新对象，保留频道、来源和统一归档 ID。 */
    @Inject(method = "removeSignature", at = @At("RETURN"))
    private void youzaiworldcore$copyUnsigned(CallbackInfoReturnable<PlayerChatMessage> cir) {
        this.youzaiworldcore$copyData(cir.getReturnValue());
    }

    @Inject(method = "filter(Z)Lnet/minecraft/network/chat/PlayerChatMessage;", at = @At("RETURN"))
    private void youzaiworldcore$copyData4(boolean enabled, CallbackInfoReturnable<PlayerChatMessage> cir) {
        this.youzaiworldcore$copyData(cir.getReturnValue());
    }

    @SuppressWarnings("null")
    @Unique
    private void youzaiworldcore$copyData(PlayerChatMessage returnValue) {
        if (returnValue == null || returnValue == (Object) this
                || this.youzaiworldcore_args == null || this.youzaiworldcore_args.isEmpty()) {
            return;
        }
        var mixin = (PlayerChatMessageMixin) (Object) returnValue;
        if (mixin.youzaiworldcore_args == null) {
            mixin.youzaiworldcore_args = new HashMap<>();
        }
        mixin.youzaiworldcore_args.putAll(this.youzaiworldcore_args);
        if (DebugLogger.SERVER.isEnabled(DebugLogger.LEVEL_DEBUG)) {
            DebugLogger.SERVER.trace(MODULE, "copied {} args to new PlayerChatMessage", this.youzaiworldcore_args.size());
        }
    }
}
