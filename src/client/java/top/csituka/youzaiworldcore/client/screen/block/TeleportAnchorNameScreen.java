package top.csituka.youzaiworldcore.client.screen.block;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import top.csituka.youzaiworldcore.client.screen.YzuiPopupScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiCloseButton;
import top.csituka.youzaiworldcore.network.TeleportAnchorActivatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * 传送锚点命名界面。
 * <p>
 * 玩家激活锚点时弹出，输入自定义名称后确认激活。
 * 若名称为空则使用默认名称。
 */
@SuppressWarnings("null")
public class TeleportAnchorNameScreen extends Screen implements YzuiPopupScreen {

    private YzuiDialog dialog;

    private final BlockPos anchorPos;
    private final ResourceKey<Level> anchorDim;
    private EditBox nameInput;
    private TransparentButton confirmButton;

    public TeleportAnchorNameScreen(BlockPos anchorPos, ResourceKey<Level> anchorDim) {
        super(Component.translatable("screen.youzaiworldcore.teleport_anchor_name.title"));
        this.anchorPos = anchorPos;
        this.anchorDim = anchorDim;
    }

    @Override
    protected void init() {
        super.init();
        String savedValue = nameInput == null ? "" : nameInput.getValue();

        dialog = YzuiDialog.fit(width, height, 3 * (font.lineHeight + 2) + 26);
        addRenderableWidget(new YzuiCloseButton(dialog.x() + dialog.width() - 28, dialog.y() + 6, 22, 8, this::onClose));

        nameInput = new EditBox(this.font,
                dialog.left(), dialog.actionY() - 34, dialog.innerWidth(), 22,
                Component.translatable("screen.youzaiworldcore.teleport_anchor_name.hint"));
        nameInput.setMaxLength(32);
        nameInput.setValue(savedValue);
        nameInput.setFocused(true);
        addRenderableWidget(nameInput);

        confirmButton = new TransparentButton(
                dialog.actionX(0), dialog.actionY(), dialog.actionWidth(), YzuiDialog.ACTION_HEIGHT,
                Component.translatable("screen.youzaiworldcore.teleport_anchor_name.confirm"),
                this::confirmName);
        confirmButton.setStyle(YzuiTheme.ButtonStyle.FILLED);
        addRenderableWidget(confirmButton);
    }

    private void confirmName() {
        String name = nameInput.getValue().trim();
        if (name.isEmpty()) {
            name = Component.translatable("screen.youzaiworldcore.teleport_anchor_name.default").getString();
        }
        ClientPlayNetworking.send(new TeleportAnchorActivatePayload(anchorPos, anchorDim, name));
        Minecraft.getInstance().setScreenAndShow(null);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        YzuiDialog.surface(guiGraphics, dialog.x(), dialog.y(), dialog.width(), dialog.height());
        YzuiTheme.label(guiGraphics, font, title, dialog.left(), dialog.y() + 12, dialog.innerWidth() - 22, YzuiTheme.text(), false);
        YzuiTheme.wrapped(guiGraphics, font, Component.translatable("screen.youzaiworldcore.teleport_anchor_name.hint"),
                dialog.left(), dialog.bodyY(), dialog.innerWidth(), 3, YzuiTheme.textMuted());
        super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent keyEvent) {
        if (nameInput != null && nameInput.isFocused()) {
            if (keyEvent.key() == InputConstants.KEY_RETURN) { // Enter
                confirmName();
                return true;
            }
            if (nameInput.keyPressed(keyEvent)) {
                return true;
            }
        }
        return super.keyPressed(keyEvent);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent characterEvent) {
        if (nameInput != null && nameInput.isFocused()) {
            if (nameInput.charTyped(characterEvent)) {
                return true;
            }
        }
        return super.charTyped(characterEvent);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mouseButtonEvent, boolean bl) {
        if (nameInput != null) {
            nameInput.setFocused(
                    mouseButtonEvent.x() >= nameInput.getX()
                    && mouseButtonEvent.x() < nameInput.getX() + nameInput.getWidth()
                    && mouseButtonEvent.y() >= nameInput.getY()
                    && mouseButtonEvent.y() < nameInput.getY() + nameInput.getHeight()
            );
        }
        return super.mouseClicked(mouseButtonEvent, bl);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 背景由共用屏幕入口在内容变换之前绘制，避免重复模糊与叠加遮罩。
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
