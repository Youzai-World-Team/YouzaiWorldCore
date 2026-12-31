package top.csituka.youzaiworldcore.client.screen.stats;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Objects;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket;
import top.csituka.youzaiworldcore.client.screen.YzuiSettingsPage;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 游戏菜单的进度页。沿用原版进度树、分类选择与关闭通知，和统计页共用分页导航。 */
@SuppressWarnings("null")
public final class YzuiAdvancementsScreen extends Screen implements ClientAdvancements.Listener, YzuiSettingsPage {
    private static final Component EMPTY = Component.translatable("advancements.empty");
    private final Screen parent;
    private final ClientAdvancements advancements;
    private final MenuListTabs menu = new MenuListTabs(this, this::addWidget, this::removeWidget, this::choose);
    private List<AdvancementList> pages = List.of();
    private AdvancementHolder selectedRoot;
    private boolean listening;

    /** 保留实际入口的父页和原版连接持有的进度数据。 */
    public YzuiAdvancementsScreen(Screen parent, ClientAdvancements advancements) {
        super(Component.translatable("gui.advancements"));
        this.parent = parent;
        this.advancements = advancements;
    }

    /** 关闭 YZUI 后重新打开旧页面引用时恢复原版。 */
    public AdvancementsScreen vanillaScreen() {
        return new AdvancementsScreen(advancements, parent);
    }

    @Override public Screen settingsParent() { return parent; }

    @Override
    protected void init() {
        repositionElements();
    }

    @Override
    protected void repositionElements() {
        if (listening) {
            layout();
            return;
        }
        // 注册时原版同步回放进度树和上次选中的根节点。两次回调都结束后再通知服务端。
        advancements.setListener(this);
        listening = true;
        layout();
        advancements.setSelectedTab(selectedRoot, true);
    }

    private int indexOf(AdvancementHolder root) {
        for (int i = 0; i < pages.size(); i++)
            if (pages.get(i).root().equals(root)) return i;
        return -1;
    }

    private void layout() {
        clearWidgets();
        int index = Math.max(0, indexOf(selectedRoot));
        selectedRoot = pages.isEmpty() ? null : pages.get(index).root();
        menu.layout(pages, index, pages.isEmpty() ? EMPTY : null);
    }

    private void choose(int index) {
        selectedRoot = pages.get(index).root();
        advancements.setSelectedTab(selectedRoot, true);
    }

    @Override
    public void onAdvancementsUpdated() {
        var previous = pages;
        pages = AdvancementList.read(advancements, previous);
        if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DETAILED))
            DebugLogger.CLIENT.debug("YzuiAdvancements", "进度已同步，可见分类 {} 个", pages.size());
        if (!listening) return;
        if (pages.equals(previous)) {
            menu.refresh();
            return;
        }
        var oldRoot = selectedRoot;
        layout();
        if (!Objects.equals(oldRoot, selectedRoot)) advancements.setSelectedTab(selectedRoot, true);
    }

    @Override
    public void onAdvancementsCleared() {
        pages = List.of();
        selectedRoot = null;
        if (listening) layout();
    }

    @Override
    public void onSelectedTabChanged(AdvancementHolder root) {
        if (!listening) {
            selectedRoot = root;
            return;
        }
        int index = indexOf(root);
        if (index >= 0) {
            selectedRoot = pages.get(index).root();
            menu.select(index);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (menu.keyPressed(event)) return true;
        if (!pages.isEmpty() && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            var page = pages.get(menu.selected());
            if ((menu.editing() || getFocused() == page) && page.revealFocused(menu.editing())) {
                menu.showResult();
                return true;
            }
        }
        if (!menu.editing() && minecraft.options.keyAdvancements.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        menu.beforePointer(event.y());
        if (!pages.isEmpty() && event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && pages.get(menu.selected()).revealAt(event.x(), event.y())) {
            menu.showResult();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        menu.beforePointer(y);
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        menu.draw(g, mx, my, tick);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        if (!listening) return;
        listening = false;
        advancements.setListener(null);
        var connection = minecraft.getConnection();
        if (connection != null) connection.send(ServerboundSeenAdvancementsPacket.closedScreen());
    }
}
