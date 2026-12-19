import top.csituka.youzaiworldcore.update.required.DeferredModUpdater;
import top.csituka.youzaiworldcore.update.required.DeferredModUpdater.Entry;
import top.csituka.youzaiworldcore.update.required.DeferredModUpdater.Plan;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** 使用隔离实例验证真实独立更新器，不启动 Fabric 或修改开发游戏实例。 */
public final class RequiredModUpdaterChecks {
    private static int checks;

    private static void expect(boolean value, String name) {
        if (!value)
            throw new AssertionError(name);
        checks++;
    }

    private static void reject(Throwing action, String name) throws Exception {
        try {
            action.run();
            throw new AssertionError(name);
        } catch (IOException expected) {
            checks++;
        }
    }

    private interface Throwing {
        void run() throws Exception;
    }

    @SuppressWarnings("null")
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("parent")) {
            Thread.sleep(20_000);
            return;
        }
        Path root = Path.of(args[0]).toAbsolutePath(), mods = root.resolve("mods"), staging = root.resolve("session");
        Files.createDirectories(mods);
        Files.createDirectories(staging);
        Files.writeString(mods.resolve("old-a.jar"), "旧 A");
        Files.writeString(mods.resolve("old-b.jar"), "旧 B");
        Files.writeString(staging.resolve("aa.jar"), "新 A");
        Files.writeString(staging.resolve("bb.jar"), "新 B");
        Entry a = new Entry("aa", "new-a.jar", "aa.jar", "sha512",
                DeferredModUpdater.hash(staging.resolve("aa.jar"), "sha512"), List.of("old-a.jar"));
        Entry b = new Entry("bb", "new-b.jar", "bb.jar", "sha1",
                DeferredModUpdater.hash(staging.resolve("bb.jar"), "sha1"), List.of("old-b.jar"));
        Plan plan = new Plan(mods, staging, ProcessHandle.current().pid(),
                ProcessHandle.current().info().startInstant().orElseThrow().toString(), true, List.of(a, b));
        DeferredModUpdater.writePlan(plan);
        expect(DeferredModUpdater.readPlan(staging).entries().equals(plan.entries()), "替换清单往返");
        DeferredModUpdater.apply(plan, a);
        expect(Files.exists(mods.resolve("old-a.jar.old")) && Files.readString(mods.resolve("new-a.jar")).equals("新 A"),
                "旧 jar 重命名且新 jar 落地");
        DeferredModUpdater.apply(plan, a); // 成功项重复落地不能再次重命名目标。
        expect(Files.exists(mods.resolve("old-a.jar.old")), "重复执行保留原备份");
        Files.writeString(mods.resolve("new-b.jar.incoming"), "中断的写入");
        DeferredModUpdater.apply(plan, b);
        expect(Files.readString(mods.resolve("new-b.jar")).equals("新 B"), "重启补偿覆盖部分 incoming 文件");
        expect(Files.exists(mods.resolve("old-a.jar.old")) && Files.exists(mods.resolve("old-b.jar.old")),
                "全部成功前统一保留 .old");
        DeferredModUpdater.cleanupOldFiles(plan);
        expect(!Files.exists(mods.resolve("old-a.jar.old")) && !Files.exists(mods.resolve("old-b.jar.old")),
                "全部成功后批量删除 .old");
        DeferredModUpdater.writeResult(plan, true, "完成");
        expect(DeferredModUpdater.readProperties(staging.resolve("result.properties")).getProperty("success")
                .equals("true"), "结果标记原子落盘");
        for (String name : List.of("../bad.jar", "evil.jar/abc.jar", "CON.jar", "a:evil.jar", "foo.jar.old",
                "x\\evil.jar"))
            reject(() -> DeferredModUpdater.safeChild(mods, name), "拒绝非法路径 " + name);
        Entry bad = new Entry("aa", "bad.jar", "aa.jar", "sha512", "0".repeat(128), List.of("new-a.jar"));
        reject(() -> DeferredModUpdater.apply(plan, bad), "哈希不符不能动旧 jar");
        expect(Files.exists(mods.resolve("new-a.jar")) && !Files.exists(mods.resolve("new-a.jar.old")), "校验失败保留旧文件");
        Files.createSymbolicLink(mods.resolve("link.jar"), mods.resolve("new-a.jar"));
        reject(() -> DeferredModUpdater.safeChild(mods, "link.jar"), "拒绝 jar 符号链接");
        // 真实外部 JVM 等待另一个活进程消失，握手期间不能修改 mods。
        Path delayed = root.resolve("session-delayed");
        Files.createDirectory(delayed);
        Files.writeString(delayed.resolve("cc.jar"), "延迟新文件");
        Files.writeString(mods.resolve("old-c.jar"), "延迟旧文件");
        String javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = System.getProperty("java.class.path");
        Process parent = new ProcessBuilder(javaExecutable, "-cp", cp, RequiredModUpdaterChecks.class.getName(),
                "parent").start();
        Plan deferred = new Plan(mods, delayed, parent.pid(), parent.info().startInstant().orElseThrow().toString(),
                true,
                List.of(new Entry("cc", "new-c.jar", "cc.jar", "sha512",
                        DeferredModUpdater.hash(delayed.resolve("cc.jar"), "sha512"), List.of("old-c.jar"))));
        DeferredModUpdater.writePlan(deferred);
        Process updater = new ProcessBuilder(javaExecutable, "-cp", cp, DeferredModUpdater.class.getName(),
                delayed.toString()).inheritIO().start();
        try {
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
            while (!Files.exists(delayed.resolve("ready.properties"))) {
                if (!updater.isAlive() || System.nanoTime() > deadline)
                    throw new AssertionError("外部更新器未就绪");
                Thread.sleep(20);
            }
            expect(Files.exists(mods.resolve("old-c.jar")) && !Files.exists(mods.resolve("new-c.jar")), "父进程存活期间不落地");
            parent.destroy();
            parent.waitFor();
            expect(updater.waitFor(10, java.util.concurrent.TimeUnit.SECONDS), "父进程退出后更新器完成");
            expect(Files.readString(mods.resolve("new-c.jar")).equals("延迟新文件")
                    && !Files.exists(mods.resolve("old-c.jar.old")), "真实外部进程落地及批量清理");
            expect(DeferredModUpdater.readProperties(delayed.resolve("result.properties")).getProperty("success")
                    .equals("true"), "外部成功结果标记");
        } finally {
            parent.destroyForcibly();
            updater.destroyForcibly();
        }
        System.out.println("真实独立更新器检查通过：" + checks + " 项。");
    }
}
