package top.csituka.youzaiworldcore.update.required;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;

/** 使用真实 index 发布数据及原始 jar，验证客户端检查、更新与重启补偿；所有写入均在临时实例。 */
public final class RequiredModsRealIndexChecks {
    private static int checks;
    private static void expect(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }

    private static final class OfflineTransport implements RequiredModsUpdater.Transport {
        final JsonObject required;
        final Map<String, JsonObject> downloads = new HashMap<>();
        final Map<String, Path> jars = new HashMap<>();
        int downloaded;
        boolean corrupt;
        OfflineTransport(JsonObject fixture) {
            required = fixture.getAsJsonObject("required");
            for (JsonElement value : fixture.getAsJsonObject("downloads").getAsJsonArray("mods")) {
                JsonObject item = value.getAsJsonObject(); downloads.put(item.get("name").getAsString(), item);
            }
            for (JsonElement value : fixture.getAsJsonArray("jars")) {
                JsonObject item = value.getAsJsonObject(); jars.put(item.get("name").getAsString(), Path.of(item.get("localFile").getAsString()));
            }
        }
        public JsonObject json(String path) throws IOException {
            if (path.equals("/api/mods/required")) return required;
            if (!path.startsWith("/api/mods/downloads?")) throw new IOException("离线验证禁止意外 API 请求：" + path);
            String encoded = path.substring(path.indexOf("&names=") + 7);
            String id = URLDecoder.decode(encoded, java.nio.charset.StandardCharsets.UTF_8);
            JsonObject item = downloads.get(id);
            if (item == null) throw new IOException("请求了清单外的模组：" + id);
            JsonObject result = new JsonObject(); result.add("revision", required.get("revision"));
            var array = new com.google.gson.JsonArray(); array.add(item); result.add("mods", array); return result;
        }
        public void download(URI uri, Path target, long size, java.util.function.LongConsumer progress) throws IOException {
            JsonObject item = downloads.values().stream().filter(download -> download.get("url").getAsString().equals(uri.toString())).findFirst().orElseThrow();
            Path source = jars.get(item.get("name").getAsString());
            if (Files.size(source) != size) throw new IOException("离线源文件大小与真实下载接口不一致");
            Files.copy(source, target);
            if (corrupt) Files.write(target, new byte[]{0x5a}, StandardOpenOption.APPEND);
            downloaded++; progress.accept(Files.size(target));
        }
    }

    private static RequiredModsUpdater updater(Path instance, OfflineTransport transport) {
        return new RequiredModsUpdater(instance.resolve("mods"), instance.resolve("data"),
                new RequiredModsSettings(true, false, URI.create("https://api.mcyzw.top"), 10), transport);
    }

    public static void main(String[] args) throws Exception {
        JsonObject fixture = JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();
        Path instance = Path.of(args[1]).toAbsolutePath(), mods = instance.resolve("mods"); Files.createDirectories(mods);
        OfflineTransport transport = new OfflineTransport(fixture);
        for (var entry : transport.downloads.entrySet()) {
            Files.copy(transport.jars.get(entry.getKey()), mods.resolve(entry.getValue().get("filename").getAsString()));
        }
        expect(!updater(instance, transport).run("26.3") && transport.downloaded == 0, "完整真实清单全部通过，无下载、不要求重启");
        String missing = fixture.getAsJsonObject("required").getAsJsonArray("mods").get(0).getAsJsonObject().get("name").getAsString();
        String tampered = fixture.getAsJsonObject("required").getAsJsonArray("mods").get(1).getAsJsonObject().get("name").getAsString();
        Path missingFile = mods.resolve(transport.downloads.get(missing).get("filename").getAsString());
        Path tamperedFile = mods.resolve(transport.downloads.get(tampered).get("filename").getAsString());
        Files.delete(missingFile); Files.write(tamperedFile, new byte[]{0x5a}, StandardOpenOption.APPEND);
        String olderId = "sophisticatedcore";
        Path olderTarget = mods.resolve(transport.downloads.get(olderId).get("filename").getAsString());
        Files.delete(olderTarget); Files.copy(Path.of(args[2]), mods.resolve("obsolete-core.jar"));
        expect(updater(instance, transport).run("26.3") && transport.downloaded == 3, "真实 jar 缺失、同版本篡改及旧版本统一修复");
        expect(Files.exists(missingFile) && !Files.exists(mods.resolve("obsolete-core.jar")), "缺失 jar 落地，旧文件更名替换");
        try (var files = Files.list(mods)) { expect(files.noneMatch(file -> file.getFileName().toString().endsWith(".old")), "全部替换后批量清理 .old"); }
        expect(StartupLoadingStatus.snapshot().phase().equals("替换模组文件") && StartupLoadingStatus.snapshot().overallRatio() == 1.0F, "替换阶段完成并上报 100%");
        Path active = instance.resolve("data/active.properties");
        Properties values = DeferredModUpdater.readProperties(active);
        Path session = instance.resolve("data").resolve(values.getProperty("session"));
        expect(DeferredModUpdater.readProperties(session.resolve("result.properties")).getProperty("success").equals("true"), "真实清单替换结果跨重启保留");
        Files.delete(session.resolve("result.properties"));
        expect(!updater(instance, transport).run("26.3") && transport.downloaded == 3 && !Files.exists(active), "结果标记缺失时重新检查并通过，不形成永久阻断");
        DeferredModUpdater.writeProperties(active, values);
        Properties failed = new Properties(); failed.setProperty("success", "false"); failed.setProperty("reason", "模拟外部更新器失败");
        DeferredModUpdater.writeProperties(session.resolve("result.properties"), failed);
        Files.write(tamperedFile, new byte[]{0x5a}, StandardOpenOption.APPEND);
        String before = DeferredModUpdater.hash(tamperedFile, "sha512"); transport.corrupt = true;
        try { updater(instance, transport).run("26.3"); throw new AssertionError("异常下载必须失败"); }
        catch (IOException expected) { checks++; }
        expect(DeferredModUpdater.hash(tamperedFile, "sha512").equals(before), "整包校验失败不会修改旧 jar");
        transport.corrupt = false;
        expect(updater(instance, transport).run("26.3"), "外部更新失败标记可通过新一次修复补偿");
        expect(!updater(instance, transport).run("26.3"), "修复后重启检查通过，恢复原启动流程");
        for (JsonElement value : transport.required.getAsJsonArray("mods")) {
            JsonObject item = value.getAsJsonObject(); String id = item.get("name").getAsString();
            Path file = mods.resolve(transport.downloads.get(id).get("filename").getAsString());
            if (!DeferredModUpdater.hash(file, "sha512").equals(item.get("hash").getAsString())) throw new AssertionError("最终整包哈希不符：" + id);
        }
        checks++;
        System.out.println("真实 index 客户端流程通过：" + checks + " 项，" + transport.required.getAsJsonArray("mods").size() + " 个模组；外网请求 0 次。");
    }
}
