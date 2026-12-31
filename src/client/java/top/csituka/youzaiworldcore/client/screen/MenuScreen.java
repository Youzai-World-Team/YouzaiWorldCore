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
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMotion;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.screen.element.SwitchWorldMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.AdminEventMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.AdminMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.MailMenuElements;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.element.MenuElementGroup;
import top.csituka.youzaiworldcore.client.screen.element.MenuLayout;
import top.csituka.youzaiworldcore.client.screen.element.MenuWorkspace;
import top.csituka.youzaiworldcore.client.screen.element.MoreMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.PetMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.SettingsMenuElements;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.WidgetFocus;
import top.csituka.youzaiworldcore.network.AdminEventStatePayload;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;
import top.csituka.youzaiworldcore.network.AdminMenuStatePayload;
import top.csituka.youzaiworldcore.network.PetMenuStatePayload;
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
                Component.translatable("gui.back"), this::onClose).setIcon(MdiIcon.CHEVRON_LEFT);
        closeButton = new MenuCloseButton(layout.closeX(), 10, this);
        backButton.setBackgroundVisible(false);
        closeButton.setBackgroundVisible(false);
        activateCurrentGroup();
        if (hasDialog() && currentDialog.isFullyVisible())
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
        currentGroup.onHidden(this);
        clearFocus();
        setDragging(false);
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

    /** 过渡预览、返回中的页面及已移除的菜单都不接收异步结果。 */
    public @Nullable MenuElementGroup activePage() {
        return targetGroup == null && currentGroup == shownGroup && !GuiAnimationController.isExiting(this)
                ? currentGroup : null;
    }

    /** 动态列表重建后同步原版输入与旁白树，不重复触发子页的进入逻辑。 */
    public void refreshPageButtons(MenuElementGroup page) {
        var buttons = pageButtons.get(page);
        if (buttons != null && activePage() == page)
            registerButtons(buttons);
    }

    private void registerButtons(List<AbstractWidget> buttons) {
        currentButtons.clear();
        currentButtons.addAll(buttons);
        if (!(currentGroup instanceof MenuWorkspace workspace && workspace.fullscreen())) {
            if (!currentGroup.isRoot())
                currentButtons.add(backButton);
            currentButtons.add(closeButton);
        }
        if (getFocused() != null && !currentButtons.contains(getFocused())) {
            clearFocus();
            setDragging(false);
        }
        clearWidgets();
        for (AbstractWidget button : currentButtons)
            addWidget(button);
    }

    private void activateCurrentGroup() {
        pageButtons.keySet().removeIf(page -> page != currentGroup && !history.contains(page));
        rememberedFocus.keySet().removeIf(page -> page != currentGroup && !history.contains(page));
        var buttons = buttonsFor(currentGroup);
        registerButtons(buttons);
        if (shownGroup != currentGroup) {
            shownGroup = currentGroup;
            currentGroup.onShown();
        }
        currentGroup.updateButtons(buttons);
        Integer focus = rememberedFocus.get(currentGroup);
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            boolean selected = focus != null && i == focus && button.active && button.visible;
            if (selected && currentGroup instanceof MenuWorkspace)
                setFocused(button);
            else
                button.setFocused(selected);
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
        currentGroup.onHidden(this);
        shownGroup = null;
        adminMenu.reset();
        super.removed();
    }

    /** 邮件反馈只发给正在操作的收件箱，过渡预览和已经离开的页面不接收。 */
    boolean isMailOpen() {
        return currentGroup instanceof MailMenuElements && targetGroup == null && !GuiAnimationController.isExiting(this);
    }

    @Override
    public void tick() {
        super.tick();
        if (hasAdminControls(targetGroup == null ? currentGroup : targetGroup)) {
            int previous = adminMenu.actions();
            adminMenu.tick();
            refreshAdminPages(previous);
        }
        if (targetGroup == null && !GuiAnimationController.isExiting(this)) {
            if (hasDialog()) currentDialog.tick();
            currentGroup.tick();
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

    /** 只将响应交给仍在前台的宠物子页，由该页核对连接及请求编号。 */
    public void applyPetMenuState(PetMenuStatePayload payload, Object connection) {
        if (targetGroup == null && currentGroup instanceof PetMenuElements pets
                && !GuiAnimationController.isExiting(this))
            pets.applyState(payload, connection);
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

    /** 异步名单只交给当前可见弹窗中的玩家选择器。 */
    public @Nullable ConfirmationDialog visibleDialog() {
        return hasDialog() ? currentDialog : null;
    }

    @Override
    public void onClose() {
        if (hasDialog()) {
            if (currentGroup instanceof MenuWorkspace)
                currentDialog.cancel();
            else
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
        if (currentGroup.handleBack())
            return;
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
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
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
            displayedGroup = progress < YzuiMotion.SWITCH_OUT ? currentGroup : targetGroup;
            var frame = YzuiMotion.subpage(YzuiTheme.visualStyle(), transitionReverse, progress);
            opacity = frame.opacity();
            offset = frame.offsetX();
        }
        var layout = new MenuLayout(width, height);
        renderPage(g, displayedGroup, opacity, offset, mouseX, mouseY, partialTick, interactive);
        if (!(displayedGroup instanceof MenuWorkspace workspace && workspace.coversMenu()))
            renderNavigation(g, displayedGroup, mouseX, mouseY, partialTick, interactive);

        if (interactive) {
            if (isMailOpen())
                MailToast.render(g, font, width);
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

    private void renderNavigation(GuiGraphicsExtractor g, MenuElementGroup group, int mouseX, int mouseY,
            float partialTick, boolean interactive) {
        if (!group.isRoot())
            renderWidget(backButton, g, mouseX, mouseY, partialTick, interactive);
        renderWidget(closeButton, g, mouseX, mouseY, partialTick, interactive);
        renderVersionText(g);
    }

    private void renderPage(GuiGraphicsExtractor g, MenuElementGroup group, float opacity, float offset,
            int mouseX, int mouseY, float partialTick, boolean interactive) {
        var previous = GuiAnimationController.pushContent(new YzuiMotion.Frame(opacity, 1f, 0f));
        try {
            if (group instanceof MenuWorkspace workspace) {
                // 过渡预览只创建绘制所需的控件，不注册到当前输入树。
                buttonsFor(group);
                g.pose().pushMatrix();
                try {
                    g.pose().translate(offset, 0f);
                    workspace.render(g, interactive ? mouseX : -10000, interactive ? mouseY : -10000, partialTick, () -> {
                        renderTitle(g, group);
                        if (workspace.coversMenu())
                            renderNavigation(g, group, -1, -1, partialTick, false);
                    });
                } finally {
                    g.pose().popMatrix();
                }
                return;
            }
            renderTitle(g, group);
            var layout = new MenuLayout(width, height);
            g.enableScissor(layout.shellLeft() + 12, 58, width - layout.shellLeft() - 12, layout.contentBottom());
            g.pose().pushMatrix();
            try {
                g.pose().translate(offset, 0f);
                List<AbstractWidget> buttons = buttonsFor(group);
                if (group instanceof YzuiScroll.Area area)
                    area.youzaiworldcore$advanceScroll();
                group.updateButtons(buttons);
                int localMouseX = (int) Math.floor(mouseX - offset);
                for (AbstractWidget button : buttons) {
                    renderWidget(button, g, localMouseX, mouseY, partialTick, interactive);
                }
                group.renderCustomContent(g, width, height, 1f, 0f,
                        interactive ? localMouseX : -1, interactive ? mouseY : -1);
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
            button.extractRenderState(g, interactive ? mouseX : -1, interactive ? mouseY : -1, partialTick);
        } finally {
            if (!interactive)
                button.setFocused(focused);
        }
    }

    private void renderTitle(GuiGraphicsExtractor g, MenuElementGroup group) {
        var layout = new MenuLayout(width, height);
        if (group.isRoot())
            MdiIcon.WORLD.renderCentered(g, layout.backX(), 10, MenuLayout.NAVIGATION_SIZE, MenuLayout.NAVIGATION_SIZE,
                    YzuiTheme.pageAccent());
        String subtitle = group instanceof MoreMenuElements ? adminMenu.statusText() : group.getSubtitleText();
        int titleY = subtitle == null ? 10 + (MenuLayout.NAVIGATION_SIZE - font.lineHeight) / 2 : 16;
        int titleWidth = group instanceof MenuWorkspace workspace ? layout.titleWidth() - workspace.headerControlsWidth()
                : layout.titleWidth();
        YzuiTheme.label(g, font, Component.literal(group.getTitleText()),
                layout.titleX(), titleY, titleWidth, YzuiTheme.text(), false);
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
        g.blit(RenderPipelines.GUI_TEXTURED, VERSION_ICON, x * 2, y * 2 - font.lineHeight / 2,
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
        if (currentGroup instanceof MenuWorkspace workspace)
            return workspace.keyPressed(event, () -> super.keyPressed(event));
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
                if (button instanceof EditBox input && input.active && input.visible && input.isFocused()
                        && input.keyPressed(event))
                    return true;
            }
        }
        return WidgetFocus.moveInGrid(event, currentButtons)
                || WidgetFocus.keyPressed(event, currentButtons) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (targetGroup != null || GuiAnimationController.isExiting(this))
            return true;
        if (hasDialog())
            return currentDialog.charTyped(event);
        currentGroup.updateButtons(buttonsFor(currentGroup));
        for (AbstractWidget button : currentButtons) {
            if (button instanceof EditBox input && input.active && input.visible && input.isFocused()
                    && input.charTyped(event))
                return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (activePage() instanceof MenuWorkspace workspace) {
            if (hasDialog()) {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT)
                    currentDialog.mouseClicked(event.x(), event.y());
                return true;
            }
            var click = workspace.prepareClick(event);
            if (click == null) return true;
            boolean handled = super.mouseClicked(click, isActuallyClick);
            // 原版在回调之后才赋予焦点。此时点击的控件可能已经随翻页被替换。
            if (handled && (hasDialog() || activePage() != workspace || !currentButtons.contains(getFocused()))) {
                clearFocus();
                setDragging(false);
            }
            return handled;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && closeButton.mouseClicked(event, isActuallyClick))
            return true;
        if (GuiAnimationController.isExiting(this) || targetGroup != null)
            return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            if (!hasDialog())
                currentGroup.mouseClicked(event);
            return true;
        }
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
            if (button.active && button.visible && button.mouseClicked(event, isActuallyClick))
                return true;
        }
        return currentGroup.mouseClicked(event);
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
        return currentGroup.mouseScrolled(mouseX, mouseY, scrollY)
                || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // 背景由共用屏幕入口在内容变换之前绘制。
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
