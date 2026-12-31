package top.csituka.youzaiworldcore.client.screen.stats;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.stats.StatsCounter;
import top.csituka.youzaiworldcore.client.screen.YzuiSettingsPage;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 游戏内统计页。保留 StatsScreen 类型，原版收包器写入玩家计数器后会直接调用 onStatsUpdated。 */
@SuppressWarnings("null")
public final class YzuiStatsScreen extends StatsScreen implements YzuiSettingsPage {
    private static final Component LOADING = Component.translatable("multiplayer.downloadingStats");
    private final StatsCounter counter;
    private final MenuListTabs menu = new MenuListTabs(this, this::addWidget, this::removeWidget, index -> { });
    private final List<StatsList> pages;
    private boolean loaded;

    /** 保留原版入口指定的父页面和统计来源。 */
    public YzuiStatsScreen(Screen parent, StatsCounter counter) {
        super(parent, counter);
        this.counter = counter;
        pages = List.of(new StatsList.General(), new ItemStatsList(), new StatsList.Mobs());
    }

    /** 关闭 YZUI 后再次打开旧的页面引用时恢复原版。 */
    public StatsScreen vanillaScreen() {
        return new StatsScreen(lastScreen, counter);
    }

    @Override public Screen settingsParent() { return lastScreen; }

    @Override
    protected void init() {
        repositionElements();
        // 原版 init 同时安装原版标签、列表和页脚，这里只沿用其统计请求。
        var connection = minecraft.getConnection();
        if (connection != null) {
            connection.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS));
            DebugLogger.CLIENT.debug("YzuiStats", "已请求玩家统计信息");
        } else {
            onStatsUpdated();
        }
    }

    @Override
    protected void repositionElements() {
        clearWidgets();
        menu.layout(pages, menu.selected(), loaded ? null : LOADING);
    }

    @Override
    public void onStatsUpdated() {
        for (var page : pages) page.reload(counter);
        loaded = true;
        menu.refresh();
        if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DETAILED))
            DebugLogger.CLIENT.debug("YzuiStats", "统计信息已同步，常规 {} 项，物品 {} 项，生物 {} 项",
                    pages.get(0).rows().size(), pages.get(1).rows().size(), pages.get(2).rows().size());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return menu.keyPressed(event) || super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        menu.beforePointer(event.y());
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        menu.beforePointer(y);
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        // 直接绘制菜单控件，避免 StatsScreen 额外绘制原版页脚分隔贴图。
        menu.draw(g, mx, my, tick);
    }
}
