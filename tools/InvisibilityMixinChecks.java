package yzui.audit;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import org.objectweb.asm.ClassWriter;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/** 在真实 26.3 字节码上检查隐身与既有聊天注入一起变换，并保留包访问器用于运行检查。 */
public final class InvisibilityMixinChecks {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.SERVER);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.SERVER);
        var service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinExtrasBootstrap.init();
        Mixins.addConfiguration("invisibility-check.mixins.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        var applied = new HashSet<String>();
        for (String target : Files.readAllLines(Path.of(args[0]))) {
            var node = service.getClassNode(target);
            if (!transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node))
                throw new AssertionError("目标未应用隐身 Mixin：" + target);
            for (var method : node.methods) if (method.visibleAnnotations != null)
                for (var annotation : method.visibleAnnotations) if (annotation.desc.endsWith("/MixinMerged;"))
                    applied.add(Annotations.<String>getValue(annotation, "mixin"));
            if (target.equals("net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket")) {
                var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                var file = Path.of(args[2], target.replace('.', '/') + ".class");
                Files.createDirectories(file.getParent());
                Files.write(file, writer.toByteArray());
            }
        }
        for (String name : Files.readAllLines(Path.of(args[1]))) if (!applied.contains(name))
            throw new AssertionError("隐身 Mixin 未合并：" + name);
        System.out.println("真实隐身与聊天 Mixin 变换通过：" + applied.size() + " 个适配。");
    }
}
