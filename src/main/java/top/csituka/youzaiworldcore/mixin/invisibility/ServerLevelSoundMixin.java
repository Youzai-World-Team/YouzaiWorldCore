package top.csituka.youzaiworldcore.mixin.invisibility;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 根据排除的玩家、发声实体和真实调用上下文过滤声音，保留本人本地播放。 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSoundMixin {
        @SuppressWarnings("null")
        @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
        private void youzaiworldcore$ownedPositionalSound(Entity excluded, double x, double y, double z,
                        Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed,
                        CallbackInfo ci) {
                ServerPlayer actor = excluded instanceof ServerPlayer player && InvisibilityManager.isInvisible(player)
                                ? player
                                : InvisibilityManager.invisibleActor();
                if (actor != null && actor.level() == (Object) this) {
                        if (excluded != actor)
                                actor.connection.send(new ClientboundSoundPacket(sound, category,
                                                x, y, z, volume, pitch, seed));
                        ci.cancel();
                }
        }

        @SuppressWarnings("null")
        @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
        private void youzaiworldcore$ownedEntitySound(Entity excluded, Entity target, Holder<SoundEvent> sound,
                        SoundSource category, float volume, float pitch, long seed, CallbackInfo ci) {
                ServerPlayer actor = target instanceof ServerPlayer player && InvisibilityManager.isInvisible(player)
                                ? player
                                : excluded instanceof ServerPlayer player && InvisibilityManager.isInvisible(player)
                                                ? player
                                                : InvisibilityManager.invisibleActor();
                if (actor != null && actor.level() == (Object) this) {
                        if (excluded != actor)
                                actor.connection.send(new ClientboundSoundEntityPacket(sound, category,
                                                target, volume, pitch, seed));
                        ci.cancel();
                }
        }
}
