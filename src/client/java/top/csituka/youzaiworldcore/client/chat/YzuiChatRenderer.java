package top.csituka.youzaiworldcore.client.chat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import top.csituka.youzaiworldcore.client.higherchat.SharedStorage;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiPalette;

import java.util.List;
import java.util.function.Consumer;

/** YZUI 聊天外观。原版仍负责文本交互、签名标记、队列提示和输入法。 */
@SuppressWarnings("null")
public final class YzuiChatRenderer {
    private YzuiChatRenderer() { }

    public static YzuiChatLayout layout() {
        var mc = Minecraft.getInstance();
        return YzuiChatLayout.of(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(),
                ChatComponent.getWidth(mc.options.chatWidth().get()),
                ChatComponent.getHeight(mc.options.chatHeightFocused().get()));
    }

    public static float scale() {
        return Math.max(0.01f, Minecraft.getInstance().options.chatScale().get().floatValue());
    }

    public static int backgroundBottom() {
        return layout().screenHeight() - Math.max(40, SharedStorage.getOptimalChatMargin());
    }

    /** 展开面板及输入底板；窗口外保持世界画面。 */
    public static void panel(GuiGraphicsExtractor g, Font font, boolean empty, boolean command) {
        var l = layout();
        YzuiTheme.card(g, l.x(), l.y(), l.width(), l.height());
        g.text(font, Component.translatable("chat.youzaiworldcore.title"), l.textX(), l.y() + 10,
                YzuiTheme.text(), false);
        g.fill(l.textX(), l.y() + YzuiChatLayout.HEADER - 2, l.x() + l.width() - YzuiChatLayout.INSET,
                l.y() + YzuiChatLayout.HEADER - 1, YzuiTheme.outlineVariant());
        YzuiTheme.field(g, l.textX() - 4, l.fieldY(), l.textWidth() + 8, 22, false, true, true, 1f);
        var hint = Component.translatable(command ? "chat.youzaiworldcore.command_keys" : "chat.youzaiworldcore.message_keys");
        g.text(font, font.plainSubstrByWidth(hint.getString(), l.textWidth()), l.textX(), l.fieldY() + 27,
                YzuiTheme.textMuted(), false);
        if (empty)
            g.text(font, font.plainSubstrByWidth(Component.translatable("chat.youzaiworldcore.empty").getString(),
                    l.textWidth()), l.textX(), l.y() + YzuiChatLayout.HEADER + 12, YzuiTheme.textMuted(), false);
    }

    /** 未展开时按原版每行寿命淡出，保留聊天背景透明度设置和 HUD 避让。 */
    public static void compact(GuiGraphicsExtractor g, List<GuiMessage.Line> lines, int scroll, int perPage, int ticks) {
        var l = layout();
        float scale = scale();
        var mc = Minecraft.getInstance();
        int lineHeight = (int) (9 * (mc.options.chatLineSpacing().get() + 1));
        int bottom = backgroundBottom();
        float opacity = mc.options.textBackgroundOpacity().get().floatValue();
        for (int i = Math.min(lines.size() - scroll, perPage) - 1; i >= 0; i--) {
            float fade = fade(ticks - lines.get(i + scroll).parent().addedTime());
            if (fade <= 0.00001f) continue;
            int top = (int) Math.floor(bottom - (i + 1) * lineHeight * scale);
            int end = (int) Math.floor(bottom - i * lineHeight * scale);
            RoundedRect.fill(g, l.x(), top, l.width(), Math.max(1, end - top), 2,
                    YzuiTheme.multiplyAlpha(YzuiTheme.surface(), opacity * fade));
        }
    }

    /** 与原版 200 tick 消息寿命保持一致。 */
    public static float fade(int age) {
        if (age >= 200) return 0;
        double t = Math.clamp((1 - age / 200.0) * 10, 0, 1);
        return (float) (t * t);
    }

    /** 只映射显示副本的颜色，不改变 Component 的样式、点击、悬停和插入行为。 */
    public static FormattedCharSequence text(FormattedCharSequence source) {
        int foreground = YzuiTheme.text();
        var readable = YzuiTheme.readableText(source, foreground, YzuiTheme.palette().surface());
        return sink -> readable
                .accept((index, style, codepoint) -> sink.accept(index,
                        style.getColor() == null ? style.withColor(foreground & 0xFFFFFF) : style, codepoint));
    }

    /** 透景消息使用对比色字形阴影，聊天背景透明度为零时仍有轮廓；原有显式阴影保留。 */
    public static FormattedCharSequence messageText(FormattedCharSequence source) {
        var readable = text(source);
        return sink -> readable.accept((index, style, codepoint) -> {
            int foreground = style.getColor().getValue();
            int shadow = YzuiPalette.luminance(foreground) < 0.18 ? 0xB3FFFFFF : 0xB3000000;
            return sink.accept(index, style.getShadowColor() == null ? style.withShadowColor(shadow) : style, codepoint);
        });
    }

    /** 原版绘制与点击采集共用此适配器，确保字体和命中坐标完全一致。 */
    public static ChatComponent.ChatGraphicsAccess access(ChatComponent.ChatGraphicsAccess original) {
        return new ThemedAccess(original, layout(), scale());
    }

    private record ThemedAccess(ChatComponent.ChatGraphicsAccess original, YzuiChatLayout layout, float scale)
            implements ChatComponent.ChatGraphicsAccess {
        @Override
        public void updatePose(Consumer<Matrix3x2f> updater) {
            original.updatePose(pose -> {
                updater.accept(pose);
                pose.translate(layout.textX() / scale - 4, 0);
            });
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int color) {
            // 负起点是每行/队列底板，已由圆角面板绘制；正起点是原版滚动条。
            if (x0 >= 0)
                original.fill(x0, y0, x1, y1, YzuiTheme.alpha(YzuiTheme.primary(), (color >>> 24) / 255f));
        }

        @Override
        public boolean handleMessage(int top, float opacity, FormattedCharSequence message) {
            return original.handleMessage(top, opacity, messageText(message));
        }

        @Override
        public void handleTag(int x0, int y0, int x1, int y1, float opacity, GuiMessageTag tag) {
            original.handleTag(x0, y0, x1, y1, opacity, tag);
        }

        @Override
        public void handleTagIcon(int left, int bottom, boolean visible, GuiMessageTag tag, GuiMessageTag.Icon icon) {
            original.handleTagIcon(left, bottom, visible, tag, icon);
        }
    }
}
