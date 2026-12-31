package top.csituka.youzaiworldcore.client.netmusic;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.util.Map;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.ClientNotice;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiLoadingIndicator;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;

/** 生成网易云扫码登录界面。关闭或取消后，任何迟到的响应都不能写入本机 Cookie。 */
@SuppressWarnings("null")
final class MusicLoginDialog implements ConfirmationDialog.Body {
    private final Minecraft minecraft = Minecraft.getInstance();
    final ConfirmationDialog dialog;
    private static final int MAX_QR_SIZE = 112;
    private final Screen parent;
    private NeteaseMusicApi.QrSession session;
    private BitMatrix qr;
    private Future<?> work;
    private boolean closed;
    private boolean working;
    private boolean finished;
    private int wait;
    private @NonNull String hint = "";

    MusicLoginDialog(Screen parent) {
        this.parent = parent;
        dialog = new ConfirmationDialog("登录网易云音乐", this, "刷新二维码", "取消登录");
    }

    @Override public int height() { return MAX_QR_SIZE + 28; }

    @Override public boolean canConfirm() { return finished && !working && !closed; }

    @Override
    public boolean confirm() {
        session = null;
        qr = null;
        finished = false;
        wait = 0;
        loadQr();
        return false;
    }

    private void loadQr() {
        working = true;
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
                minecraft.execute(() -> requestFailed("无法获取网易云登录二维码"));
            }
        });
    }

    @Override
    public void tick() {
        if (closed || working || finished) return;
        if (session == null) loadQr();
        else if (--wait <= 0) poll();
    }

    private void poll() {
        var pending = session;
        working = true;
        work = NetMusicClient.IO.submit(() -> {
            try {
                int code = NeteaseMusicApi.checkLogin(pending);
                minecraft.execute(() -> checked(code));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (MusicHttp.Failure e) {
                @Nullable String detail = e.getMessage();
                minecraft.execute(() -> requestFailed(detail == null ? "网易云登录查询失败" : detail));
            } catch (Exception e) {
                minecraft.execute(() -> requestFailed("网易云登录查询失败"));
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
                dialog.hide();
            }
            case 800 -> showFailure("二维码已过期，请刷新后重新扫码");
            default -> showFailure("网易云登录未成功，状态 " + code);
        }
    }

    private boolean valid() {
        return !closed && dialog.isVisible() && minecraft.gui.screen() == parent && NetMusicClient.state() != null
                && NetMusicClient.state().listening();
    }

    private void requestFailed(@NonNull String message) {
        if (!valid()) return;
        ClientNotice.MUSIC.show(message);
        showFailure("请刷新二维码后重试");
    }

    private void showFailure(@NonNull String message) {
        if (!valid()) return;
        working = false;
        finished = true;
        qr = null;
        hint = message;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, YzuiDialog layout) {
        int size = Math.min(MAX_QR_SIZE, Math.min(layout.bodyHeight() - 28, layout.innerWidth()));
        int center = layout.left() + layout.innerWidth() / 2;
        int left = center - size / 2, top = layout.bodyY();
        if (qr == null && !finished) {
            YzuiLoadingIndicator.draw(graphics, center, top + layout.bodyHeight() / 2, YzuiTheme.textMuted());
            return;
        }
        if (qr != null && size >= qr.getWidth()) {
            graphics.fill(left, top, left + size, top + size, 0xfff2f3f5);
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
        String message = qr != null && size < qr.getWidth() ? "请放大窗口以显示二维码" : hint;
        YzuiTheme.wrapped(graphics, minecraft.font, Component.literal(message), layout.left(), top + size + 6,
                layout.innerWidth(), 2, finished ? YzuiTheme.warning() : YzuiTheme.textMuted());
    }

    @Override
    public void close() {
        closed = true;
        if (work != null) work.cancel(true);
        qr = null;
        session = null;
    }
}
