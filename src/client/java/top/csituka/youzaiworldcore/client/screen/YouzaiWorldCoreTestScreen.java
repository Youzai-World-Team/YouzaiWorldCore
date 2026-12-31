package top.csituka.youzaiworldcore.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 开发者测试入口：本地账户界面预览与原有测试环境分别选择。 */
public final class YouzaiWorldCoreTestScreen extends AccountDialogScreen {
    private final Screen parent;
    private final Runnable openTestEnvironment;

    public YouzaiWorldCoreTestScreen(Screen parent, Runnable openTestEnvironment) {
        super(Component.translatable("title.youzaiworldcore.test_page"));
        this.parent = parent;
        this.openTestEnvironment = openTestEnvironment;
    }

    @Override
    protected void init() {
        dialog = YzuiDialog.fit(width, height, 90);
        int x = dialog.left(), y = dialog.bodyY(), w = dialog.innerWidth();
        addRenderableWidget(new TransparentButton(x, y + 30, w, 26,
                text("login"), () -> openPreview(false)).setLeadingIcon(MdiIcon.ACCOUNT)
                .setTrailingIcon(MdiIcon.CHEVRON_RIGHT));
        addRenderableWidget(new TransparentButton(x, y + 62, w, 26,
                text("register"), () -> openPreview(true)).setLeadingIcon(MdiIcon.REGISTER)
                .setTrailingIcon(MdiIcon.CHEVRON_RIGHT));
        addRenderableWidget(new TransparentButton(dialog.actionX(0), dialog.actionY(), dialog.actionWidth(), YzuiDialog.ACTION_HEIGHT,
                text("environment"), openTestEnvironment).setStyle(YzuiTheme.ButtonStyle.TEXT));
        addRenderableWidget(createCloseButton());
    }

    @SuppressWarnings("null")
    private void openPreview(boolean registration) {
        Minecraft client = Minecraft.getInstance();
        String name = client.player == null ? client.getUser().getName() : client.player.getName().getString();
        DebugLogger.CLIENT.debug("CoreTestScreen", "打开本地账户界面预览：{}", registration ? "注册" : "登入");
        client.setScreenAndShow(registration ? RegisterScreen.preview(name, this) : LoginScreen.preview(name, this));
    }

    @SuppressWarnings("null")
    @Override
    public void extractRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g, int mouseX, int mouseY,
            float tick) {
        dialog.drawForm(g, font, title, text("description"));
        super.extractRenderState(g, mouseX, mouseY, tick);
    }

    @Override
    public void closeMenu() {
        GuiAnimationController.setScreenImmediately(Minecraft.getInstance().gui, parent);
    }

    @Override
    public void onClose() {
        closeMenu();
    }

    @SuppressWarnings("null")
    @Override
    public boolean keyPressed(@SuppressWarnings("null") KeyEvent event) {
        return YzuiMenuScreen.handleEscape(this, event) || super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component text(String suffix) {
        return Component.translatable("screen.youzaiworldcore.test." + suffix);
    }
}
