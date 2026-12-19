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
        private int failuresRemaining;
        private final java.util.List<URI> downloadUris = new java.util.ArrayList<>();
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
            JsonArray urls = new JsonArray(); urls.add("https://cdn.modrinth.com/data/project/versions/v/sample.jar");
            urls.add("https://edge.forgecdn.net/files/1/2/sample.jar"); download.add("urls", urls);
            JsonArray mods = new JsonArray(); mods.add(download); result.add("mods", mods); result.addProperty("revision", "revision"); return result;
        }
        public void download(URI uri, Path target, long size, java.util.function.LongConsumer progress) throws Exception {
            downloads++; downloadUris.add(uri);
            if (failuresRemaining-- > 0) {
                Files.write(target, new byte[] {0}); progress.accept(1);
                throw new java.util.concurrent.TimeoutException();
            }
            Files.write(target, delivered); progress.accept(delivered.length);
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
        Path retry = root.resolve("retry"); Files.createDirectories(retry); platform = new Platform(retry, correct);
        platform.failuresRemaining = 2;
        expect(updater(retry, platform).run("26.3") && platform.downloads == 3, "下载暂时超时会重试并最终成功");
        expect(platform.downloadUris.get(1).getHost().equals("edge.forgecdn.net"), "重试优先轮换清单的备用地址");
        expect(DeferredModUpdater.hash(retry.resolve("mods/sample.jar"), "sha512")
                .equals(DeferredModUpdater.hash(retry.resolve("expected.jar"), "sha512")), "重试成功后仍执行整包校验");
        Path timeout = root.resolve("timeout"); Files.createDirectories(timeout); platform = new Platform(timeout, correct);
        platform.failuresRemaining = 3;
        try { updater(timeout, platform).run("26.3"); throw new AssertionError("连续下载失败不能放行"); }
        catch (IOException expected) { expect(expected.getMessage().contains("sample_mod") && expected.getMessage().contains("TimeoutException")
                && !expected.getMessage().contains("失败：null"), "无消息的超时异常仍说明具体模组和失败类型"); }
        expect(platform.downloads == 3 && !Files.exists(timeout.resolve("mods/sample.jar")), "达到重试上限后不修改 mods");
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
        Path clientConfig = config.getParent().resolve("client/global_settings.json");
        expect(!Files.exists(clientConfig), "首次预启动读取不生成不完整的客户端配置");
        Files.createDirectories(clientConfig.getParent());
        Files.writeString(clientConfig, "{\"update_module\":{\"enabled\":false,\"check_on_startup\":false,\"show_on_title_screen\":true}}");
        expect(!RequiredModsSettings.read().enabled(), "开发客户端已关闭更新时，服务端开启也不触发下载");
        Files.writeString(clientConfig, "{\"update_module\":{\"enabled\":true,\"check_on_startup\":false}}");
        expect(!RequiredModsSettings.read().enabled(), "仅关闭客户端启动检查也跳过必需模组检查");
        Files.writeString(clientConfig, "{\"update_module\":{\"enabled\":false,\"check_on_startup\":true}}");
        Files.writeString(config, "非法服务端 JSON");
        expect(!RequiredModsSettings.read().enabled() && !Files.exists(config.resolveSibling("global_settings.json.error")),
                "客户端总开关关闭时不读取服务端配置或 API 设置");
        Path updateData = config.getParent().resolve("server/data/update_module/required-mods");
        Files.createDirectories(updateData);
        Path active = updateData.resolve("active.properties");
        Files.writeString(active, "session=不存在的旧会话\n");
        top.csituka.youzaiworldcore.client.startup.StartupSplashWindow.checkRequiredMods();
        try (var entries = Files.list(updateData)) {
            expect(Files.readString(active).equals("session=不存在的旧会话\n") && entries.count() == 1,
                    "客户端关闭时启动入口不消费旧更新会话或创建更新文件");
        }
        Files.writeString(config, "{\"api_module\":{\"base_url\":\"https://custom.example\",\"timeout_seconds\":7}}");
        Files.writeString(clientConfig, "{\"update_module\":{\"enabled\":true,\"check_on_startup\":true,\"show_on_title_screen\":false}}");
        expect(RequiredModsSettings.read().enabled() && RequiredModsSettings.read().timeoutSeconds() == 7,
                "重新开启客户端检查时读取磁盘新值，标题页显示开关不影响启动检查");
        Files.writeString(config, "{\"update_module\":{\"check_on_startup_client\":false}}");
        expect(!RequiredModsSettings.read().enabled(), "客户端开启时仍遵守原有服务端启动开关");
        Files.writeString(config, "{}");
        Files.writeString(clientConfig, "{}");
        expect(RequiredModsSettings.read().enabled(), "两端缺少更新分节时沿用默认开启行为");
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
            server.createContext("/slow-file", exchange -> {
                try { exchange.sendResponseHeaders(200, 12);
                    for (int i = 0; i < 12; i++) {
                        exchange.getResponseBody().write(i); exchange.getResponseBody().flush(); Thread.sleep(300);
                    } }
                catch (Exception ignored) { } finally { exchange.close(); }
            });
            server.createContext("/timeout-file", exchange -> {
                try { exchange.sendResponseHeaders(200, 2); exchange.getResponseBody().write(1); exchange.getResponseBody().flush();
                    Thread.sleep(3000); exchange.getResponseBody().write(2); }
                catch (Exception ignored) { } finally { exchange.close(); }
            });
            var loopRequests = new java.util.concurrent.atomic.AtomicInteger();
            server.createContext("/redirect-file", exchange -> {
                try { byte[] body = "redirect-body".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Location", "/final-file"); exchange.sendResponseHeaders(302, body.length); exchange.getResponseBody().write(body); }
                finally { exchange.close(); }
            });
            server.createContext("/final-file", exchange -> {
                try { exchange.sendResponseHeaders(200, 2); exchange.getResponseBody().write(new byte[]{1, 2}); }
                finally { exchange.close(); }
            });
            server.createContext("/redirect-loop", exchange -> {
                loopRequests.incrementAndGet(); exchange.getResponseHeaders().set("Location", "/redirect-loop"); exchange.sendResponseHeaders(302, -1); exchange.close();
            });
            server.createContext("/redirect-unsafe", exchange -> {
                exchange.getResponseHeaders().set("Location", "https://127.0.0.1:12345/secret.jar"); exchange.sendResponseHeaders(302, -1); exchange.close();
            });
            server.createContext("/redirect-missing", exchange -> { exchange.sendResponseHeaders(302, -1); exchange.close(); });
            server.start();
            RequiredModsHttp client = new RequiredModsHttp(new RequiredModsSettings(true, false, URI.create("http://127.0.0.1:" + server.getAddress().getPort()), 1));
            URI local = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            RequiredModsHttp.RedirectValidator localOnly = uri -> {
                if (!uri.getScheme().equals(local.getScheme()) || !uri.getAuthority().equals(local.getAuthority())) throw new IOException("本机回归拒绝跨源跳转");
            };
            Path redirectTarget = root.resolve("redirected.jar");
            client.transfer(local.resolve("/redirect-file"), redirectTarget, 2, ignored -> { }, 2, uri -> {
                localOnly.validate(uri);
                if (Files.exists(redirectTarget)) throw new AssertionError("重定向响应体不应写入暂存 jar");
            });
            expect(java.util.Arrays.equals(Files.readAllBytes(redirectTarget), new byte[]{1, 2}), "白名单目标验证后跟随相对 302，重定向响应体不污染 jar");
            try { client.transfer(local.resolve("/redirect-loop"), root.resolve("loop.jar"), 2, ignored -> { }, 2, localOnly);
                throw new AssertionError("重定向循环不得无限请求"); }
            catch (IOException expected) { expect(expected.getMessage().contains("重定向次数") && loopRequests.get() == 6, "客户端重定向循环受次数上限控制"); }
            Path unsafeTarget = root.resolve("unsafe.jar");
            try { client.transfer(local.resolve("/redirect-unsafe"), unsafeTarget, 2, ignored -> { }, 2);
                throw new AssertionError("不能请求内网重定向目标"); }
            catch (IOException expected) { expect(expected.getMessage().contains("白名单") && !Files.exists(unsafeTarget), "客户端在下一跳前拒绝非 CDN 地址"); }
            try { client.transfer(local.resolve("/redirect-missing"), root.resolve("missing-location.jar"), 2, ignored -> { }, 2);
                throw new AssertionError("缺失目标地址不得通过"); }
            catch (IOException expected) { expect(expected.getMessage().contains("缺少目标"), "客户端缺失 Location 明确失败"); }
            Path downloaded = root.resolve("slow-file.jar");
            client.transfer(local.resolve("/slow-file"), downloaded, 12, ignored -> { }, 1);
            expect(Files.size(downloaded) == 12, "持续低速下载超过 API 和停滞阈值的总时长仍能成功");
            try { client.transfer(local.resolve("/timeout-file"), root.resolve("timed-out.jar"), 2, ignored -> { }, 1);
                throw new AssertionError("持续不收取新数据必须失败"); }
            catch (IOException expected) { expect(expected.getMessage().contains("连续 1 秒未收到数据") && expected.getMessage().contains("1/2 字节")
                    && expected.getMessage().contains("/timeout-file"), "停滞日志包含无数据期限、已下载字节和来源"); }
            expect(StartupLoadingStatus.snapshot().downloadStatus().isEmpty(), "下载结束或失败后清除实时速度");
            for (String endpoint : java.util.List.of("/status", "/large", "/slow")) {
                long started = System.nanoTime();
                try { client.json(endpoint); throw new AssertionError("非法或超时响应不得通过：" + endpoint); } catch (Exception expected) { checks++; }
                if (endpoint.equals("/slow")) expect(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(2), "超时覆盖响应体传输，不只等待响应头");
            }
        } finally { server.stop(0); }
        var now = new java.util.concurrent.atomic.AtomicLong();
        var transfer = new RequiredModsHttp.TransferProgress(now::get);
        now.set(TimeUnit.SECONDS.toNanos(1)); transfer.record(1024);
        expect(transfer.speed() == 1024 && transfer.idleNanos() == 0, "按实际接收字节和时间显示 KiB 每秒速度");
        now.set(TimeUnit.SECONDS.toNanos(3));
        expect(transfer.speed() == 0 && transfer.idleNanos() == TimeUnit.SECONDS.toNanos(2), "没有新数据时速度降为零并累计停滞时间");
        transfer.record(1024);
        expect(transfer.idleNanos() == TimeUnit.SECONDS.toNanos(2), "重复进度或零字节不能重置停滞计时");
        transfer.record(2048);
        expect(transfer.idleNanos() == 0, "收到新字节后重新计算停滞时间");
        System.out.println("真实启动更新流程检查通过：" + checks + " 项。");
    }
}
