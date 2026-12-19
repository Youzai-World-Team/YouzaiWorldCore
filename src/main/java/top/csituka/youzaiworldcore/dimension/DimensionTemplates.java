package top.csituka.youzaiworldcore.dimension;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.LevelStem;
import top.csituka.youzaiworldcore.config.GlobalSettings;

import java.util.LinkedHashMap;
import java.util.Map;

/** 全局维度模板；name 为显示名称，namespace 为命名空间和路径两项，context 使用原版维度 JSON。 */
public final class DimensionTemplates {
    public record Template(String name, JsonObject context) {
    }

    private DimensionTemplates() {
    }

    public static void writeDefaults() {
        var section = GlobalSettings.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE);
        section.set("template", new JsonArray());
        GlobalSettings.save();
    }

    public static Map<Identifier, Template> all() {
        var templates = new LinkedHashMap<Identifier, Template>();
        add(templates, "minecraft:overworld", "原版主世界", noise("overworld", "multi_noise", "overworld"));
        add(templates, "youzaiworldcore:nether", "原版下界", noise("the_nether", "multi_noise", "nether"));
        add(templates, "youzaiworldcore:end", "原版末地", noise("the_end", "the_end", "end"));
        add(templates, "minecraft:grass_flat", "原版超平坦",
                flat(new String[] { "bedrock", "dirt", "grass_block" }, new int[] { 1, 2, 1 }, false));
        add(templates, "youzaiworldcore:void", "虚空世界", flat(new String[] {}, new int[] {}, true));
        add(templates, "youzaiworldcore:glass_flat", "白色染色玻璃超平坦",
                flat(new String[] { "air", "white_stained_glass" }, new int[] { 64, 1 }, false));
        add(templates, "youzaiworldcore:water_flat", "水世界",
                flat(new String[] { "air", "bedrock", "water" }, new int[] { 64, 1, 5 }, false));
        var section = GlobalSettings.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE);
        JsonArray custom = section.getArray("template");
        if (custom == null)
            return templates;
        for (int i = 0; i < custom.size(); i++) {
            try {
                JsonObject entry = custom.get(i).getAsJsonObject();
                JsonArray namespace = entry.getAsJsonArray("namespace");
                if (namespace.size() != 2)
                    throw new IllegalArgumentException("namespace 必须为 [命名空间, 模板路径]");
                Identifier id = DimensionManager
                        .parseId(namespace.get(0).getAsString() + ":" + namespace.get(1).getAsString());
                String name = entry.get("name").getAsString();
                if (name.isBlank() || name.length() > 128)
                    throw new IllegalArgumentException("模板显示名称必须为 1～128 个字符");
                var context = entry.get("context");
                JsonObject json = (context.isJsonPrimitive() ? JsonParser.parseString(context.getAsString()) : context)
                        .getAsJsonObject();
                if (templates.putIfAbsent(id, new Template(name, json.deepCopy())) != null)
                    throw new IllegalArgumentException("模板 ID 重复：" + id);
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("template[" + i + "]：" + error.getMessage(), error);
            }
        }
        return templates;
    }

    public static Template require(MinecraftServer server, Identifier id) {
        var template = all().get(id);
        if (template == null)
            throw new IllegalArgumentException("生成模板不存在：" + id);
        decode(server, template.context());
        return template;
    }

    /** 严格解码，不接受 Codec 的 partial 结果；原版超平坦的宽松引用也必须先检查。 */
    public static LevelStem decode(MinecraftServer server, JsonObject context) {
        if (!context.has("type") || !context.has("generator"))
            throw new IllegalArgumentException("context 必须包含 type 和 generator");
        JsonObject generator = context.getAsJsonObject("generator");
        if (generator.has("settings") && generator.get("settings").isJsonObject()) {
            var settings = generator.getAsJsonObject("settings");
            if (settings.has("biome")) {
                var id = DimensionManager.parseId(settings.get("biome").getAsString());
                if (server.registryAccess().lookupOrThrow(Registries.BIOME).getOptional(id).isEmpty())
                    throw new IllegalArgumentException("生物群系不存在：" + id);
            }
            if (settings.has("structure_overrides")) {
                for (var reference : settings.getAsJsonArray("structure_overrides")) {
                    var id = DimensionManager.parseId(reference.getAsString());
                    if (server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getOptional(id).isEmpty())
                        throw new IllegalArgumentException("结构集不存在：" + id);
                }
            }
        }
        @SuppressWarnings("null")
        var result = LevelStem.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), context);
        return result.getOrThrow(message -> new IllegalArgumentException("生成配置非法：" + message));
    }

    @SuppressWarnings("null")
    private static void add(Map<Identifier, Template> templates, String id, String name, JsonObject context) {
        templates.put(Identifier.parse(id), new Template(name, context));
    }

    private static JsonObject noise(String type, String biomeSource, String settings) {
        var context = new JsonObject();
        context.addProperty("type", "minecraft:" + type);
        var generator = new JsonObject();
        generator.addProperty("type", "minecraft:noise");
        generator.addProperty("settings", "minecraft:" + settings);
        var biome = new JsonObject();
        biome.addProperty("type", "minecraft:" + biomeSource);
        if (biomeSource.equals("multi_noise"))
            biome.addProperty("preset", "minecraft:" + settings);
        generator.add("biome_source", biome);
        context.add("generator", generator);
        return context;
    }

    private static JsonObject flat(String[] blocks, int[] heights, boolean voidBiome) {
        var context = new JsonObject();
        context.addProperty("type", "minecraft:overworld");
        var generator = new JsonObject();
        generator.addProperty("type", "minecraft:flat");
        var settings = new JsonObject();
        settings.addProperty("biome", voidBiome ? "minecraft:the_void" : "minecraft:plains");
        settings.addProperty("features", false);
        settings.addProperty("lakes", false);
        settings.add("structure_overrides", new JsonArray());
        var layers = new JsonArray();
        for (int i = 0; i < blocks.length; i++) {
            var layer = new JsonObject();
            layer.addProperty("block", "minecraft:" + blocks[i]);
            layer.addProperty("height", heights[i]);
            layers.add(layer);
        }
        settings.add("layers", layers);
        generator.add("settings", settings);
        context.add("generator", generator);
        return context;
    }
}
