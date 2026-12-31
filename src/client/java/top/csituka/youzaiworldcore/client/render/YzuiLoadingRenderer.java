package top.csituka.youzaiworldcore.client.render;

import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.util.DebugLogger;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.io.BufferedInputStream;
import java.io.InputStream;

/**
 * 首次启动与资源重载共用的纯色加载界面。仅用几何和原版提前注册的标志纹理，
 * 不访问字体、语言管理器或尚未完成重载的模组纹理。
 */
public final class YzuiLoadingRenderer {
    private static final Identifier SERVER_LOGO_TEXTURE = YzuiBrandLogo.TEXTURE;
    private static boolean soundStarted;

    public record Layout(int x, int y, int width, int height, int logoWidth, int barX, int barY, int barWidth) {
        public static Layout of(int screenWidth, int screenHeight) {
            int width = Math.min(420, screenWidth - 40);
            int height = Math.min(184, screenHeight - 40);
            int x = (screenWidth - width) / 2;
            int y = (screenHeight - height) / 2;
            return new Layout(x, y, width, height, Math.min(276, width - 56),
                    x + 28, y + height - 56, width - 56);
        }
    }

    private YzuiLoadingRenderer() {
    }

    /** 在原版已准备好的背景层绘制，保留其淡入/淡出透明度与绘制顺序。 */
    public static void background(GuiGraphicsExtractor g, float alpha) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), YzuiTheme.alpha(YzuiTheme.palette().background(), alpha));
    }

    /** 每次资源加载使用自己的进度状态，避免短时间内连续重载时继承上一次的弹簧速度。 */
    public static void render(GuiGraphicsExtractor g, LoadingProgress animation, float progress, float alpha) {
        if (alpha <= 0f)
            return;
        Layout l = Layout.of(g.guiWidth(), g.guiHeight());
        if (!soundStarted) {
            soundStarted = true;
            playLoadingSound();
        }
        renderBrand(g, g.guiWidth() / 2, l, alpha);
        var frame = animation.sample(progress, l.barWidth(), !GuiAnimationController.prefersStaticVisuals(), System.nanoTime());
        YzuiProgressBar.draw(g, l.barX(), l.barY() + 3, l.barWidth(), frame, alpha);
    }

    @SuppressWarnings("null")
    private static void renderBrand(GuiGraphicsExtractor g, int center, Layout layout, float alpha) {
        int serverWidth = layout.logoWidth();
        int serverHeight = YzuiBrandLogo.heightForWidth(serverWidth);
        int serverX = center - serverWidth / 2;
        int serverY = layout.y() + 42;
        g.blit(RenderPipelines.GUI_TEXTURED, SERVER_LOGO_TEXTURE, serverX, serverY,
                YzuiBrandLogo.CONTENT_X, YzuiBrandLogo.CONTENT_Y,
                serverWidth, serverHeight, YzuiBrandLogo.CONTENT_WIDTH,
                YzuiBrandLogo.CONTENT_HEIGHT, YzuiBrandLogo.TEXTURE_WIDTH,
                YzuiBrandLogo.TEXTURE_HEIGHT,
                YzuiTheme.alpha(0xFFFFFFFF, alpha));
    }

    private static void playLoadingSound() {
        Thread soundThread = new Thread(() -> {
            try (InputStream stream = YzuiLoadingRenderer.class.getResourceAsStream(
                    "/assets/youzaiworldcore/sounds/loading_logo.wav")) {
                if (stream == null)
                    return;
                try (BufferedInputStream buffered = new BufferedInputStream(stream);
                        AudioInputStream audio = AudioSystem.getAudioInputStream(buffered)) {
                    Clip clip = AudioSystem.getClip();
                    clip.open(audio);
                    clip.start();
                }
            } catch (Exception exception) {
                DebugLogger.CLIENT.debug("YzuiLoading", "加载动画音效不可用: {}", exception.getClass().getSimpleName());
            }
        }, "YouzaiWorldCore-LoadingSound");
        soundThread.setDaemon(true);
        soundThread.start();
    }
}
