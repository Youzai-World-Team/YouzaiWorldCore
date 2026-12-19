package top.csituka.youzaiworldcore.mixin.skill;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import top.csituka.youzaiworldcore.skill.AttributeManager;

@Mixin(Player.class)
public class PlayerFoodExhaustionMixin {

    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float youzaiworldcore$slowSatietyConsumption(float exhaustion) {
        if (exhaustion <= 0f) return exhaustion;
        if (!((Object) this instanceof ServerPlayer player)) return exhaustion;
        return exhaustion * AttributeManager.getSatietyConsumptionMultiplier(player.getUUID());
    }
}
