package top.csituka.youzaiworldcore.client.startup;

import top.csituka.youzaiworldcore.client.render.MdiFont;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.ClientGlobalSettings;
import top.csituka.youzaiworldcore.config.JsonFileStore;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.util.DebugLogger;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JButton;
import javax.swing.JTextArea;
import javax.swing.JScrollPane;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.fabricmc.loader.api.FabricLoader;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.update.required.RequiredModsSettings;
import top.csituka.youzaiworldcore.update.required.RequiredModsUpdater;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import java.awt.AlphaComposite;
import java.awt.AWTError;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;

/**
 * Minecraft 主窗口显示前使用的轻量启动窗口。
 * <p>
 * 窗口默认使用浅绿色圆角无边框样式，左上角显示悠哉世界标志，
 * 左下角显示几何加载动画、当前初始化阶段与模组进度条。启动失败时切换为红色提示样式，
 * 并在中部显示自动换行、可滚动的错误详情。右上角提供最小化与关闭按钮。
 * 窗口使用独立任务栏入口，方便玩家在启动期间点击恢复或切回窗口。
 * Linux 使用不透明窗口与原生圆角裁剪，避免逐像素透明窗口更新元素时闪烁。
 * 所有 Swing 生命周期操作都在 AWT 事件调度线程执行。
 * </p>
 */
public final class StartupSplashWindow {

    private static final int WINDOW_WIDTH = 520;
    private static final int WINDOW_HEIGHT = 300;
    private static final int CORNER_ARC = 32;
    private static final int CONTROL_INSET = 8;
    // Swing 的圆角参数是直径。让关闭按钮右上角与窗口外角同心。
    private static final int CONTROL_ARC = CORNER_ARC - 2 * CONTROL_INSET;
    private static final int LOGO_WIDTH = 320;
    private static final int LOGO_LEFT_MARGIN = 24;
    private static final int LOADING_LEFT_MARGIN = 34;
    private static final int LOADING_BOTTOM_MARGIN = 34;
    private static final int LOADING_TEXT_LEFT_MARGIN = 16;
    /** 状态文字与进度条共用的最大显示宽度（像素）。 */
    private static final int STATUS_TEXT_WIDTH = 360;
    private static final int STATUS_REFRESH_INTERVAL_MILLIS = 16;
    private static final float LOADING_FONT_SIZE = 16.0F;
    private static final float PHASE_FONT_SIZE = 12.0F;
    /** 下载速度行使用更小的字号，避免与当前文件状态争夺视线。 */
    private static final float DOWNLOAD_FONT_SIZE = 11.0F;
    private static final String LOGO_RESOURCE =
            "/assets/youzaiworldcore/textures/gui/startup/logo.png";
    private static final String TASKBAR_ICON_RESOURCE =
            "/assets/youzaiworldcore/jar_icon.png";
    private static final String LOADING_FONT_RESOURCE =
            "/assets/youzaiworldcore/font/opposans_bold.ttf";
    private static final Color BACKGROUND_COLOR = new Color(0xDDF2E1);
    private static final Color TEXT_COLOR = new Color(0x385246);
    private static final Color FAILURE_BACKGROUND_COLOR = new Color(0xF5DDDD);
    private static final Color FAILURE_TEXT_COLOR = new Color(0xA33A3A);
    private static final Color FAILURE_BAR_BACKGROUND_COLOR = new Color(0xDFB8B8);
    private static final String FAILURE_MESSAGE = "启动失败，请查看日志以获取更多信息。";
    private static final AtomicBoolean SHOW_REQUESTED = new AtomicBoolean(false);
    private static final AtomicBoolean CLOSE_REQUESTED = new AtomicBoolean(false);

    private static volatile JFrame window;
    private static volatile JPanel contentPanel;
    private static volatile JPanel windowControls;
    private static volatile JPanel errorPanel;
    private static volatile JTextArea errorArea;
    private static volatile StartupLoadingIndicator loadingIndicator;
    private static volatile JLabel phaseLabel;
    private static volatile JLabel loadingLabel;
    private static volatile JLabel downloadLabel;
    private static volatile JProgressBar progressBar;
    private static volatile Timer statusRefreshTimer;
    /** 终态窗口只能通过关闭按钮退出游戏，避免无窗口的进程常驻。 */
    private static volatile boolean exitOnClose;
    private static volatile int exitCode;
    private static boolean failureStyleApplied;

    private StartupSplashWindow() {}

    /**
     * 同步等待启动窗口完成创建并显示，重复调用不会创建多个窗口。
     */
    public static void show() {
        DebugLogger.CLIENT.entering("StartupSplash", "show");

        boolean firstRequest = SHOW_REQUESTED.compareAndSet(false, true);
        DebugLogger.CLIENT.branch("StartupSplash", "首次请求显示启动窗口", firstRequest);
        if (!firstRequest || CLOSE_REQUESTED.get()) {
            DebugLogger.CLIENT.exiting("StartupSplash", "show", "已显示或已请求关闭");
            return;
        }

        Thread startupThread = Thread.currentThread();
        try {
            if (GraphicsEnvironment.isHeadless()) {
                DebugLogger.CLIENT.debug("StartupSplash", "当前图形环境不支持窗口，已跳过启动窗口");
                DebugLogger.CLIENT.exiting("StartupSplash", "show", "无图形环境");
                return;
            }

            if (EventQueue.isDispatchThread()) {
                createAndShow();
            } else {
                EventQueue.invokeAndWait(StartupSplashWindow::createAndShow);
            }

            if (window != null) {
                startCleanupGuard(startupThread);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            DebugLogger.CLIENT.exception("StartupSplash", "等待启动窗口显示", e);
            close();
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            DebugLogger.CLIENT.exception("StartupSplash", "创建启动窗口", cause);
            close();
        } catch (RuntimeException | AWTError | LinkageError e) {
            // DISPLAY 无效、桌面模块不可用等情况只跳过启动窗口，不影响 Minecraft。
            DebugLogger.CLIENT.exception("StartupSplash", "显示启动窗口", e);
            close();
        }

        DebugLogger.CLIENT.exiting("StartupSplash", "show");
    }

    /** 在游戏窗口创建前提交最后一帧，避免快速启动时最后一次定时刷新晚于窗口切换。 */
    public static void finishModLoading() {
        if (progressBar == null || CLOSE_REQUESTED.get() || exitOnClose) return;
        try {
            if (EventQueue.isDispatchThread()) {
                paintCompletionOnEventThread();
                return;
            }
            var paint = new FutureTask<>(StartupSplashWindow::paintCompletionOnEventThread, null);
            EventQueue.invokeLater(paint);
            // 正常绘制完成即放行。桌面事件线程卡住时也不能阻止游戏窗口创建。
            paint.get(250, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException e) {
            DebugLogger.CLIENT.debug("StartupSplash", "启动窗口末帧绘制超时，继续创建游戏窗口");
        } catch (ExecutionException | RuntimeException | AWTError | LinkageError e) {
            DebugLogger.CLIENT.exception("StartupSplash", "绘制启动窗口末帧", e);
        }
    }

    private static void paintCompletionOnEventThread() {
        JProgressBar bar = progressBar;
        if (bar == null || CLOSE_REQUESTED.get() || exitOnClose || failureStyleApplied) return;
        refreshStatusOnEventThread();
        if (failureStyleApplied) return;
        // 未能安装 Fabric 入口追踪时，图形后端开始初始化同样标志着模组入口已经结束。
        bar.setValue(bar.getMaximum());
        bar.paintImmediately(0, 0, bar.getWidth(), bar.getHeight());
    }

    /** 异步关闭并释放启动窗口，允许从 Minecraft 渲染线程安全调用。 */
    public static void close() {
        DebugLogger.CLIENT.entering("StartupSplash", "close");
        CLOSE_REQUESTED.set(true);

        if (window == null) {
            DebugLogger.CLIENT.exiting("StartupSplash", "close", "窗口尚未创建或已经关闭");
            return;
        }

        try {
            if (EventQueue.isDispatchThread()) {
                disposeOnEventThread();
            } else {
                EventQueue.invokeLater(StartupSplashWindow::disposeOnEventThread);
            }
        } catch (RuntimeException | AWTError | LinkageError e) {
            DebugLogger.CLIENT.exception("StartupSplash", "调度启动窗口关闭", e);
        }

        DebugLogger.CLIENT.exiting("StartupSplash", "close");
    }

    /** 检查在工作线程执行；需要重启或失败时，PreLaunch 线程保持阻塞直到用户退出。 */
    public static void checkRequiredMods() {
        boolean announce = true;
        try {
            RequiredModsSettings settings = RequiredModsSettings.read();
            announce = settings.announce();
            if (!settings.enabled()) return;
            FabricLoader loader = FabricLoader.getInstance();
            String minecraft = loader.getModContainer("minecraft").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("未知");
            FutureTask<Boolean> work = new FutureTask<>(() -> new RequiredModsUpdater(
                    loader.getGameDir().resolve("mods"), ModPaths.serverData("update_module").resolve("required-mods"), settings).run(minecraft));
            Thread worker = new Thread(work, "YouzaiWorldCore-RequiredMods");
            worker.setDaemon(true);
            worker.start();
            if (!work.get()) return;
            StartupLoadingStatus.completeStage();
            StartupLoadingStatus.setStage("模组更新已准备完毕");
            holdStartup("模组更新已准备完毕，点击按钮关闭游戏，关闭后请再次启动游戏。", false);
        } catch (Exception failure) {
            Throwable cause = failure instanceof java.util.concurrent.ExecutionException && failure.getCause() != null ? failure.getCause() : failure;
            String detail = "必需模组检查失败：" + cause.getMessage() + "\n日志：logs/youzaiworldcore-client.log\n更新数据：" + ModPaths.serverData("update_module").resolve("required-mods");
            StartupLoadingStatus.markFailed(detail);
            if (announce) DebugLogger.CLIENT.exception("RequiredMods", "客户端启动更新", cause);
            holdStartup(detail, true);
        }
    }

    /** 终态只提供关闭按钮；不返回到 Fabric 主入口，EDT 与原有刷新定时器继续运行。 */
    private static void holdStartup(String message, boolean failed) {
        if (GraphicsEnvironment.isHeadless()) throw new IllegalStateException(message);
        CountDownLatch neverContinue = new CountDownLatch(1);
        try {
            EventQueue.invokeAndWait(() -> {
                JFrame splash = window;
                if (splash == null) {
                    splash = new JFrame();
                    splash.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
                    splash.setSize(620, 380);
                    splash.setLocationRelativeTo(null);
                    splash.setContentPane(new JPanel(new BorderLayout()));
                    installWindowDrag(splash, splash.getContentPane());
                    window = splash;
                }
                splash.setTitle(failed ? "YouzaiWorldCore 启动失败" : "YouzaiWorldCore 模组更新已准备完毕");
                exitOnClose = true;
                exitCode = failed ? 1 : 0;
                if (loadingIndicator != null) loadingIndicator.stopAnimation();
                if (!failed && progressBar != null) progressBar.setValue(progressBar.getMaximum());
                JPanel result = new JPanel(new BorderLayout(12, 12));
                result.setOpaque(false);
                result.setBorder(BorderFactory.createEmptyBorder(12, 24, 12, 24));
                JTextArea text = new JTextArea(message);
                text.setEditable(false); text.setLineWrap(true); text.setWrapStyleWord(true);
                text.setFont(createLoadingFont().deriveFont(14.0F));
                text.setForeground(failed ? FAILURE_TEXT_COLOR : TEXT_COLOR);
                text.setOpaque(false);
                JScrollPane scroll = new JScrollPane(text);
                scroll.setOpaque(false); scroll.getViewport().setOpaque(false); scroll.setBorder(null);
                result.add(scroll, BorderLayout.CENTER);
                JButton closeButton = new JButton("关闭游戏");
                closeButton.setPreferredSize(new Dimension(132, 28));
                closeButton.addActionListener(event -> System.exit(failed ? 1 : 0));
                // 关闭按钮保持固定宽度并靠左，不横向拉伸占满整行。
                JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
                actions.setOpaque(false);
                actions.add(closeButton);
                result.add(actions, BorderLayout.PAGE_END);
                // 加载阶段的错误详情区由终态正文替换，避免旧组件继续绘制。
                JPanel previousError = errorPanel;
                if (previousError != null && previousError.getParent() != null) {
                    previousError.getParent().remove(previousError);
                }
                errorPanel = null;
                errorArea = null;
                splash.getContentPane().add(result, BorderLayout.CENTER);
                splash.getRootPane().setDefaultButton(closeButton);
                splash.setSize(620, failed ? 460 : 380);
                if (splash.getShape() != null) applyNativeRoundedShape(splash);
                installWindowControls(splash);
                splash.setVisible(true);
                splash.revalidate(); splash.repaint();
                closeButton.requestFocusInWindow();
            });
        } catch (Exception | AWTError failure) { throw new IllegalStateException(message, failure); }
        // 线程中断不能解除启动拦截；只有关闭按钮终止 JVM。
        for (;;) {
            try { neverContinue.await(); }
            catch (InterruptedException ignored) { /* 不继续启动 */ }
        }
    }

    // ===== 窗口创建与清理 =====

    private static void createAndShow() {
        if (CLOSE_REQUESTED.get() || window != null) {
            return;
        }

        boolean usePerPixelTranslucency = !System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT).contains("linux");
        JFrame splash = createTranslucencyAwareWindow(usePerPixelTranslucency);
        StartupLoadingIndicator indicator = null;
        try {
            splash.setTitle("YouzaiWorldCore 启动中");
            splash.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            splash.setResizable(false);
            splash.setFocusableWindowState(true);
            splash.setAutoRequestFocus(false);
            applyTaskbarIcon(splash);

            // Linux 的透明窗口可能直接呈现清空背景到子组件绘制之间的中间帧。
            // 使用默认图形配置与不透明面板，让 Swing 将背景和子组件一起缓冲重绘。
            boolean antialiasedCorners = usePerPixelTranslucency && enableAntialiasedCorners(splash);
            JPanel content;
            if (antialiasedCorners) {
                content = new AntialiasedRoundedPanel();
            } else {
                splash.setBackground(BACKGROUND_COLOR);
                content = new JPanel(new BorderLayout());
                content.setBackground(BACKGROUND_COLOR);
            }

            JLabel logoLabel = createLogoLabel();
            if (logoLabel != null) {
                content.add(logoLabel, BorderLayout.PAGE_START);
            }

            indicator = new StartupLoadingIndicator(TEXT_COLOR);
            indicator.setAlignmentY(Component.CENTER_ALIGNMENT);

            Font loadingFont = createLoadingFont();
            JLabel currentPhaseLabel = new JLabel("启动", SwingConstants.LEFT);
            currentPhaseLabel.setForeground(new Color(0x5E7C6B));
            currentPhaseLabel.setFont(loadingFont.deriveFont(PHASE_FONT_SIZE));
            currentPhaseLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            configureFixedWidthLabel(currentPhaseLabel, STATUS_TEXT_WIDTH);

            JLabel currentLoadingLabel = new JLabel("正在启动 Fabric 模组加载器", SwingConstants.LEFT);
            currentLoadingLabel.setForeground(TEXT_COLOR);
            currentLoadingLabel.setFont(loadingFont);
            currentLoadingLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            configureFixedWidthLabel(currentLoadingLabel, STATUS_TEXT_WIDTH);

            JLabel currentDownloadLabel = new JLabel("", SwingConstants.LEFT);
            currentDownloadLabel.setForeground(new Color(0x5E7C6B));
            currentDownloadLabel.setFont(loadingFont.deriveFont(DOWNLOAD_FONT_SIZE));
            currentDownloadLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            configureFixedWidthLabel(currentDownloadLabel, STATUS_TEXT_WIDTH);
            currentDownloadLabel.setVisible(false);

            JProgressBar currentProgressBar = new StartupProgressBar();
            currentProgressBar.setForeground(TEXT_COLOR);
            currentProgressBar.setBackground(new Color(0xB9D8C2));
            currentProgressBar.setAlignmentX(Component.LEFT_ALIGNMENT);
            currentProgressBar.setPreferredSize(new Dimension(STATUS_TEXT_WIDTH, 12));
            currentProgressBar.setMinimumSize(new Dimension(180, 12));
            currentProgressBar.setMaximumSize(new Dimension(STATUS_TEXT_WIDTH, 12));

            JPanel statusText = new JPanel();
            statusText.setOpaque(false);
            statusText.setLayout(new BoxLayout(statusText, BoxLayout.Y_AXIS));
            statusText.setAlignmentY(Component.CENTER_ALIGNMENT);
            statusText.add(currentPhaseLabel);
            statusText.add(Box.createVerticalStrut(2));
            statusText.add(currentLoadingLabel);
            statusText.add(currentDownloadLabel);
            statusText.add(Box.createVerticalStrut(6));
            statusText.add(currentProgressBar);

            JPanel loadingRow = new JPanel();
            loadingRow.setOpaque(false);
            loadingRow.setLayout(new BoxLayout(loadingRow, BoxLayout.X_AXIS));
            loadingRow.setBorder(BorderFactory.createEmptyBorder(
                    0,
                    LOADING_LEFT_MARGIN,
                    LOADING_BOTTOM_MARGIN,
                    0
            ));
            loadingRow.add(indicator);
            loadingRow.add(Box.createHorizontalStrut(LOADING_TEXT_LEFT_MARGIN));
            loadingRow.add(statusText);
            content.add(loadingRow, BorderLayout.PAGE_END);

            // 居中区域平时留白，启动失败时切换为自动换行且可滚动的错误详情。
            JTextArea currentErrorArea = new JTextArea();
            currentErrorArea.setEditable(false);
            currentErrorArea.setLineWrap(true);
            currentErrorArea.setWrapStyleWord(true);
            currentErrorArea.setOpaque(false);
            currentErrorArea.setFont(loadingFont.deriveFont(13.0F));
            currentErrorArea.setForeground(FAILURE_TEXT_COLOR);
            JScrollPane currentErrorScroll = new JScrollPane(currentErrorArea,
                    JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            currentErrorScroll.setOpaque(false);
            currentErrorScroll.getViewport().setOpaque(false);
            currentErrorScroll.setBorder(null);
            currentErrorScroll.getVerticalScrollBar().setUnitIncrement(12);
            JPanel currentErrorPanel = new JPanel(new BorderLayout());
            currentErrorPanel.setOpaque(false);
            currentErrorPanel.setBorder(BorderFactory.createEmptyBorder(
                    4, LOADING_LEFT_MARGIN, 4, 24));
            currentErrorPanel.add(currentErrorScroll, BorderLayout.CENTER);
            currentErrorPanel.setVisible(false);
            content.add(currentErrorPanel, BorderLayout.CENTER);

            splash.setContentPane(content);
            // 带提示的标签会自己接收鼠标事件，需与底板共享拖动处理。
            installWindowDrag(splash, content, currentLoadingLabel);
            splash.setSize(WINDOW_WIDTH, WINDOW_HEIGHT);
            splash.setLocationRelativeTo(null);
            if (!antialiasedCorners) {
                applyNativeRoundedShape(splash);
            }
            installWindowControls(splash);

            if (CLOSE_REQUESTED.get()) {
                splash.dispose();
                return;
            }

            window = splash;
            contentPanel = content;
            failureStyleApplied = false;
            exitOnClose = false;
            exitCode = 0;
            errorPanel = currentErrorPanel;
            errorArea = currentErrorArea;
            loadingIndicator = indicator;
            phaseLabel = currentPhaseLabel;
            loadingLabel = currentLoadingLabel;
            downloadLabel = currentDownloadLabel;
            progressBar = currentProgressBar;
            splash.setVisible(true);
            indicator.startAnimation();
            startStatusRefreshTimer();
            DebugLogger.CLIENT.debug("StartupSplash", "启动加载窗口已显示（逐像素透明：{}）", antialiasedCorners);

            if (CLOSE_REQUESTED.get()) {
                disposeOnEventThread();
            }
        } catch (RuntimeException | AWTError | LinkageError e) {
            if (indicator != null) {
                indicator.stopAnimation();
            }
            try {
                splash.dispose();
            } catch (RuntimeException | AWTError disposeError) {
                DebugLogger.CLIENT.exception("StartupSplash", "清理创建失败的启动窗口", disposeError);
            } finally {
                if (window == splash) {
                    window = null;
                }
                if (loadingIndicator == indicator) {
                    loadingIndicator = null;
                }
                phaseLabel = null;
                loadingLabel = null;
                downloadLabel = null;
                progressBar = null;
                contentPanel = null;
                windowControls = null;
                errorPanel = null;
                errorArea = null;
            }
            throw e;
        }
    }

    /** 按平台策略选择图形配置；不透明窗口使用默认配置，避免仍落入透明视觉路径。 */
    private static JFrame createTranslucencyAwareWindow(boolean usePerPixelTranslucency) {
        if (usePerPixelTranslucency) {
            try {
                GraphicsDevice device = GraphicsEnvironment
                        .getLocalGraphicsEnvironment()
                        .getDefaultScreenDevice();
                if (device.isWindowTranslucencySupported(
                        GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                    for (GraphicsConfiguration configuration : device.getConfigurations()) {
                        if (configuration.isTranslucencyCapable()) {
                            JFrame splash = new JFrame(configuration);
                            splash.setUndecorated(true);
                            return splash;
                        }
                    }
                }
            } catch (RuntimeException | AWTError e) {
                DebugLogger.CLIENT.exception("StartupSplash", "选择逐像素透明图形配置", e);
            }
        }
        JFrame splash = new JFrame();
        splash.setUndecorated(true);
        return splash;
    }

    private static boolean enableAntialiasedCorners(JFrame splash) {
        try {
            GraphicsConfiguration configuration = splash.getGraphicsConfiguration();
            GraphicsDevice device = configuration.getDevice();
            if (!configuration.isTranslucencyCapable()
                    || !device.isWindowTranslucencySupported(
                            GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                DebugLogger.CLIENT.debug("StartupSplash", "当前窗口系统不支持抗锯齿圆角，已使用原生圆角");
                return false;
            }

            splash.setBackground(new Color(0, 0, 0, 0));
            splash.getRootPane().setOpaque(false);
            splash.getLayeredPane().setOpaque(false);
            DebugLogger.CLIENT.debug("StartupSplash", "启动窗口已启用逐像素透明抗锯齿圆角");
            return true;
        } catch (RuntimeException | AWTError e) {
            DebugLogger.CLIENT.exception("StartupSplash", "启用启动窗口抗锯齿圆角", e);
            return false;
        }
    }

    private static Font createLoadingFont() {
        // 启动窗口先于客户端初始化，只读已有配置，避免提前加载游戏注册表。
        JsonFileStore store = new JsonFileStore(ModPaths.clientSettingsFile());
        store.setDefaultsWriter(() -> store.section(ClientGlobalSettings.CORE_MODULE)
                .set(ClientExternalSettings.OPPO_SANS_KEY, ClientExternalSettings.DEFAULT_OPPO_SANS));
        store.load();
        if (!store.section(ClientGlobalSettings.CORE_MODULE).getBoolean(
                ClientExternalSettings.OPPO_SANS_KEY, ClientExternalSettings.DEFAULT_OPPO_SANS))
            return createFallbackLoadingFont();
        try (InputStream stream = StartupSplashWindow.class.getResourceAsStream(LOADING_FONT_RESOURCE)) {
            if (stream == null) {
                DebugLogger.CLIENT.warn("StartupSplash", "启动窗口字体资源未找到：" + LOADING_FONT_RESOURCE);
                return createFallbackLoadingFont();
            }

            Font loadingFont = Font.createFont(Font.TRUETYPE_FONT, stream).deriveFont(LOADING_FONT_SIZE);
            DebugLogger.CLIENT.debug("StartupSplash", "启动窗口已加载 OPPOSans-Bold 字体");
            return loadingFont;
        } catch (IOException | FontFormatException | RuntimeException e) {
            DebugLogger.CLIENT.exception("StartupSplash", "读取启动窗口字体资源", e);
            return createFallbackLoadingFont();
        }
    }

    private static Font createFallbackLoadingFont() {
        return new Font(Font.SANS_SERIF, Font.BOLD, Math.round(LOADING_FONT_SIZE));
    }

    private static JLabel createLogoLabel() {
        try (InputStream stream = StartupSplashWindow.class.getResourceAsStream(LOGO_RESOURCE)) {
            if (stream == null) {
                DebugLogger.CLIENT.warn("StartupSplash", "启动窗口标志资源未找到：" + LOGO_RESOURCE);
                return null;
            }

            BufferedImage sourceImage = ImageIO.read(stream);
            if (sourceImage == null || sourceImage.getWidth() <= 0 || sourceImage.getHeight() <= 0) {
                DebugLogger.CLIENT.warn("StartupSplash", "启动窗口标志资源无法解码：" + LOGO_RESOURCE);
                return null;
            }

            int logoHeight = Math.max(1, (int) Math.round(
                    LOGO_WIDTH * (double) sourceImage.getHeight() / sourceImage.getWidth()
            ));
            Image scaledImage = sourceImage.getScaledInstance(LOGO_WIDTH, logoHeight, Image.SCALE_SMOOTH);

            JLabel logoLabel = new JLabel(new ImageIcon(scaledImage));
            logoLabel.setHorizontalAlignment(SwingConstants.LEFT);
            logoLabel.setVerticalAlignment(SwingConstants.TOP);
            logoLabel.setBorder(BorderFactory.createEmptyBorder(24, LOGO_LEFT_MARGIN, 0, 0));
            return logoLabel;
        } catch (IOException e) {
            DebugLogger.CLIENT.exception("StartupSplash", "读取启动窗口标志资源", e);
            return null;
        }
    }

    /** 为无边框启动窗口设置 Windows 任务栏图标。 */
    private static void applyTaskbarIcon(JFrame splash) {
        try (InputStream stream = StartupSplashWindow.class.getResourceAsStream(TASKBAR_ICON_RESOURCE)) {
            if (stream == null) {
                DebugLogger.CLIENT.warn("StartupSplash", "启动窗口任务栏图标未找到：" + TASKBAR_ICON_RESOURCE);
                return;
            }

            BufferedImage icon = ImageIO.read(stream);
            if (icon == null) {
                DebugLogger.CLIENT.warn("StartupSplash", "启动窗口任务栏图标无法解码：" + TASKBAR_ICON_RESOURCE);
                return;
            }
            splash.setIconImage(icon);
            DebugLogger.CLIENT.debug("StartupSplash", "启动窗口任务栏图标已设置");
        } catch (IOException | RuntimeException e) {
            DebugLogger.CLIENT.exception("StartupSplash", "读取启动窗口任务栏图标", e);
        }
    }

    private static void applyNativeRoundedShape(JFrame splash) {
        GraphicsDevice device = splash.getGraphicsConfiguration().getDevice();
        if (!device.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)) {
            DebugLogger.CLIENT.debug("StartupSplash", "当前窗口系统不支持圆角窗口，已使用矩形外观");
            return;
        }

        try {
            splash.setShape(new RoundRectangle2D.Double(
                    0,
                    0,
                    splash.getWidth(),
                    splash.getHeight(),
                    CORNER_ARC,
                    CORNER_ARC
            ));
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            DebugLogger.CLIENT.exception("StartupSplash", "设置启动窗口圆角", e);
        }
    }

    /**
     * 使用逐像素透明度绘制带抗锯齿边缘的圆角背景。
     */
    private static final class AntialiasedRoundedPanel extends JPanel {
        @java.io.Serial
        private static final long serialVersionUID = 1L;

        private AntialiasedRoundedPanel() {
            super(new BorderLayout());
            setOpaque(false);
            setBackground(BACKGROUND_COLOR);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D roundedGraphics = (Graphics2D) graphics.create();
            try {
                roundedGraphics.setComposite(AlphaComposite.Clear);
                roundedGraphics.fillRect(0, 0, getWidth(), getHeight());
                roundedGraphics.setComposite(AlphaComposite.SrcOver);
                roundedGraphics.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON
                );
                roundedGraphics.setRenderingHint(
                        RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY
                );
                roundedGraphics.setRenderingHint(
                        RenderingHints.KEY_ALPHA_INTERPOLATION,
                        RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY
                );
                roundedGraphics.setColor(getBackground());
                roundedGraphics.fill(new RoundRectangle2D.Double(
                        0.5,
                        0.5,
                        Math.max(0.0, getWidth() - 1.0),
                        Math.max(0.0, getHeight() - 1.0),
                        CORNER_ARC,
                        CORNER_ARC
                ));
            } finally {
                roundedGraphics.dispose();
            }
        }
    }

    private static void disposeOnEventThread() {
        Timer refreshTimer = statusRefreshTimer;
        statusRefreshTimer = null;
        if (refreshTimer != null) {
            refreshTimer.stop();
        }

        StartupLoadingIndicator indicator = loadingIndicator;
        loadingIndicator = null;
        if (indicator != null) {
            indicator.stopAnimation();
        }

        JFrame splash = window;
        if (splash == null) {
            return;
        }

        try {
            splash.setVisible(false);
        } catch (RuntimeException | AWTError e) {
            DebugLogger.CLIENT.exception("StartupSplash", "隐藏启动窗口", e);
        }

        try {
            // 即使隐藏操作失败也必须继续释放，避免 AWT 窗口阻止进程自然退出。
            splash.dispose();
            DebugLogger.CLIENT.debug("StartupSplash", "启动加载窗口已关闭");
        } catch (RuntimeException | AWTError e) {
            DebugLogger.CLIENT.exception("StartupSplash", "释放启动窗口", e);
        } finally {
            if (indicator != null) {
                indicator.stopAnimation();
            }
            window = null;
            phaseLabel = null;
            loadingLabel = null;
            downloadLabel = null;
            progressBar = null;
            contentPanel = null;
            windowControls = null;
            errorPanel = null;
            errorArea = null;
            failureStyleApplied = false;
        }
    }

    /** 启动 Swing 定时器，将入口点线程发布的状态刷新到窗口。 */
    private static void startStatusRefreshTimer() {
        Timer timer = new Timer(STATUS_REFRESH_INTERVAL_MILLIS, event -> refreshStatusOnEventThread());
        timer.setCoalesce(true);
        timer.setRepeats(true);
        statusRefreshTimer = timer;
        refreshStatusOnEventThread();
        // 首次刷新已进入失败态时不再启动无意义的周期刷新。
        if (!failureStyleApplied) {
            timer.start();
        }
    }

    /** 仅在 AWT 事件线程读取状态并更新组件，避免跨线程操作 Swing。 */
    private static void refreshStatusOnEventThread() {
        JLabel currentPhaseLabel = phaseLabel;
        JLabel currentLoadingLabel = loadingLabel;
        JProgressBar currentProgressBar = progressBar;
        if (currentPhaseLabel == null || currentLoadingLabel == null || currentProgressBar == null) {
            return;
        }

        StartupLoadingStatus.Snapshot snapshot = StartupLoadingStatus.snapshot();
        if (!snapshot.failed() && isFabricErrorWindowVisible()) {
            StartupLoadingStatus.markFailed(FAILURE_MESSAGE);
            snapshot = StartupLoadingStatus.snapshot();
        }
        JLabel currentDownloadLabel = downloadLabel;
        if (currentDownloadLabel != null) {
            currentDownloadLabel.setText(snapshot.downloadStatus());
            currentDownloadLabel.setVisible(!snapshot.failed() && !snapshot.downloadStatus().isEmpty());
        }
        if (snapshot.failed()) {
            applyFailureStyle(currentPhaseLabel, currentLoadingLabel, currentProgressBar);
            showFailureDetail(snapshot.stage());
            currentLoadingLabel.setToolTipText(snapshot.stage());
            return;
        }
        currentLoadingLabel.setToolTipText(snapshot.stage());
        String phaseText = snapshot.stageCount() > 0
                ? snapshot.phase() + "  " + snapshot.stageIndex() + "/" + snapshot.stageCount()
                : snapshot.phase();
        int textWidth = currentProgressBar.getWidth();
        if (textWidth <= 0) {
            textWidth = currentProgressBar.getPreferredSize().width;
        }
        currentPhaseLabel.setText(truncateWithEllipsis(
                phaseText,
                currentPhaseLabel.getFontMetrics(currentPhaseLabel.getFont()),
                textWidth
        ));
        currentLoadingLabel.setText(truncateWithEllipsis(
                snapshot.stage(),
                currentLoadingLabel.getFontMetrics(currentLoadingLabel.getFont()),
                textWidth
        ));
        // 下载重试、嵌套入口切换时沿用已到达的位置，阶段文字仍显示当前任务。
        int value = Math.round(snapshot.overallRatio() * currentProgressBar.getMaximum());
        currentProgressBar.setValue(Math.max(currentProgressBar.getValue(), value));
        // 即使进度暂时不变，波纹仍由现有的状态定时器推进。
        currentProgressBar.repaint();
    }

    /** 检测 Fabric Loader 已经显示的错误窗口，作为字节码回调之外的兜底。 */
    private static boolean isFabricErrorWindowVisible() {
        JFrame splash = window;
        for (Window candidate : Window.getWindows()) {
            if (candidate == splash || !candidate.isVisible()) {
                continue;
            }
            if (candidate instanceof Frame frame) {
                String title = frame.getTitle();
                if (title != null && title.startsWith("Fabric Loader ")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 切换为启动失败样式，并停止继续旋转的加载动画。 */
    private static void applyFailureStyle(
            JLabel currentPhaseLabel,
            JLabel currentLoadingLabel,
            JProgressBar currentProgressBar
    ) {
        if (failureStyleApplied) {
            return;
        }
        failureStyleApplied = true;

        StartupLoadingIndicator indicator = loadingIndicator;
        if (indicator != null) {
            indicator.stopAnimation();
            indicator.setForeground(FAILURE_TEXT_COLOR);
            indicator.repaint();
        }

        JPanel content = contentPanel;
        if (content != null && !FAILURE_BACKGROUND_COLOR.equals(content.getBackground())) {
            content.setBackground(FAILURE_BACKGROUND_COLOR);
            content.repaint();
        }

        JFrame splash = window;
        if (splash != null) {
            splash.setTitle("YouzaiWorldCore 启动失败");
        }

        currentPhaseLabel.setForeground(FAILURE_TEXT_COLOR.darker());
        currentPhaseLabel.setText("启动失败");
        currentLoadingLabel.setForeground(FAILURE_TEXT_COLOR);
        currentLoadingLabel.setText(FAILURE_MESSAGE);
        currentProgressBar.setForeground(FAILURE_TEXT_COLOR);
        currentProgressBar.setBackground(FAILURE_BAR_BACKGROUND_COLOR);
        // 失败后状态不再变化，停止每 16 毫秒的刷新，错误详情由滚动区域静态展示。
        Timer refreshTimer = statusRefreshTimer;
        if (refreshTimer != null) {
            refreshTimer.stop();
        }
        DebugLogger.CLIENT.error("StartupSplash", FAILURE_MESSAGE);
    }

    // ===== 窗口按钮与失败详情 =====

    /** 只在非交互区域开始拖动，按钮和滚动文本仍由 Swing 处理。 */
    private static void installWindowDrag(Component target, Component... handles) {
        var drag = new MouseAdapter() {
            private Point offset;

            @Override
            public void mousePressed(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1) {
                    offset = new Point(event.getXOnScreen() - target.getX(), event.getYOnScreen() - target.getY());
                }
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (offset != null && (event.getModifiersEx() & MouseEvent.BUTTON1_DOWN_MASK) != 0) {
                    target.setLocation(event.getXOnScreen() - offset.x, event.getYOnScreen() - offset.y);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1) offset = null;
            }
        };
        for (Component handle : handles) {
            handle.addMouseListener(drag);
            handle.addMouseMotionListener(drag);
        }
    }

    /** 在无边框窗口右上角安装最小化与关闭按钮。 */
    private static void installWindowControls(JFrame splash) {
        JLayeredPane layers = splash.getRootPane().getLayeredPane();
        JPanel previous = windowControls;
        if (previous != null) {
            layers.remove(previous);
        }
        WindowControlButton minimize = new WindowControlButton(false);
        minimize.addActionListener(event -> splash.setState(Frame.ICONIFIED));
        WindowControlButton close = new WindowControlButton(true);
        close.addActionListener(event -> requestWindowClose());
        JPanel controls = new JPanel();
        controls.setOpaque(false);
        controls.setLayout(new BoxLayout(controls, BoxLayout.X_AXIS));
        controls.add(minimize);
        controls.add(Box.createHorizontalStrut(4));
        controls.add(close);
        controls.setSize(controls.getPreferredSize());
        windowControls = controls;
        layers.add(controls, JLayeredPane.MODAL_LAYER);
        positionWindowControls(splash.getWidth());
    }

    /** 窗口尺寸变化后把按钮保持在右上角。 */
    private static void positionWindowControls(int windowWidth) {
        JPanel controls = windowControls;
        if (controls == null) return;
        Dimension size = controls.getPreferredSize();
        controls.setBounds(Math.max(0, windowWidth - size.width - CONTROL_INSET), CONTROL_INSET,
                size.width, size.height);
    }

    /** 关闭按钮在终态退出游戏；失败且没有其他窗口时也直接退出，加载阶段只关闭启动窗口。 */
    private static void requestWindowClose() {
        if (exitOnClose) {
            System.exit(exitCode);
            return;
        }
        if (StartupLoadingStatus.snapshot().failed() && !hasOtherVisibleWindow()) {
            // 失败后关闭唯一的窗口会留下无法操作的进程，直接以失败码退出。
            System.exit(1);
            return;
        }
        close();
    }

    /** @return 除启动窗口外是否还存在可见窗口 */
    private static boolean hasOtherVisibleWindow() {
        JFrame splash = window;
        for (Window candidate : Window.getWindows()) {
            if (candidate != splash && candidate.isVisible()) {
                return true;
            }
        }
        return false;
    }

    /** 失败时展示完整错误，文本自动换行并可在区域内滚动。 */
    private static void showFailureDetail(String detail) {
        JTextArea area = errorArea;
        JPanel panel = errorPanel;
        if (area == null || panel == null) return;
        String text = detail == null ? "" : detail;
        if (!text.equals(area.getText())) {
            area.setText(text);
            area.setCaretPosition(0);
        }
        if (!panel.isVisible()) {
            panel.setVisible(true);
            panel.revalidate();
            panel.repaint();
        }
    }

    /** 启动前直接加载同一份 MDI 文件，不触发游戏字体或资源管理器初始化。 */
    @SuppressWarnings("serial")
    private static final class WindowControlButton extends JButton {
        private static final Font ICON_FONT = loadIcons();
        private final boolean close;
        private final String glyph;

        private static Font loadIcons() {
            try (var input = MdiFont.class.getResourceAsStream(MdiFont.RESOURCE)) {
                if (input == null) throw new IOException("找不到 MDI 字体");
                return Font.createFont(Font.TRUETYPE_FONT, input);
            } catch (FontFormatException | IOException error) {
                throw new IllegalStateException("无法加载启动窗口图标", error);
            }
        }

        private WindowControlButton(boolean close) {
            this.close = close;
            glyph = Character.toString(MdiFont.codepoint(close ? "close" : "minus"));
            Dimension size = new Dimension(30, 24);
            setPreferredSize(size);
            setMinimumSize(size);
            setMaximumSize(size);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setRolloverEnabled(true);
            setFocusPainted(false);
            setFocusable(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(close ? "关闭窗口" : "最小化窗口");
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                boolean active = getModel().isRollover() || getModel().isPressed();
                if (active) {
                    painter.setColor(close ? new Color(0xE3B4B4) : new Color(0xBFD6C7));
                    painter.fillRoundRect(0, 0, getWidth(), getHeight(), CONTROL_ARC, CONTROL_ARC);
                }
                painter.setColor(close && active ? FAILURE_TEXT_COLOR : TEXT_COLOR);
                painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                float size = MdiFont.sizeFor(getWidth(), getHeight());
                if (size <= 0) return;
                painter.setFont(ICON_FONT.deriveFont(size));
                painter.drawString(glyph, (getWidth() - size) / 2, getHeight() / 2f + size * 3 / 8);
            } finally {
                painter.dispose();
            }
        }
    }

    /** 将状态文字限制在进度条右端以内，超出时保留前缀并追加省略号。 */
    private static String truncateWithEllipsis(String value, FontMetrics metrics, int maxWidth) {
        if (value == null || value.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (metrics.stringWidth(value) <= maxWidth) {
            return value;
        }

        String ellipsis = "…";
        int ellipsisWidth = metrics.stringWidth(ellipsis);
        if (ellipsisWidth > maxWidth) {
            return "";
        }

        int low = 0;
        int high = value.codePointCount(0, value.length());
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            int end = value.offsetByCodePoints(0, middle);
            if (metrics.stringWidth(value.substring(0, end) + ellipsis) <= maxWidth) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return value.substring(0, value.offsetByCodePoints(0, low)) + ellipsis;
    }

    /** 固定状态标签宽度，保证其右边界与进度条对齐。 */
    private static void configureFixedWidthLabel(JLabel label, int width) {
        Dimension preferred = label.getPreferredSize();
        Dimension fixed = new Dimension(width, Math.max(1, preferred.height));
        label.setMinimumSize(fixed);
        label.setPreferredSize(fixed);
        label.setMaximumSize(fixed);
    }

    private static void startCleanupGuard(Thread startupThread) {
        try {
            Thread cleanupGuard = new Thread(() -> {
                try {
                    startupThread.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    DebugLogger.CLIENT.exception("StartupSplash", "等待游戏启动线程结束", e);
                } finally {
                    // 非正常异常可能会让 Fabric 错误窗口以非退出模式停留；此时保留本窗口的失败提示。
                    if (!StartupLoadingStatus.snapshot().failed()) {
                        close();
                    }
                }
            }, "YouzaiWorldCore-StartupSplashGuard");
            cleanupGuard.setDaemon(true);
            cleanupGuard.start();
        } catch (RuntimeException e) {
            DebugLogger.CLIENT.exception("StartupSplash", "创建启动窗口清理守护线程", e);
        }
    }
}
