package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Action;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerReply;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerRequest;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerRow;

/** 显示服务端候选名单，点击玩家后按 UUID 提交。 */
@SuppressWarnings("null")
final class MusicPlayerPickerScreen extends Screen implements YzuiMenuScreen {
    private static final int ROW_STEP = 22;
    private final MusicMenuScreen parent;
    private final Action action;
    private final String room;
    private final Consumer<PlayerRow> select;
    private final List<TransparentButton> rows = new ArrayList<>();
    private EditBox search;
    private TransparentButton previous;
    private TransparentButton next;
    private String query = "";
    private int page;
    private int pending;
    private int waitingTicks;
    private String status = "";
    private boolean failed;

    MusicPlayerPickerScreen(MusicMenuScreen parent, String title, Action action, String room, Consumer<PlayerRow> select) {
        super(Component.literal(title));
        this.parent = parent;
        this.action = action;
        this.room = room;
        this.select = select;
    }

    @Override
    protected void init() {
        String draft = search == null ? query : search.getValue();
        rows.clear();
        Component prompt = Component.literal("搜索玩家");
        search = addRenderableWidget(new EditBox(font, left() + 12, top() + 28, panelWidth() - 82, 20, prompt));
        search.setMaxLength(64);
        search.setHint(prompt);
        search.setValue(draft);
        setInitialFocus(search);
        button("搜索", left() + panelWidth() - 64, top() + 28, 52, this::search);
        int footer = top() + panelHeight() - 30;
        previous = button("上一页", left() + 12, footer, 52, () -> load(page - 1));
        next = button("下一页", left() + 68, footer, 52, () -> load(page + 1));
        button("取消", left() + panelWidth() - 64, footer, 52, this::onClose)
                .setStyle(YzuiTheme.ButtonStyle.TEXT);
        load(page);
    }

    private void search() {
        query = search.getValue().strip();
        load(0);
    }

    private void load(int page) {
        this.page = page;
        show(List.of(), false);
        failed = !ClientPlayNetworking.canSend(PlayerPickerRequest.ID);
        if (failed) {
            pending = 0;
            status = "当前服务器不支持音乐玩家选择器";
            return;
        }
        status = "正在获取玩家名单…";
        waitingTicks = 0;
        pending = MusicMenuScreen.nextRequestId();
        ClientPlayNetworking.send(new PlayerPickerRequest(pending, action, room, query, page, pageSize()));
    }

    void reply(PlayerPickerReply reply) {
        if (pending != reply.requestId()) return;
        pending = 0;
        failed = !reply.error().isEmpty();
        status = failed ? reply.error() : reply.players().isEmpty() ? "没有匹配的玩家" : "";
        show(reply.players(), reply.more());
    }

    private void show(List<PlayerRow> players, boolean more) {
        if (rows.contains(getFocused())) setFocused(search);
        rows.forEach(this::removeWidget);
        rows.clear();
        for (int i = 0; i < players.size(); i++) {
            PlayerRow player = players.get(i);
            String label = player.online() ? player.name() : player.name() + " · 离线";
            var row = button(label, left() + 12, top() + 54 + i * ROW_STEP, panelWidth() - 24, () -> {
                onClose();
                select.accept(player);
            });
            row.setTextLeftAligned(true);
            row.setTooltip(Tooltip.create(Component.literal(label)));
            rows.add(row);
        }
        previous.active = page > 0;
        next.active = more;
    }

    private TransparentButton button(String label, int x, int y, int width, Runnable run) {
        return addRenderableWidget(new TransparentButton(x, y, width, 20, Component.literal(label), run));
    }

    private int panelWidth() { return Math.min(350, width - 20); }
    private int pageSize() { return Math.clamp((height - 106) / ROW_STEP, 1, NetMusicMenuPackets.MAX_PLAYER_PAGE); }
    private int panelHeight() { return 88 + pageSize() * ROW_STEP; }
    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - panelHeight()) / 2; }

    @Override
    public void tick() {
        if (pending != 0 && ++waitingTicks >= 100) {
            pending = 0;
            failed = true;
            status = "获取玩家名单超时，请重试";
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (getFocused() == search && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            search();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() { parent.open(parent); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        YzuiMenuPanel.card(graphics, left(), top(), panelWidth(), panelHeight());
        YzuiTheme.label(graphics, font, title, left() + 12, top() + 11, panelWidth() - 24, YzuiTheme.text(), false);
        if (!status.isEmpty()) {
            YzuiTheme.label(graphics, font, Component.literal(status), left() + 12, top() + 58,
                    panelWidth() - 24, failed ? YzuiTheme.warning() : YzuiTheme.textMuted(), false);
        }
        super.extractRenderState(graphics);
    }
}
