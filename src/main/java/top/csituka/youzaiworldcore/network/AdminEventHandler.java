package top.csituka.youzaiworldcore.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.command.EventCommand;
import top.csituka.youzaiworldcore.config.ChargedCreeperConfig;
import top.csituka.youzaiworldcore.config.LaowuMemeConfig;
import top.csituka.youzaiworldcore.event.ManagedEvent;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.Change;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.Query;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.SetChance;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.SetCooldown;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.Toggle;
import top.csituka.youzaiworldcore.network.AdminEventStatePayload.Result;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 在服务端线程授权并更新事件模块，回传当前配置。 */
@SuppressWarnings("null")
final class AdminEventHandler {
    private AdminEventHandler() {
    }

    static boolean mayConfigure(ServerPlayer player, CommandSourceStack source) {
        return ServerPlayNetworking.canSend(player, AdminEventStatePayload.ID)
                && EventCommand.canQuery(source) && EventCommand.canSet(source);
    }

    static void handle(ServerPlayer player, AdminEventRequestPayload request) {
        if (player.hasDisconnected() || !ServerPlayNetworking.canSend(player, AdminEventStatePayload.ID)) {
            return;
        }
        var source = player.createCommandSourceStack();
        if (!AdminMenuHandler.mayOpen(player, source) || !mayConfigure(player, source)) {
            ServerPlayNetworking.send(player, new AdminEventStatePayload(request.requestId(), Result.DENIED, 0, 0, 0));
            return;
        }

        Result result;
        try {
            result = apply(request.change()) ? Result.SUCCESS : Result.INVALID;
            if (result == Result.SUCCESS && !(request.change() instanceof Query)) {
                DebugLogger.SERVER.notice("AdminEvent", "管理员 {} 通过界面调整了全局事件：{}",
                        player.getScoreboardName(), request.change());
            }
        } catch (RuntimeException error) {
            DebugLogger.SERVER.exception("AdminEvent", "更新全局事件", error);
            result = Result.FAILED;
        }

        int enabled = 0;
        for (ManagedEvent event : ManagedEvent.values()) {
            if (event.isEnabled()) {
                enabled |= event.bit();
            }
        }
        ServerPlayNetworking.send(player, new AdminEventStatePayload(request.requestId(), result, enabled,
                ChargedCreeperConfig.getChance(), LaowuMemeConfig.getCooldownSeconds()));
    }

    private static boolean apply(Change change) {
        switch (change) {
            case Query _ -> {
            }
            case Toggle toggle -> toggle.event().setEnabled(toggle.enabled());
            case SetChance chance -> {
                double value = chance.chance();
                if (!(value >= 0.0 && value <= 1.0)) {
                    return false;
                }
                ChargedCreeperConfig.setChance(value);
            }
            case SetCooldown cooldown -> {
                if (cooldown.seconds() < LaowuMemeConfig.MIN_COOLDOWN_SECONDS) {
                    return false;
                }
                LaowuMemeConfig.setCooldownSeconds(cooldown.seconds());
            }
        }
        return true;
    }
}
