package yzui.audit;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.FieldInsnNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import top.csituka.youzaiworldcore.client.dimension.DimensionNames;
import top.csituka.youzaiworldcore.network.DimensionsPayload;

/** 不启动窗口的真实客户端 Mixin 变换、名称更新和数据包边界检查。 */
public final class DimensionClientMixinChecks {
    @SuppressWarnings("null")
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        var service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinExtrasBootstrap.init();
        Mixins.addConfiguration("dimension-client-audit.mixins.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        var target = "net.minecraft.client.multiplayer.ClientPacketListener";
        var node = service.getClassNode(target);
        if (!transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node))
            throw new AssertionError("客户端未变换");
        var setter = node.methods.stream().filter(method -> method.name.equals("youzaiworldcore$setLevels")).findFirst()
                .orElseThrow();
        boolean written = false;
        for (var instruction : setter.instructions)
            if (instruction instanceof FieldInsnNode field
                    && field.getOpcode() == Opcodes.PUTFIELD && field.name.equals("levels")
                    && field.desc.equals("Ljava/util/Set;"))
                written = true;
        if (!written)
            throw new AssertionError("客户端维度列表未接入原版字段");

        @SuppressWarnings("null")
        var payload = new DimensionsPayload(List.of(new DimensionsPayload.Entry("example:world", "原名称")));
        @SuppressWarnings("null")
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            DimensionsPayload.STREAM_CODEC.encode(buf, payload);
            DimensionNames.apply(DimensionsPayload.STREAM_CODEC.decode(buf));
            if (!DimensionNames.display("example:world").getString().equals("原名称"))
                throw new AssertionError("首次名称同步");
            DimensionNames.apply(new DimensionsPayload(List.of(new DimensionsPayload.Entry("example:world", "新名称"))));
            if (!DimensionNames.display("example:world").getString().equals("新名称"))
                throw new AssertionError("在线名称更新");
            DimensionNames.clear();
            if (!DimensionNames.display("example:world").getString().equals("example:world"))
                throw new AssertionError("断开连接清理名称");
            buf.clear();
            buf.writeVarInt(-1);
            try {
                DimensionsPayload.STREAM_CODEC.decode(buf);
                throw new AssertionError("接受负数条目");
            } catch (IllegalArgumentException expected) {
            }
            buf.clear();
            buf.writeVarInt(4097);
            try {
                DimensionsPayload.STREAM_CODEC.decode(buf);
                throw new AssertionError("接受过多条目");
            } catch (IllegalArgumentException expected) {
            }
        } finally {
            buf.release();
        }
        System.out.println("客户端维度列表真实 Mixin、在线名称同步和数据包边界检查通过");
    }
}
