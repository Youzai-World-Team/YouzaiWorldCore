import javax.swing.*;
import java.awt.*;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;
import top.csituka.youzaiworldcore.startup.StartupEntrypointBridge;
import top.csituka.youzaiworldcore.client.startup.StartupSplashWindow;

/** 在真实 AWT 线程验证启动窗口的下载速度、大小、阶段切换与共享状态。 */
public final class StartupDownloadWindowChecks {
    private static int checks;
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void field(String name, Object value) throws Exception {
        var field = StartupSplashWindow.class.getDeclaredField(name); field.setAccessible(true); field.set(null, value);
    }
    public static void main(String[] args) throws Exception {
        EventQueue.invokeAndWait(() -> {
            try {
                JLabel phase = new JLabel(), loading = new JLabel(), download = new JLabel();
                download.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
                JProgressBar progress = new JProgressBar(0, 100); progress.setPreferredSize(new Dimension(360, 6));
                field("phaseLabel", phase); field("loadingLabel", loading); field("downloadLabel", download); field("progressBar", progress);
                var refresh = StartupSplashWindow.class.getDeclaredMethod("refreshStatusOnEventThread"); refresh.setAccessible(true);
                StartupLoadingStatus.beginPhase("下载模组更新", 1); StartupLoadingStatus.beginStage("下载 skinlayers3d");
                StartupLoadingStatus.setProgress(1, 4); StartupLoadingStatus.setDownloadProgress(4 * 1024 * 1024, 16 * 1024 * 1024, 1024 * 1024);
                refresh.invoke(null);
                check(download.isVisible() && download.getText().contains("1.0 MiB/s"), "下载界面单独显示实时速度");
                check(download.getText().contains("4.0 MiB / 16.0 MiB") && progress.getValue() == 25, "文件大小与进度百分比同时可见");
                check(download.getFontMetrics(download.getFont()).stringWidth(download.getText()) <= 360, "速度与大小在现有窗口宽度内完整显示");
                StartupLoadingStatus.beginPhase("替换模组文件", 1); refresh.invoke(null);
                check(!download.isVisible(), "离开下载阶段隐藏速度行");
                var attach = StartupLoadingStatus.class.getDeclaredMethod("attachBridge", Class.class); attach.setAccessible(true);
                attach.invoke(null, StartupEntrypointBridge.class);
                StartupLoadingStatus.beginPhase("下载模组更新", 1); StartupLoadingStatus.setDownloadProgress(1024, 4096, 2048); refresh.invoke(null);
                check(download.getText().contains("2.0 KiB/s") && download.isVisible(), "下载状态通过共享类加载器桥接到真实窗口");
                StartupLoadingStatus.markFailed("下载连接失败"); refresh.invoke(null);
                check(!download.isVisible(), "失败态不继续显示旧速度");
                attach.invoke(null, new Object[] {null});
            } catch (Exception error) { throw new AssertionError(error); }
        });
        System.out.println("启动下载窗口速度与状态验证通过：" + checks + " 项。");
    }
}
