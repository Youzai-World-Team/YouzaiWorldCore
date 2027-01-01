package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.feedback.ConnectionCheck;
import top.csituka.youzaiworldcore.client.feedback.ConnectionLogs;
import top.csituka.youzaiworldcore.client.feedback.FeedbackScreen;
import top.csituka.youzaiworldcore.config.ModPaths;

/** 仅替换断线原因所在行，保留各类原版返回按钮、报告目录和服务器报告链接。 */
@Mixin(DisconnectedScreen.class)
@SuppressWarnings("null")
public abstract class DisconnectedScreenMixin extends Screen {
    @Shadow @Final private DisconnectionDetails details;
    @Shadow @Final private LinearLayout layout;
    @Unique private ConnectionLogs.Snapshot youzaiworldcore$logs;
    @Unique private FittingMultiLineTextWidget youzaiworldcore$analysis;

    protected DisconnectedScreenMixin(Component title) {
        super(title);
    }

    @ModifyArg(method = "init", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/layouts/LinearLayout;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private LayoutElement youzaiworldcore$diagnose(LayoutElement original) {
        Component reason = details.reason();
        if (youzaiworldcore$logs == null)
            youzaiworldcore$logs = ConnectionLogs.capture(ModPaths.latestLogFile(), ModPaths.clientLogFile(), reason.getString(), true);
        String key = reason.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
        Component diagnosis = Component.literal(ConnectionLogs.advice(key + " " + reason.getString()))
                .append("\n\n原始提示\n").append(reason);
        LinearLayout section = LinearLayout.vertical().spacing(6);
        section.defaultCellSetting().alignHorizontallyCenter();
        var text = section.addChild(new FittingMultiLineTextWidget(0, 0, 240, 80, diagnosis, font));
        youzaiworldcore$analysis = text;
        LinearLayout actions = section.addChild(LinearLayout.horizontal().spacing(4));
        var check = actions.addChild(Button.builder(Component.literal("检查连接"), button -> {
            button.active = false;
            text.setScrollAmount(0);
            text.setMessage(Component.literal("正在查询服务器状态…\n\n").append(diagnosis));
            ConnectionCheck.ping(youzaiworldcore$logs.address()).thenAccept(result -> minecraft.execute(() -> {
                button.active = true;
                text.setMessage(Component.literal(result + "\n\n").append(diagnosis));
                text.setScrollAmount(0);
            }));
        }).width(78).build());
        check.active = !youzaiworldcore$logs.address().isBlank();
        actions.addChild(Button.builder(Component.literal("本次日志"),
                button -> FeedbackScreen.open(this, youzaiworldcore$logs, true)).width(78).build());
        actions.addChild(Button.builder(Component.translatable("screen.youzaiworldcore.navigation.report"),
                button -> FeedbackScreen.open(this, youzaiworldcore$logs, false)).width(78).build());
        return section;
    }

    @Inject(method = "repositionElements", at = @At("HEAD"))
    private void youzaiworldcore$fitAnalysis(CallbackInfo ci) {
        if (youzaiworldcore$analysis == null) return;
        int extra = (details.report().isPresent() ? 24 : 0) + (details.bugReportLink().isPresent() ? 24 : 0);
        youzaiworldcore$analysis.setWidth(Math.min(420, width - 42));
        youzaiworldcore$analysis.setHeight(Math.clamp(height - 116 - extra, 36, 142));
        layout.arrangeElements();
    }
}
