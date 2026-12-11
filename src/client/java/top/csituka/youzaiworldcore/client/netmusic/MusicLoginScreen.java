package top.csituka.youzaiworldcore.client.netmusic;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.util.Map;
import java.util.concurrent.Future;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 生成网易云扫码登录界面。关闭或取消后，任何迟到的响应都不能写入本机 Cookie。 */
final class MusicLoginScreen extends Screen implements YzuiMenuScreen {
    private static final int MAX_QR_SIZE = 112;
    private final Screen parent;
    private NeteaseMusicApi.QrSession session;
    private BitMatrix qr;
    private Future<?> work;
    private boolean closed;
    private boolean working;
    private boolean finished;
    private int wait;
    private TransparentButton retry;
    private @NonNull String hint = "正在获取登录二维码…";

    MusicLoginScreen(Screen parent) {
        super(Component.literal("登录网易云音乐"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int bottom = panelTop() + panelHeight() - 32;
        retry = addRenderableWidget(new TransparentButton(panelLeft() + 12, bottom, (panelWidth() - 30) / 2, 22,
                Component.literal("刷新二维码"), () -> {
                    session = null;
                    qr = null;
                    finished = false;
                    loadQr();
                }));
        addRenderableWidget(new TransparentButton(panelLeft() + panelWidth() / 2 + 3, bottom,
                (panelWidth() - 30) / 2, 22, Component.literal("取消登录"), this::onClose)
                .setStyle(YzuiTheme.ButtonStyle.TEXT));
        if (!working && session == null && !finished) loadQr();
    }

    private void loadQr() {
        working = true;
        hint = "正在获取登录二维码…";
        work = NetMusicClient.IO.submit(() -> {
            try {
                var next = NeteaseMusicApi.loginKey();
                BitMatrix image = new QRCodeWriter().encode(next.url(), BarcodeFormat.QR_CODE,
                        0, 0, Map.of(EncodeHintType.MARGIN, 4));
                minecraft.execute(() -> {
                    if (!valid()) return;
                    session = next;
                    qr = image;
                    working = false;
                    hint = "请用网易云音乐 App 扫码，并在手机上确认";
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                minecraft.execute(() -> showFailure("无法获取网易云登录二维码"));
            }
        });
    }

    @Override
    public void tick() {
        if (!working && !finished && session != null && --wait <= 0) poll();
    }

    private void poll() {
        working = true;
        work = NetMusicClient.IO.submit(() -> {
            try {
                int code = NeteaseMusicApi.checkLogin(session);
                minecraft.execute(() -> checked(code));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (MusicHttp.Failure e) {
                @Nullable String detail = e.getMessage();
                minecraft.execute(() -> showFailure(detail == null ? "网易云登录查询失败" : detail));
            } catch (Exception e) {
                minecraft.execute(() -> showFailure("网易云登录查询失败"));
            }
        });
    }

    private void checked(int code) {
        if (!valid()) return;
        working = false;
        wait = 40;
        switch (code) {
            case 801 -> hint = "请用网易云音乐 App 扫码，并在手机上确认";
            case 802 -> hint = "已扫码，请在手机上确认登录";
            case 803 -> {
                NetMusicClientConfig.setCookie(session.cookie());
                NetMusicClient.message(minecraft, "网易云音乐登录成功");
                onClose();
            }
            case 800 -> showFailure("二维码已过期，请刷新后重新扫码");
            default -> showFailure("网易云登录未成功，状态 " + code);
        }
    }

    private boolean valid() {
        return !closed && minecraft.gui.screen() == this && NetMusicClient.state() != null
                && NetMusicClient.state().listening();
    }

    private void showFailure(@NonNull String message) {
        if (!valid()) return;
        working = false;
        finished = true;
        qr = null;
        hint = message;
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        int size = qrSize();
        int left = (width - size) / 2;
        int top = panelTop() + 32;
        YzuiMenuPanel.card(graphics, panelLeft(), panelTop(), panelWidth(), panelHeight());
        YzuiTheme.label(graphics, font, title, panelLeft() + 12, panelTop() + 12,
                panelWidth() - 24, YzuiTheme.text(), true);
        graphics.fill(left, top, left + size, top + size, 0xfff2f3f5);
        if (qr != null) {
            int scale = Math.max(1, size / qr.getWidth());
            int margin = (size - scale * qr.getWidth()) / 2;
            for (int row = 0; row < qr.getHeight(); row++) {
                for (int col = 0; col < qr.getWidth();) {
                    int start = col;
                    if (!qr.get(col++, row)) continue;
                    while (col < qr.getWidth() && qr.get(col, row)) col++;
                    int x = left + margin + start * scale;
                    int y = top + margin + row * scale;
                    graphics.fill(x, y, x + (col - start) * scale, y + scale, 0xff000000);
                }
            }
        }
        YzuiTheme.wrapped(graphics, font, Component.literal(hint), panelLeft() + 16, top + size + 10,
                panelWidth() - 32, 2, finished ? YzuiTheme.warning() : YzuiTheme.textMuted());
        retry.active = finished && !working;
        super.extractRenderState(graphics);
    }

    private int qrSize() {
        return Math.clamp(height - 126, 56, MAX_QR_SIZE);
    }

    private int panelWidth() { return Math.min(330, width - 20); }
    private int panelHeight() { return qrSize() + 114; }
    private int panelLeft() { return (width - panelWidth()) / 2; }
    private int panelTop() { return (height - panelHeight()) / 2; }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        cancelWork();
        GuiAnimationController.setScreenImmediately(minecraft.gui, parent);
    }

    @Override
    public void removed() {
        cancelWork();
        super.removed();
    }

    void cancelWork() {
        closed = true;
        if (work != null) work.cancel(true);
    }
}
