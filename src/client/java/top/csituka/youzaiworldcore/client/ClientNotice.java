package top.csituka.youzaiworldcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/** 页面请求的非阻塞反馈。由客户端线程在收到结果时提交，开关只影响原版通知的外观。 */
public enum ClientNotice {
    MAIL("screen.youzaiworldcore.navigation.mail"),
    TITLE("screen.youzaiworldcore.title_management.title"),
    ACCOUNT("screen.youzaiworldcore.account_management.error_title"),
    REGISTER("screen.youzaiworldcore.register.error_title"),
    RESET("screen.youzaiworldcore.password_reset.error_title"),
    COSMETIC("screen.youzaiworldcore.cosmetic_settings.title"),
    MUSIC("screen.youzaiworldcore.navigation.music");

    private final SystemToast.SystemToastId id = new SystemToast.SystemToastId();
    private final String title;

    ClientNotice(String title) {
        this.title = title;
    }

    /** 服务器文字按纯文本处理，无消息的后台同步不会创建通知。 */
    public void show(String message) {
        if (message != null && !message.isBlank()) show(Component.literal(message));
    }

    /** 各页面独立更新已有通知，连续失败不会在队列中累积。 */
    public void show(Component message) {
        SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(), id, Component.translatable(title), message);
    }
}
