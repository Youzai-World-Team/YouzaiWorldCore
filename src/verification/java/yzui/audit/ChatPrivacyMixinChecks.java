package yzui.audit;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FilterMask;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.SignedMessageBody;
import net.minecraft.network.chat.SignedMessageLink;
import org.objectweb.asm.ClassWriter;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;
import top.csituka.youzaiworldcore.chat.ExtPlayerChatMessage;

/** 真实目标变换及去签名后的消息参数、过滤结果与 ID 复制验证。 */
public final class ChatPrivacyMixinChecks {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition)
            throw new AssertionError(message);
    }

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
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        var applied = new HashSet<String>();
        byte[] messageBytes = null;
        for (String target : Files.readAllLines(Path.of(args[0]))) {
            var node = service.getClassNode(target);
            check(transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target, node),
                    "保护 Mixin 未应用：" + target);
            for (var method : node.methods)
                if (method.visibleAnnotations != null)
                    for (var annotation : method.visibleAnnotations)
                        if (annotation.desc.endsWith("/MixinMerged;"))
                            applied.add(Annotations.<String>getValue(annotation, "mixin"));
            if (target.equals("net.minecraft.network.chat.PlayerChatMessage")) {
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                messageBytes = writer.toByteArray();
            }
        }
        for (String name : Files.readAllLines(Path.of(args[1])))
            check(applied.contains(name), "保护 Mixin 未合并：" + name);
        check(messageBytes != null, "未得到变换后的消息类");
        verifyMetadata(messageBytes, Files.readAllBytes(Path.of(args[2])));
        System.out.println("聊天保护真实 Mixin 变换及元数据检查通过：" + applied.size() + " 个适配，" + checks + " 项断言。");
    }

    @SuppressWarnings("null")
    private static void verifyMetadata(byte[] bytes, byte[] helperBytes) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        ClassLoader loader = new ClassLoader(ChatPrivacyMixinChecks.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                byte[] definition = name.equals("net.minecraft.network.chat.PlayerChatMessage") ? bytes
                        : name.equals("top.csituka.youzaiworldcore.chat.ChatFormatHelper") ? helperBytes : null;
                if (definition == null)
                    return super.loadClass(name, resolve);
                Class<?> result = findLoadedClass(name);
                if (result == null)
                    result = defineClass(name, definition, 0, definition.length);
                if (resolve)
                    resolveClass(result);
                return result;
            }
        };
        Class<?> type = loader.loadClass("net.minecraft.network.chat.PlayerChatMessage");
        UUID sender = UUID.randomUUID();
        Component display = Component.literal("[i] 物品正文").withColor(0x12AB34);
        FilterMask filter = new FilterMask(10);
        filter.setFiltered(2);
        MessageSignature signature = new MessageSignature(new byte[MessageSignature.BYTES]);
        @SuppressWarnings("null")
        Object original = type.getConstructor(SignedMessageLink.class, MessageSignature.class,
                SignedMessageBody.class, Component.class, FilterMask.class).newInstance(
                        SignedMessageLink.root(sender, UUID.randomUUID()), signature,
                        new SignedMessageBody("你好 [i]", java.time.Instant.now(), 991L, LastSeenMessages.EMPTY), display,
                        filter);
        ExtPlayerChatMessage originalMetadata = (ExtPlayerChatMessage) original;
        Component header = Component.literal("Lv.42 玩家");
        @SuppressWarnings("null")
        Component id = Component.literal(UUID.randomUUID().toString());
        originalMetadata.youzaiworldcore_setArg("chat_header", header);
        originalMetadata.youzaiworldcore_setArg("chat_archive_id", id);
        originalMetadata.youzaiworldcore_setArg("conversation", Component.literal("private:receiver"));
        Object unsigned = type.getMethod("removeSignature").invoke(original);
        ExtPlayerChatMessage metadata = (ExtPlayerChatMessage) unsigned;
        check(type.getMethod("signature").invoke(unsigned) == null, "玩家消息签名未移除");
        check(type.getMethod("signature").invoke(original) == signature, "原始消息签名被修改");
        check(type.getMethod("sender").invoke(unsigned).equals(sender), "玩家身份丢失");
        check(type.getMethod("signedContent").invoke(unsigned).equals("你好 [i]"), "原始正文丢失");
        check(type.getMethod("unsignedContent").invoke(unsigned) == display, "显示正文或样式丢失");
        check(type.getMethod("filterMask").invoke(unsigned) == filter, "过滤结果丢失");
        check(metadata.youzaiworldcore_getArg("chat_header") == header, "等级姓名前缀丢失");
        check(metadata.youzaiworldcore_getArg("chat_archive_id") == id, "归档 ID 丢失");
        check(metadata.youzaiworldcore_getArg("conversation").getString().equals("private:receiver"), "频道参数丢失");
        Object another = type.getMethod("removeSignature").invoke(original);
        check(((ExtPlayerChatMessage) another).youzaiworldcore_getArg("chat_archive_id") == id, "收件人之间的归档 ID 不一致");
        Object filtered = type.getMethod("filter", boolean.class).invoke(unsigned, true);
        check(((ExtPlayerChatMessage) filtered).youzaiworldcore_getArg("chat_header") == header, "过滤后前缀丢失");
        Object modified = type.getMethod("withUnsignedContent", Component.class).invoke(filtered,
                Component.literal("新显示副本"));
        check(((ExtPlayerChatMessage) modified).youzaiworldcore_getArg("chat_archive_id") == id, "显示副本的归档 ID 丢失");
    }
}
