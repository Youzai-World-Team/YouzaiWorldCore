package top.csituka.youzaiworldcore.update.required;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** 仅依赖 JDK 的独立更新器；结果与诊断写入跨重启暂存区，不依赖游戏类路径。 */
public final class DeferredModUpdater {
    private DeferredModUpdater() {
    }

    /** 单条落地任务，只保存文件名，不能逃逸 mods 或当前暂存区。 */
    public record Entry(String id, String filename, String staged, String algorithm, String hash,
            List<String> oldFiles) {
    }

    /** 不可变替换清单。 */
    public record Plan(Path mods, Path staging, long parentPid, String parentStarted, boolean announce,
            List<Entry> entries) {
    }

    /** 外部进程入口：先写就绪标记，等原 JVM 退出后才取得实例写锁并落地。 */
    @SuppressWarnings("unused")
    public static void main(String[] args) {
        if (args.length != 1)
            return;
        Path staging = Path.of(args[0]).toAbsolutePath().normalize();
        try {
            Plan plan = readPlan(staging);
            log(plan, "外部更新器已就绪，等待游戏 PID " + plan.parentPid());
            Properties ready = new Properties();
            ready.setProperty("pid", Long.toString(ProcessHandle.current().pid()));
            ready.setProperty("started", ProcessHandle.current().info().startInstant().orElseThrow().toString());
            writeProperties(staging.resolve("ready.properties"), ready);
            while (sameProcess(plan.parentPid(), plan.parentStarted()))
                Thread.sleep(200);
            log(plan, "游戏进程已退出，开始落地");
            Path lockPath = staging.getParent().resolve("update.lock");
            try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock lock = channel.lock()) {
                if (!lock.isValid()) throw new IOException("更新锁已失效");
                for (Entry entry : plan.entries())
                    apply(plan, entry);
                cleanupOldFiles(plan);
                writeResult(plan, true, "全部落地成功");
            }
        } catch (Exception failure) {
            try {
                Properties result = new Properties();
                result.setProperty("success", "false");
                result.setProperty("reason", failure.getClass().getSimpleName() + ": " + failure.getMessage());
                writeProperties(staging.resolve("result.properties"), result);
            } catch (IOException ignored) {
                /* 暂存路径失去权限时由下次启动检测缺失标记 */ }
        }
    }

    /** 读取并验证替换清单；外部进程启动握手前执行。 */
    public static Plan readPlan(Path staging) throws IOException {
        Properties values = readProperties(staging.resolve("plan.properties"));
        Path mods = Path.of(values.getProperty("mods")).toAbsolutePath().normalize();
        if (!Files.isDirectory(mods) || Files.isSymbolicLink(mods) || Files.isSymbolicLink(staging))
            throw new IOException("mods 或暂存区无效");
        int count = Integer.parseInt(values.getProperty("count"));
        if (count <= 0 || count > 1000)
            throw new IOException("替换数量无效");
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String prefix = i + ".";
            String id = values.getProperty(prefix + "id");
            if ("youzaiworldcore".equals(id) || id == null || !id.matches("[a-z][a-z0-9_-]{1,63}"))
                throw new IOException("模组 id 无效");
            String filename = values.getProperty(prefix + "filename");
            safeChild(mods, filename);
            String staged = values.getProperty(prefix + "staged");
            safeChild(staging, staged);
            String algorithm = values.getProperty(prefix + "algorithm"), hash = values.getProperty(prefix + "hash");
            validateHash(algorithm, hash);
            int oldCount = Integer.parseInt(values.getProperty(prefix + "oldCount"));
            if (oldCount < 0 || oldCount > 1000)
                throw new IOException("旧文件数量无效");
            List<String> old = new ArrayList<>();
            for (int j = 0; j < oldCount; j++) {
                String name = values.getProperty(prefix + "old." + j);
                safeChild(mods, name);
                old.add(name);
            }
            entries.add(new Entry(id, filename, staged, algorithm, hash, List.copyOf(old)));
        }
        long parentPid = Long.parseLong(values.getProperty("parentPid"));
        String parentStarted = values.getProperty("parentStarted");
        if (parentPid <= 0)
            throw new IOException("父 PID 无效");
        try {
            Instant.parse(parentStarted);
        } catch (RuntimeException invalid) {
            throw new IOException("父进程启动时间无效", invalid);
        }
        return new Plan(mods, staging, parentPid, parentStarted,
                Boolean.parseBoolean(values.getProperty("announce", "true")), List.copyOf(entries));
    }

    /** 保存可重复执行的清单；原地成功项也保留暂存副本用于重启补偿。 */
    public static void writePlan(Plan plan) throws IOException {
        Properties values = new Properties();
        values.setProperty("mods", plan.mods().toString());
        values.setProperty("parentPid", Long.toString(plan.parentPid()));
        values.setProperty("parentStarted", plan.parentStarted());
        values.setProperty("announce", Boolean.toString(plan.announce()));
        values.setProperty("count", Integer.toString(plan.entries().size()));
        for (int i = 0; i < plan.entries().size(); i++) {
            Entry entry = plan.entries().get(i);
            String prefix = i + ".";
            values.setProperty(prefix + "id", entry.id());
            values.setProperty(prefix + "filename", entry.filename());
            values.setProperty(prefix + "staged", entry.staged());
            values.setProperty(prefix + "algorithm", entry.algorithm());
            values.setProperty(prefix + "hash", entry.hash());
            values.setProperty(prefix + "oldCount", Integer.toString(entry.oldFiles().size()));
            for (int j = 0; j < entry.oldFiles().size(); j++)
                values.setProperty(prefix + "old." + j, entry.oldFiles().get(j));
        }
        writeProperties(plan.staging().resolve("plan.properties"), values);
    }

    /** 落地一条任务；中途失败保留 .old，不自动回滚。 */
    public static void apply(Plan plan, Entry entry) throws IOException {
        Path source = safeChild(plan.staging(), entry.staged()), target = safeChild(plan.mods(), entry.filename());
        if (!hash(source, entry.algorithm()).equals(entry.hash()))
            throw new IOException("暂存文件哈希不符：" + entry.id());
        boolean installed = Files.isRegularFile(target) && hash(target, entry.algorithm()).equals(entry.hash());
        for (String name : entry.oldFiles()) {
            Path old = safeChild(plan.mods(), name);
            if (installed && old.equals(target))
                continue;
            if (Files.exists(old))
                backupOld(old);
        }
        if (installed)
            return;
        if (Files.exists(target))
            backupOld(target);
        Path incoming = plan.mods().resolve(entry.filename() + ".incoming");
        if (Files.isSymbolicLink(incoming))
            throw new IOException("落地中间文件不能是符号链接：" + incoming);
        // 上次退出可能只写入部分中间文件；覆盖本清单拥有的 .incoming，实现幂等补偿。
        Files.copy(source, incoming, StandardCopyOption.REPLACE_EXISTING);
        if (!hash(incoming, entry.algorithm()).equals(entry.hash()))
            throw new IOException("落地副本哈希不符：" + entry.id());
        move(incoming, target);
        log(plan, "已落地 " + entry.id() + " → " + target);
    }

    private static void backupOld(Path file) throws IOException {
        Path backup = file.resolveSibling(file.getFileName() + ".old");
        if (Files.exists(backup))
            throw new IOException("已有 .old 备份，请人工恢复或移走：" + backup);
        Files.move(file, backup);
    }

    /** 所有任务成功后统一清理 .old，失败时保持现场。 */
    public static void cleanupOldFiles(Plan plan) throws IOException {
        for (Entry entry : plan.entries()) {
            if (!hash(safeChild(plan.mods(), entry.filename()), entry.algorithm()).equals(entry.hash()))
                throw new IOException("落地结果哈希不符：" + entry.id());
        }
        for (Entry entry : plan.entries()) {
            List<String> names = new ArrayList<>(entry.oldFiles());
            names.add(entry.filename());
            for (String name : names) {
                Path original = safeChild(plan.mods(), name);
                Path backup = original.resolveSibling(original.getFileName() + ".old");
                if (Files.isSymbolicLink(backup))
                    throw new IOException("备份不能是符号链接：" + backup);
                Files.deleteIfExists(backup);
            }
        }
    }

    /** 整文件摘要，读取句柄及时关闭。 */
    public static String hash(Path file, String algorithm) throws IOException {
        try {
            validateHash(algorithm, "sha512".equals(algorithm) ? "0".repeat(128) : "0".repeat(40));
            MessageDigest digest = MessageDigest.getInstance("sha512".equals(algorithm) ? "SHA-512" : "SHA-1");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[128 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1)
                    digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IOException(impossible);
        }
    }

    /** 拒绝路径穿越、特殊设备名、符号链接和非 jar 文件名。 */
    public static Path safeChild(Path directory, String filename) throws IOException {
        if (filename == null || filename.length() > 240 || !filename.toLowerCase(Locale.ROOT).endsWith(".jar")
                || filename.contains("..") || filename.matches(".*[/\\\\\\x00-\\x1f<>:\"|?*].*")
                || filename.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\\..*)?"))
            throw new IOException("不安全的 jar 文件名：" + filename);
        Path child = directory.resolve(filename).normalize();
        if (!child.getParent().equals(directory) || Files.isSymbolicLink(child))
            throw new IOException("jar 路径越界或为符号链接：" + child);
        return child;
    }

    /** 限定清单支持的算法及十六进制摘要长度。 */
    public static void validateHash(String algorithm, String hash) throws IOException {
        if (!("sha512".equals(algorithm) && hash != null && hash.matches("[a-f0-9]{128}")
                || "sha1".equals(algorithm) && hash != null && hash.matches("[a-f0-9]{40}")))
            throw new IOException("整包哈希格式无效");
    }

    /** 有界读取跨重启清单或标记，拒绝符号链接。 */
    public static Properties readProperties(Path file) throws IOException {
        Properties values = new Properties();
        if (Files.size(file) > 2 * 1024 * 1024 || Files.isSymbolicLink(file))
            throw new IOException("标记或清单文件无效：" + file);
        try (InputStream input = Files.newInputStream(file)) {
            values.load(input);
        }
        return values;
    }

    /** 先强制刷新再原子交换，避免退出中断留下半个结果标记。 */
    public static void writeProperties(Path file, Properties values) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".writing");
        if (Files.isSymbolicLink(temporary) || Files.isSymbolicLink(file))
            throw new IOException("标记路径不能是符号链接");
        try (OutputStream output = Files.newOutputStream(temporary)) {
            values.store(output, "YouzaiWorldCore required mods");
        }
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(source, target);
        }
    }

    /** 写入权威落地结果及结束时间，供下次启动补偿。 */
    public static void writeResult(Plan plan, boolean success, String reason) throws IOException {
        Properties result = new Properties();
        result.setProperty("success", Boolean.toString(success));
        result.setProperty("reason", reason);
        result.setProperty("finishedAt", Instant.now().toString());
        writeProperties(plan.staging().resolve("result.properties"), result);
        log(plan, reason);
    }

    /** PID 和启动时间共同判断进程身份，避免 PID 重用。 */
    @SuppressWarnings("null")
    public static boolean sameProcess(long pid, String started) {
        return ProcessHandle.of(pid).filter(ProcessHandle::isAlive)
                .map(process -> process.info().startInstant().map(instant -> instant.toString().equals(started))
                        .orElse(true))
                .orElse(false);
    }

    private static void log(Plan plan, String message) {
        if (!plan.announce())
            return;
        try {
            Files.writeString(plan.staging().resolve("updater.log"),
                    Instant.now() + " " + message + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            /* 结果标记仍是权威状态，日志写入失败不影响落地 */ }
    }
}
