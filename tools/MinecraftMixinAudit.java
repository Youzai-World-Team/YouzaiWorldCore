package yzui.audit;

import com.google.gson.JsonParser;
import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/** 使用实际 Minecraft 与依赖字节码变换全部已注册 Mixin，报告缺失的可选目标与注入失败。 */
public final class MinecraftMixinAudit {
    public static void main(String[] args) throws Exception {
        String side = args[0];
        Path output = Path.of(args[1]);
        MixinBootstrap.init();
        var selectedSide = side.equals("server") ? MixinEnvironment.Side.SERVER : MixinEnvironment.Side.CLIENT;
        MixinEnvironment.getCurrentEnvironment().setSide(selectedSide);
        MixinEnvironment.getDefaultEnvironment().setSide(selectedSide);
        var service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinExtrasBootstrap.init();
        var targets = new LinkedHashSet<String>();
        var expected = new LinkedHashSet<String>();
        var skipped = new ArrayList<String>();
        var metadata = JsonParser.parseReader(new java.io.InputStreamReader(
                service.getResourceAsStream("fabric.mod.json"))).getAsJsonObject();
        for (var entry : metadata.getAsJsonArray("mixins")) {
            String name;
            if (entry.isJsonPrimitive()) name = entry.getAsString();
            else {
                var object = entry.getAsJsonObject();
                if (object.has("environment") && !object.get("environment").getAsString().equals(side)) continue;
                name = object.get("config").getAsString();
            }
            var config = JsonParser.parseReader(new java.io.InputStreamReader(service.getResourceAsStream(name))).getAsJsonObject();
            String prefix = config.get("package").getAsString() + ".";
            for (String section : List.of("mixins", side)) {
                if (!config.has(section)) continue;
                for (var value : config.getAsJsonArray(section)) {
                    String mixin = prefix + value.getAsString();
                    ClassNode node = service.getClassNode(mixin);
                    var annotation = Annotations.getInvisible(node, org.spongepowered.asm.mixin.Mixin.class);
                    List<Type> classes = Annotations.getValue(annotation, "value");
                    List<String> names = Annotations.getValue(annotation, "targets");
                    var selected = new ArrayList<String>();
                    if (classes != null) for (Type type : classes) selected.add(type.getClassName());
                    if (names != null) selected.addAll(names);
                    boolean optional = Annotations.getInvisible(node, org.spongepowered.asm.mixin.Pseudo.class) != null;
                    int available = 0;
                    for (String target : selected) {
                        try { service.getClassNode(target); targets.add(target); available++; }
                        catch (ClassNotFoundException exception) {
                            if (!optional) throw new AssertionError("必需 Mixin 目标缺失：" + mixin + " -> " + target, exception);
                        }
                    }
                    if (available > 0) expected.add(mixin); else skipped.add(mixin);
                }
            }
            Mixins.addConfiguration(name);
        }
        if (args.length > 2) {
            String requested = args[2];
            targets.removeIf(target -> !target.equals(requested));
            for (String mixin : new ArrayList<>(expected)) {
                var node = service.getClassNode(mixin);
                var annotation = Annotations.getInvisible(node, org.spongepowered.asm.mixin.Mixin.class);
                List<Type> classes = Annotations.getValue(annotation, "value");
                List<String> names = Annotations.getValue(annotation, "targets");
                boolean matches = classes != null && classes.stream().anyMatch(type -> type.getClassName().equals(requested))
                        || names != null && names.contains(requested);
                if (!matches) expected.remove(mixin);
            }
            if (targets.isEmpty()) throw new AssertionError("没有已注册的 Mixin 目标：" + requested);
        }
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true); phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        var applied = new HashSet<String>();
        var failures = new ArrayList<String>();
        for (String target : targets) {
            try {
                ClassNode node = service.getClassNode(target);
                transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node);
                for (var method : node.methods) if (method.visibleAnnotations != null)
                    for (var annotation : method.visibleAnnotations) if (annotation.desc.endsWith("/MixinMerged;"))
                        applied.add(Annotations.<String>getValue(annotation, "mixin"));
                ClassWriter writer = new ClassWriter(0); node.accept(writer);
                Path destination = output.resolve(target.replace('.', '/') + ".class");
                Files.createDirectories(destination.getParent()); Files.write(destination, writer.toByteArray());
            } catch (Throwable error) {
                failures.add(target + ": " + error);
                error.printStackTrace();
            }
        }
        System.out.println("SKIPPED OPTIONAL: " + skipped);
        System.out.println("FAILED TARGETS: " + failures);
        var missing = new LinkedHashSet<>(expected); missing.removeAll(applied);
        System.out.println("MISSING MIXINS: " + missing);
        System.out.println("Mixin audit " + side + ": targets=" + targets.size() + ", applied=" + applied.size()
                + ", optional=" + skipped.size() + ", failures=" + failures.size());
        if (!failures.isEmpty() || !missing.isEmpty()) System.exit(1);
    }
}
