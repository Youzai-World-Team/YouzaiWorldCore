package top.csituka.youzaiworldcore.mixin.client.dynamiclight;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLights;

/** 让玩家、掉落物和其他实体也受到附近动态光源照明，包含覆写方块光的实体渲染器。 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererDynamicLightMixin {
    @ModifyReturnValue(method = "getPackedLightCoords(Lnet/minecraft/world/entity/Entity;F)I", at = @At("RETURN"))
    private int youzaiworldcore$dynamicLight(int original, Entity entity, float partialTick) {
        return DynamicLights.apply(entity, partialTick, original);
    }
}
