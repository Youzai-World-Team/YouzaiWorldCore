package top.csituka.youzaiworldcore.guidebook;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.io.IOException;
import java.util.*;

/** 原版数据包中的指引定义与原子重载；文件位于 data/命名空间/guide_book/{route,node}/。 */
@SuppressWarnings("null")
public final class GuideDefinitions {
    private static volatile Snapshot active = new Snapshot(Map.of(), Map.of());
    private static volatile long revision;
    private GuideDefinitions() {}

    /** 一次完整且已校验的定义快照。 */
    public static final class Snapshot {
        public final Map<String, JsonObject> routes;
        public final Map<String, Node> nodes;
        public final GuideGraph<String> graph;
        public final Map<String, GuideRequirements<String>> completionConditions;
        public Snapshot(Map<String, JsonObject> routes, Map<String, Node> nodes) {
            this.routes = Collections.unmodifiableMap(new LinkedHashMap<>(routes));
            this.nodes = Collections.unmodifiableMap(new LinkedHashMap<>(nodes));
            Map<String, GuideRequirements<String>> parents = new LinkedHashMap<>();
            Map<String, GuideRequirements<String>> conditions = new LinkedHashMap<>();
            nodes.forEach((id, node) -> { parents.put(id, node.parents()); conditions.put(id, node.requirements()); });
            graph = new GuideGraph<>(parents);
            completionConditions = Collections.unmodifiableMap(conditions);
        }
        public JsonObject json() {
            JsonObject result = new JsonObject(), routeJson = new JsonObject(), nodeJson = new JsonObject();
            routes.forEach((id, value) -> routeJson.add(id, value.deepCopy()));
            nodes.forEach((id, value) -> nodeJson.add(id, value.json()));
            result.add("routes", routeJson); result.add("nodes", nodeJson);
            return result;
        }
    }

    /** 节点详情；保留富文本、物品组件、条件参数与引用资源的原始定义。 */
    public record Node(String id, String route, Component title, Component description, JsonObject icon,
                       GuideRequirements<String> parents, Map<String, JsonObject> criteria,
                       GuideRequirements<String> requirements, int experience, List<JsonObject> rewards,
                       List<JsonObject> references, int order, boolean main, JsonObject raw) {
        public JsonObject json() { return raw.deepCopy(); }
    }

    public static Snapshot get() { return active; }
    public static long revision() { return revision; }

    /** 必须在公共初始化阶段注册，覆盖专用服务端和内置服务器的首次资源加载。 */
    public static void register() {
        GuideConditions.initialize();
        ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(
                Identifier.fromNamespaceAndPath("youzaiworldcore", "guide_book"), new Loader());
    }

    public static Node parseNode(String id, JsonObject source) {
        Identifier.parse(id);
        if (id.length() > 256) throw new IllegalArgumentException("节点内部 ID 不能超过 256 个字符");
        JsonObject raw = source.deepCopy();
        if (raw.has("id") && !id.equals(string(raw, "id"))) throw new IllegalArgumentException("内部 ID 与文件路径不一致：" + id);
        String route = string(raw, "route"); Identifier.parse(route);
        Component title = text(required(raw, "title"));
        Component description = text(required(raw, "description"));
        JsonObject icon = object(raw, "icon"); Identifier.parse(string(icon, "id"));
        JsonObject criterionJson = object(raw, "criteria");
        if (criterionJson.isEmpty()) throw new IllegalArgumentException("节点必须至少定义一个完成条件：" + id);
        Map<String, JsonObject> criteria = new LinkedHashMap<>();
        criterionJson.entrySet().forEach(entry -> {
            if (entry.getKey().isBlank() || !entry.getValue().isJsonObject()) throw new IllegalArgumentException("无效条件：" + id);
            JsonObject criterion = entry.getValue().getAsJsonObject().deepCopy();
            if (criterion.has("title")) text(criterion.get("title"));
            Identifier.parse(string(criterion, "type")); criteria.put(entry.getKey(), criterion);
        });
        GuideRequirements<String> conditions = raw.has("requirements") ? groups(raw.get("requirements"))
                : new GuideRequirements<>(criteria.keySet().stream().map(List::of).toList());
        if (!conditions.references().equals(criteria.keySet())) throw new IllegalArgumentException("requirements 必须覆盖且仅引用已定义条件：" + id);
        GuideRequirements<String> parents = raw.has("parents") ? groups(raw.get("parents")) : new GuideRequirements<>(List.of());
        parents.references().forEach(Identifier::parse);
        int experience = integer(raw, "experience", 5, 1, 10_000);
        List<JsonObject> rewards = objects(raw, "rewards");
        if (rewards.size() > 32) throw new IllegalArgumentException("节点手动奖励不能超过 32 项：" + id);
        for (JsonObject reward : rewards) {
            switch (string(reward, "type")) {
                case "item" -> { Identifier.parse(string(reward, "id")); integer(reward, "count", 1, 1, 256); }
                case "levels" -> integer(reward, "amount", 1, 1, 100);
                case "effect" -> {
                    Identifier.parse(string(reward, "id")); integer(reward, "duration", 1200, 1, 72_000);
                    integer(reward, "amplifier", 0, 0, 255);
                }
                default -> throw new IllegalArgumentException("未知奖励类型：" + id);
            }
        }
        List<JsonObject> references = objects(raw, "references");
        for (JsonObject reference : references) {
            switch (string(reference, "type")) {
                case "recipe" -> Identifier.parse(string(reference, "item"));
                case "wiki", "image" -> {
                    var uri = java.net.URI.create(string(reference, "url"));
                    if (!"https".equals(uri.getScheme()) || uri.getHost() == null) throw new IllegalArgumentException("Wiki 或图片必须使用完整 HTTPS 地址");
                }
                default -> throw new IllegalArgumentException("未知描述引用类型：" + id);
            }
        }
        return new Node(id, route, title, description, icon.deepCopy(), parents,
                Collections.unmodifiableMap(criteria), conditions, experience, rewards, references,
                integer(raw, "order", 0, -1_000_000, 1_000_000), bool(raw, "main", false), raw);
    }

    public static Component text(JsonElement value) {
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, value).getOrThrow();
    }
    public static JsonElement required(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) throw new IllegalArgumentException("缺少字段：" + key);
        return value;
    }
    public static String string(JsonObject object, String key) {
        JsonElement value = required(object, key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank())
            throw new IllegalArgumentException("字段必须是非空字符串：" + key);
        return value.getAsString();
    }
    public static JsonObject object(JsonObject object, String key) {
        JsonElement value = required(object, key);
        if (!value.isJsonObject()) throw new IllegalArgumentException("字段必须是对象：" + key);
        return value.getAsJsonObject();
    }
    public static boolean bool(JsonObject object, String key, boolean fallback) {
        if (!object.has(key)) return fallback;
        JsonElement value = required(object, key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("字段必须是布尔值：" + key);
        return value.getAsBoolean();
    }
    public static int integer(JsonObject object, String key, int fallback, int min, int max) {
        if (!object.has(key)) return fallback;
        try {
            JsonElement value = required(object, key);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException();
            int number = value.getAsBigDecimal().intValueExact();
            if (number < min || number > max) throw new IllegalArgumentException();
            return number;
        } catch (RuntimeException error) { throw new IllegalArgumentException("整数字段无效或越界：" + key, error); }
    }
    public static GuideRequirements<String> groups(JsonElement value) {
        List<List<String>> result = new ArrayList<>();
        for (JsonElement group : value.getAsJsonArray()) {
            List<String> entries = new ArrayList<>();
            for (JsonElement entry : group.getAsJsonArray()) {
                if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString() || entry.getAsString().isBlank())
                    throw new IllegalArgumentException("前置或条件引用必须是非空字符串");
                entries.add(entry.getAsString());
            }
            result.add(entries);
        }
        return new GuideRequirements<>(result);
    }
    public static List<JsonObject> objects(JsonObject source, String key) {
        if (!source.has(key)) return List.of();
        List<JsonObject> result = new ArrayList<>();
        for (JsonElement value : source.getAsJsonArray(key)) result.add(value.getAsJsonObject().deepCopy());
        return List.copyOf(result);
    }

    private static final class Loader extends SimplePreparableReloadListener<Snapshot> {
        @Override protected Snapshot prepare(ResourceManager resources, ProfilerFiller profiler) {
            Map<String, JsonObject> allRoutes = read(resources, "guide_book/route/");
            Map<String, JsonObject> routes = new LinkedHashMap<>();
            allRoutes.forEach((id, json) -> {
                text(required(json, "title"));
                integer(json, "order", 0, -1_000_000, 1_000_000);
                boolean enabled = true;
                if (json.has("required_mods")) for (JsonElement mod : json.getAsJsonArray("required_mods"))
                    enabled &= FabricLoader.getInstance().isModLoaded(mod.getAsString());
                if (enabled) routes.put(id, json);
            });
            Map<String, Node> nodes = new LinkedHashMap<>();
            read(resources, "guide_book/node/").forEach((id, json) -> {
                Node node = parseNode(id, json);
                if (!allRoutes.containsKey(node.route())) throw new IllegalArgumentException("节点引用不存在的路线：" + id);
                if (routes.containsKey(node.route())) {
                    node.criteria().values().forEach(GuideConditions::validate);
                    nodes.put(id, node);
                }
            });
            Map<String, Node> ordered = new LinkedHashMap<>();
            nodes.values().stream().sorted(Comparator.comparingInt(Node::order).thenComparing(Node::id))
                    .forEach(node -> ordered.put(node.id(), node));
            return new Snapshot(routes, ordered);
        }
        @Override protected void apply(Snapshot snapshot, ResourceManager resources, ProfilerFiller profiler) {
            active = snapshot; revision++;
            DebugLogger.SERVER.notice("GuideBook", "已加载指引：{} 条路线，{} 个节点", snapshot.routes.size(), snapshot.nodes.size());
        }
        private Map<String, JsonObject> read(ResourceManager resources, String prefix) {
            Map<String, JsonObject> result = new TreeMap<>();
            resources.listResources(prefix.substring(0, prefix.length() - 1), id -> id.getPath().endsWith(".json")).forEach((file, resource) -> {
                String path = file.getPath();
                String id = Identifier.fromNamespaceAndPath(file.getNamespace(), path.substring(prefix.length(), path.length() - 5)).toString();
                try (var reader = resource.openAsReader()) {
                    result.put(id, JsonParser.parseReader(reader).getAsJsonObject());
                } catch (IOException | RuntimeException error) {
                    throw new IllegalArgumentException("指引数据包文件无效：" + file, error);
                }
            });
            return result;
        }
    }
}
