package top.csituka.youzaiworldcore.client.screen.stats;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiTabBar;

/** 暂停菜单的统计与进度页共用导航、搜索、列表翻页和页脚。控件直接挂在所属屏幕上。 */
@SuppressWarnings("null")
final class MenuListTabs {
    private static final int BODY_TOP = 84;
    private static final int FOOTER = 54;
    private final Screen screen;
    private final Consumer<AbstractWidget> add, remove;
    private final IntConsumer onSelect;
    private final YzuiPageMotion<MenuListPage> motion = new YzuiPageMotion<>();
    private List<? extends MenuListPage> pages = List.of();
    private int selected;
    private Component notice;
    private YzuiPageWindow window;
    private YzuiTabBar tabs;
    private YzuiSearchBox search;
    private TransparentButton back, done;

    MenuListTabs(Screen screen, Consumer<AbstractWidget> add, Consumer<AbstractWidget> remove, IntConsumer onSelect) {
        this.screen = screen;
        this.add = add;
        this.remove = remove;
        this.onSelect = onSelect;
    }

    int selected() { return selected; }
    boolean editing() { return search != null && screen.getFocused() == search; }

    private MenuListPage current() {
        return pages.get(selected);
    }

    /** 所属屏幕清空旧控件后调用。等待统计和没有可见进度时保留返回与完成按钮。 */
    void layout(List<? extends MenuListPage> pages, int index, Component notice) {
        motion.finish();
        boolean editing = editing();
        boolean navigating = tabs != null && screen.getFocused() == tabs;
        screen.clearFocus();
        this.pages = pages;
        this.selected = pages.isEmpty() ? -1 : index;
        this.notice = notice;
        int w = Math.min(680, screen.width - 48), x = (screen.width - w) / 2;
        window = YzuiPageWindow.around(x, w, screen.width);
        back = new TransparentButton(x, 20, 28, 26, Component.translatable("gui.back"), screen::onClose)
                .setIcon(MdiIcon.CHEVRON_LEFT).setStyle(YzuiTheme.ButtonStyle.TEXT);
        add.accept(back);
        var hint = Component.translatable("screen.youzaiworldcore.options.search");
        int searchWidth = Math.min(188, w / 2);
        search = new YzuiSearchBox(Minecraft.getInstance().font, x + w - searchWidth, 23, searchWidth, 20, hint);
        search.setHint(hint);
        search.setMaxLength(128);
        search.active = notice == null;
        add.accept(search);
        tabs = null;
        if (!pages.isEmpty()) {
            search.setValue(current().query());
            search.setResponder(value -> {
                if (value.equals(current().query())) return;
                motion.finish();
                var previous = current().body();
                current().filter(value);
                if (previous != current().body()) {
                    remove.accept(previous);
                    add.accept(current().body());
                }
            });
            tabs = new YzuiTabBar(x, 52, w, screen.getTitle(), pages.stream().map(MenuListPage::title).toList(),
                    selected, this::choose);
            add.accept(tabs);
            for (var page : pages) page.layout(x, BODY_TOP, w, screen.height - BODY_TOP - FOOTER, window);
            updateAvailability();
            addPage();
        }
        done = new TransparentButton(x + w - 150, screen.height - 44, 150, 24,
                CommonComponents.GUI_DONE, screen::onClose).setStyle(YzuiTheme.ButtonStyle.FILLED);
        done.setTabOrderGroup(1);
        add.accept(done);
        if (editing && search.active) screen.setFocused(search);
        else if (navigating && tabs != null) screen.setFocused(tabs);
    }

    /** 数据更新时优先保留输入焦点和搜索框光标。 */
    void refresh() {
        motion.finish();
        if (tabs == null) return;
        boolean firstUpdate = notice != null;
        notice = null;
        search.active = true;
        updateAvailability();
        if (firstUpdate) screen.setFocused(tabs);
        if (!current().available()) select(0);
    }

    private void updateAvailability() {
        tabs.active = notice == null;
        for (int i = 1; i < pages.size(); i++)
            tabs.setDisabledHint(i, pages.get(i).available() ? null : pages.get(i).emptyHint());
    }

    private void addPage() {
        for (var button : current().headers()) add.accept(button);
        add.accept(current().body());
    }

    /** 选中搜索结果后回到对应分类的正文。 */
    void showResult() {
        search.setValue("");
        screen.setFocused(current().body());
    }

    private void choose(int index) {
        if (select(index)) onSelect.accept(index);
    }

    /** 服务端同步选择时只切换本地显示，不再回发选择包。 */
    boolean select(int index) {
        if (notice != null || index == selected || !pages.get(index).available()) return false;
        var old = current();
        motion.start(selected, index, window.travel(), screen.height - BODY_TOP - FOOTER, old, System.nanoTime());
        for (var button : old.headers()) remove.accept(button);
        remove.accept(old.body());
        selected = index;
        tabs.setSelected(index);
        search.setValue(current().query());
        addPage();
        screen.setFocused(tabs);
        return true;
    }

    boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && !search.getValue().isEmpty()) {
            search.setValue("");
            return true;
        }
        if (tabs != null && tabs.active && event.hasControlDownWithQuirk()) {
            if (event.key() == InputConstants.KEY_F) {
                screen.setFocused(search);
                return true;
            }
            if (event.isCycleFocus()) {
                choose(tabs.nextEnabled(selected, event.hasShiftDown() ? -1 : 1));
                return true;
            }
            var number = InputConstants.getKey(event).getNumericKeyValue();
            if (number.isPresent()) {
                choose(Math.min(pages.size() - 1, Math.floorMod(number.getAsInt() - 1, 10)));
                return true;
            }
        }
        if (screen.getFocused() != tabs) motion.finish();
        return false;
    }

    void beforePointer(double y) {
        if (y >= BODY_TOP) motion.finish();
    }

    void draw(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var font = Minecraft.getInstance().font;
        int left = back.getRight() + 8;
        YzuiTheme.label(g, font, screen.getTitle(), left, back.getY() + 8, search.getX() - left - 8, YzuiTheme.text(), false);
        back.extractRenderState(g, mx, my, tick);
        search.extractRenderState(g, mx, my, tick);
        if (tabs != null) tabs.extractRenderState(g, mx, my, tick);
        done.extractRenderState(g, mx, my, tick);
        if (notice != null) {
            YzuiTheme.label(g, font, notice, back.getX(), screen.height / 2, done.getRight() - back.getX(),
                    YzuiTheme.textMuted(), true);
            return;
        }
        current().drawFooter(g, back.getX(), done.getY(), done.getX() - back.getX() - 10);
        var leaving = motion.sample(System.nanoTime());
        if (leaving == null) {
            current().draw(g, mx, my, tick);
        } else {
            window.clip(g, BODY_TOP, screen.height - FOOTER);
            try {
                window.draw(g, () -> {
                    leaving.drawSliding(g, motion, true, BODY_TOP, tick);
                    current().drawSliding(g, motion, false, BODY_TOP, tick);
                });
            } finally {
                g.disableScissor();
            }
        }
    }
}
