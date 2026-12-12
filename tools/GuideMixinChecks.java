package yzui.audit;

import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/** 在真实 Minecraft 字节码上验证手册按键、HUD 及四个服务端注入，避免编译通过但加载失败。 */
public final class GuideMixinChecks {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        var service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        Mixins.addConfiguration("guide-client.mixins.json");
        Mixins.addConfiguration("guide-server.mixins.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true); phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        var targets = new LinkedHashMap<String, String>();
        String base = "top.csituka.youzaiworldcore.mixin.";
        targets.put("net.minecraft.client.Minecraft", base + "client.GuideBookKeyMixin");
        targets.put("net.minecraft.client.gui.Hud", base + "client.InventoryHudMixin");
        targets.put("net.minecraft.server.PlayerAdvancements", base + "guidebook.GuideAdvancementMixin");
        targets.put("net.minecraft.world.inventory.ResultSlot", base + "guidebook.GuideCraftingMixin");
        targets.put("net.minecraft.advancements.triggers.InventoryChangeTrigger", base + "guidebook.GuideInventoryMixin");
        targets.put("net.minecraft.world.entity.LivingEntity", base + "guidebook.GuidePickupMixin");
        Set<String> applied = new HashSet<>();
        for (var entry : targets.entrySet()) {
            var node = service.getClassNode(entry.getKey());
            if (!transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), entry.getKey(), node))
                throw new AssertionError("手册 Mixin 未变换目标：" + entry.getKey());
            for (var method : node.methods) if (method.visibleAnnotations != null)
                for (var annotation : method.visibleAnnotations) if (annotation.desc.endsWith("/MixinMerged;"))
                    applied.add(Annotations.<String>getValue(annotation, "mixin"));
            if (!applied.contains(entry.getValue())) throw new AssertionError("手册 Mixin 未合并：" + entry.getValue());
            if (entry.getKey().equals("net.minecraft.client.Minecraft")) {
                var keys = node.methods.stream().filter(method -> method.name.equals("handleKeybinds")).findFirst().orElseThrow();
                boolean injected = false;
                for (var instruction : keys.instructions) if (instruction instanceof MethodInsnNode call && call.name.contains("$openGuideBook")) injected = true;
                if (!injected) throw new AssertionError("原版按键处理没有调用手册入口");
                var guideEntry = node.methods.stream().filter(method -> method.name.contains("$openGuideBook")).findFirst().orElseThrow();
                for (var instruction : guideEntry.instructions)
                    if (instruction instanceof MethodInsnNode call && call.owner.equals("net/minecraft/client/Minecraft")
                            && call.name.equals("close"))
                        throw new AssertionError("手册按键入口不能关闭 Minecraft 客户端");
            }
            if (entry.getKey().equals("net.minecraft.client.gui.Hud")) {
                boolean rendersGuide = false;
                for (var method : node.methods) for (var instruction : method.instructions)
                    if (instruction instanceof MethodInsnNode call && call.owner.endsWith("/GuideBookHud") && call.name.equals("render")) rendersGuide = true;
                if (!rendersGuide) throw new AssertionError("HUD 目标没有合并指引绘制入口");
            }
        }
        System.out.println("手册真实 Mixin 变换通过：" + targets.size() + " 个目标、" + applied.size() + " 个注入，按键及 HUD 调用已确认。");
    }
}
