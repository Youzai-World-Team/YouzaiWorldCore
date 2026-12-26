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
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiPalette;
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;

import java.util.List;
import java.util.function.Consumer;

/** YZUI 聊天外观。原版仍负责文本交互、签名标记、队列提示和输入法。 */
@SuppressWarnings("null")
public final class YzuiChatRenderer {
    private YzuiChatRenderer() {
    }

    public static YzuiChatLayout layout() {
        var mc = Minecraft.getInstance();
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen) {
            int sidebar = Math.clamp(sw / 4, Math.min(80, sw / 3), Math.min(180, sw / 3));
            return new YzuiChatLayout(sidebar, 0, sw - sidebar, sh, sw, sh, true);
        }
        @SuppressWarnings("unused")
        float hudScale = YzHudSettings.getScale(YzHudComponent.CHAT);
        int w = Math.min(sw - 16, YzHudLayout.scaledWidth(YzHudComponent.CHAT));
        int h = Math.min(sh - 16, YzHudLayout.scaledHeight(YzHudComponent.CHAT));
        return YzuiChatLayout.at(sw, sh, YzHudLayout.componentLeft(YzHudComponent.CHAT, sw, w),
                YzHudLayout.componentTop(YzHudComponent.CHAT, sh, h), w, h,
                mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen);
    }

    public static float scale() {
        return Math.max(0.01f, Minecraft.getInstance().options.chatScale().get().floatValue())
                * YzHudSettings.getScale(YzHudComponent.CHAT);
    }

    public static int backgroundBottom() {
        return layout().messageBottom();
    }

    /** 展开面板及输入底板；窗口外保持世界画面。 */
    public static void panel(GuiGraphicsExtractor g, Font font, boolean empty, boolean command) {
        var l = layout();
        frame(g, font, l, 1f, false);
        YzuiTheme.field(g, l.textX() - 4, l.fieldY(), l.textWidth() + 8, 22, 0f, true, true, 1f);
        if (!l.compact()) {
            var hint = Component
                    .translatable(command ? "chat.youzaiworldcore.command_keys" : "chat.youzaiworldcore.message_keys");
            g.text(font, font.plainSubstrByWidth(hint.getString(), l.textWidth()), l.textX(), l.fieldY() + 27,
                    YzuiTheme.textMuted(), false);
        }
        if (empty)
            g.text(font, font.plainSubstrByWidth(Component.translatable("chat.youzaiworldcore.empty").getString(),
                    l.textWidth()), l.textX(), l.y() + l.headerHeight() + 4, YzuiTheme.textMuted(), false);
    }

    /** 未展开时按原版每行寿命淡出，保留聊天背景透明度设置和 HUD 避让。 */
    public static void compact(GuiGraphicsExtractor g, List<GuiMessage.Line> lines, int scroll, int perPage,
            int ticks) {
        temporary(g);
    }

    /** 两种模式共用 HUD 编辑器指定的区域，仅每条文字所在处绘制连接背景。 */
    public static void temporary(GuiGraphicsExtractor g) {
        if (Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen
                || !YzHudSettings.isEnabled(YzHudComponent.CHAT)) return;
        var l = layout(); var font = Minecraft.getInstance().font;
        float scale = scale(), opacity = YzHudSettings.getOpacity(YzHudComponent.CHAT);
        int width = Math.max(1, (int) (l.width() / scale)), height = Math.max(1, (int) (l.height() / scale));
        int row = Math.max(10, (int) (9 * (1 + Minecraft.getInstance().options.chatLineSpacing().get())) + 4);
        long now = System.currentTimeMillis();
        g.enableScissor(l.x(), l.y(), l.x() + l.width(), l.y() + l.height());
        g.pose().pushMatrix();
        try {
            g.pose().translate(l.x(), l.y()); g.pose().scale(scale, scale);
            if (ChatHudSettings.temporaryMode() == ChatHudSettings.TemporaryMode.BARRAGE) {
                for (var message : ChatHudState.temporary().barrage(now, width, height / row, text -> font.width(ChatMessageRenderer.present(text)))) {
                    if (message.start > now) continue;
                    int x = (int) ChatTransientMessages.x(message, now, width), y = message.lane * row;
                    strip(g, x - 3, y, font.width(ChatMessageRenderer.present(message.content)) + 6, row, opacity);
                    g.text(font, messageText(ChatMessageRenderer.present(message.content).getVisualOrderText()), x, y + 2,
                            YzuiTheme.multiplyAlpha(YzuiTheme.text(), opacity), true);
                }
            } else {
                int bottom = height;
                var messages = ChatHudState.temporary().fixed(now);
                for (int i = messages.size() - 1; i >= 0; i--) {
                    var message = messages.get(i);
                    Component text = top.csituka.youzaiworldcore.chat.ChatMessageStyle.repeated(ChatMessageRenderer.present(message.content), message.count);
                    var wrapped = font.split(text, Math.max(1, width - 8));
                    int h = wrapped.size() * row;
                    if (bottom - h < 0 && i != messages.size() - 1) { ChatHudState.temporary().removeFixed(message); continue; }
                    int y = bottom - h, w = wrapped.stream().mapToInt(font::width).max().orElse(0);
                    strip(g, 0, y, w + 8, h, opacity);
                    for (var line : wrapped) { g.text(font, messageText(line), 4, y + 2, YzuiTheme.multiplyAlpha(YzuiTheme.text(), opacity), true); y += row; }
                    bottom -= h;
                }
            }
        } finally { g.pose().popMatrix(); g.disableScissor(); }
    }

    private static void strip(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        if (ChatHudSettings.background()) g.fill(x, y, x + w, y + h, YzuiTheme.multiplyAlpha(YzuiTheme.surface(),
                opacity * Minecraft.getInstance().options.textBackgroundOpacity().get().floatValue()));
    }

    /** 浮动 HUD 外壳，消息区域和操作控件保持相同位置。 */
    private static void frame(GuiGraphicsExtractor g, Font font, YzuiChatLayout l, float opacity, boolean tabs) {
        float background = Minecraft.getInstance().options.textBackgroundOpacity().get().floatValue();
        RoundedRect.fill(g, l.x(), l.y(), l.width(), l.height(), 6,
                YzuiTheme.multiplyAlpha(YzuiTheme.surface(), background * opacity));
        YzuiTheme.border(g, l.x(), l.y(), l.width(), l.height(), 6,
                YzuiTheme.alpha(YzuiTheme.outlineVariant(), opacity * .5f));
        if (!l.compact()) {
            g.text(font, Component.translatable("chat.youzaiworldcore.title"), l.textX(), l.y() + 8,
                    YzuiTheme.multiplyAlpha(YzuiTheme.text(), opacity), true);
            if (ChatHudState.searching() && l.focused())
                YzuiTheme.field(g, l.textX() - 4, l.y() + 3, Math.max(12, l.textWidth() - 84), 18, true, true, opacity);
        }
        if (tabs) {
            int width = Math.max(12, (l.textWidth() - 16) / 5);
            for (var group : ChatHudHistory.Group.values()) {
                int x = l.textX() + group.ordinal() * (width + 4);
                if (group == ChatHudState.group())
                    RoundedRect.fill(g, x, l.tabsY(), width, 18, 4,
                            YzuiTheme.multiplyAlpha(YzuiTheme.primaryContainer(), opacity));
                int count = ChatHudState.unread(group);
                String name = Component
                        .translatable(
                                "chat.youzaiworldcore.hud.short." + group.name().toLowerCase(java.util.Locale.ROOT))
                        .getString();
                String label = name + (count > 0 ? " " + Math.min(count, 99) : "");
                g.text(font, font.plainSubstrByWidth(label, width - 4), x + 2, l.tabsY() + 5,
                        YzuiTheme.multiplyAlpha(YzuiTheme.text(), opacity), true);
            }
        }
    }

    public static void preview(GuiGraphicsExtractor g, Font font, float opacity) {
        float scale = YzHudSettings.getScale(YzHudComponent.CHAT);
        int w = YzHudLayout.scaledWidth(YzHudComponent.CHAT), h = YzHudLayout.scaledHeight(YzHudComponent.CHAT);
        g.pose().pushMatrix();
        try {
            g.pose().scale(1f / scale, 1f / scale);
            String[] examples = {"Alex: 一条新的聊天消息", "Bob: 展示主手物品", "Alex: 重复消息 [!2]"};
            int y = Math.max(0, h - examples.length * 18);
            for (String example : examples) {
                String text = font.plainSubstrByWidth(example, Math.max(1, w - 8));
                strip(g, 0, y, font.width(text) + 8, 16, opacity);
                g.text(font, text, 4, y + 3, YzuiTheme.multiplyAlpha(YzuiTheme.text(), opacity), true); y += 18;
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    public static void alerts(GuiGraphicsExtractor g, Font font) {
        int w = Math.max(100, Math.min(250, g.guiWidth() - 16));
        int y = 8;
        for (var alert : ChatHudState.alerts()) {
            if (y + 42 > g.guiHeight() - 8)
                break;
            int x = g.guiWidth() - w - 8;
            YzuiTheme.card(g, x, y, w, 42);
            g.text(font,
                    font.plainSubstrByWidth(
                            Component.translatable("chat.youzaiworldcore.hud.alert", alert.sender()).getString(),
                            w - 16),
                    x + 8, y + 7, YzuiTheme.primary(), false);
            g.text(font, font.plainSubstrByWidth(alert.text(), w - 16), x + 8, y + 23, YzuiTheme.text(), false);
            y += 48;
        }
    }

    /** 与原版 200 tick 消息寿命保持一致。 */
    public static float fade(int age) {
        if (age >= 200)
            return 0;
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
            return sink.accept(index, style.getShadowColor() == null ? style.withShadowColor(shadow) : style,
                    codepoint);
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
            float alpha = layout.focused() ? 1f : YzHudSettings.getOpacity(YzHudComponent.CHAT);
            return original.handleMessage(top, opacity * alpha, messageText(message));
        }

        @Override
        public void handleTag(int x0, int y0, int x1, int y1, float opacity, GuiMessageTag tag) {
            original.handleTag(x0, y0, x1, y1,
                    opacity * (layout.focused() ? 1f : YzHudSettings.getOpacity(YzHudComponent.CHAT)), tag);
        }

        @Override
        public void handleTagIcon(int left, int bottom, boolean visible, GuiMessageTag tag, GuiMessageTag.Icon icon) {
            original.handleTagIcon(left, bottom, visible, tag, icon);
        }
    }
}
