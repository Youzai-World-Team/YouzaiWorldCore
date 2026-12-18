import com.google.gson.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import top.csituka.youzaiworldcore.guidebook.*;
import java.nio.file.*;
import java.util.*;

/** 用生产解析器校验正式数据包全部节点和跨路线网络，覆盖真实 Minecraft 文本 Codec。 */
public final class GuideDataChecks {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); GuideConditions.initialize();
        Path root = Path.of(args[0]); Map<String, JsonObject> routes = new LinkedHashMap<>(); Map<String, GuideDefinitions.Node> nodes = new LinkedHashMap<>();
        try (var files = Files.walk(root.resolve("route"))) {
            for (Path path : files.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                String id = "youzaiworldcore:" + root.resolve("route").relativize(path).toString().replace('\\', '/').replaceFirst("\\.json$", "");
                JsonObject json = JsonParser.parseString(Files.readString(path)).getAsJsonObject(); GuideDefinitions.text(json.get("title")); routes.put(id, json);
            }
        }
        try (var files = Files.walk(root.resolve("node"))) {
            for (Path path : files.filter(file -> file.toString().endsWith(".json")).sorted().toList()) {
                String id = "youzaiworldcore:" + root.resolve("node").relativize(path).toString().replace('\\', '/').replaceFirst("\\.json$", "");
                var node = GuideDefinitions.parseNode(id, JsonParser.parseString(Files.readString(path)).getAsJsonObject());
                if (!routes.containsKey(node.route())) throw new AssertionError("无效路线：" + id);
                node.criteria().values().forEach(GuideConditions::validate); nodes.put(id, node);
            }
        }
        var snapshot = new GuideDefinitions.Snapshot(routes, nodes);
        if (snapshot.graph.topologicalOrder().size() != nodes.size()) throw new AssertionError("未覆盖全部节点");
        var generated = snapshot.json(); int size = new Gson().toJson(generated).length();
        if (GuideSnapshotAssembler.split(new Gson().toJson(generated)).size() > GuideSnapshotAssembler.MAX_PARTS) throw new AssertionError("同步体积超限");
        System.out.println("正式指引数据校验通过：" + routes.size() + " 条路线，" + nodes.size() + " 个节点，" + size + " 个同步字符。");
        System.exit(0);
    }
}
