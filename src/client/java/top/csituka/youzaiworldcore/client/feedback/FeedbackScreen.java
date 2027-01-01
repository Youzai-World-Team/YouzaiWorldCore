package top.csituka.youzaiworldcore.client.feedback;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.account.OnlineUuidLoginClient;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiPopupScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.config.ModPaths;

/** 断线和菜单共用的反馈流程。草稿只保存在当前界面，明确同意并提交后才发出请求。 */
@SuppressWarnings("null")
public final class FeedbackScreen extends Screen implements YzuiPopupScreen {
    private enum Page { CONSENT, LOGS, FORM, FILES, SENDING, SUCCESS }
    private static final int CHUNK = 6000;
    private final Screen parent;
    private final ConnectionLogs.Snapshot snapshot;
    private final UUID requestId = UUID.randomUUID();
    private final List<Path> files = new ArrayList<>();
    private final String username;
    private final UUID uuid;
    private final boolean online;
    private Page page;
    private Page logParent;
    private Map<String, String> logs = Map.of();
    private boolean loaded;
    private String description = "";
    private Boolean notifyPlayer;
    private String ticket = "";
    private String notice = "";
    private String logName = "";
    private int logPage;
    private int left, top, span, bottom;
    private TransparentButton sendButton;

    private FeedbackScreen(Screen parent, ConnectionLogs.Snapshot snapshot, boolean showLogs) {
        super(Component.translatable("screen.youzaiworldcore.navigation.report"));
        this.parent = parent;
        this.snapshot = snapshot;
        page = showLogs ? Page.LOGS : Page.CONSENT;
        User user = Minecraft.getInstance().getUser();
        username = user.getName();
        online = user.getProfileId() != null && !OnlineUuidLoginClient.isOfflineUser(user);
        var player = Minecraft.getInstance().player;
        uuid = player != null ? player.getUUID()
                : online ? user.getProfileId() : UUIDUtil.createOfflinePlayerUUID(username);
    }

    /** Shift+F 菜单入口。 */
    public static void fromMenu(Screen parent) {
        open(parent, ConnectionLogs.capture(ModPaths.latestLogFile(), ModPaths.clientLogFile(), "", false), false);
    }

    /** 打开断线快照的反馈或日志页。 */
    public static void open(Screen parent, ConnectionLogs.Snapshot snapshot, boolean showLogs) {
        Minecraft client = Minecraft.getInstance();
        var screen = new FeedbackScreen(parent, snapshot, showLogs);
        client.gui.setScreen(screen);
        CompletableFuture.supplyAsync(snapshot::read).whenComplete((files, error) -> client.execute(() -> {
            if (files != null) screen.logs = files;
            screen.loaded = true;
            screen.selectLog(screen.logs.keySet().stream().findFirst().orElse(""));
            if (client.gui.screen() == screen) screen.rebuildWidgets();
        }));
    }

    private void show(Page next) {
        page = next;
        notice = "";
        rebuildWidgets();
    }

    @Override
    protected void init() {
        span = Math.min(430, width - 44);
        left = (width - span) / 2;
        int panel = switch (page) {
            case CONSENT -> 184;
            case SENDING, SUCCESS -> 120;
            case FILES -> 224;
            default -> 322;
        };
        top = Math.max(18, (height - panel) / 2);
        bottom = height - top - 20;
        sendButton = null;
        switch (page) {
            case CONSENT -> {
                String consent = "是否将问题提交给悠哉世界团队分析？\n\n提交时会上传玩家代号、UUID、会话类型、系统、Java、启动器、CPU、GPU、内存、游戏版本、本次连接及最近运行日志和所选附件。\n\n每份日志最多截取 1 MiB，可能包含聊天和服务器地址，请先预览。选择“否”将直接返回。";
                addText(consent, top + 20, bottom - top - 28);
                button(0, bottom, 58, "否", this::onClose);
                button(62, bottom, 82, "预览日志", this::preview);
                primary(span - 102, bottom, 102, "是，填写反馈", () -> show(Page.FORM)).active = loaded;
            }
            case LOGS -> buildLogs();
            case FORM -> buildForm();
            case FILES -> buildFiles();
            case SENDING -> addText("正在收集运行环境、压缩并提交，请稍候…", top + 28, 50);
            case SUCCESS -> {
                addText("反馈已提交，请保留工单号以便后续查询。\n\n" + ticket, top + 20, 58);
                button(0, bottom, 88, "复制工单号", () -> {
                    minecraft.keyboardHandler.setClipboard(ticket);
                    notice = "已复制";
                });
                primary(span - 80, bottom, 80, "完成", this::onClose);
            }
        }
    }

    private void buildForm() {
        MultiLineEditBox input = MultiLineEditBox.builder().setX(left).setY(top + 51)
                .setPlaceholder(Component.literal("请说明发生了什么，以及哪些操作或条件会触发问题…"))
                .setShowDecorations(false).build(font, span, bottom - top - 135, Component.literal("问题描述和复现步骤"));
        input.setCharacterLimit(2000);
        input.setValue(description);
        input.setValueListener(text -> {
            description = text;
            refreshSubmit();
        });
        addRenderableWidget(input);
        button(span - 118, bottom - 80, 118, "选择或管理附件", () -> show(Page.FILES));
        for (int i = 0; i < 2; i++) {
            boolean yes = i == 0;
            boolean selected = notifyPlayer != null && notifyPlayer == yes;
            button(span - 82 + 42 * i, bottom - 56, 40, yes ? "是" : "否", () -> {
                notifyPlayer = yes;
                rebuildWidgets();
            }).setStyle(selected ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TONAL);
        }
        button(0, bottom - 32, span, "上传日志 · " + (logs.isEmpty() ? "无可用文件" : String.join("、", logs.keySet())),
                this::preview).setTooltip(Tooltip.create(Component.literal("点击预览\n" + String.join("\n", logs.keySet()))));
        button(0, bottom, 62, "返回", this::onClose);
        sendButton = primary(span - 88, bottom, 88, "提交反馈", this::submit);
        refreshSubmit();
    }

    private void refreshSubmit() {
        if (sendButton != null) sendButton.active = loaded && notifyPlayer != null && !description.isBlank();
    }

    private void buildFiles() {
        for (int i = 0; i < files.size(); i++) {
            int index = i;
            String name = files.get(i).getFileName().toString();
            button(0, top + 43 + i * 22, span, "移除 · " + name, () -> {
                files.remove(index);
                show(Page.FILES);
            }).setTooltip(Tooltip.create(Component.literal(name)));
        }
        button(0, bottom, 94, "选择文件", () -> FeedbackFilePicker.choose(minecraft, this)).active = files.size() < 5;
        primary(span - 72, bottom, 72, "完成", this::onClose);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (page != Page.FORM && page != Page.FILES) return;
        page = Page.FILES;
        try {
            var next = new ArrayList<>(files);
            next.addAll(paths);
            FeedbackUpload.validate(next);
            files.addAll(paths);
            notice = "";
        } catch (IOException e) {
            notice = e instanceof java.nio.file.FileSystemException ? "无法读取附件，请检查文件权限" : e.getMessage();
        }
        rebuildWidgets();
    }

    void pickerFailed() {
        notice = "无法打开文件选择器，请直接拖入文件";
    }

    private void preview() {
        logParent = page;
        show(Page.LOGS);
    }

    private void selectLog(String name) {
        logName = name;
        logPage = Math.max(0, (logs.getOrDefault(name, "").length() - 1) / CHUNK);
    }

    private void buildLogs() {
        String content = logs.getOrDefault(logName, loaded ? "无可用日志" : "正在读取日志…");
        int pages = (content.length() + CHUNK - 1) / CHUNK;
        int start = CHUNK * logPage;
        int end = Math.min(start + CHUNK, content.length());
        if (start > 0 && Character.isLowSurrogate(content.charAt(start))) start--;
        if (end < content.length() && Character.isLowSurrogate(content.charAt(end))) end--;
        addText(content.substring(start, end), top + 42, bottom - top - 48);
        button(0, top + 16, span, logName.isEmpty() ? "本次日志" : logName + (logs.size() > 1 ? " · 切换文件" : ""), () -> {
            var names = List.copyOf(logs.keySet());
            selectLog(names.get((names.indexOf(logName) + 1) % names.size()));
            rebuildWidgets();
        }).active = logs.size() > 1;
        button(0, bottom, 58, "返回", this::onClose);
        button(span - 122, bottom, 58, "上一页", () -> { logPage--; rebuildWidgets(); }).active = logPage > 0;
        button(span - 60, bottom, 60, "下一页", () -> { logPage++; rebuildWidgets(); }).active = logPage + 1 < pages;
        notice = (logPage + 1) + " / " + pages;
    }

    private void submit() {
        if (page != Page.FORM || !sendButton.active) return;
        List<Path> paths = List.copyOf(files);
        show(Page.SENDING);
        CompletableFuture.supplyAsync(() -> {
            var manifest = new FeedbackUpload.Manifest(1, requestId, username, uuid, online, description, notifyPlayer,
                    snapshot.reason(), FeedbackEnvironment.collect(), List.copyOf(logs.keySet()),
                    paths.stream().map(path -> path.getFileName().toString()).toList());
            return FeedbackUpload.submit(manifest, logs, paths);
        }).whenComplete((result, error) -> minecraft.execute(() -> {
            if (result != null && !result.ticket().isBlank()) {
                ticket = result.ticket();
                show(Page.SUCCESS);
            } else {
                show(Page.FORM);
                notice = result == null ? "提交失败，请稍后重试" : result.error();
            }
        }));
    }

    private TransparentButton button(int x, int y, int w, String label, Runnable action) {
        return addRenderableWidget(new TransparentButton(left + x, y, w, 20, Component.literal(label), action));
    }

    private TransparentButton primary(int x, int y, int w, String label, Runnable action) {
        return button(x, y, w, label, action).setStyle(YzuiTheme.ButtonStyle.FILLED);
    }

    private void addText(String text, int y, int h) {
        addRenderableWidget(new FittingMultiLineTextWidget(left, y, span, h, Component.literal(text), font));
    }

    private void label(GuiGraphicsExtractor g, String text, int y, int maxWidth, int color) {
        YzuiTheme.label(g, font, Component.literal(text), left, y, maxWidth, color, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        YzuiDialog.surface(g, left - 12, top - 11, span + 24, bottom - top + 43);
        String heading = switch (page) {
            case LOGS -> "日志预览";
            case FILES -> "补充附件 · " + files.size() + " / 5";
            case SUCCESS -> "提交成功";
            default -> getTitle().getString();
        };
        label(g, heading, top, span, YzuiTheme.primary());
        if (page == Page.FORM) {
            label(g, "玩家代号  " + username, top + 18, span, YzuiTheme.text());
            label(g, "问题描述与复现步骤  " + description.length() + " / 2000", top + 35, span, YzuiTheme.text());
            label(g, "补充附件（可选） " + files.size() + " / 5", bottom - 74, span - 122, YzuiTheme.text());
            label(g, "用绑定邮箱接收处理进展？", bottom - 50, span - 86, YzuiTheme.text());
        } else if (page == Page.FILES) {
            label(g, "选择或拖入图片、视频或文本，每个最多 10 MB。", top + 18, span, YzuiTheme.text());
            label(g, "PNG / JPG / GIF / WebP · MP4 / MOV / WebM 等 · UTF-8", top + 30, span, YzuiTheme.textMuted());
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        if (page == Page.SUCCESS || page == Page.LOGS) {
            g.text(font, notice, left + (page == Page.SUCCESS ? 96 : 66), bottom + 6, YzuiTheme.textMuted(), false);
        } else if (!notice.isBlank()) {
            label(g, notice, bottom - 11, span, YzuiTheme.error());
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return page != Page.SENDING; }

    @Override
    public void onClose() {
        if (page == Page.SENDING) return;
        if (page == Page.FILES) show(Page.FORM);
        else if (page == Page.FORM) show(Page.CONSENT);
        else if (page == Page.LOGS && logParent != null) show(logParent);
        else minecraft.gui.setScreen(parent);
    }
}
