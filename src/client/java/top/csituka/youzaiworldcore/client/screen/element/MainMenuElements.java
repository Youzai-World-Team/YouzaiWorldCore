package top.csituka.youzaiworldcore.client.screen.element;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.netmusic.MusicMenuElements;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.map.YzWorldMapScreen;
import top.csituka.youzaiworldcore.client.screen.widget.MenuNavigationButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiListButton;
import top.csituka.youzaiworldcore.client.skill.ClientAttributeData;
import top.csituka.youzaiworldcore.client.title.TitleClientState;

/** 首页六宫格就地显示常用操作与玩家状态，下方横排提供快捷入口。 */
@SuppressWarnings("null")
public class MainMenuElements implements MenuElementGroup {
    private static final String[] ENTRIES = {
            "switch_worlds", "mail", "map", "about_me", "level", "title"
    };
    private static final MdiIcon[] ICONS = {
            MdiIcon.WORLD, MdiIcon.MAIL, MdiIcon.MAP, MdiIcon.ACCOUNT, MdiIcon.LEVEL, MdiIcon.CROWN
    };

    @Override public String getTitleText() { return I18n.get("youzaiworldcore.message.gui.title_main_menu"); }
    @Override public String getSubtitleText() { return null; }
    @Override public boolean isRoot() { return true; }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        Runnable[] actions = {
                () -> screen.switchTo(new SwitchWorldMenuElements()),
                () -> screen.switchTo(new MailMenuElements()),
                () -> screen.startExit(() -> Minecraft.getInstance().setScreenAndShow(new YzWorldMapScreen(screen))),
                () -> screen.switchTo(new AboutMeMenuElements()),
                () -> screen.switchTo(new AdventureLevelMenuElements()),
                () -> screen.switchTo(new TitleMenuElements())
        };
        var layout = new MenuLayout(width, height).dashboard(YzuiListRow.GAP);
        int columns = MenuLayout.Dashboard.COLUMNS;
        List<AbstractWidget> buttons = new ArrayList<>();
        for (int i = 0; i < ENTRIES.length; i++) {
            var bounds = layout.tile(i);
            var cell = YzuiListRow.cell(i < columns, i >= ENTRIES.length - columns,
                    i % columns == 0, i % columns == columns - 1);
            var button = new MenuNavigationButton(bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                    ENTRIES[i], ICONS[i], cell, actions[i]);
            button.setExternalAlpha(alpha);
            buttons.add(button);
        }
        Runnable[] shortcuts = {
                () -> screen.switchTo(new PetMenuElements()),
                () -> screen.startExit(() -> Minecraft.getInstance().setScreenAndShow(YzWorldMapScreen.withWaypoints(screen))),
                () -> screen.switchTo(new SettingsMenuElements()),
                () -> screen.switchTo(new MoreMenuElements()),
                () -> screen.switchTo(new MusicMenuElements())
        };
        Component[] labels = { text("pets"), text("waypoints"),
                Component.translatable("screen.youzaiworldcore.navigation.settings"), text("more"),
                Component.translatable("screen.youzaiworldcore.navigation.music") };
        for (int i = 0; i < shortcuts.length; i++) {
            var bounds = layout.shortcut(i, shortcuts.length);
            var button = new YzuiListButton(bounds.x(), bounds.y(), bounds.width(), bounds.height(), labels[i],
                    YzuiListRow.horizontal(i == 0, i == shortcuts.length - 1), shortcuts[i]);
            button.setTextColor(YzuiTheme::text);
            button.setExternalAlpha(alpha);
            buttons.add(button);
        }
        updateButtons(buttons);
        return buttons;
    }

    @Override
    public void updateButtons(List<AbstractWidget> buttons) {
        if (buttons.size() < ENTRIES.length) return;
        ((MenuNavigationButton) buttons.get(0)).setDetail(text("world_hint"));
        ((MenuNavigationButton) buttons.get(1)).setDetail(MailClientState.unreadCount > 0
                ? text("mail_pending", MailClientState.unreadCount) : text("mail_clear"));
        ((MenuNavigationButton) buttons.get(2)).setDetail(text("map_hint"));
        ((MenuNavigationButton) buttons.get(3)).setDetail(text("account_hint"));
        ((MenuNavigationButton) buttons.get(4)).setDetail(text("level_state",
                ClientAttributeData.getPlayerLevel(), ClientAttributeData.getSkillPointsAvailable()));
        var player = Minecraft.getInstance().player;
        Component title = player == null ? Component.empty() : TitleClientState.equippedComponent(player.getUUID());
        ((MenuNavigationButton) buttons.get(5)).setDetail(title.getString().isBlank() ? text("title_none") : title);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.youzaiworldcore.home." + key, args);
    }
}
