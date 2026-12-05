package top.csituka.youzaiworldcore.mixin.client.dynamiclight;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightRegion;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLights;

/** 将创建时的光场绑定到区块编译区域，异步编译期间不读取可变实体集合。 */
@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionMixin implements DynamicLightRegion {
    @Shadow @Final private ClientLevel level;
    @Unique private DynamicLights.Snapshot youzaiworldcore$lightSnapshot;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void youzaiworldcore$captureLights(CallbackInfo ci) {
        youzaiworldcore$lightSnapshot = DynamicLights.snapshotFor(level);
    }

    @Override
    public DynamicLights.Snapshot youzaiworldcore$dynamicLightSnapshot() {
        return youzaiworldcore$lightSnapshot;
    }
}
