package yzui.audit;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Set;
import java.util.Objects;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/** 执行真实 Mixin/MixinExtras 变换，并逐个确认主题方法已合并至实际目标。 */
public final class YzuiMixinAudit {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        YzuiMixinService service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinExtrasBootstrap.init();
        Mixins.addConfiguration("yzui-audit.mixins.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        Set<String> applied = new HashSet<>();
        Map<String, ClassNode> transformed = new HashMap<>();
        int targets = 0;
        for (String target : Files.readAllLines(Path.of(args[0]))) {
            ClassNode node = service.getClassNode(target);
            if (!transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node)) {
                throw new AssertionError("未变换目标：" + target);
            }
            for (MethodNode method : node.methods) {
                if (method.visibleAnnotations == null) continue;
                for (AnnotationNode annotation : method.visibleAnnotations) {
                    if (annotation.desc.endsWith("/MixinMerged;")) {
                        applied.add(Annotations.<String>getValue(annotation, "mixin"));
                    }
                }
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            Path destination = Path.of(args[2], target.replace('.', '/') + ".class");
            Files.createDirectories(destination.getParent());
            Files.write(destination, writer.toByteArray());
            targets++;
            transformed.put(target, node);
        }
        var missing = new ArrayList<String>();
        for (String mixin : Files.readAllLines(Path.of(args[1]))) if (!applied.contains(mixin)) missing.add(mixin);
        if (!missing.isEmpty()) throw new AssertionError("Mixin 被跳过或未合并：" + missing);
        verifyBehaviors(service, transformed);
        System.out.println("真实 Mixin 变换通过：" + targets + " 个目标，" + applied.size() + " 个已合并适配。");
    }

    private static void verifyBehaviors(YzuiMixinService service, Map<String, ClassNode> transformed) throws Exception {
        ClassNode screen = service.getClassNode("net.minecraft.client.gui.screens.Screen");
        MethodNode frame = screen.methods.stream().filter(method -> method.name.equals("extractRenderStateWithTooltipAndSubtitles")).findFirst().orElseThrow();
        int background = -1, foreground = -1, index = 0;
        for (AbstractInsnNode instruction : frame.instructions) {
            if (instruction instanceof MethodInsnNode call) {
                if (call.name.equals("extractBackground")) background = index;
                if (call.name.equals("extractRenderState")) foreground = index;
            }
            index++;
        }
        require(background >= 0 && foreground > background, "未确认 26.3 的背景先于正文提取");
        for (String target : new String[]{"StorageScreenBase", "SettingsScreen"}) {
            ClassNode node = transformed.get("net.p3pp3rf1y.sophisticatedcore.client.gui." + target);
            require(reaches(node, "extractBackground", "top/csituka/youzaiworldcore/client/render/YzuiSophisticatedStyle", "begin", new HashSet<>()),
                    "背包背景阶段未建立主题作用域：" + target);
            require(reaches(node, "extractRenderState", "top/csituka/youzaiworldcore/client/render/YzuiSophisticatedStyle", "restore", new HashSet<>()),
                    "背包正文阶段未恢复主题作用域：" + target);
            MethodNode scope = node.methods.stream().filter(method -> method.name.contains("$withTheme")).findFirst().orElseThrow();
            require(scope.tryCatchBlocks.stream().anyMatch(block -> block.type == null), "背包异常时未执行 finally 恢复");
        }
        ClassNode editBox = transformed.get("net.minecraft.client.gui.components.EditBox");
        MethodNode field = editBox.methods.stream().filter(method -> method.name.contains("$replaceAll")).findFirst().orElseThrow();
        boolean bypass = false;
        for (AbstractInsnNode instruction : field.instructions) {
            if (instruction instanceof TypeInsnNode type && type.getOpcode() == Opcodes.INSTANCEOF
                    && type.desc.equals("mezz/jei/gui/input/GuiTextFieldFilter")) {
                AbstractInsnNode next = instruction.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                require(next != null && next.getOpcode() == Opcodes.IFEQ, "JEI 搜索框的判定未形成早退分支");
                next = Objects.requireNonNull(next).getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                bypass = next != null && next.getOpcode() == Opcodes.RETURN;
                break;
            }
        }
        require(bypass, "通用 EditBox 仍会为 JEI 的正文坐标额外绘制外框");
        ClassNode filter = transformed.get("mezz.jei.gui.input.GuiTextFieldFilter");
        int nativeForeground = 0, nativeBackground = 0;
        for (MethodNode method : filter.methods) for (AbstractInsnNode instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call) {
                if (call.owner.equals("net/minecraft/client/gui/components/EditBox") && call.name.equals("extractWidgetRenderState")) nativeForeground++;
                if (method.name.equals("extractBackgroundRenderState") && call.owner.endsWith("/ScalableDrawable") && call.name.equals("draw")) nativeBackground++;
            }
        }
        require(nativeForeground == 1 && nativeBackground == 1, "JEI 搜索的正文/外框不再各提取一次");
        for (String target : new String[]{"mezz.jei.common.gui.elements.DrawableSprite", "net.mezzdev.config.gui.textures.ConfigDrawableStatic"}) {
            ClassNode node = transformed.get(target);
            if (node == null) continue;
            require(reaches(node, "draw", "top/csituka/youzaiworldcore/client/render/YzuiJeiStyle", "sprite", new HashSet<>()),
                    "JEI 槽位或分类标签没有接入主题：" + target);
        }
        System.out.println("绘制调用链回归通过：背包两个阶段与异常恢复、JEI 搜索单外框/单正文、槽位及分类精灵入口。");
    }

    private static boolean reaches(ClassNode node, String name, String owner, String target, Set<String> visited) {
        if (!visited.add(name)) return false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals(name)) continue;
            for (AbstractInsnNode instruction : method.instructions) {
                if (!(instruction instanceof MethodInsnNode call)) continue;
                if (call.owner.equals(owner) && call.name.equals(target)) return true;
                if (call.owner.equals(node.name) && reaches(node, call.name, owner, target, visited)) return true;
            }
        }
        return false;
    }

    private static void require(boolean value, String description) {
        if (!value) throw new AssertionError(description);
    }
}
