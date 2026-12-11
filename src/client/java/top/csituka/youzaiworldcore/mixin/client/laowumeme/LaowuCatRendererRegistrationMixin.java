package top.csituka.youzaiworldcore.mixin.client.laowumeme;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.laowumeme.geo.LaowuCatRenderer;

/** 资源重载创建渲染器后替换原版猫，保留注册表中其他生物与模组的渲染器。 */
@Mixin(EntityRenderers.class)
public abstract class LaowuCatRendererRegistrationMixin {
    @Inject(method = "createEntityRenderers", at = @At("RETURN"), cancellable = true)
    private static void youzaiworldcore$replaceCat(EntityRendererProvider.Context context,
            CallbackInfoReturnable<Map<EntityType<?>, EntityRenderer<?, ?>>> callback) {
        var renderers = new HashMap<>(callback.getReturnValue());
        renderers.put(EntityTypes.CAT, new LaowuCatRenderer(context));
        callback.setReturnValue(Map.copyOf(renderers));
    }
}
