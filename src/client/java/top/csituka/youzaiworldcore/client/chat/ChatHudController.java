package top.csituka.youzaiworldcore.client.chat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.accessor.YzuiChatHistoryView;
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.ChatHudSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** 聊天 HUD 的控件、拖动、独立尺寸调整和消息操作菜单，输入仍由原版负责。 */
@SuppressWarnings("null")
public final class ChatHudController {
    private final ChatScreen screen;
    private final EditBox input;
    private final CommandSuggestions suggestions;
    private final Font font;
    private final EditBox search;
    private final EnumMap<ChatHudHistory.Group, TransparentButton> tabs = new EnumMap<>(ChatHudHistory.Group.class);
    private final TransparentButton searchButton, settingsButton;
    private boolean moving, resizing;
    private double startX, startY;
    private YzuiChatLayout start;
    private long lastReflow;
    private GuiMessage menuMessage;
    private int menuX, menuY, menuIndex;
    public ChatHudController(ChatScreen screen, EditBox input, CommandSuggestions suggestions, Font font) {
        this.screen = screen; this.input = input; this.suggestions = suggestions; this.font = font;
        input.setCanLoseFocus(true);
        search = new EditBox(font, 0, 0, 100, 18, text("search"));
        search.setMaxLength(200); search.setValue(ChatHudState.search());
        search.setResponder(ChatHudState::search); search.setBordered(true);
        for (var group : ChatHudHistory.Group.values()) {
            var button = new TransparentButton(0, 0, 40, 18, Component.translatable(group.key()), () -> {
                ChatHudState.group(group); screen.setFocused(input);
            });
            button.setTextInsets(2, 2); button.setTooltip(Tooltip.create(Component.translatable(group.key()))); tabs.put(group, button);
        }
        searchButton = new TransparentButton(0, 0, 30, 18, text("search_short"), this::toggleSearch).setStyle(YzuiTheme.ButtonStyle.TEXT);
        searchButton.setTooltip(Tooltip.create(text("search")));
        settingsButton = new TransparentButton(0, 0, 44, 18, text("settings_short"), () ->
                Minecraft.getInstance().gui.setScreen(new ChatHudSettingsScreen(screen))).setStyle(YzuiTheme.ButtonStyle.TEXT);
        settingsButton.setTooltip(Tooltip.create(text("settings")));
        update();
    }
    public List<AbstractWidget> widgets() {
        var widgets = new ArrayList<AbstractWidget>(tabs.values()); widgets.add(search); widgets.add(searchButton); widgets.add(settingsButton); return widgets;
    }
    public boolean inputFocused() { return input.isFocused(); }
    public void update() {
        var l = YzuiChatRenderer.layout();
        input.setRectangle(l.textWidth() + 8, 22, l.textX() - 4, l.fieldY());
        input.setTextColor(YzuiTheme.text()); input.setTextColorUneditable(YzuiTheme.textMuted());
        search.setVisible(ChatHudState.searching()); search.setTextColor(YzuiTheme.text()); search.setTextShadow(true);
        if (ChatHudState.searching()) {
            // 极小窗口将搜索放在消息区顶端，输入区保持可达。
            search.setRectangle(Math.max(20, l.textWidth() - (l.compact() ? 0 : 84)), 18, l.textX() - 4,
                    l.compact() ? l.y() + l.headerHeight() : l.y() + 3);
        }
        int extra = l.compact() ? 58 : 0;
        int width = Math.max(12, (l.textWidth() - 16 - extra) / 5);
        for (var group : ChatHudHistory.Group.values()) {
            var button = tabs.get(group);
            button.setRectangle(width, 18, l.textX() + group.ordinal() * (width + 4), l.tabsY());
            button.setStyle(group == ChatHudState.group() ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TEXT);
            int count = ChatHudState.unread(group);
            String suffix = count == 0 ? "" : " " + Math.min(count, 99) + (count > 99 ? "+" : "");
            String label = Component.translatable("chat.youzaiworldcore.hud.short." + group.name().toLowerCase(java.util.Locale.ROOT)).getString();
            label = font.plainSubstrByWidth(label, Math.max(6, width - font.width(suffix) - 4));
            button.setMessage(Component.literal(label + suffix));
        }
        int y = l.y() + (l.compact() ? 4 : 3);
        searchButton.setRectangle(l.compact() ? 24 : 34, 18, l.x() + l.width() - (l.compact() ? 58 : 84), y);
        settingsButton.setRectangle(l.compact() ? 30 : 44, 18, l.x() + l.width() - (l.compact() ? 34 : 48), y);
        input.setTooltip(Tooltip.create(text("public_input")));
    }
    private void toggleSearch() {
        ChatHudState.searching(!ChatHudState.searching()); update();
        suggestions.hide();
        screen.setFocused(ChatHudState.searching() ? search : input);
    }
    public boolean key(KeyEvent event) {
        if (menuMessage != null) {
            if (event.isEscape()) closeMenu();
            else if (event.isUp()) menuIndex = Math.floorMod(menuIndex - 1, 4);
            else if (event.isDown()) menuIndex = (menuIndex + 1) % 4;
            else if (event.isConfirmation()) action(menuIndex);
            return true;
        }
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) { toggleSearch(); return true; }
        if (event.hasControlDown() && event.isCycleFocus()) {
            var groups = ChatHudHistory.Group.values();
            ChatHudState.group(groups[Math.floorMod(ChatHudState.group().ordinal() + (event.hasShiftDown() ? -1 : 1), groups.length)]); return true;
        }
        if (search.isFocused() && event.isEscape()) { ChatHudState.searching(false); update(); screen.setFocused(input); return true; }
        return search.isFocused() && event.isConfirmation();
    }
    public boolean click(MouseButtonEvent event) {
        if (menuMessage != null) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= menuX && event.x() < menuX + 180
                    && event.y() >= menuY + 4 && event.y() < menuY + 76) action((int) (event.y() - menuY - 4) / 18);
            else closeMenu();
            return true;
        }
        if (search.isVisible() && search.isMouseOver(event.x(), event.y())) {
            suggestions.hide(); screen.setFocused(search); return search.mouseClicked(event, false);
        }
        for (var widget : widgets()) if (widget != search && widget.isVisible() && widget.isMouseOver(event.x(), event.y())) {
            if (widget.mouseClicked(event, false)) return true;
        }
        if (inputFocused() && suggestions.mouseClicked(event)) return true;
        int alertY = 8, alertWidth = Math.min(250, screen.width - 16);
        for (var alert : ChatHudState.alerts()) {
            if (alertY + 42 > screen.height - 8) break;
            if (event.x() >= screen.width - alertWidth - 8 && event.x() < screen.width - 8 && event.y() >= alertY && event.y() < alertY + 42) {
                ChatHudState.group(alert.group()); return true;
            }
            alertY += 48;
        }
        var l = YzuiChatRenderer.layout();
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            GuiMessage message = messageAt(event.x(), event.y());
            if (message != null) {
                menuMessage = message; menuIndex = 0;
                menuX = Math.clamp((int) event.x(), 8, Math.max(8, screen.width - 188));
                menuY = Math.clamp((int) event.y(), 8, Math.max(8, screen.height - 88));
                screen.setFocused(null); suggestions.hide(); return true;
            }
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (event.x() >= l.x() + l.width() - 12 && event.x() < l.x() + l.width()
                && event.y() >= l.y() + l.height() - 12 && event.y() < l.y() + l.height()) resizing = true;
        else if (event.x() >= l.x() && event.x() < l.x() + l.width() && event.y() >= l.y()
                && event.y() < l.y() + (l.compact() ? 3 : 24)
                && widgets().stream().noneMatch(widget -> widget.isVisible() && widget.isMouseOver(event.x(), event.y()))) moving = true;
        if (moving || resizing) { start = l; startX = event.x(); startY = event.y(); suggestions.hide(); screen.setDragging(true); return true; }
        return false;
    }
    public boolean drag(MouseButtonEvent event) {
        if (!moving && !resizing) return false;
        float scale = YzHudSettings.getScale(YzHudComponent.CHAT);
        int w = start.width(), h = start.height(), left = start.x(), top = start.y();
        if (resizing) {
            w = Math.clamp((int) (start.width() + event.x() - startX), Math.min(160, screen.width - 16), screen.width - 16);
            h = Math.clamp((int) (start.height() + event.y() - startY), Math.min(120, screen.height - 16), screen.height - 16);
            ChatHudSettings.size(Math.round(w / scale), Math.round(h / scale));
        } else { left += (int) (event.x() - startX); top += (int) (event.y() - startY); }
        left = Math.clamp(left, 8, Math.max(8, screen.width - w - 8)); top = Math.clamp(top, 8, Math.max(8, screen.height - h - 8));
        YzHudSettings.setPositionPreview(YzHudComponent.CHAT, YzHudLayout.positionXFromLeft(YzHudComponent.CHAT, screen.width, w, left),
                YzHudLayout.positionYFromTop(YzHudComponent.CHAT, screen.height, h, top));
        if (YzHudSettings.isScaleLocked(YzHudComponent.CHAT)) YzHudSettings.setLockedPositionPreview(YzHudComponent.CHAT, left, top);
        update();
        if (resizing && System.currentTimeMillis() - lastReflow > 100) { lastReflow = System.currentTimeMillis(); ChatHudState.refresh(); }
        return true;
    }
    public boolean release() {
        if (!moving && !resizing) return false;
        moving = resizing = false; screen.setDragging(false);
        ChatHudSettings.save(); YzHudSettings.save();
        ChatHudState.refresh(); suggestions.updateCommandInfo(); return true;
    }
    private GuiMessage messageAt(double x, double y) {
        var l = YzuiChatRenderer.layout();
        if (x < l.textX() - 4 || x >= l.x() + l.width() - 4 || y < l.y() + l.headerHeight() || y >= l.messageBottom()) return null;
        float row = (float) (9 * (1 + Minecraft.getInstance().options.chatLineSpacing().get())) * YzuiChatRenderer.scale();
        int index = (int) ((l.messageBottom() - y) / row);
        var lines = ((YzuiChatHistoryView) Minecraft.getInstance().gui.hud.getChat()).youzaiworldcore$visibleLines();
        return index >= 0 && index < lines.size() ? lines.get(index).parent() : null;
    }
    private void closeMenu() { menuMessage = null; screen.setFocused(input); }
    private void action(int index) {
        var entry = ChatHudState.entry(menuMessage);
        Component content = entry == null ? menuMessage.content() : entry.original.content();
        String sender = entry == null ? "" : entry.info.sender();
        if (index == 0) {
            try { Minecraft.getInstance().keyboardHandler.setClipboard(content.getString()); ChatHudState.feedback(text("copied").getString()); }
            catch (Exception error) { ChatHudState.feedback(text("copy_failed").getString()); }
        }
        else if (index == 1 && playerSender()) { screen.insertText("@" + sender + " ", false); }
        else if (index == 2 && playerSender()) { ChatHudSettings.blockPlayer(sender); ChatHudState.refresh(); }
        else if (index == 3) { ChatHudState.hide(menuMessage); }
        closeMenu();
    }
    private boolean playerSender() {
        var entry = ChatHudState.entry(menuMessage);
        if (entry == null || entry.info.sender().isBlank()) return false;
        return switch (entry.info.kind()) {
            case CHAT, PRIVATE, ADVANCEMENT, JOIN, DEATH, LEAVE -> true;
            default -> {
                var connection = Minecraft.getInstance().getConnection();
                yield connection != null && connection.getOnlinePlayers().stream()
                        .anyMatch(player -> player.getProfile().name().equalsIgnoreCase(entry.info.sender()));
            }
        };
    }
    public void overlay(GuiGraphicsExtractor g, int mx, int my) {
        var l = YzuiChatRenderer.layout();
        for (int i = 0; i < 3; i++) g.fill(l.x() + l.width() - 4 - i * 3, l.y() + l.height() - 3,
                l.x() + l.width() - 3 - i * 3, l.y() + l.height() - 5 - i * 3, YzuiTheme.outline());
        if (menuMessage != null) {
            YzuiTheme.card(g, menuX, menuY, 180, 80);
            String[] keys = {"copy", "mention_sender", "block_sender", "hide_message"};
            for (int i = 0; i < 4; i++) {
                int y = menuY + 4 + i * 18;
                boolean hovered = mx >= menuX && mx < menuX + 180 && my >= y && my < y + 18;
                if (hovered) menuIndex = i;
                if (menuIndex == i) RoundedRect.fill(g, menuX + 3, y, 174, 18, 4, YzuiTheme.primaryContainer());
                g.text(font, text(keys[i]), menuX + 9, y + 5,
                        (i == 1 || i == 2) && !playerSender() ? YzuiTheme.textMuted() : YzuiTheme.text(), false);
            }
        }
        YzuiChatRenderer.alerts(g, font);
    }
    private static Component text(String key) { return Component.translatable("chat.youzaiworldcore.hud." + key); }
}
