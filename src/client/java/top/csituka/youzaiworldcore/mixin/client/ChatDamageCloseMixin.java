package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.accessor.YzuiChatDraftAccess;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 伤害包覆盖护盾/吸收伤害；生命同步补充没有伤害动画的掉血情况。 */
@Mixin(ClientPacketListener.class)
@SuppressWarnings("null")
public abstract class ChatDamageCloseMixin {
    @Unique private float youzaiworldcore$lastHealth = Float.NaN;
    @Inject(method = "handleDamageEvent", at = @At("RETURN"))
    private void youzaiworldcore$damage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && packet.entityId() == mc.player.getId()) youzaiworldcore$close();
    }
    @Inject(method = "handleSetHealth", at = @At("RETURN"))
    private void youzaiworldcore$health(ClientboundSetHealthPacket packet, CallbackInfo ci) {
        if (!Float.isNaN(youzaiworldcore$lastHealth) && packet.getHealth() < youzaiworldcore$lastHealth) youzaiworldcore$close();
        youzaiworldcore$lastHealth = packet.getHealth();
    }
    @Unique private static void youzaiworldcore$close() {
        var mc = Minecraft.getInstance();
        if (YzuiTheme.enabled() && mc.gui.screen() instanceof YzuiChatDraftAccess chat) chat.youzaiworldcore$closeForDamage();
    }
}
