package top.csituka.youzaiworldcore.mixin.chat;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import top.csituka.youzaiworldcore.chat.ChatMessageStyle;

/** 命令成功、失败和管理员广播保留实际执行者，模组命令反馈标记发送模组。 */
@Mixin(CommandSourceStack.class)
public abstract class CommandSourceStackChatMixin {
    @ModifyArg(method = { "sendSystemMessage",
            "sendFailure" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/CommandSource;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"), index = 0)
    private Component youzaiworldcore$formatCommandOutput(Component message) {
        return ChatMessageStyle.system(message, (CommandSourceStack) (Object) this);
    }

    @ModifyArg(method = "sendSystemMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"), index = 0)
    private Component youzaiworldcore$formatCommandOutputToPlayer(Component message) {
        return ChatMessageStyle.system(message, (CommandSourceStack) (Object) this);
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "sendSuccess(Ljava/util/function/Supplier;Z)V")
    private void youzaiworldcore$formatSuccess(java.util.function.Supplier<Component> message, boolean informAdmins,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        original.call((java.util.function.Supplier<Component>) () -> ChatMessageStyle.system(message.get(),
                (CommandSourceStack) (Object) this), informAdmins);
    }

    @Redirect(method = "broadcastToAdmins", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private static MutableComponent youzaiworldcore$replaceAdminOutput(@NonNull String key, Object @NonNull [] args,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) net.minecraft.server.MinecraftServer server,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) net.minecraft.commands.CommandSource sender) {
        if ("chat.type.admin".equals(key) && args.length == 2 && args[1] instanceof Component message) {
            CommandSourceStack source = sender instanceof net.minecraft.server.level.ServerPlayer player
                    ? player.createCommandSourceStack()
                    : new CommandSourceStack(sender, net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec2.ZERO,
                            server.overworld(), net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS,
                            args[0] instanceof Component name ? name : Component.literal(String.valueOf(args[0])), server);
            return ChatMessageStyle.system(message, source).copy();
        }
        return Component.translatable(key, args);
    }
}
