package yzui.audit;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/** 在真实目标字节码上验证聊天注入点和继承方法，防止只通过 javac 却无法加载。 */
public final class ChatMixinChecks {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        var service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinExtrasBootstrap.init();
        Mixins.addConfiguration("chat-client.mixins.json");
        Mixins.addConfiguration("chat-server.mixins.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true); phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        var applied = new HashSet<String>();
        for (String target : Files.readAllLines(Path.of(args[0]))) {
            var node = service.getClassNode(target);
            if (!transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node))
                throw new AssertionError("目标未应用聊天 Mixin：" + target);
            for (var method : node.methods) if (method.visibleAnnotations != null)
                for (var annotation : method.visibleAnnotations) if (annotation.desc.endsWith("/MixinMerged;"))
                    applied.add(Annotations.<String>getValue(annotation, "mixin"));
        }
        for (String name : Files.readAllLines(Path.of(args[1]))) if (!applied.contains(name))
            throw new AssertionError("聊天 Mixin 未合并：" + name);
        System.out.println("真实聊天 Mixin 变换通过：" + applied.size() + " 个适配。");
    }
}
