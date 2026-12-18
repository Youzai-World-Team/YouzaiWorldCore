package top.csituka.youzaiworldcore.mixin.dimension;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.network.DimensionTypeStreamCodecs;

/** 两端同步原版维度 JSON 的内联 type；注册表引用仍使用原版协议。 */
@Mixin(DimensionType.class)
public abstract class DimensionTypeNetworkMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/codec/ByteBufCodecs;holderRegistry(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/network/codec/StreamCodec;"))
    private static StreamCodec<RegistryFriendlyByteBuf, Holder<DimensionType>> youzaiworldcore$inlineType(
            StreamCodec<RegistryFriendlyByteBuf, Holder<DimensionType>> original) {
        return DimensionTypeStreamCodecs.extend(original);
    }
}
