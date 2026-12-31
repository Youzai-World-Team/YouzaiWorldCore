package top.csituka.youzaiworldcore.update.required;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.Version;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.zip.ZipFile;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.update.required.DeferredModUpdater.Entry;
import top.csituka.youzaiworldcore.update.required.DeferredModUpdater.Plan;

/** 客户端启动关键链路：检查、下载、原地替换与退出后落地补偿；不在 AWT 线程执行。 */
public final class RequiredModsUpdater {
    private static final String MODULE = "RequiredMods";
    private static final String CORE_ID = "youzaiworldcore";
    private final Path mods;
    private final Path data;
    private final RequiredModsSettings settings;
    private final Transport http;
    private final Map<String, String> hashCache = new HashMap<>();
    private String minecraftHint = "";
    private Plan previousPlan;

    /** 公开传输边界，便于离线验证启动关键链路。 */
    interface Transport {
        JsonObject json(String path) throws Exception;

        void download(URI uri, Path target, long size, java.util.function.LongConsumer progress) throws Exception;
    }

    private record Required(String id, String version, String algorithm, String hash) {
    }

    private record Local(Path file, String id, String version) {
    }

    /** 更新成功表示需要关闭并重启；无需更新时返回 false。 */
    public RequiredModsUpdater(Path mods, Path data, RequiredModsSettings settings) {
        this(mods, data, settings, new RequiredModsHttp(settings));
    }

    RequiredModsUpdater(Path mods, Path data, RequiredModsSettings settings, Transport transport) {
        this.mods = mods.toAbsolutePath().normalize();
        this.data = data.toAbsolutePath().normalize();
        this.settings = settings;
        this.http = transport;
    }

    /** 持有实例锁，防止外部更新器与另一启动进程同时写 mods。 */
    public boolean run(String minecraftVersion) throws Exception {
        Files.createDirectories(mods);
        Files.createDirectories(data);
        if (Files.isSymbolicLink(mods) || Files.isSymbolicLink(data))
            throw new IOException("mods 或更新数据目录不能是符号链接");
        waitForPreviousUpdater();
        Path lockPath = data.resolve("update.lock");
        if (Files.isSymbolicLink(lockPath))
            throw new IOException("更新锁不能是符号链接");
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            FileLock lock = channel.tryLock();
            if (lock == null)
                throw new IOException("另一个更新进程正在处理此实例：" + data);
            try (lock) {
                reconcile();
                return checkAndUpdate(minecraftVersion);
            }
        }
    }

    private boolean checkAndUpdate(String minecraftVersion) throws Exception {
        phase(StartupLoadingStatus.CHECK);
        StartupLoadingStatus.setStage("请求必需模组清单");
        JsonObject response = http.json("/api/mods/required");
        String revision = string(response, "revision");
        String requiredMinecraft = string(response, "minecraft");
        if (!requiredMinecraft.equals(minecraftVersion)) {
            minecraftHint = "（Minecraft " + minecraftVersion + "，清单要求 " + requiredMinecraft + "）";
            log("Minecraft 版本不一致：本地 {}，清单 {}，仍继续检查", minecraftVersion, requiredMinecraft);
        }
        JsonArray remote = response.getAsJsonArray("mods");
        if (remote == null || remote.size() > 1000)
            throw new IOException("必需模组清单格式非法");
        List<Required> required = new ArrayList<>();
        HashSet<String> ids = new HashSet<>();
        for (JsonElement element : remote) {
            JsonObject item = element.getAsJsonObject();
            String id = string(item, "name");
            if (CORE_ID.equals(id))
                continue;
            if (!id.matches("[a-z][a-z0-9_-]{1,63}") || !ids.add(id))
                throw new IOException("清单包含非法或重复 Fabric id");
            String version = string(item, "version"), hash = string(item, "hash");
            String algorithm = item.has("hashAlgorithm") ? string(item, "hashAlgorithm")
                    : hash.length() == 128 ? "sha512" : "sha1";
            DeferredModUpdater.validateHash(algorithm, hash);
            Version.parse(version);
            required.add(new Required(id, version, algorithm, hash));
        }
        StartupLoadingStatus.setStage("扫描本地 mods" + minecraftHint);
        Map<String, List<Local>> local = scan();
        List<Required> repairs = new ArrayList<>();
        for (int i = 0; i < required.size(); i++) {
            Required mod = required.get(i);
            StartupLoadingStatus.setStage("检查 " + mod.id() + minecraftHint);
            List<Local> installed = local.getOrDefault(mod.id(), List.of());
            boolean acceptable = installed.size() == 1 && acceptable(installed.getFirst(), mod, revision);
            if (!acceptable) {
                repairs.add(mod);
                log("不达标 {}：{}", mod.id(), installed.isEmpty() ? "未安装" : installed.size() > 1 ? "重复模组" : "版本不符或整包哈希异常");
            }
            StartupLoadingStatus.setProgress(i + 1, required.size());
        }
        StartupLoadingStatus.completeStage();
        if (repairs.isEmpty()) {
            if (previousPlan != null) {
                try {
                    DeferredModUpdater.cleanupOldFiles(previousPlan);
                } catch (IOException failure) {
                    log("旧会话备份保留供人工恢复：{}", failure.getMessage());
                }
            }
            Files.deleteIfExists(data.resolve("active.properties"));
            log("必需模组检查通过，共 {} 项", required.size());
            return false;
        }
        Path staging = data.resolve("session-" + UUID.randomUUID());
        Files.createDirectory(staging);
        try {
            phase(StartupLoadingStatus.DOWNLOAD);
            List<Entry> entries = download(repairs, local, staging, revision);
            Plan plan = new Plan(mods, staging, ProcessHandle.current().pid(),
                    ProcessHandle.current().info().startInstant().orElseThrow().toString(), settings.announce(),
                    entries);
            DeferredModUpdater.writePlan(plan);
            Properties active = new Properties();
            active.setProperty("session", staging.getFileName().toString());
            DeferredModUpdater.writeProperties(data.resolve("active.properties"), active);
            phase(StartupLoadingStatus.REPLACE);
            boolean deferred = false;
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                StartupLoadingStatus.setStage((deferred ? "准备退出后落地 " : "替换 ") + entry.id() + minecraftHint);
                if (!deferred) {
                    try {
                        DeferredModUpdater.apply(plan, entry);
                    } catch (IOException error) {
                        if (!fileInUse(error))
                            throw error;
                        deferred = true;
                        log("文件占用，启用退出后落地：{}；暂存区 {}", entry.id(), staging);
                    }
                }
                // 最后一步留给清理、记录结果或启动退出后更新器；成功后才填满进度条。
                StartupLoadingStatus.setProgress(i + 1, entries.size() + 1);
            }
            if (!deferred) {
                try {
                    DeferredModUpdater.cleanupOldFiles(plan);
                } catch (IOException error) {
                    if (!fileInUse(error))
                        throw error;
                    deferred = true;
                }
            }
            if (deferred)
                launchUpdater(plan);
            else
                DeferredModUpdater.writeResult(plan, true, "原地替换成功");
            StartupLoadingStatus.completeStage();
            log("模组更新已准备完毕（{}），暂存区 {}", deferred ? "退出后落地" : "原地替换", staging);
            return true;
        } catch (Exception failure) {
            throw new IOException("模组更新失败：" + failureMessage(failure) + "；暂存区：" + staging + "；保留 .old 供人工恢复", failure);
        }
    }

    private Map<String, List<Local>> scan() throws IOException {
        Map<String, List<Local>> result = new HashMap<>();
        try (var files = Files.list(mods)) {
            for (Path file : files
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).toList()) {
                if (Files.isSymbolicLink(file))
                    throw new IOException("mods 内 jar 不能是符号链接：" + file);
                try {
                    Local local = metadata(file);
                    if (local != null && !CORE_ID.equals(local.id()))
                        result.computeIfAbsent(local.id(), ignored -> new ArrayList<>()).add(local);
                } catch (Exception failure) {
                    log("无法读取 jar 元数据 {}：{}", file, failure.getMessage());
                }
            }
        }
        return result;
    }

    private static Local metadata(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            var entry = zip.getEntry("fabric.mod.json");
            if (entry == null)
                return null;
            if (entry.getSize() > 1024 * 1024)
                throw new IOException("Fabric 元数据过大");
            try (InputStream input = zip.getInputStream(entry)) {
                byte[] bytes = input.readNBytes(1024 * 1024 + 1);
                if (bytes.length > 1024 * 1024)
                    throw new IOException("Fabric 元数据过大");
                JsonObject json = JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
                return new Local(file, string(json, "id"), string(json, "version"));
            }
        }
    }

    private boolean acceptable(Local local, Required required, String revision) throws Exception {
        int comparison;
        try {
            comparison = Version.parse(local.version()).compareTo(Version.parse(required.version()));
        } catch (Exception invalid) {
            return false;
        }
        if (comparison < 0)
            return false;
        if (comparison == 0)
            return hash(local.file(), required.algorithm()).equals(required.hash());
        JsonObject verified = http
                .json("/api/mods/verify?revision=" + encode(revision) + "&name=" + encode(required.id())
                        + "&version=" + encode(local.version()) + "&hash=" + hash(local.file(), "sha512"));
        if (!verified.has("verified") || !verified.get("verified").isJsonPrimitive()
                || !verified.getAsJsonPrimitive("verified").isBoolean())
            throw new IOException("平台校验响应非法");
        return verified.get("verified").getAsBoolean();
    }

    private List<Entry> download(List<Required> repairs, Map<String, List<Local>> local, Path staging, String revision)
            throws Exception {
        List<Entry> entries = new ArrayList<>();
        HashSet<String> filenames = new HashSet<>();
        // 逐项请求避免清单过大超出 URL 长度限制，也能逐项更新进度。
        for (int i = 0; i < repairs.size(); i++) {
            Required required = repairs.get(i);
            JsonObject response = http
                    .json("/api/mods/downloads?revision=" + encode(revision) + "&names=" + encode(required.id()));
            if (!revision.equals(string(response, "revision")))
                throw new IOException("检查与下载清单版本不一致");
            JsonArray downloads = response.getAsJsonArray("mods");
            if (downloads == null || downloads.size() != 1)
                throw new IOException("更新文件响应非法");
            JsonObject item = downloads.get(0).getAsJsonObject();
            if (!required.id().equals(string(item, "name")))
                throw new IOException("下载模组 id 不符");
            String filename = string(item, "filename");
            Path target = DeferredModUpdater.safeChild(mods, filename);
            if (!filenames.add(filename.toLowerCase(Locale.ROOT)))
                throw new IOException("目标 jar 文件名冲突");
            if (Files.exists(target)) {
                Local owner = metadata(target);
                if (owner != null && !owner.id().equals(required.id()))
                    throw new IOException("目标文件属于其他模组，拒绝覆盖：" + target);
            }
            long size = item.get("fileSize").getAsLong();
            URI uri = URI.create(string(item, "url"));
            RequiredModsHttp.validateDownload(uri);
            String urlFilename = URLDecoder.decode(
                    uri.getRawPath().substring(uri.getRawPath().lastIndexOf('/') + 1).replace("+", "%2B"),
                    java.nio.charset.StandardCharsets.UTF_8);
            if (!filename.equals(urlFilename))
                throw new IOException("下载文件名与目标文件名不一致");
            Path source = DeferredModUpdater.safeChild(staging, required.id() + ".jar");
            int fileIndex = i;
            List<URI> urls = new ArrayList<>(); urls.add(uri);
            JsonArray alternatives = item.getAsJsonArray("urls");
            if (alternatives != null) {
                if (alternatives.size() > 10) throw new IOException("备用下载地址数量超过上限");
                for (JsonElement value : alternatives) {
                    URI alternative = URI.create(value.getAsString());
                    RequiredModsHttp.validateDownload(alternative);
                    if (!urls.contains(alternative)) urls.add(alternative);
                }
            }
            for (int attempt = 0; attempt < 3; attempt++) {
                URI download = urls.get(attempt % urls.size());
                Path partial = DeferredModUpdater.safeChild(staging, required.id() + ".attempt-" + (attempt + 1) + ".jar");
                StartupLoadingStatus.setStage("下载 " + required.id() + minecraftHint);
                log("开始下载 {}：{} 字节，来源 {}，第 {}/3 次", required.id(), size, download, attempt + 1);
                try {
                    http.download(download, partial, size, bytes -> StartupLoadingStatus.setProgress(
                            fileIndex * 1000 + (int) Math.min(1000, bytes * 1000 / size), repairs.size() * 1000));
                    Files.move(partial, source);
                    break;
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt(); throw interrupted;
                } catch (Exception failure) {
                    log("下载 {} 失败（第 {}/3 次）：{}", required.id(), attempt + 1, failureMessage(failure));
                    // 独立尝试文件避免取消尚未完全释放的句柄影响下一次下载。
                    if (attempt == 2) throw new IOException("下载 " + required.id() + " 连续 3 次失败：" + failureMessage(failure), failure);
                    Thread.sleep(500L * (attempt + 1));
                }
            }
            if (!DeferredModUpdater.hash(source, required.algorithm()).equals(required.hash()))
                throw new IOException("下载后整包哈希不符：" + required.id());
            Local actual = metadata(source);
            if (actual == null || !actual.id().equals(required.id()) || !actual.version().equals(required.version()))
                throw new IOException("下载 jar 的 Fabric id/版本与清单不符");
            java.util.LinkedHashSet<String> old = new java.util.LinkedHashSet<>(
                    local.getOrDefault(required.id(), List.of()).stream()
                            .map(mod -> mod.file().getFileName().toString()).toList());
            if (previousPlan != null)
                for (Entry prior : previousPlan.entries())
                    if (prior.id().equals(required.id())) {
                        old.addAll(prior.oldFiles());
                        old.add(prior.filename());
                    }
            entries.add(new Entry(required.id(), filename, source.getFileName().toString(), required.algorithm(),
                    required.hash(), List.copyOf(old)));
            StartupLoadingStatus.setProgress(i + 1, repairs.size());
            log("已下载并校验 {}", required.id());
        }
        StartupLoadingStatus.completeStage();
        return List.copyOf(entries);
    }

    @SuppressWarnings("null")
    private String hash(Path file, String algorithm) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
        String key = file + ":" + algorithm + ":" + attributes.size() + ":" + attributes.lastModifiedTime() + ":"
                + attributes.fileKey();
        String cached = hashCache.get(key);
        if (cached == null) {
            cached = DeferredModUpdater.hash(file, algorithm);
            hashCache.put(key, cached);
        }
        return cached;
    }

    private void phase(String name) {
        StartupLoadingStatus.beginPhase(name, 1);
        StartupLoadingStatus.beginStage(name);
        log("开始阶段：{}", name);
    }

    /** 只把明确的共享/占用错误降级；无写权限和其他 I/O 错误保留失败态。 */
    public static boolean fileInUse(IOException failure) {
        if (!(failure instanceof FileSystemException error))
            return false;
        String reason = error.getReason();
        if (reason == null)
            return false;
        String lower = reason.toLowerCase(Locale.ROOT);
        return lower.contains("being used") || lower.contains("used by another process")
                || lower.contains("sharing violation")
                || lower.contains("resource busy") || lower.contains("text file busy") || lower.contains("另一个程序")
                || lower.contains("另一进程") || lower.contains("正由") || lower.contains("共享冲突");
    }

    private void launchUpdater(Plan plan) throws Exception {
        Path runtime = plan.staging().resolve("updater-classes");
        for (String suffix : List.of("", "$Entry", "$Plan")) {
            String resource = DeferredModUpdater.class.getName().replace('.', '/') + suffix + ".class";
            Path destination = runtime.resolve(resource);
            Files.createDirectories(destination.getParent());
            try (InputStream input = DeferredModUpdater.class.getClassLoader().getResourceAsStream(resource)) {
                if (input == null)
                    throw new IOException("独立更新器类文件缺失：" + resource);
                Files.copy(input, destination);
            }
        }
        Path javaExecutable = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java");
        Process updater = new ProcessBuilder(javaExecutable.toString(), "-cp", runtime.toString(),
                DeferredModUpdater.class.getName(), plan.staging().toString())
                .redirectErrorStream(true).redirectOutput(plan.staging().resolve("process.log").toFile()).start();
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(settings.timeoutSeconds());
        while (System.nanoTime() < deadline && updater.isAlive()) {
            Path ready = plan.staging().resolve("ready.properties");
            if (Files.isRegularFile(ready)) {
                Properties values = DeferredModUpdater.readProperties(ready);
                if (Long.parseLong(values.getProperty("pid")) != updater.pid())
                    throw new IOException("外部更新器握手 PID 不符");
                log("外部更新器启动成功，PID {}，暂存区 {}", updater.pid(), plan.staging());
                return;
            }
            Thread.sleep(50);
        }
        updater.destroy();
        throw new IOException("外部更新器未能启动或握手超时；查看 " + plan.staging().resolve("process.log"));
    }

    private Path activeSession() throws IOException {
        Path active = data.resolve("active.properties");
        if (!Files.exists(active))
            return null;
        String name = DeferredModUpdater.readProperties(active).getProperty("session");
        if (name == null || !name.matches("session-[a-f0-9-]{36}"))
            throw new IOException("更新会话标记非法：" + active);
        Path session = data.resolve(name);
        if (Files.isSymbolicLink(session))
            throw new IOException("暂存区不能是符号链接");
        return session;
    }

    private void waitForPreviousUpdater() throws Exception {
        Path session = activeSession();
        if (session == null)
            return;
        Path ready = session.resolve("ready.properties");
        if (!Files.isRegularFile(ready))
            return;
        Properties values = DeferredModUpdater.readProperties(ready);
        long pid = Long.parseLong(values.getProperty("pid"));
        String started = values.getProperty("started");
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(settings.timeoutSeconds());
        while (DeferredModUpdater.sameProcess(pid, started)) {
            StartupLoadingStatus.setStage("等待上次更新落地：" + session);
            if (System.nanoTime() >= deadline)
                throw new IOException("上次外部更新器仍在运行，请稍后重新启动；暂存区：" + session);
            Thread.sleep(100);
        }
    }

    private void reconcile() throws Exception {
        Path session = activeSession();
        if (session == null)
            return;
        try {
            previousPlan = DeferredModUpdater.readPlan(session);
        } catch (Exception failure) {
            log("旧替换清单不可读，将重新检查：{}；暂存区 {}", failure.getMessage(), session);
        }
        Path result = session.resolve("result.properties");
        if (Files.isRegularFile(result)) {
            Properties values = DeferredModUpdater.readProperties(result);
            if (Boolean.parseBoolean(values.getProperty("success"))) {
                try {
                    Plan plan = DeferredModUpdater.readPlan(session);
                    for (Entry entry : plan.entries())
                        if (!DeferredModUpdater
                                .hash(DeferredModUpdater.safeChild(mods, entry.filename()), entry.algorithm())
                                .equals(entry.hash()))
                            throw new IOException("落地哈希不符：" + entry.id());
                    log("上次更新落地已校验：{}", session);
                } catch (Exception failure) {
                    log("结果标记成功但落地校验失败，将重新检查：{}", failure.getMessage());
                }
            } else
                log("上次落地失败，将重新检查：{}；暂存区 {}", values.getProperty("reason"), session);
        } else
            log("上次更新结果标记缺失，将重新检查与修复；暂存区 {}", session);
        // 不把旧失败缓存变成永久拦截；先检查最新清单，保留暂存及 .old 现场。
    }

    private static String string(JsonObject object, String key) throws IOException {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank() || value.getAsString().length() > 2048)
            throw new IOException("响应字段非法：" + key);
        return value.getAsString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String failureMessage(Throwable failure) {
        return failure.getMessage() == null || failure.getMessage().isBlank()
                ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    private void log(String message, Object... arguments) {
        if (settings.announce())
            DebugLogger.CLIENT.notice(MODULE, message, arguments);
    }
}
