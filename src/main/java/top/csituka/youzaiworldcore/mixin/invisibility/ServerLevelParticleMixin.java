package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 只过滤真实隐身调用者产生的广播粒子，不影响附近其他玩家或环境粒子。 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelParticleMixin {
    @SuppressWarnings("null")
    @Inject(method = "sendParticles(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDIDDDD)I", at = @At("HEAD"), cancellable = true)
    private <T extends ParticleOptions> void youzaiworldcore$ownedParticles(T options, boolean longDistance,
            boolean overrideLimiter, double x, double y, double z, int count,
            double dx, double dy, double dz, double speed, CallbackInfoReturnable<Integer> cir) {
        var actor = InvisibilityManager.invisibleActor();
        if (actor != null && actor.level() == (Object) this) {
            actor.connection.send(new ClientboundLevelParticlesPacket(options, longDistance, overrideLimiter,
                    x, y, z, (float) dx, (float) dy, (float) dz, (float) speed, count));
            cir.setReturnValue(1);
        }
    }
}
