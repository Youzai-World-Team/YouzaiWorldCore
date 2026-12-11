package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMotion;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.MenuIcon;
import top.csituka.youzaiworldcore.client.screen.element.SwitchWorldMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.AboutMeMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.AdminEventMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.AdminMenuElements;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.element.MenuElementGroup;
import top.csituka.youzaiworldcore.client.screen.element.MenuLayout;
import top.csituka.youzaiworldcore.client.screen.element.MoreMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.SettingsMenuElements;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.WidgetFocus;
import top.csituka.youzaiworldcore.network.AdminEventStatePayload;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;
import top.csituka.youzaiworldcore.network.AdminMenuStatePayload;
import top.csituka.youzaiworldcore.network.PlayerSettingsStatePayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** Shift+F 菜单：页面控件按视口复用，标题、内容与页脚各自保留边界。 */
@SuppressWarnings("null")
public class MenuScreen extends Screen implements YzuiMenuScreen {
    private static final Identifier VERSION_ICON = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID,
            "textures/gui/icon.png");
    private final Deque<MenuElementGroup> history = new ArrayDeque<>();
    private final AdminMenuSession adminMenu = new AdminMenuSession();
    private final Map<MenuElementGroup, Integer> rememberedFocus = new IdentityHashMap<>();
    private MenuElementGroup shownGroup;
    private final Map<MenuElementGroup, List<AbstractWidget>> pageButtons = new IdentityHashMap<>();
    private final List<AbstractWidget> currentButtons = new ArrayList<>();
    private MenuElementGroup currentGroup;
    private MenuElementGroup targetGroup;
    private boolean transitionReverse;
    private long transitionStartTime;
    private ConfirmationDialog currentDialog;
    private TransparentButton backButton;
    private TransparentButton closeButton;

    public MenuScreen(MenuElementGroup elementGroup) {
        super(Component.translatable("screen.youzaiworldcore.menu.title"));
        currentGroup = elementGroup;
    }

    @Override
    protected void init() {
        rememberPageFocus();
        super.init();
        pageButtons.clear();
        var layout = new MenuLayout(width, height);
        backButton = new TransparentButton(layout.backX(), 10, MenuLayout.NAVIGATION_SIZE, MenuLayout.NAVIGATION_SIZE,
                Component.translatable("gui.back"), this::onClose).setLineIcon(MenuIcon.CHEVRON_LEFT);
        closeButton = new MenuCloseButton(layout.closeX(), 10, this);
        backButton.setBackgroundVisible(false);
        closeButton.setBackgroundVisible(false);
        activateCurrentGroup();
        if (currentDialog != null)
            currentDialog.init(width, height);
        DebugLogger.CLIENT.debug("MenuScreen", "菜单布局更新：{}×{}，当前页面 {}", width, height, currentGroup.getClass().getSimpleName());
    }

    public void switchTo(MenuElementGroup newGroup) {
        if (targetGroup != null || GuiAnimationController.isExiting(this))
            return;
        if (!canAccess(newGroup))
            return;
        history.push(currentGroup);
        navigate(newGroup, false);
    }

    public void goBack() {
        if (targetGroup != null || history.isEmpty() || GuiAnimationController.isExiting(this))
            return;
        navigate(history.pop(), true);
    }

    private void navigate(MenuElementGroup next, boolean reverse) {
        rememberPageFocus();
        if (hasAdminControls(next)) {
            adminMenu.cancelAction();
        } else if (hasAdminControls(currentGroup)) {
            adminMenu.reset();
            pageButtons.keySet().removeIf(MenuScreen::hasAdminControls);
        }
        for (AbstractWidget button : currentButtons) {
            button.setFocused(false);
            if (button instanceof DropdownButton dropdown)
                dropdown.closePopup();
        }
        DebugLogger.CLIENT.debug("MenuScreen", "菜单切换：{} → {}", currentGroup.getClass().getSimpleName(), next.getClass().getSimpleName());
        if (GuiAnimationController.isDisabled()) {
            currentGroup = next;
            activateCurrentGroup();
        } else {
            targetGroup = next;
            transitionReverse = reverse;
            transitionStartTime = System.currentTimeMillis();
        }
    }

    private List<AbstractWidget> buttonsFor(MenuElementGroup group) {
        return pageButtons.computeIfAbsent(group, page -> page.createButtons(this, width, height, 1f, 1f));
    }

    private void activateCurrentGroup() {
        pageButtons.keySet().removeIf(page -> page != currentGroup && !history.contains(page));
        rememberedFocus.keySet().removeIf(page -> page != currentGroup && !history.contains(page));
        clearWidgets();
        currentButtons.clear();
        currentButtons.addAll(buttonsFor(currentGroup));
        if (!currentGroup.isRoot())
            currentButtons.add(backButton);
        currentButtons.add(closeButton);
        for (AbstractWidget button : currentButtons)
            addWidget(button);
        if (shownGroup != currentGroup) {
            shownGroup = currentGroup;
            currentGroup.onShown();
        }
        currentGroup.updateButtons(buttonsFor(currentGroup));
        Integer focus = rememberedFocus.get(currentGroup);
        var buttons = buttonsFor(currentGroup);
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            button.setFocused(focus != null && i == focus && button.active && button.isVisible());
        }
    }

    /** 返回与窗口重排后恢复原入口，避免键盘从首页第一个按钮重新开始。 */
    private void rememberPageFocus() {
        var buttons = pageButtons.get(currentGroup);
        if (buttons == null)
            return;
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i).isFocused())
                rememberedFocus.put(currentGroup, i);
        }
    }

    @Override
    public void removed() {
        rememberPageFocus();
        adminMenu.reset();
        super.removed();
    }

    @Override
    public void tick() {
        super.tick();
        if (hasAdminControls(targetGroup == null ? currentGroup : targetGroup)) {
            int previous = adminMenu.actions();
            adminMenu.tick();
            refreshAdminPages(previous);
        }
        if (targetGroup == null && currentGroup instanceof AdminEventMenuElements events) {
            events.tick();
        }
    }

    public boolean canOpenAdminMenu() {
        return adminMenu.allows(Action.OPEN);
    }

    /** 打开管理页及执行工具均须取得本次服务端确认。 */
    public void requestAdminAction(Action action) {
        if (targetGroup != null || GuiAnimationController.isExiting(this) || action == Action.STATUS)
            return;
        if (action == Action.OPEN ? currentGroup instanceof MoreMenuElements : currentGroup instanceof AdminMenuElements)
            adminMenu.request(action);
    }

    public void applyAdminMenuState(AdminMenuStatePayload payload) {
        if (!hasAdminControls(targetGroup == null ? currentGroup : targetGroup))
            return;
        int previous = adminMenu.actions();
        Action action = adminMenu.accept(payload);
        if (action == null)
            return;
        refreshAdminPages(previous);
        if (payload.result() != AdminMenuStatePayload.Result.SUCCESS || !adminMenu.allows(action)
                || targetGroup != null || GuiAnimationController.isExiting(this))
            return;

        switch (action) {
            case OPEN -> switchTo(new AdminMenuElements(adminMenu));
            case MAIL_COMPOSE -> minecraft.setScreenAndShow(new MailComposeScreen(false, null, this));
            case MAIL_SENT -> payload.sentMail().ifPresent(mail -> {
                MailClientState.currentSentList = new ArrayList<>(mail.summaries());
                minecraft.setScreenAndShow(new MailSentScreen(this));
            });
            case TELEPORT_ANCHORS -> minecraft.setScreenAndShow(new ChatScreen("/yzwc teleport_anchor list ", false));
            case EVENTS -> switchTo(new AdminEventMenuElements(adminMenu));
            case WORLD_POOLS, AFK_PLAYERS, LOGIN_COOLDOWN, BACKUPS, RELOAD ->
                    minecraft.setScreenAndShow(new ChatScreen("", false));
            case PERMISSIONS -> minecraft.setScreenAndShow(new PermissionEditorScreen(this));
            case STATUS -> { }
        }
    }

    /** 将事件设置回包交给仍处于前台的原页面。 */
    public void applyAdminEventState(AdminEventStatePayload payload) {
        if (targetGroup == null && currentGroup instanceof AdminEventMenuElements events
                && !GuiAnimationController.isExiting(this)) {
            events.applyState(payload);
        }
    }

    private static boolean hasAdminControls(MenuElementGroup group) {
        return group instanceof MoreMenuElements || group instanceof AdminMenuElements
                || group instanceof AdminEventMenuElements;
    }

    private boolean canAccess(MenuElementGroup group) {
        if (group instanceof AdminEventMenuElements)
            return adminMenu.allows(Action.OPEN) && adminMenu.allows(Action.EVENTS);
        return !(group instanceof AdminMenuElements) || canOpenAdminMenu();
    }

    private void refreshAdminPages(int previous) {
        boolean lostAccess = adminMenu.checked() && (!canAccess(currentGroup) || !canAccess(targetGroup));
        if (!lostAccess && previous == adminMenu.actions())
            return;

        rememberPageFocus();
        pageButtons.keySet().removeIf(MenuScreen::hasAdminControls);
        if (lostAccess) {
            // 撤权时返回最近仍可访问的上级菜单。
            if (canAccess(currentGroup)) {
                if (history.peek() == currentGroup)
                    history.pop();
            } else if (transitionReverse && targetGroup != null && canAccess(targetGroup)) {
                currentGroup = targetGroup;
            } else {
                while (!history.isEmpty() && !canAccess(history.peek()))
                    history.pop();
                currentGroup = history.isEmpty() ? new MoreMenuElements() : history.pop();
            }
            targetGroup = null;
            currentDialog = null;
            adminMenu.cancelAction();
        } else if (currentGroup instanceof AdminMenuElements) {
            currentDialog = null;
        }
        if (hasAdminControls(currentGroup))
            activateCurrentGroup();
    }

    public void showDialog(ConfirmationDialog dialog) {
        currentDialog = dialog;
        dialog.init(width, height);
        dialog.show();
    }

    public void closeDialog() {
        if (currentDialog != null)
            currentDialog.hide();
    }

    public boolean hasDialog() {
        return currentDialog != null && currentDialog.isVisible();
    }

    @Override
    public void onClose() {
        if (hasDialog()) {
            closeDialog();
            return;
        }
        for (AbstractWidget button : currentButtons) {
            if (button instanceof DropdownButton dropdown && dropdown.isOpen()) {
                dropdown.closePopup();
                return;
            }
        }
        if (targetGroup != null) {
            // 前进途中取消本次前进；返回途中完成本次返回，每次 Esc 只退一层。
            if (transitionReverse)
                currentGroup = targetGroup;
            else if (!history.isEmpty())
                history.pop();
            targetGroup = null;
            if (!hasAdminControls(currentGroup))
                adminMenu.reset();
            activateCurrentGroup();
            return;
        }
        if (!history.isEmpty())
            goBack();
        else
            closeMenu();
    }

    /** 网络结果只交给实际打开的世界页，迟到响应不能关闭其他页面。 */
    public void applyWorldPoolState(top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload payload) {
        if (currentGroup instanceof SwitchWorldMenuElements worlds)
            worlds.applyState(payload);
    }

    public void applyWorldPoolResult(top.csituka.youzaiworldcore.network.WorldPoolTeleportResultPayload payload) {
        if (targetGroup == null && currentGroup instanceof SwitchWorldMenuElements worlds)
            worlds.applyResult(this, payload);
    }

    /** 只向当前设置页交付服务端确认，由页面核对请求。 */
    public void applyPlayerSettings(PlayerSettingsStatePayload payload) {
        if (currentGroup instanceof SettingsMenuElements settings)
            settings.applyState(payload);
    }

    public void startExit(Runnable onComplete) {
        if (!GuiAnimationController.isExiting(this)) {
            rememberPageFocus();
            onComplete.run();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        float progress = targetGroup == null ? 1f
                : YzuiMotion.progress(
                        System.currentTimeMillis() - transitionStartTime,
                        YzuiMotion.switchDuration(YzuiTheme.visualStyle()));
        if (targetGroup != null && (GuiAnimationController.isDisabled() || progress >= 1f)) {
            currentGroup = targetGroup;
            targetGroup = null;
            activateCurrentGroup();
        }

        boolean interactive = targetGroup == null && !hasDialog() && !GuiAnimationController.isExiting(this)
                && !GuiAnimationController.isBackgroundRendering();
        MenuElementGroup displayedGroup = currentGroup;
        float opacity = 1f, offset = 0f;
        if (targetGroup != null) {
            // MD3 依次淡出、淡入；同一位置的标题、模型和按钮不会互相叠印。
            boolean outgoing = progress < 0.4f;
            displayedGroup = outgoing ? currentGroup : targetGroup;
            float phase = outgoing ? progress / 0.4f : (progress - 0.4f) / 0.6f;
            opacity = outgoing ? 1f - YzuiMotion.accelerate(phase) : YzuiMotion.decelerate(phase);
            float distance = YzuiTheme.frosted() ? 18f : 10f;
            float direction = transitionReverse ? 1f : -1f;
            offset = (outgoing ? direction : -direction) * (1f - opacity) * distance;
        }
        var layout = new MenuLayout(width, height);
        YzuiMenuPanel.card(g, layout.shellLeft(), 6, width - layout.shellLeft() * 2, 50);
        if (!displayedGroup.isRoot() && !(displayedGroup instanceof SwitchWorldMenuElements)
                && !(displayedGroup instanceof AboutMeMenuElements)) {
            YzuiMenuPanel.card(g, layout.shellLeft(), 60, width - layout.shellLeft() * 2,
                    layout.contentBottom() - 60);
        }
        renderPage(g, displayedGroup, opacity, offset, mouseX, mouseY, partialTick, interactive);
        if (!displayedGroup.isRoot())
            renderWidget(backButton, g, mouseX, mouseY, partialTick, interactive);
        renderWidget(closeButton, g, mouseX, mouseY, partialTick, interactive);
        renderVersionText(g);

        if (interactive) {
            for (AbstractWidget button : currentButtons) {
                if (button instanceof DropdownButton dropdown) {
                    dropdown.renderPopup(g, mouseX, mouseY, partialTick,
                            MenuLayout.CONTENT_TOP, layout.contentBottom(), 0);
                }
            }
        }
        if (hasDialog()) {
            currentDialog.render(g, width, height);
            currentDialog.renderButtons(g, mouseX, mouseY, partialTick);
        } else if (currentDialog != null) {
            currentDialog = null;
        }
    }

    private void renderPage(GuiGraphicsExtractor g, MenuElementGroup group, float opacity, float offset,
            int mouseX, int mouseY, float partialTick, boolean interactive) {
        var previous = GuiAnimationController.pushContent(new YzuiMotion.Frame(opacity, 1f, 0f));
        try {
            renderTitle(g, group);
            var layout = new MenuLayout(width, height);
            g.enableScissor(layout.shellLeft() + 12, 58, width - layout.shellLeft() - 12, layout.contentBottom());
            g.pose().pushMatrix();
            try {
                g.pose().translate(offset, 0f);
                group.renderCustomBackground(g, width, height, 1f, 0f);
                List<AbstractWidget> buttons = buttonsFor(group);
                group.updateButtons(buttons);
                int localMouseX = (int) Math.floor(mouseX - offset);
                for (AbstractWidget button : buttons) {
                    renderWidget(button, g, localMouseX, mouseY, partialTick, interactive);
                }
                group.renderCustomContent(g, width, height, 1f, 0f,
                        interactive ? localMouseX : width / 2, interactive ? mouseY : height / 2);
            } finally {
                g.pose().popMatrix();
                g.disableScissor();
            }
        } finally {
            GuiAnimationController.restoreContent(previous);
        }
    }

    private void renderWidget(AbstractWidget button, GuiGraphicsExtractor g, int mouseX, int mouseY,
            float partialTick, boolean interactive) {
        boolean focused = button.isFocused();
        if (!interactive)
            button.setFocused(false);
        try {
            // 原版入口同时维护提示计时和焦点朗读，不再绕过它直接画控件。
            button.extractRenderState(g);
        } finally {
            if (!interactive)
                button.setFocused(focused);
        }
    }

    private void renderTitle(GuiGraphicsExtractor g, MenuElementGroup group) {
        var layout = new MenuLayout(width, height);
        if (group.isRoot())
            MenuIcon.WORLD.render(g, layout.backX() + 4, 19, YzuiTheme.primary());
        YzuiTheme.label(g, font, Component.literal(group.getTitleText()),
                layout.titleX(), 16, layout.titleWidth(), YzuiTheme.text(), false);
        String subtitle = group instanceof MoreMenuElements ? adminMenu.statusText() : group.getSubtitleText();
        if (subtitle != null) {
            YzuiTheme.label(g, font, Component.literal(subtitle),
                    layout.titleX(), 31, layout.titleWidth(), YzuiTheme.textMuted(), false);
        }
    }

    private void renderVersionText(GuiGraphicsExtractor g) {
        String version = FabricLoader.getInstance().getModContainer(YouzaiworldCore.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        int x = new MenuLayout(width, height).shellLeft() + 16, y = height - 17;
        g.pose().pushMatrix();
        g.pose().scale(0.5f, 0.5f);
        int iconSize = font.lineHeight * 2;
        String versionText = I18n.get("youzaiworldcore.message.gui.version_text", version);
        YzuiMenuPanel.card(g, x * 2 - 8, y * 2 - 10, font.width(versionText) + iconSize + 20, 28);
        g.blit(GuiPipeline.TEXTURED, VERSION_ICON, x * 2, y * 2 - font.lineHeight / 2,
                0, 0, iconSize, iconSize, iconSize, iconSize);
        g.text(font, versionText,
                x * 2 + iconSize + 4, y * 2, YzuiTheme.textMuted(), false);
        g.pose().popMatrix();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (YzuiMenuScreen.handleEscape(this, event))
            return true;
        if (hasDialog())
            return currentDialog.keyPressed(event);
        if (GuiAnimationController.isExiting(this) || targetGroup != null)
            return true;
        currentGroup.updateButtons(buttonsFor(currentGroup));
        for (AbstractWidget button : currentButtons) {
            if (button instanceof DropdownButton dropdown && dropdown.isOpen() && dropdown.keyPressed(event))
                return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (event.key() != InputConstants.KEY_TAB) {
            for (AbstractWidget button : currentButtons) {
                if (button instanceof EditBox input && input.active && input.isVisible() && input.isFocused()
                        && input.keyPressed(event))
                    return true;
            }
        }
        return WidgetFocus.moveInGrid(event, currentButtons)
                || WidgetFocus.keyPressed(event, currentButtons) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (targetGroup != null || hasDialog() || GuiAnimationController.isExiting(this))
            return true;
        currentGroup.updateButtons(buttonsFor(currentGroup));
        for (AbstractWidget button : currentButtons) {
            if (button instanceof EditBox input && input.active && input.isVisible() && input.isFocused()
                    && input.charTyped(event))
                return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && closeButton.mouseClicked(event, isActuallyClick))
            return true;
        if (GuiAnimationController.isExiting(this) || targetGroup != null
                || event.button() != InputConstants.MOUSE_BUTTON_LEFT)
            return true;
        if (hasDialog())
            return currentDialog.mouseClicked(event.x(), event.y());
        currentGroup.updateButtons(buttonsFor(currentGroup));
        for (AbstractWidget button : currentButtons) {
            if (button instanceof DropdownButton dropdown && dropdown.isOpen()) {
                if (!dropdown.mouseClicked(event, isActuallyClick))
                    dropdown.closePopup();
                return true;
            }
        }
        WidgetFocus.mouseFocus(event.x(), event.y(), currentButtons);
        for (AbstractWidget button : currentButtons) {
            if (button.active && button.isVisible() && button.mouseClicked(event, isActuallyClick))
                return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (hasDialog())
            return currentDialog.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        if (GuiAnimationController.isExiting(this) || targetGroup != null)
            return true;
        for (AbstractWidget button : currentButtons) {
            if (button instanceof DropdownButton dropdown && dropdown.isOpen()) {
                dropdown.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        // 背景由共用屏幕入口在内容变换之前绘制。
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
