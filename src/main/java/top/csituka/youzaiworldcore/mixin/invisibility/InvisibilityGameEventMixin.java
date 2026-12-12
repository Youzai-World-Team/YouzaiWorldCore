package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 隐身者的脚步、容器等事件不会触发幽匿感测体或监守者的振动感知。 */
@Mixin(ServerLevel.class)
public abstract class InvisibilityGameEventMixin {
    @Inject(method = "gameEvent(Lnet/minecraft/core/Holder;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$noHiddenVibrations(Holder<GameEvent> event, Vec3 pos,
            GameEvent.Context context, CallbackInfo ci) {
        if (context.sourceEntity() != null && InvisibilityManager.isInvisible(context.sourceEntity())
                || InvisibilityManager.invisibleActor() != null) ci.cancel();
    }
}
