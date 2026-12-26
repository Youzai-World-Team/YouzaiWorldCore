package top.csituka.youzaiworldcore.client.screen;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.chat.ChatHudState;
import top.csituka.youzaiworldcore.client.config.ChatHudSettings;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 本机聊天显示、提醒与屏蔽设置；纯客户端，不改变服务端聊天范围。 */
@SuppressWarnings("null")
public final class ChatHudSettingsScreen extends Screen {
    private final Screen parent;
    private EditBox keywords, players, phrases;
    private final java.util.Map<AbstractWidget, Integer> content = new java.util.LinkedHashMap<>();
    private final java.util.List<AbstractWidget> footer = new java.util.ArrayList<>();
    private int scroll;
    public ChatHudSettingsScreen(Screen parent) { super(text("settings")); this.parent = parent; }
    @Override protected void init() {
        content.clear(); footer.clear();
        int w = Math.min(380, width - 24), x = (width - w) / 2, y = 34;
        row(new TransparentButton(x, y, w, 20, mode(), () -> { save(); ChatHudSettings.temporaryMode(ChatHudSettings.temporaryMode() == ChatHudSettings.TemporaryMode.FIXED ? ChatHudSettings.TemporaryMode.BARRAGE : ChatHudSettings.TemporaryMode.FIXED); rebuildWidgets(); })); y += 24;
        row(new TransparentButton(x, y, w, 20, Component.literal("消息背景：" + (ChatHudSettings.background() ? "显示" : "隐藏")), () -> { save(); ChatHudSettings.background(!ChatHudSettings.background()); rebuildWidgets(); })); y += 24;
        sizeRow(x, y, w, true); y += 24;
        sizeRow(x, y, w, false); y += 24;
        row(new TransparentButton(x, y, w, 20, toggle("mentions", ChatHudSettings.mentions()), () -> { save(); ChatHudSettings.mentions(!ChatHudSettings.mentions()); rebuildWidgets(); })); y += 24;
        row(new TransparentButton(x, y, w, 20, toggle("sound", ChatHudSettings.sound()), () -> { save(); ChatHudSettings.sound(!ChatHudSettings.sound()); rebuildWidgets(); })); y += 28;
        keywords = field(x, y, w, "keywords", String.join(", ", ChatHudSettings.keywords())); y += 40;
        players = field(x, y, w, "blocked_players", String.join(", ", ChatHudSettings.blockedPlayers())); y += 40;
        phrases = field(x, y, w, "blocked_phrases", String.join(", ", ChatHudSettings.blockedPhrases()));
        footer.add(addRenderableWidget(new TransparentButton(x, height - 30, (w - 8) / 2, 22, text("layout"), () -> {
            save(); minecraft.gui.setScreen(new YzHudSettingsScreen(this));
        })));
        footer.add(addRenderableWidget(new TransparentButton(x + (w + 8) / 2, height - 30, (w - 8) / 2, 22, text("done"), this::onClose)));
        scroll(scroll);
    }
    private void sizeRow(int x, int y, int w, boolean horizontal) {
        int value = horizontal ? ChatHudSettings.width() : ChatHudSettings.height();
        String label = (horizontal ? "区域宽度：" : "区域高度：") + value;
        for (int i = 0; i < 2; i++) {
            int delta = i == 0 ? -20 : 20;
            row(new TransparentButton(x + i * (w + 4) / 2, y, (w - 4) / 2, 20,
                    Component.literal(label + (i == 0 ? "  −" : "  ＋")), () -> {
                save(); ChatHudSettings.size(horizontal ? value + delta : ChatHudSettings.width(),
                        horizontal ? ChatHudSettings.height() : value + delta); ChatHudSettings.save(); rebuildWidgets();
            }));
        }
    }
    private void row(AbstractWidget widget) { content.put(widget, widget.getY()); addRenderableWidget(widget); }
    private void scroll(int value) {
        int bottom = content.entrySet().stream().mapToInt(e -> e.getValue() + e.getKey().getHeight()).max().orElse(34);
        scroll = Math.clamp(value, 0, Math.max(0, bottom - height + 40));
        content.forEach((widget, originalY) -> widget.setY(originalY - scroll));
    }
    private EditBox field(int x, int y, int w, String key, String value) {
        var field = new EditBox(font, x, y + 12, w, 20, text(key)); field.setMaxLength(2000); field.setValue(value);
        row(field); return field;
    }
    @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.text(font, getTitle(), (width - font.width(getTitle())) / 2, 12, top.csituka.youzaiworldcore.client.render.YzuiTheme.text(), false);
        g.enableScissor(0, 30, width, Math.max(31, height - 38));
        labels(g, keywords, "keywords"); labels(g, players, "blocked_players"); labels(g, phrases, "blocked_phrases");
        content.keySet().forEach(widget -> widget.extractRenderState(g, mx, my, delta));
        g.disableScissor();
        footer.forEach(widget -> widget.extractRenderState(g, mx, my, delta));
    }
    private void labels(net.minecraft.client.gui.GuiGraphicsExtractor g, EditBox field, String key) {
        g.text(font, text(key), field.getX(), field.getY() - 12, top.csituka.youzaiworldcore.client.render.YzuiTheme.textMuted(), false);
    }
    private void save() { if (keywords != null) ChatHudSettings.terms(keywords.getValue(), players.getValue(), phrases.getValue()); }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y >= 30 && y < height - 38) { scroll(scroll - (int) (vertical * 24)); return true; }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean actuallyClick) {
        if (event.y() >= height - 30) {
            for (var widget : footer) if (widget.mouseClicked(event, actuallyClick)) { setFocused(widget); return true; }
            return false;
        }
        if (event.y() < 30 || event.y() >= height - 38 && event.y() < height - 30) return false;
        return super.mouseClicked(event, actuallyClick);
    }
    @Override protected void rebuildWidgets() { save(); super.rebuildWidgets(); }
    @Override public boolean keyPressed(KeyEvent event) {
        boolean handled = super.keyPressed(event);
        if (getFocused() instanceof AbstractWidget widget && content.containsKey(widget)) {
            if (widget.getY() < 42) scroll(scroll + widget.getY() - 42);
            else if (widget.getY() + widget.getHeight() > height - 40)
                scroll(scroll + widget.getY() + widget.getHeight() - height + 40);
        }
        return handled;
    }
    @Override public void removed() { save(); }
    @Override public void onClose() { save(); ChatHudState.refresh(); minecraft.gui.setScreen(parent); }
    private static Component text(String key) { return Component.translatable("chat.youzaiworldcore.hud." + key); }
    private static Component toggle(String key, boolean value) { return Component.translatable("chat.youzaiworldcore.hud.toggle", text(key), text(value ? "on" : "off")); }
    private static Component mode() { return Component.literal("临时消息模式：" + (ChatHudSettings.temporaryMode() == ChatHudSettings.TemporaryMode.FIXED ? "固定位置" : "弹幕")); }
}
