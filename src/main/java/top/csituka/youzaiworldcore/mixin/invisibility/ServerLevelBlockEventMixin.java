package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 将真实隐身交互者的动画只发给本人，不保留任何跨维度的坐标标记。 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelBlockEventMixin {
    @SuppressWarnings("null")
    @Inject(method = "blockEvent", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$ownedBlockEvent(BlockPos pos, Block block, int type, int data, CallbackInfo ci) {
        var actor = InvisibilityManager.invisibleActor();
        if (actor != null && actor.level() == (Object) this) {
            actor.connection.send(new ClientboundBlockEventPacket(pos, block, type, data));
            ci.cancel();
        }
    }
}
