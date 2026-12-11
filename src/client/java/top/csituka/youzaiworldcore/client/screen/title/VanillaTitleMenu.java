package top.csituka.youzaiworldcore.client.screen.title;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.ClientUpdateCheckerConfig;
import top.csituka.youzaiworldcore.client.screen.ForcedUpdateScreen;
import top.csituka.youzaiworldcore.client.screen.JoinBlockedScreen;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreTestScreen;
import top.csituka.youzaiworldcore.client.update.ClientUpdateState;
import top.csituka.youzaiworldcore.mixin.client.ScreenAccessor;
import top.csituka.youzaiworldcore.update.UpdateResult;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

/**
 * 关闭 YZUI 时的标题页：完全保留原版全景、标志、闪屏语与按钮列，
 * 只在该列下方补上悠哉世界入口（加入服务器 / 测试页 / 更新下载与忽略）。
 */
@SuppressWarnings("null")
public final class VanillaTitleMenu {

    private static final int WIDTH = 200;
    private static final int HEIGHT = 20;
    private static final int STEP = 24;

    private final TitleScreen screen;
    private final Minecraft minecraft;
    private final List<Button> entries = new ArrayList<>();
    private final Button downloadButton;
    private final Button ignoreButton;
    private final int startY;

    public VanillaTitleMenu(TitleScreen screen) {
        this.screen = screen;
        this.minecraft = ((ScreenAccessor) screen).youzaiworldcore$getMinecraft();
        this.startY = youzaiworldcore$belowVanillaButtons(screen) + 4;

        entries.add(youzaiworldcore$add("title.youzaiworldcore.join_server", this::join));
        if (ClientExternalSettings.isDevModeEnabled())
            entries.add(youzaiworldcore$add("title.youzaiworldcore.test_page", this::test));
        downloadButton = youzaiworldcore$add("title.youzaiworldcore.update_download_btn", this::download);
        ignoreButton = youzaiworldcore$add("title.youzaiworldcore.update_ignore_btn", this::ignore);
        downloadButton.setVisible(false);
        ignoreButton.setVisible(false);
        entries.add(downloadButton);
        entries.add(ignoreButton);
        DebugLogger.CLIENT.debug("VanillaTitleMenu", "原版标题页补充模组入口，起始 y={}", startY);
    }

    private Button youzaiworldcore$add(String key, Runnable action) {
        Button button = Button.builder(Component.translatable(key), pressed -> action.run())
                .bounds(screen.width / 2 - WIDTH / 2, startY, WIDTH, HEIGHT)
                .build();
        ScreenAccessor accessor = (ScreenAccessor) screen;
        accessor.youzaiworldcore$getChildren().add(button);
        accessor.youzaiworldcore$getRenderables().add(button);
        accessor.youzaiworldcore$getNarratables().add(button);
        return button;
    }

    /** 取原版按钮列最底部，补充入口在其下方继续排列。 */
    private static int youzaiworldcore$belowVanillaButtons(TitleScreen screen) {
        int bottom = 0;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.isVisible())
                bottom = Math.max(bottom, widget.getY() + widget.getHeight());
        }
        return bottom;
    }

    /** 每帧同步更新入口的可见性与位置，其余绘制完全交还原版标题页。 */
    public void render(GuiGraphicsExtractor g) {
        UpdateResult update = visibleUpdate();
        downloadButton.setVisible(update != null);
        ignoreButton.setVisible(update != null && !update.forcedUpdate());
        downloadButton.active = update != null && update.downloadUrl() != null && !update.downloadUrl().isBlank();
        int y = startY;
        for (Button button : entries) {
            if (!button.isVisible()) continue;
            button.setY(y);
            y += STEP;
        }
    }

    private static UpdateResult visibleUpdate() {
        if (!ClientUpdateCheckerConfig.isShowOnTitleScreen()) return null;
        UpdateResult result = ClientUpdateState.get();
        if (result == null || !result.updateAvailable()) return null;
        if (!result.forcedUpdate() && result.latestVersion() != null
                && result.latestVersion().equals(ClientExternalSettings.getIgnoredUpdateVersion())) return null;
        return result;
    }

    private void join() {
        UpdateResult update = visibleUpdate();
        if (update != null && update.forcedUpdate()) {
            minecraft.gui.setScreen(new ForcedUpdateScreen());
        } else if (JoinBlockedScreen.isBlocked()) {
            DebugLogger.CLIENT.debug("VanillaTitleMenu", "开发版账号命中限制，显示加入限制弹窗");
            minecraft.gui.setScreen(new JoinBlockedScreen());
        } else {
            connect("Youzai World", "play.mcyzw.top");
        }
    }

    private void test() {
        minecraft.gui.setScreen(new YouzaiWorldCoreTestScreen(screen, this::testEnvironment));
    }

    private void testEnvironment() {
        if ("dedicated".equals(ClientExternalSettings.getDebugModeType())) {
            connect("Debug Server", ClientExternalSettings.getDebugServerAddress());
        } else {
            minecraft.gui.setScreen(new SelectWorldScreen(screen));
        }
    }

    private void connect(String name, String address) {
        ConnectScreen.startConnecting(screen, minecraft, ServerAddress.parseString(address),
                new ServerData(name, address, ServerData.Type.OTHER), false, null);
    }

    private void download() {
        UpdateResult result = visibleUpdate();
        if (result == null || result.downloadUrl() == null || result.downloadUrl().isBlank()) return;
        try {
            ConfirmLinkScreen.confirmLinkNow(screen, Util.parseAndValidateUntrustedUri(result.downloadUrl()));
        } catch (URISyntaxException e) {
            DebugLogger.CLIENT.warn("VanillaTitleMenu", "更新下载地址无效，已忽略：{}", result.downloadUrl());
        }
    }

    private void ignore() {
        UpdateResult result = visibleUpdate();
        if (result == null || result.forcedUpdate() || result.latestVersion() == null) return;
        ClientExternalSettings.setIgnoredUpdateVersion(result.latestVersion());
        DebugLogger.CLIENT.debug("VanillaTitleMenu", "已忽略版本更新提示: {}", result.latestVersion());
    }
}
