package top.csituka.youzaiworldcore.guidebook;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

import java.util.*;
import java.util.function.Consumer;

/** 可扩展的 Java 条件接口；轮询条件与服务端事件都可在节点解锁前记录。 */
@SuppressWarnings("null")
public final class GuideConditions {
    @FunctionalInterface
    public interface Condition {
        boolean test(ServerPlayer player, JsonObject parameters);
    }

    private record Type(Condition test, Consumer<JsonObject> validator) {
    }

    private static final Map<String, Type> TYPES = new LinkedHashMap<>();
    private static boolean initialized;

    private GuideConditions() {
    }

    /** 其他模组或 Mixin 可注册专用条件，重复 ID 会明确报错。 */
    public static void register(Identifier id, Condition test, Consumer<JsonObject> validator) {
        if (TYPES.putIfAbsent(id.toString(),
                new Type(Objects.requireNonNull(test), Objects.requireNonNull(validator))) != null)
            throw new IllegalArgumentException("重复的指引条件类型：" + id);
    }

    private static void builtin(String name, Condition test, Consumer<JsonObject> validator) {
        register(Identifier.fromNamespaceAndPath("minecraft", name), test, validator);
    }

    public static void initialize() {
        if (initialized)
            return;
        initialized = true;
        builtin("inventory", (player, json) -> {
            int count = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);
                boolean matches = json.has("item")
                        ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()
                                .equals(GuideDefinitions.string(json, "item"))
                        : stack.is(
                                TagKey.create(Registries.ITEM, Identifier.parse(GuideDefinitions.string(json, "tag"))));
                if (matches)
                    count += stack.getCount();
            }
            return count >= GuideDefinitions.integer(json, "count", 1, 1, 1_000_000);
        }, json -> {
            if (json.has("item") == json.has("tag"))
                throw new IllegalArgumentException("inventory 条件需要且只允许 item 或 tag 之一");
            Identifier.parse(GuideDefinitions.string(json, json.has("item") ? "item" : "tag"));
            GuideDefinitions.integer(json, "count", 1, 1, 1_000_000);
        });
        builtin("advancement", (player, json) -> {
            var advancement = player.level().getServer().getAdvancements()
                    .get(Identifier.parse(GuideDefinitions.string(json, "id")));
            return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
        }, json -> Identifier.parse(GuideDefinitions.string(json, "id")));
        builtin("dimension", (player, json) -> player.level().dimension().identifier().toString()
                .equals(GuideDefinitions.string(json, "id")),
                json -> Identifier.parse(GuideDefinitions.string(json, "id")));
        builtin("biome", (player, json) -> player.level().getBiome(player.blockPosition()).unwrapKey()
                .map(key -> key.identifier().toString().equals(GuideDefinitions.string(json, "id"))).orElse(false),
                json -> Identifier.parse(GuideDefinitions.string(json, "id")));
        builtin("structure",
                (player, json) -> player.level().structureManager().getStructureWithPieceAt(player.blockPosition(),
                        holder -> holder.unwrapKey()
                                .map(key -> key.identifier().toString().equals(GuideDefinitions.string(json, "id")))
                                .orElse(false))
                        .isValid(),
                json -> Identifier.parse(GuideDefinitions.string(json, "id")));
        builtin("statistic", GuideConditions::statistic, json -> {
            Identifier.parse(GuideDefinitions.string(json, "stat"));
            Identifier.parse(GuideDefinitions.string(json, "value"));
            GuideDefinitions.integer(json, "count", 1, 1, Integer.MAX_VALUE);
        });
        builtin("predicate", (player, json) -> {
            var key = ResourceKey.create(Registries.PREDICATE, Identifier.parse(GuideDefinitions.string(json, "id")));
            var predicate = player.level().registryAccess().lookupOrThrow(Registries.PREDICATE).get(key);
            var params = new LootParams.Builder(player.level()).withParameter(LootContextParams.THIS_ENTITY, player)
                    .withParameter(LootContextParams.ORIGIN, player.position()).create(LootContextParamSets.COMMAND);
            return predicate.isPresent()
                    && predicate.get().value().test(new LootContext.Builder(params).create(Optional.empty()));
        }, json -> Identifier.parse(GuideDefinitions.string(json, "id")));
        builtin("event", (player, json) -> false, json -> {
            Identifier.parse(GuideDefinitions.string(json, "event"));
            if (json.has("subject"))
                Identifier.parse(GuideDefinitions.string(json, "subject"));
        });
        builtin("manual", (player, json) -> false, json -> {
        });
    }

    public static void validate(JsonObject json) {
        Type type = TYPES.get(GuideDefinitions.string(json, "type"));
        if (type == null)
            throw new IllegalArgumentException("未注册的指引条件类型：" + json);
        type.validator().accept(json);
    }

    public static boolean test(ServerPlayer player, JsonObject json) {
        return TYPES.get(GuideDefinitions.string(json, "type")).test().test(player, json);
    }

    /** 用累计数或状态作为轮询基线，避免管理员取消完成后被未变化的旧条件立即覆盖。 */
    public record Observation(String value, boolean satisfied) {
    }

    public static Observation observe(ServerPlayer player, JsonObject json) {
        return switch (GuideDefinitions.string(json, "type")) {
            case "minecraft:statistic" -> {
                int count = statisticValue(player, json);
                yield new Observation(Integer.toString(count),
                        count >= GuideDefinitions.integer(json, "count", 1, 1, Integer.MAX_VALUE));
            }
            case "minecraft:inventory" -> {
                int count = 0;
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    ItemStack stack = player.getInventory().getItem(i);
                    boolean matches = json.has("item")
                            ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()
                                    .equals(GuideDefinitions.string(json, "item"))
                            : stack.is(TagKey.create(Registries.ITEM,
                                    Identifier.parse(GuideDefinitions.string(json, "tag"))));
                    if (matches)
                        count += stack.getCount();
                }
                yield new Observation(Integer.toString(count),
                        count >= GuideDefinitions.integer(json, "count", 1, 1, 1_000_000));
            }
            case "minecraft:dimension" -> {
                String dimension = player.level().dimension().identifier().toString();
                yield new Observation(dimension, dimension.equals(GuideDefinitions.string(json, "id")));
            }
            default -> {
                boolean passed = test(player, json);
                yield new Observation(Boolean.toString(passed), passed);
            }
        };
    }

    private static boolean statistic(ServerPlayer player, JsonObject json) {
        return statisticValue(player, json) >= GuideDefinitions.integer(json, "count", 1, 1, Integer.MAX_VALUE);
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static int statisticValue(ServerPlayer player, JsonObject json) {
        StatType type = BuiltInRegistries.STAT_TYPE.getValue(Identifier.parse(GuideDefinitions.string(json, "stat")));
        if (type == null)
            return 0;
        Object value = type.getRegistry().getValue(Identifier.parse(GuideDefinitions.string(json, "value")));
        return value == null ? 0 : player.getStats().getValue(type.get(value));
    }

    /** 服务端事件/Mixin 的统一入口，subject 为物品、方块、实体或机制的注册 ID。 */
    public static void trigger(ServerPlayer player, Identifier event, Identifier subject) {
        GuideBookManager.recordEvent(player, event.toString(), subject == null ? "" : subject.toString());
    }
}
