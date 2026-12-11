package top.csituka.youzaiworldcore.client.screen.element;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.MenuIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.AdminMenuSession;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.MenuNavigationButton;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;

/** 通过当前服务端授予的操作范围生成管理首页与分类页。 */
public final class AdminMenuElements implements MenuElementGroup {
    private record Tool(Action action, String name, MenuIcon icon) {
    }

    private enum Section {
        @SuppressWarnings("null")
        MAIL("mail", MenuIcon.MAIL, List.of(
                new Tool(Action.MAIL_COMPOSE, "mail_compose", MenuIcon.EDIT),
                new Tool(Action.MAIL_SENT, "mail_sent", MenuIcon.MAIL))),
        @SuppressWarnings("null")
        PLAYERS_WORLDS("players_worlds", MenuIcon.WORLD, List.of(
                new Tool(Action.WORLD_POOLS, "world_pools", MenuIcon.PORTAL),
                new Tool(Action.TELEPORT_ANCHORS, "teleport_anchors", MenuIcon.PIN),
                new Tool(Action.AFK_PLAYERS, "afk_players", MenuIcon.ACCOUNT),
                new Tool(Action.LOGIN_COOLDOWN, "login_cooldown", MenuIcon.ADMIN),
                new Tool(Action.PERMISSIONS, "permissions", MenuIcon.ADMIN))),
        @SuppressWarnings("null")
        SERVER("server", MenuIcon.SETTINGS, List.of(
                new Tool(Action.EVENTS, "events", MenuIcon.EVENTS),
                new Tool(Action.BACKUPS, "backups", MenuIcon.BOOK),
                new Tool(Action.RELOAD, "reload", MenuIcon.SETTINGS)));

        private final String name;
        private final MenuIcon icon;
        private final List<Tool> tools;

        Section(String name, MenuIcon icon, List<Tool> tools) {
            this.name = name;
            this.icon = icon;
            this.tools = tools;
        }
    }

    private record Entry(String name, MenuIcon icon, Runnable activate) {
    }

    private final AdminMenuSession session;
    private final Section section;

    public AdminMenuElements(AdminMenuSession session) {
        this(session, null);
    }

    private AdminMenuElements(AdminMenuSession session, Section section) {
        this.session = session;
        this.section = section;
    }

    @Override
    public boolean isRoot() {
        return false;
    }

    @Override
    public String getTitleText() {
        String name = section != null && session.allows(Action.OPEN) ? "admin_" + section.name : "management";
        return I18n.get("screen.youzaiworldcore.navigation." + name);
    }

    @Override
    public String getSubtitleText() {
        String status = session.statusText();
        if (status != null) {
            return status;
        }
        if (!session.checked()) {
            return I18n.get(AdminMenuSession.TEXT + "checking");
        }
        return section == null && session.allows(Action.OPEN)
                ? I18n.get(AdminMenuSession.TEXT + "online", session.onlinePlayers())
                : null;
    }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        if (!session.allows(Action.OPEN)) {
            return List.of();
        }
        List<Entry> entries = new ArrayList<>();
        if (section == null) {
            for (Section group : Section.values()) {
                if (hasTools(group)) {
                    entries.add(new Entry(group.name, group.icon,
                            () -> screen.switchTo(new AdminMenuElements(session, group))));
                }
            }
        } else {
            for (Tool tool : section.tools) {
                if (session.allows(tool.action())) {
                    entries.add(new Entry(tool.name(), tool.icon(), () -> activate(screen, tool.action())));
                }
            }
        }
        if (entries.isEmpty()) {
            return List.of();
        }
        var grid = new MenuLayout(width, height).adminNavigation(entries.size());
        List<AbstractWidget> buttons = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            var bounds = grid.tile(buttons.size());
            var button = new MenuNavigationButton(bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                    "admin_" + entry.name(), entry.icon(), entry.activate());
            button.setDetail(Component.translatable(AdminMenuSession.TEXT + entry.name()));
            button.setExternalAlpha(alpha);
            buttons.add(button);
        }
        return buttons;
    }

    @Override
    public void updateButtons(List<AbstractWidget> buttons) {
        boolean visible = session.allows(Action.OPEN);
        for (AbstractWidget button : buttons) {
            button.setVisible(visible);
            button.active = visible && !session.busy();
        }
    }

    @Override
    public void renderCustomContent(GuiGraphicsExtractor graphics, int width, int height, float alpha,
            float xOffset, int mouseX, int mouseY) {
        if (!session.allows(Action.OPEN)) {
            return;
        }
        if (!(section == null ? Arrays.stream(Section.values()).anyMatch(this::hasTools) : hasTools(section))) {
            var layout = new MenuLayout(width, height);
            YzuiTheme.label(graphics, Minecraft.getInstance().font,
                    Component.translatable(AdminMenuSession.TEXT + "empty"),
                    layout.left(640), layout.centeredTop(12), layout.contentWidth(640), YzuiTheme.textMuted(), true);
        }
    }

    private boolean hasTools(Section group) {
        return group.tools.stream().anyMatch(tool -> session.allows(tool.action()));
    }

    private static void activate(MenuScreen screen, Action action) {
        if (action == Action.RELOAD) {
            screen.showDialog(new ConfirmationDialog(
                    I18n.get("screen.youzaiworldcore.navigation.admin_reload"),
                    new String[] { I18n.get(AdminMenuSession.TEXT + "reload_confirm") },
                    I18n.get("screen.youzaiworldcore.navigation.admin_reload"),
                    I18n.get("youzaiworldcore.message.gui.confirm_cancel"),
                    () -> screen.requestAdminAction(action), null));
        } else {
            screen.requestAdminAction(action);
        }
    }
}
