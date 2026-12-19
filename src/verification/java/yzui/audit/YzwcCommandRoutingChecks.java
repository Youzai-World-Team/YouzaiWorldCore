package yzui.audit;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals;
import net.minecraft.network.chat.Component;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import top.csituka.youzaiworldcore.command.YzwcClientCommandRouting;
import top.csituka.youzaiworldcore.highlightitem.HighLightCommands;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** 对实际 Fabric 执行器复现第 5 字符错误，并加载真实 Mixin 变换后的执行器验证修复。 */
@SuppressWarnings("null")
public final class YzwcCommandRoutingChecks {
    private static int checks;
    private static int localRuns;

    private static void check(boolean result, String message) {
        checks++;
        if (!result) throw new AssertionError(message);
    }

    private static CommandDispatcher<FabricClientCommandSource> dispatcher() {
        var dispatcher = new CommandDispatcher<FabricClientCommandSource>();
        var root = literal("yzwc");
        root.then(literal("function").then(literal("dynamic_lights")
                .executes(_ -> ++localRuns)
                .then(argument("enabled", BoolArgumentType.bool()).executes(_ -> ++localRuns))));
        root.then(literal("chat_style").executes(_ -> ++localRuns)
                .then(literal("plain").executes(_ -> ++localRuns)));
        root.then(literal("settings").then(literal("size")
                .then(argument("value", IntegerArgumentType.integer(1, 100)).executes(_ -> ++localRuns))));
        root.then(literal("map").executes(_ -> ++localRuns).then(literal("shared")));
        root.then(literal("reload"));
        dispatcher.register(root);
        dispatcher.register(literal("unrelated").executes(_ -> ++localRuns));
        return dispatcher;
    }

    private static Class<?> transformedExecutor() throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        var service = (YzuiMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinExtrasBootstrap.init();
        Mixins.addConfiguration("command-routing-audit.mixins.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        String target = ClientCommandInternals.class.getName();
        var node = service.getClassNode(target);
        check(transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node),
                "实际 Fabric 命令执行器已变换");
        boolean routed = false;
        for (var method : node.methods) for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.name.equals("shouldForward")
                    && call.owner.equals("top/csituka/youzaiworldcore/command/YzwcClientCommandRouting")) routed = true;
        }
        check(routed, "分流接入实际 executeCommand 的 HEAD 注入");
        var writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        var loader = new ClassLoader(YzwcCommandRoutingChecks.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(target)) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    var loaded = findLoadedClass(name);
                    if (loaded == null) loaded = defineClass(name, bytes, 0, bytes.length);
                    if (resolve) resolveClass(loaded);
                    return loaded;
                }
            }
        };
        return loader.loadClass(target);
    }

    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var errors = new ArrayList<Component>();
        var source = (FabricClientCommandSource) Proxy.newProxyInstance(
                FabricClientCommandSource.class.getClassLoader(), new Class<?>[]{FabricClientCommandSource.class},
                (_, method, values) -> {
                    if (method.getName().equals("sendError")) errors.add((Component) values[0]);
                    return null;
                });
        var dispatcher = dispatcher();
        ClientCommandInternals.setActiveDispatcher(dispatcher);
        check(ClientCommandInternals.executeCommand("yzwc md list", source, null), "原 Fabric 拦截服务端 md 指令");
        check(errors.size() == 1 && errors.getFirst().getString().contains("5"), "复现用户的第 5 字符错误");
        errors.clear();

        var executor = transformedExecutor();
        executor.getMethod("setActiveDispatcher", CommandDispatcher.class).invoke(null, dispatcher);
        var execute = executor.getMethod("executeCommand", String.class, FabricClientCommandSource.class,
                FabricClientCommandSource.class);
        for (String command : List.of("yzwc", "yzwc md list",
                "yzwc md import 存档 minecraft:overworld example:world true", "yzwc md create example:new normal 1234",
                "yzwc backup list", "yzwc guidebook list", "yzwc reload", "yzwc map shared list",
                "yzwc function future_server_option true", "yzwc future_feature value", "yzwc md invalid")) {
            int before = localRuns;
            check(!(boolean) execute.invoke(null, command, source, null), "服务端原样接收：" + command);
            check(errors.isEmpty() && localRuns == before, "转发不执行本机动作、不产生客户端假错误：" + command);
        }
        for (String command : List.of("yzwc function dynamic_lights", "yzwc function dynamic_lights true",
                "yzwc function dynamic_lights false", "yzwc chat_style", "yzwc chat_style plain",
                "yzwc settings size 40", "yzwc map", "unrelated")) {
            int before = localRuns;
            check((boolean) execute.invoke(null, command, source, null), "保留本机执行：" + command);
            check(localRuns == before + 1 && errors.isEmpty(), "本机动作仅执行一次：" + command);
        }
        for (String command : List.of("yzwc function dynamic_lights invalid", "yzwc chat_style plain extra",
                "yzwc settings size invalid", "yzwc settings size 101")) {
            int before = localRuns;
            check((boolean) execute.invoke(null, command, source, null), "本机参数错误由 Fabric 处理：" + command);
            check(errors.size() == 1 && localRuns == before, "保留本机错误，不执行或转发：" + command);
            errors.clear();
        }
        check(!YzwcClientCommandRouting.shouldForward("yzwc_extra md list", dispatcher, source), "不拦截相似根名称");
        check(!YzwcClientCommandRouting.shouldForward("yzwc:other md list", dispatcher, source), "不拦截其他命名空间根");
        check(YzwcClientCommandRouting.shouldForward("yzwc md list", null, source), "无客户端树仍可交给服务端");
        check(!(boolean) execute.invoke(null, "yzwc md list", source, source), "消息点击来源仍交给服务端权限检查");
        var highlights = new CommandDispatcher<FabricClientCommandSource>();
        new HighLightCommands().register();
        ClientCommandRegistrationCallback.EVENT.invoker().register(highlights, null);
        int[] ambiguities = {0};
        highlights.findAmbiguities((parent, child, sibling, inputs) -> ambiguities[0]++);
        check(ambiguities[0] == 0, "真实高亮命令树的预设颜色与 custom 无歧义");
        for (String color : List.of("default", "blue", "yellow", "red", "green", "BLUE", "ReD", "custom 1 2 3 0.5")) {
            var parsed = highlights.parse("yzwc settings highlight_item color " + color, source);
            check(!parsed.getReader().canRead() && parsed.getContext().getCommand() != null, "保留实际颜色命令解析：" + color);
        }
        check(!YzwcClientCommandRouting.shouldForward("yzwc settings highlight_item color invalid", highlights, source),
                "非法本机颜色不会被转发给服务端");
        System.out.println("真实 Fabric 第5字符错误复现与 Mixin 分流回归通过：" + checks + " 项断言。");
    }
}
