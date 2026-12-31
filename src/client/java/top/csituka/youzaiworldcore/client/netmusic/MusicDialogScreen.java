package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;

/** 游戏内没有音乐菜单时承载公共扫码或邀请弹窗。 */
@SuppressWarnings("null")
final class MusicDialogScreen extends Screen implements YzuiMenuScreen {
    private final Screen parent;
    private final ConfirmationDialog dialog;

    MusicDialogScreen(Screen parent) {
        super(Component.literal("登录网易云音乐"));
        this.parent = parent;
        dialog = new MusicLoginDialog(this).dialog;
    }

    MusicDialogScreen(ConfirmationDialog invitation) {
        super(Component.literal("音乐房间邀请"));
        parent = null;
        dialog = invitation;
    }

    @Override
    protected void init() {
        dialog.init(width, height);
        if (!dialog.isVisible()) dialog.show();
    }

    @Override
    public void tick() {
        if (!dialog.isVisible()) GuiAnimationController.setScreenImmediately(minecraft.gui, parent);
        else dialog.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        dialog.render(g, width, height);
        dialog.renderButtons(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) dialog.mouseClicked(event.x(), event.y());
        return true;
    }

    @Override public boolean keyPressed(KeyEvent key) { return dialog.keyPressed(key); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { dialog.hide(); }

    @Override
    public void removed() {
        dialog.hide();
        super.removed();
    }
}
