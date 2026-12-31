package top.csituka.youzaiworldcore.client.netmusic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.ClientNotice;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Action;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerReply;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerRequest;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerRow;

/** 公共弹窗内的玩家选择器，按请求编号匹配候选名单，按 UUID 提交。 */
@SuppressWarnings("null")
final class MusicPlayerPicker implements ConfirmationDialog.Body {
    private static final int STEP = 22;
    private final Font font;
    private final Action action;
    private final String room;
    private final Consumer<PlayerRow> select;
    private final YzuiSearchBox search;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private String query = "";
    private int page, pageSize, pending, waitingTicks;
    private String status = "";
    private boolean failed;
    private YzuiDialog layout;

    MusicPlayerPicker(Font font, Action action, String room, Consumer<PlayerRow> select) {
        this.font = font;
        this.action = action;
        this.room = room;
        this.select = select;
        var label = Component.literal("搜索玩家");
        search = new YzuiSearchBox(font, 0, 0, 256, 20, label);
        search.setMaxLength(64);
        search.setHint(label);
    }

    @Override public int height() { return 48 + STEP * NetMusicMenuPackets.MAX_PLAYER_PAGE; }
    @Override public List<AbstractWidget> widgets() { return widgets; }

    @Override
    public void arrange(YzuiDialog layout) {
        this.layout = layout;
        search.setRectangle(layout.innerWidth(), 20, layout.left(), layout.bodyY());
        pageSize = Math.clamp((layout.bodyHeight() - 48) / STEP, 1, NetMusicMenuPackets.MAX_PLAYER_PAGE);
        load(page);
    }

    @Override
    public boolean confirm() {
        query = search.getValue().strip();
        load(0);
        return false;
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
        status = "";
        waitingTicks = 0;
        pending = MusicMenuElements.nextRequestId();
        ClientPlayNetworking.send(new PlayerPickerRequest(pending, action, room, query, page, pageSize));
    }

    void reply(PlayerPickerReply reply) {
        if (pending == 0 || pending != reply.requestId()) return;
        pending = 0;
        failed = !reply.error().isEmpty();
        status = failed ? reply.error() : reply.players().isEmpty() ? "没有匹配的玩家" : "";
        show(reply.players(), reply.more());
    }

    private void show(List<PlayerRow> players, boolean more) {
        if (widgets.stream().anyMatch(AbstractWidget::isFocused)) search.setFocused(true);
        widgets.clear();
        widgets.add(search);
        for (int i = 0; i < Math.min(pageSize, players.size()); i++) {
            var player = players.get(i);
            String label = player.online() ? player.name() : player.name() + " · 离线";
            var row = new TransparentButton(layout.left(), layout.bodyY() + 25 + i * STEP, layout.innerWidth(), 20,
                    Component.literal(label), () -> select.accept(player));
            row.setTextLeftAligned(true);
            row.setTooltip(Tooltip.create(Component.literal(label)));
            widgets.add(row);
        }
        int y = layout.bodyY() + 28 + pageSize * STEP;
        var previous = new TransparentButton(layout.left(), y, 56, 20, Component.literal("上一页"), () -> load(page - 1));
        var next = new TransparentButton(layout.left() + layout.innerWidth() - 56, y, 56, 20,
                Component.literal("下一页"), () -> load(page + 1));
        previous.active = page > 0;
        next.active = more;
        widgets.add(previous);
        widgets.add(next);
    }

    @Override public void close() { pending = 0; }

    @Override
    public void tick() {
        if (pending != 0 && ++waitingTicks >= 100) {
            pending = 0;
            failed = true;
            status = "获取玩家名单超时，请重试";
            ClientNotice.MUSIC.show(status);
        }
    }

    @Override
    public void render(GuiGraphicsExtractor g, YzuiDialog layout) {
        int y = layout.bodyY() + 25;
        if (pending != 0) {
            MusicMenuControls.loading(g, layout.left(), y + pageSize * STEP / 2, layout.innerWidth());
        } else if (!status.isEmpty()) {
            YzuiTheme.label(g, font, Component.literal(status), layout.left(), y + 5, layout.innerWidth(),
                    failed ? YzuiTheme.warning() : YzuiTheme.textMuted(), false);
        }
        YzuiTheme.label(g, font, Component.literal("第 " + (page + 1) + " 页"), layout.left() + 56,
                y + 8 + pageSize * STEP, layout.innerWidth() - 112, YzuiTheme.textMuted(), true);
    }
}
