package top.csituka.youzaiworldcore.mixin.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.guidebook.GuideBookClient;
import top.csituka.youzaiworldcore.network.GuideBookPackets;

/** 复用原版可修改的进度按键（默认 L），只在服务端支持手册时接管该按键。 */
@Mixin(Minecraft.class)
public final class GuideBookKeyMixin {
    @SuppressWarnings("null")
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void youzaiworldcore$openGuideBook(CallbackInfo info) {
        // 这里只借用客户端实例，不能用 try-with-resources 自动关闭整个游戏。
        Minecraft minecraft = (Minecraft) (Object) this;
        if (minecraft.player != null && minecraft.gui.screen() == null
                && ClientPlayNetworking.canSend(GuideBookPackets.Action.ID))
            while (minecraft.options.keyAdvancements.consumeClick())
                GuideBookClient.open();
    }
}
