package top.csituka.youzaiworldcore.update.required;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.FileSystemException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.swing.Timer;
import java.awt.EventQueue;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;
import top.csituka.youzaiworldcore.startup.StartupEntrypointBridge;

/** 真实客户端更新流程的离线 HTTP 边界验证，生产配置与状态桥接仍参与执行。 */
public final class RequiredModsStartupChecks {
    private static int checks;
    private static final RequiredModsSettings SETTINGS = new RequiredModsSettings(true, false, URI.create("https://api.mcyzw.top"), 10);
    private static void expect(boolean value, String name) { if (!value) throw new AssertionError(name); checks++; }
    private static byte[] jar(String id, String version, String content) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\",\"version\":\"" + version + "\"}").getBytes(java.nio.charset.StandardCharsets.UTF_8)); zip.closeEntry();
            zip.putNextEntry(new ZipEntry("content.txt")); zip.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8)); zip.closeEntry();
        }
        return output.toByteArray();
    }
    private static final class Platform implements RequiredModsUpdater.Transport {
        private final byte[] expected;
        private byte[] delivered;
        private final JsonObject required = new JsonObject();
        private int downloads;
        private boolean verified = true;
        private boolean offline;
        Platform(Path root, byte[] expected) throws Exception {
            this.expected = expected; this.delivered = expected;
            Path file = root.resolve("expected.jar"); Files.write(file, expected);
            JsonObject mod = new JsonObject(); mod.addProperty("name", "sample_mod"); mod.addProperty("version", "1.0.0");
            mod.addProperty("hashAlgorithm", "sha512"); mod.addProperty("hash", DeferredModUpdater.hash(file, "sha512"));
            JsonArray mods = new JsonArray(); mods.add(mod);
            JsonObject core = new JsonObject(); core.addProperty("name", "youzaiworldcore"); mods.add(core);
            required.addProperty("revision", "revision"); required.addProperty("minecraft", "26.3"); required.add("mods", mods);
        }
        public JsonObject json(String path) throws Exception {
            if (offline) throw new IOException("离线测试");
            if (path.startsWith("/api/mods/required")) return required;
            JsonObject result = new JsonObject();
            if (path.startsWith("/api/mods/verify")) { result.addProperty("verified", verified); return result; }
            JsonObject download = new JsonObject(); download.addProperty("name", "sample_mod"); download.addProperty("filename", "sample.jar");
            download.addProperty("url", "https://cdn.modrinth.com/data/project/versions/v/sample.jar"); download.addProperty("fileSize", expected.length);
            JsonArray mods = new JsonArray(); mods.add(download); result.add("mods", mods); result.addProperty("revision", "revision"); return result;
        }
        public void download(URI uri, Path target, long size, java.util.function.LongConsumer progress) throws Exception {
            downloads++; Files.write(target, delivered); progress.accept(delivered.length);
        }
    }
    private static RequiredModsUpdater updater(Path root, Platform transport) { return new RequiredModsUpdater(root.resolve("mods"), root.resolve("data"), SETTINGS, transport); }
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]); Files.createDirectories(root);
        byte[] correct = jar("sample_mod", "1.0.0", "原始内容");
        Path passed = root.resolve("passed"); Files.createDirectories(passed.resolve("mods"));
        Files.write(passed.resolve("mods/anything.jar"), correct); Files.write(passed.resolve("mods/core.jar"), jar("youzaiworldcore", "5.0", "核心"));
        Platform platform = new Platform(passed, correct);
        expect(!updater(passed, platform).run("26.3") && platform.downloads == 0, "全部通过继续启动，不下载也不拦截");
        expect(Files.exists(passed.resolve("mods/core.jar")), "固定排除 Core 自身");
        Path higher = root.resolve("higher"); Files.createDirectories(higher.resolve("mods"));
        Files.write(higher.resolve("mods/higher.jar"), jar("sample_mod", "2.0.0", "新版本"));
        platform = new Platform(higher, correct);
        expect(!updater(higher, platform).run("26.3") && platform.downloads == 0, "更高版本由平台确认后接受");
        platform.verified = false;
        expect(updater(higher, platform).run("26.3") && platform.downloads == 1, "平台不确认的较高版本进入修复");
        expect(!Files.exists(higher.resolve("mods/higher.jar")) && !Files.exists(higher.resolve("mods/higher.jar.old")), "替换旧文件并批量清理 .old");
        expect(StartupLoadingStatus.snapshot().overallRatio() == 1.0F, "替换完成进度 100%");
        Path missing = root.resolve("missing"); Files.createDirectories(missing); platform = new Platform(missing, correct);
        expect(updater(missing, platform).run("旧 MC") && Files.exists(missing.resolve("mods/sample.jar")), "缺失模组自动下载，MC 不一致仍检查");
        expect(StartupLoadingStatus.snapshot().stage().contains("清单要求 26.3"), "进度提示 MC 版本不一致");
        Path modified = root.resolve("modified"); Files.createDirectories(modified.resolve("mods"));
        Files.write(modified.resolve("mods/local.jar"), jar("sample_mod", "1.0.0", "篡改内容")); platform = new Platform(modified, correct);
        expect(updater(modified, platform).run("26.3"), "同版本整包哈希不同必须修复");
        Path invalid = root.resolve("invalid"); Files.createDirectories(invalid.resolve("mods"));
        byte[] original = jar("sample_mod", "0.9.0", "旧版本"); Files.write(invalid.resolve("mods/local.jar"), original);
        platform = new Platform(invalid, correct); platform.delivered = jar("sample_mod", "1.0.0", "恶意内容");
        try { updater(invalid, platform).run("26.3"); throw new AssertionError("下载校验失败必须抛出"); } catch (IOException expected) { checks++; }
        expect(java.util.Arrays.equals(Files.readAllBytes(invalid.resolve("mods/local.jar")), original), "下载校验失败前不修改 mods");
        platform = new Platform(invalid, correct); platform.offline = true;
        try { updater(invalid, platform).run("26.3"); throw new AssertionError("接口失败不能放行"); } catch (IOException expected) { checks++; }
        expect(RequiredModsUpdater.fileInUse(new FileSystemException("a.jar", null, "The process cannot access the file because it is being used by another process")), "明确文件占用触发降级");
        expect(!RequiredModsUpdater.fileInUse(new FileSystemException("a.jar", null, "Permission denied")), "权限失败不能误判占用");
        for (String uri : java.util.List.of("http://cdn.modrinth.com/a.jar", "https://evil.test/a.jar", "https://user@cdn.modrinth.com/a.jar")) {
            try { RequiredModsHttp.validateDownload(URI.create(uri)); throw new AssertionError("注入地址不应通过"); } catch (IOException expected) { checks++; }
        }
        System.setProperty("required.test.root", root.resolve("settings").toString());
        Path config = root.resolve("settings/global_settings.json"); Files.createDirectories(config.getParent());
        Files.writeString(config, "{\"update_module\":{\"enabled\":false},\"api_module\":{\"base_url\":\"非法地址\"}}");
        expect(!RequiredModsSettings.read().enabled(), "总开关关闭时跳过 API 配置与旧缓存");
        Files.writeString(config, "{\"update_module\":{\"check_on_startup_client\":false}}");
        expect(!RequiredModsSettings.read().enabled(), "客户端启动开关关闭时跳过检查");
        Files.writeString(config, "{\"update_module\":{\"enabled\":true},\"api_module\":{\"base_url\":\"https://custom.example\",\"timeout_seconds\":7}}");
        expect(RequiredModsSettings.read().timeoutSeconds() == 7 && RequiredModsSettings.read().baseUrl().getHost().equals("custom.example"), "复用 API 地址与超时配置");
        // 阻塞预启动线程时，真实 AWT 定时器仍能采样共享桥接状态。
        StartupEntrypointBridge.beginPhase("替换模组文件", 1); StartupEntrypointBridge.beginStage("完成"); StartupEntrypointBridge.completeStage();
        CountDownLatch blocked = new CountDownLatch(1), ticked = new CountDownLatch(1);
        Thread prelaunch = new Thread(() -> { try { blocked.await(); } catch (InterruptedException ignored) { } }); prelaunch.start();
        EventQueue.invokeAndWait(() -> { Timer timer = new Timer(16, event -> { if ((int) StartupEntrypointBridge.snapshot()[4] == 1) ticked.countDown(); ((Timer) event.getSource()).stop(); }); timer.start(); });
        expect(ticked.await(3, TimeUnit.SECONDS) && prelaunch.isAlive(), "PreLaunch 阻塞期间 AWT 定时刷新保持工作"); blocked.countDown(); prelaunch.join();
        // 真实 JDK HTTP 请求验证完整响应超时、非法响应与响应体上限。
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            server.setExecutor(executor);
            server.createContext("/status", exchange -> { exchange.sendResponseHeaders(503, -1); exchange.close(); });
            server.createContext("/large", exchange -> {
                try { byte[] bytes = new byte[2 * 1024 * 1024 + 1]; exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); }
                catch (IOException ignored) { } finally { exchange.close(); }
            });
            server.createContext("/slow", exchange -> {
                try { exchange.sendResponseHeaders(200, 0); exchange.getResponseBody().write('{'); exchange.getResponseBody().flush(); Thread.sleep(3_000); exchange.getResponseBody().write('}'); }
                catch (Exception ignored) { } finally { exchange.close(); }
            });
            server.start();
            RequiredModsHttp client = new RequiredModsHttp(new RequiredModsSettings(true, false, URI.create("http://127.0.0.1:" + server.getAddress().getPort()), 1));
            for (String endpoint : java.util.List.of("/status", "/large", "/slow")) {
                long started = System.nanoTime();
                try { client.json(endpoint); throw new AssertionError("非法或超时响应不得通过：" + endpoint); } catch (Exception expected) { checks++; }
                if (endpoint.equals("/slow")) expect(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(2), "超时覆盖响应体传输，不只等待响应头");
            }
        } finally { server.stop(0); }
        System.out.println("真实启动更新流程检查通过：" + checks + " 项。");
    }
}
