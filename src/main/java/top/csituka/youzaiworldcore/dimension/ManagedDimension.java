package top.csituka.youzaiworldcore.dimension;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** 受管理维度的原版生成配置、独立种子、显示名称和单层绑定；区块不存入此配置。 */
public final class ManagedDimension {
    public enum Kind { NETHER, END }

    public final Identifier id;
    public final String template;
    public final JsonObject context;
    public final long seed;
    public final boolean structures;
    public String nick;
    public @Nullable Identifier nether;
    public @Nullable Identifier end;
    public @Nullable Identifier parent;
    public @Nullable Kind kind;
    public BlockPos spawn = new BlockPos(0, 1, 0);
    public @Nullable BlockPos exit;
    public boolean initialized;

    public ManagedDimension(Identifier id, String template, JsonObject context, long seed, boolean structures) {
        this.id = id;
        this.template = template;
        this.context = context.deepCopy();
        this.seed = seed;
        this.structures = structures;
        this.nick = id.toString();
    }

    public boolean hasBindings() { return parent != null || nether != null || end != null; }

    public JsonObject toJson() {
        var json = new JsonObject();
        json.addProperty("id", id.toString());
        json.addProperty("nick", nick);
        json.addProperty("template", template);
        json.add("context", context.deepCopy());
        json.addProperty("seed", seed);
        json.addProperty("generate_structures", structures);
        if (nether != null) json.addProperty("nether", nether.toString());
        if (end != null) json.addProperty("end", end.toString());
        if (parent != null) json.addProperty("parent", parent.toString());
        if (kind != null) json.addProperty("kind", kind.name());
        json.addProperty("spawn", spawn.asLong());
        if (exit != null) json.addProperty("exit", exit.asLong());
        json.addProperty("initialized", initialized);
        return json;
    }

    public static ManagedDimension fromJson(JsonObject json) {
        var definition = new ManagedDimension(DimensionManager.parseId(json.get("id").getAsString()),
                json.get("template").getAsString(), json.getAsJsonObject("context"),
                Long.parseLong(json.get("seed").getAsString()), json.get("generate_structures").getAsBoolean());
        definition.nick = json.get("nick").getAsString();
        if (definition.nick.isBlank() || definition.nick.length() > 128) throw new IllegalArgumentException("显示名称必须为 1～128 个字符");
        definition.nether = optionalId(json, "nether");
        definition.end = optionalId(json, "end");
        definition.parent = optionalId(json, "parent");
        definition.kind = json.has("kind") ? Kind.valueOf(json.get("kind").getAsString()) : null;
        definition.spawn = BlockPos.of(Long.parseLong(json.get("spawn").getAsString()));
        definition.exit = json.has("exit") ? BlockPos.of(Long.parseLong(json.get("exit").getAsString())) : null;
        definition.initialized = json.get("initialized").getAsBoolean();
        return definition;
    }

    private static @Nullable Identifier optionalId(JsonObject json, String key) {
        return json.has(key) ? DimensionManager.parseId(json.get(key).getAsString()) : null;
    }
}
