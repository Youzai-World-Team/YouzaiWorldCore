package top.csituka.youzaiworldcore.client.screen.options;

import com.mojang.blaze3d.Blaze3D;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import top.csituka.youzaiworldcore.client.cosmetic.CosmeticPreviewTextures;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiSettingsPage;
import top.csituka.youzaiworldcore.client.screen.widget.CosmeticPreviewWidget;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** Core 设置中的本地皮肤／披风预览；无需世界、服务器连接或外观上传权限。 */
@SuppressWarnings("null")
public final class CosmeticPreviewScreen extends Screen implements YzuiSettingsPage {
    private static final int NOTICE_HEIGHT = 20;
    private static final int ROWS_HEIGHT = 96;
    private static final int MAX_MODEL_HEIGHT = 320;
    private final Screen parent;
    private SettingsFrame frame;
    private CosmeticPreviewTextures preview;
    private CosmeticPreviewWidget model;
    private TransparentButton cloakButton;
    private boolean showCloak = true;

    /** 从设置中心或独立模组配置进入，返回时保留父页的分类和滚动位置。 */
    public CosmeticPreviewScreen(Screen parent) {
        super(previewText("title"));
        this.parent = parent;
    }

    @Override
    public Screen settingsParent() {
        return parent;
    }

    @Override
    protected void init() {
        if (preview == null) preview = new CosmeticPreviewTextures(fallbackSkin());
        String query = frame == null ? "" : frame.search.getValue();
        double scroll = frame == null ? 0 : frame.content.scrollAmount();
        var folder = action("folder", this::openFolder);
        var reload = action("reload", this::reload).setStyle(YzuiTheme.ButtonStyle.FILLED);
        frame = new SettingsFrame(this, rows(), List.of(folder, reload), this::addRenderableWidget, query, 0, true);

        // 预览固定在列表上方。小窗口允许操作行滚动，搜索和滚动都不会移走模型。
        int available = frame.bodyHeight - NOTICE_HEIGHT;
        int modelHeight = Math.min(MAX_MODEL_HEIGHT, Math.max(available / 2, available - ROWS_HEIGHT));
        int modelWidth = frame.content.getRowWidth();
        int modelX = frame.content.getRowLeft();
        if (model == null) model = new CosmeticPreviewWidget(modelX, frame.bodyY, modelWidth, modelHeight, this::previewSkin);
        else model.setRectangle(modelWidth, modelHeight, modelX, frame.bodyY);
        addRenderableWidget(model);
        frame.content.updateSizeAndPosition(frame.bodyWidth, available - modelHeight, frame.bodyX,
                model.getBottom() + NOTICE_HEIGHT);
        frame.content.setScrollAmount(scroll);
    }

    private List<SettingsList.Row> rows() {
        var skin = SettingsList.Row.controls(previewText("skin"), fileStatus(preview.skinFile(), true),
                action("front", () -> model.face(false)), action("back", () -> model.face(true)));
        cloakButton = action(showCloak ? "hide_cloak" : "show_cloak", () -> {
            showCloak = !showCloak;
            cloakButton.setMessage(previewText(showCloak ? "hide_cloak" : "show_cloak"));
        });
        cloakButton.active = preview.hasCloak();
        var cloak = SettingsList.Row.controls(previewText("cloak"), fileStatus(preview.cloakFile(), false), cloakButton);
        cloak.addSearchTerms(previewText("show_cloak").getString() + " " + previewText("hide_cloak").getString());
        return List.of(skin, cloak);
    }

    private static TransparentButton action(String name, Runnable onPress) {
        return new TransparentButton(0, 0, 120, 24, previewText(name), onPress);
    }

    private void reload() {
        double scroll = frame.content.scrollAmount();
        preview.reload(fallbackSkin());
        frame.content.setRows(rows(), frame.search.getValue());
        frame.content.setScrollAmount(scroll);
    }

    private PlayerSkin fallbackSkin() {
        Minecraft client = Minecraft.getInstance();
        return client.player == null ? DefaultPlayerSkin.get(client.getUser().getProfileId()) : client.player.getSkin();
    }

    private PlayerSkin previewSkin() {
        PlayerSkin skin = preview.skin();
        return showCloak ? skin : PlayerSkin.insecure(skin.body(), null, null, skin.model());
    }

    private void openFolder() {
        ModPaths.ensureDir(CosmeticPreviewTextures.directory());
        Blaze3D.openPath(CosmeticPreviewTextures.directory());
        DebugLogger.CLIENT.debug("CosmeticPreviewScreen", "已打开本地皮肤与披风目录");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        frame.render(g);
        YzuiTheme.label(g, font, previewText("local_notice"), model.getX(),
                model.getBottom() + (NOTICE_HEIGHT - font.lineHeight) / 2, model.getWidth(), YzuiTheme.textMuted(), true);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        if (model.isMouseOver(mouseX, mouseY))
            g.setTooltipForNextFrame(font, model.getMessage(), mouseX, mouseY);
    }

    private Component fileStatus(CosmeticPreviewTextures.FilePreview file, boolean skin) {
        return switch (file.status()) {
            case INVALID -> previewText("invalid", file.fileName()).copy().withColor(YzuiTheme.error());
            case MISSING -> previewText(skin ? "skin_missing" : "cloak_missing");
            case LOADED -> skin ? previewText(preview.skinConflict() ? "skin_conflict"
                    : file.fileName().equals("skin.png") ? "skin_wide" : "skin_slim") : previewText("cloak_loaded");
        };
    }

    private static Component previewText(String suffix, Object... arguments) {
        return Component.translatable("screen.youzaiworldcore.cosmetic_preview." + suffix, arguments);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void removed() {
        if (preview != null) {
            preview.close();
            preview = null;
            model = null;
        }
        super.removed();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && !frame.search.getValue().isEmpty()) {
            frame.search.setValue("");
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
