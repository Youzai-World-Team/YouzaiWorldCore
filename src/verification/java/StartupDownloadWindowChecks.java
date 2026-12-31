import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;
import top.csituka.youzaiworldcore.startup.StartupEntrypointBridge;
import top.csituka.youzaiworldcore.client.startup.StartupLoadingIndicator;
import top.csituka.youzaiworldcore.client.startup.StartupSplashWindow;
import top.csituka.youzaiworldcore.client.render.LoadingIndicator;
import top.csituka.youzaiworldcore.client.render.LoadingProgress;
import top.csituka.youzaiworldcore.client.render.MdiFont;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.ClientGlobalSettings;
import top.csituka.youzaiworldcore.client.config.UiPreference;
import top.csituka.youzaiworldcore.config.ModPaths;

import java.nio.file.Files;

/** 在真实 AWT 线程验证启动窗口的下载速度、大小、阶段切换与共享状态。 */
public final class StartupDownloadWindowChecks {
    private static int checks;
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void field(String name, Object value) throws Exception {
        var field = StartupSplashWindow.class.getDeclaredField(name); field.setAccessible(true); field.set(null, value);
    }
    /** 启动窗口遵守本机字体偏好，首次启动不抢先创建残缺的全局配置。 */
    private static void checkLoadingFont() throws Exception {
        var read = StartupSplashWindow.class.getDeclaredMethod("createLoadingFont");
        read.setAccessible(true);
        var config = ModPaths.clientSettingsFile();
        var fallback = (Font) read.invoke(null);
        check(Font.SANS_SERIF.equals(fallback.getName()) && !Files.exists(config), "首次启动使用系统字体");
        ClientGlobalSettings.load();
        check(ClientExternalSettings.usesNewLayout() && !ClientExternalSettings.isOppoSansEnabled(),
                "首次初始化默认全新布局，不强制替换字体");
        ClientExternalSettings.completeWelcomeGuide(false, true);
        ClientGlobalSettings.load();
        check(ClientExternalSettings.isWelcomeGuideCompleted() && !ClientExternalSettings.isYzuiEnabled()
                && ClientExternalSettings.isOppoSansEnabled(), "首次导览在原版界面下也可保存 OPPO Sans");
        for (var layout : UiPreference.values()) {
            ClientExternalSettings.setUiPreference(layout);
            for (boolean enabled : new boolean[]{true, false}) {
                ClientExternalSettings.setOppoSansEnabled(enabled);
                ClientGlobalSettings.load();
                check(ClientExternalSettings.getUiPreference() == layout && ClientExternalSettings.isOppoSansEnabled() == enabled,
                        "字体和 UI 偏好分别落盘并重读：" + layout);
                var font = (Font) read.invoke(null);
                check(enabled ? font.getFontName().toLowerCase(java.util.Locale.ROOT).contains("oppo") : fallback.equals(font),
                        "启动窗口遵守游戏内设置：" + layout + " / " + enabled);
            }
        }
        Files.writeString(config, """
                {"core_module":{"yzui_enabled":false}}
                """);
        ClientGlobalSettings.load();
        check(ClientExternalSettings.getUiPreference() == UiPreference.VANILLA_UI && fallback.equals(read.invoke(null)),
                "旧版配置关闭 YZUI 时保留原版 UI 和默认字体");
    }

    /** 检查随包字体实际包含的补充码点，不依赖系统字体回退。 */
    private static void checkIcons() throws Exception {
        var names = new java.util.Properties();
        try (var index = MdiFont.class.getResourceAsStream("/assets/youzaiworldcore/font/mdi.properties");
                var file = MdiFont.class.getResourceAsStream(MdiFont.RESOURCE)) {
            names.load(index);
            var font = Font.createFont(Font.TRUETYPE_FONT, file);
            var codes = new java.util.HashSet<Integer>();
            for (String name : names.stringPropertyNames()) {
                int code = MdiFont.codepoint(name);
                check(codes.add(code) && code == MdiFont.codepoint("mdi-" + name) && font.canDisplay(code), "图标缺失或重复：" + name);
            }
            check(codes.size() == 7447, "MDI 7.4.47 应完整打包");
        }
    }

    /** 形变过冲也不能裁边，扇形网格不得翻转或留下空洞。 */
    private static void checkIndicator() {
        double minArea = Double.MAX_VALUE, maxArea = 0;
        for (int ms = 0; ms <= 4550; ms += 10) {
            var frame = LoadingIndicator.sample(ms * 1_000_000L);
            double area = 0;
            for (int i = 0; i < LoadingIndicator.POINTS; i++) {
                int next = (i + 1) % LoadingIndicator.POINTS;
                float x = frame.x(i), y = frame.y(i);
                float cross = x * frame.y(next) - y * frame.x(next);
                check(cross > 0 && Math.hypot(x, y) * 10.6 < 10, "形变或抗锯齿边越界：" + ms);
                area += cross;
            }
            minArea = Math.min(minArea, area);
            maxArea = Math.max(maxArea, area);
        }
        check(maxArea > minArea * 1.15, "加载图案应有明显形变");
        var indicator = new StartupLoadingIndicator(Color.BLUE);
        indicator.setSize(indicator.getPreferredSize());
        indicator.startAnimation();
        indicator.stopAnimation();
        var pixels = new java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var canvas = pixels.createGraphics();
        try { indicator.paint(canvas); } finally { canvas.dispose(); }
        check(pixels.getRGB(20, 20) == Color.BLUE.getRGB() && pixels.getRGB(0, 20) == 0,
                "停止时应保留实心图案和透明边距");
    }

    /** 用无顶层窗口的真实 Swing 事件验证跨屏拖动、松手和按钮隔离。 */
    private static void checkWindowDrag() throws Exception {
        var target = new JPanel();
        target.setLocation(100, 80);
        var content = new JPanel();
        var label = new JLabel("正在加载");
        label.setToolTipText("状态");
        var button = new JButton();
        content.add(label);
        content.add(button);
        var install = StartupSplashWindow.class.getDeclaredMethod("installWindowDrag", Component.class, Component[].class);
        install.setAccessible(true);
        install.invoke(null, target, new Component[]{content, label});
        for (Component handle : new Component[]{content, label}) {
            target.setLocation(100, 80);
            mouse(handle, MouseEvent.MOUSE_PRESSED, 140, 110, MouseEvent.BUTTON1);
            mouse(handle, MouseEvent.MOUSE_DRAGGED, 250, 195, MouseEvent.NOBUTTON);
            check(target.getLocation().equals(new Point(210, 165)), "拖动应保留按下位置");
            mouse(handle, MouseEvent.MOUSE_DRAGGED, -60, 60, MouseEvent.NOBUTTON);
            check(target.getLocation().equals(new Point(-100, 30)), "连续拖动到负屏幕坐标不应累加偏移");
            mouse(handle, MouseEvent.MOUSE_RELEASED, -60, 60, MouseEvent.BUTTON1);
            mouse(handle, MouseEvent.MOUSE_DRAGGED, 190, 100, MouseEvent.NOBUTTON);
            check(target.getLocation().equals(new Point(-100, 30)), "松开后仍在拖动");
        }
        mouse(button, MouseEvent.MOUSE_PRESSED, 120, 120, MouseEvent.BUTTON1);
        mouse(button, MouseEvent.MOUSE_DRAGGED, 200, 240, MouseEvent.NOBUTTON);
        mouse(button, MouseEvent.MOUSE_RELEASED, 200, 240, MouseEvent.BUTTON1);
        mouse(content, MouseEvent.MOUSE_PRESSED, 120, 120, MouseEvent.BUTTON3);
        mouse(content, MouseEvent.MOUSE_DRAGGED, 200, 240, MouseEvent.NOBUTTON);
        check(target.getLocation().equals(new Point(-100, 30)), "按钮或右键误触拖动");
    }

    private static void mouse(Component source, int type, int x, int y, int button) {
        int mask = type == MouseEvent.MOUSE_DRAGGED ? MouseEvent.BUTTON1_DOWN_MASK : 0;
        source.dispatchEvent(new MouseEvent(source, type, 0, mask, 1, 1, x, y, 1, false, button));
    }

    /** 检查连续曲线的切线、波形和不足一个采样间距的尾段。 */
    private static void checkWave(Class<?> bar) throws Exception {
        var wave = bar.getDeclaredMethod("wavePath", LoadingProgress.Frame.class);
        wave.setAccessible(true);
        for (float progress : new float[]{.012f, .1234f, .5f, .997f, 1}) {
            for (int ms = 0; ms < 1000; ms += 37) {
                var frame = LoadingProgress.frame(progress, 180, true, ms * 1_000_000L);
                var path = (java.awt.geom.Path2D) wave.invoke(null, frame);
                var iterator = path.getPathIterator(null);
                float[] points = new float[6];
                check(iterator.currentSegment(points) == java.awt.geom.PathIterator.SEG_MOVETO
                        && points[0] == 1 && points[1] == 0, "起点圆头居中");
                float x = 1, y = 0, slope = 0;
                for (iterator.next(); !iterator.isDone(); iterator.next()) {
                    check(iterator.currentSegment(points) == java.awt.geom.PathIterator.SEG_CUBICTO,
                            "波浪应使用连续曲线");
                    check(points[4] > x && Math.abs(points[1] - y - slope * (points[0] - x)) < .0001f,
                            "相邻波段的连接点切线连续");
                    float mid = (y + 3 * points[1] + 3 * points[3] + points[5]) / 8;
                    check(Math.abs(mid - frame.wave((x + points[4]) / 2)) < .02f, "曲线与共享波形吻合");
                    x = points[4]; y = points[5];
                    slope = (y - points[3]) / (x - points[2]);
                }
                check(x == frame.end() - 1 && y == 0 && slope == 0, "末段在实际进度处水平收束");
            }
        }
    }

    /** 正常启动时，嵌套初始化只占本模组入口，客户端入口完成时独立窗口必须填满。 */
    private static void checkEntrypoints() {
        StartupLoadingStatus.reset("启动");
        StartupEntrypointBridge.beforeEntrypointType("main", Runnable.class, 3);
        StartupEntrypointBridge.beforeSingleEntrypoint("main", "", "first", "");
        StartupEntrypointBridge.beforeSingleEntrypoint("main", "", "youzaiworldcore", "");
        StartupLoadingStatus.beginPhase(StartupLoadingStatus.COMMON, 2);
        StartupLoadingStatus.beginStage("注册方块");
        StartupLoadingStatus.completeStage();
        StartupEntrypointBridge.beforeEntrypointType("custom", Runnable.class, 2);
        StartupEntrypointBridge.beforeSingleEntrypoint("custom", "", "other", "");
        StartupEntrypointBridge.afterEntrypointType("custom");
        var nested = StartupLoadingStatus.snapshot();
        check(nested.stage().equals("注册方块") && Math.abs(nested.overallRatio() - .325) < .0001,
                "其他入口不应打断当前项目或总进度");
        StartupLoadingStatus.beginStage("注册物品");
        StartupLoadingStatus.completeStage();
        float registered = StartupLoadingStatus.snapshot().overallRatio();
        StartupEntrypointBridge.beforeSingleEntrypoint("main", "", "last", "");
        check(registered == StartupLoadingStatus.snapshot().overallRatio() && registered < .55f, "下一模组入口接续上一个入口");
        StartupEntrypointBridge.afterEntrypointType("main");
        float common = StartupLoadingStatus.snapshot().overallRatio();
        StartupEntrypointBridge.beforeEntrypointType("client", Runnable.class, 2);
        check(common == .55f && common == StartupLoadingStatus.snapshot().overallRatio() && common > registered,
                "客户端入口接续公共入口");
        StartupEntrypointBridge.beforeSingleEntrypoint("client", "", "first", "");
        StartupEntrypointBridge.beforeSingleEntrypoint("client", "", "last", "");
        check(StartupLoadingStatus.snapshot().overallRatio() == .775f, "客户端入口使用剩余进度");
        StartupEntrypointBridge.afterEntrypointType("client");
        check(StartupLoadingStatus.snapshot().overallRatio() == 1f, "客户端入口完成后启动窗满格");
        check(new LoadingProgress().resources(0, false) == 0f, "游戏内首次资源加载独立计量");
    }

    public static void main(String[] args) throws Exception {
        checkLoadingFont();
        checkIcons();
        EventQueue.invokeAndWait(() -> {
            try {
                checkIndicator();
                checkWindowDrag();
                JLabel phase = new JLabel(), loading = new JLabel(), download = new JLabel();
                download.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
                var bar = Class.forName(StartupSplashWindow.class.getPackageName() + ".StartupProgressBar").getDeclaredConstructor();
                bar.setAccessible(true);
                var progress = (JProgressBar) bar.newInstance();
                checkWave(progress.getClass());
                progress.setSize(360, 12);
                field("phaseLabel", phase); field("loadingLabel", loading); field("downloadLabel", download); field("progressBar", progress);
                var refresh = StartupSplashWindow.class.getDeclaredMethod("refreshStatusOnEventThread"); refresh.setAccessible(true);
                StartupLoadingStatus.beginPhase(StartupLoadingStatus.CHECK, 1);
                StartupLoadingStatus.beginStage("检查模组"); StartupLoadingStatus.completeStage(); refresh.invoke(null);
                check(progress.getPercentComplete() == .10, "检查完成只占总进度的前段");
                StartupLoadingStatus.beginPhase(StartupLoadingStatus.DOWNLOAD, 1); StartupLoadingStatus.beginStage("下载 skinlayers3d");
                StartupLoadingStatus.setProgress(1, 4); StartupLoadingStatus.setDownloadProgress(4 * 1024 * 1024, 16 * 1024 * 1024, 1024 * 1024);
                refresh.invoke(null);
                check(download.isVisible() && download.getText().contains("1.0 MiB/s"), "下载界面单独显示实时速度");
                check(download.getText().contains("4.0 MiB / 16.0 MiB") && progress.getPercentComplete() == .30, "文件大小与总进度同步");
                StartupLoadingStatus.setProgress(0, 4); refresh.invoke(null);
                check(progress.getPercentComplete() == .30, "下载重试不应让进度条倒退");
                check(!progress.isStringPainted() && !phase.getText().contains("%"), "启动界面不显示百分比");
                var pixels = new java.awt.image.BufferedImage(360, 12, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                progress.setForeground(Color.BLUE); progress.setBackground(Color.GREEN);
                var canvas = pixels.createGraphics();
                try { progress.paint(canvas); } finally { canvas.dispose(); }
                int end = Math.round((float) progress.getPercentComplete() * pixels.getWidth());
                check(pixels.getRGB(end + 2, 6) == 0 && pixels.getRGB(end + 20, 6) == Color.GREEN.getRGB()
                        && pixels.getRGB(358, 6) == Color.BLUE.getRGB(), "活动段和轨道留出间隔，终点标记可见");
                var controls = Class.forName(StartupSplashWindow.class.getName() + "$WindowControlButton")
                        .getDeclaredConstructor(boolean.class);
                controls.setAccessible(true);
                for (boolean close : new boolean[]{true, false}) {
                    JButton button = (JButton) controls.newInstance(close);
                    button.setSize(30, 24);
                    var icon = new java.awt.image.BufferedImage(30, 24, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    var brush = icon.createGraphics();
                    try { button.paint(brush); } finally { brush.dispose(); }
                    int ink = 0;
                    for (int y = 0; y < 24; y++) for (int x = 0; x < 30; x++) {
                        if ((icon.getRGB(x, y) >>> 24) == 0) continue;
                        ink++;
                        check(x >= 4 && x < 26 && y >= 4 && y < 20, "启动窗口图标超出内边距");
                    }
                    check(ink > 4, "启动窗口图标缺失");
                    button.getModel().setRollover(true);
                    brush = icon.createGraphics();
                    try { button.paint(brush); } finally { brush.dispose(); }
                    check(icon.getRGB(1, 1) == 0 && icon.getRGB(28, 1) == 0
                            && (icon.getRGB(21, 0) >>> 24) == 255, "悬停底色的两侧圆角应与外窗协调");
                }
                JPanel panel = new JPanel();
                panel.setPreferredSize(new Dimension(64, 24));
                field("windowControls", panel);
                var position = StartupSplashWindow.class.getDeclaredMethod("positionWindowControls", int.class);
                position.setAccessible(true);
                for (int width : new int[]{520, 620}) {
                    position.invoke(null, width);
                    check(panel.getY() == 8 && panel.getX() + panel.getWidth() == width - 8, "顶边与右边间距不等");
                }
                field("windowControls", null);
                check(download.getFontMetrics(download.getFont()).stringWidth(download.getText()) <= 360, "速度与大小在现有窗口宽度内完整显示");
                StartupLoadingStatus.beginPhase(StartupLoadingStatus.REPLACE, 1); refresh.invoke(null);
                check(!download.isVisible() && progress.getPercentComplete() == .90, "替换阶段隐藏速度，保留末段进度");
                StartupLoadingStatus.completeStage(); refresh.invoke(null);
                check(progress.getPercentComplete() == 1, "需要重启时替换完成才填满");
                var attach = StartupLoadingStatus.class.getDeclaredMethod("attachBridge", Class.class); attach.setAccessible(true);
                attach.invoke(null, StartupEntrypointBridge.class);
                checkEntrypoints();
                progress.setValue(5500);
                StartupSplashWindow.finishModLoading();
                var full = pixels.createGraphics();
                try { progress.paint(full); } finally { full.dispose(); }
                for (int x = 1; x < 359; x++) check(pixels.getRGB(x, 6) == Color.BLUE.getRGB(), "末帧收平并填满整条轨道");
                progress.setValue(0);
                StartupLoadingStatus.reset("启动");
                StartupLoadingStatus.beginPhase(StartupLoadingStatus.DOWNLOAD, 1);
                StartupLoadingStatus.setProgress(1, 4);
                StartupLoadingStatus.setDownloadProgress(1024, 4096, 2048); refresh.invoke(null);
                check(download.getText().contains("2.0 KiB/s") && download.isVisible(), "下载状态通过共享类加载器桥接到真实窗口");
                StartupLoadingStatus.markFailed("下载连接失败"); refresh.invoke(null);
                StartupSplashWindow.finishModLoading();
                check(!download.isVisible() && progress.getPercentComplete() == .30
                        && StartupLoadingStatus.snapshot().overallRatio() == .30f, "失败后隐藏速度并保留进度");
                attach.invoke(null, new Object[] {null});
            } catch (Exception error) { throw new AssertionError(error); }
        });
        System.out.println("启动下载窗口速度与状态验证通过：" + checks + " 项。");
    }
}
