package top.csituka.youzaiworldcore.guidebook;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.JsonFileStore;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.network.GuideBookPackets;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

/** 服务端权威手册状态、世界持久化、完成判定与奖励，玩家数据位于世界 data/yzwc。 */
@SuppressWarnings("null")
public final class GuideBookManager {
    private static final Gson GSON = new Gson();
    private static final Map<UUID, GuidePlayerProgress> PLAYERS = new LinkedHashMap<>();
    private static final Map<UUID, JsonFileStore> STORES = new HashMap<>();
    private static final Map<UUID, String> NAMES = new HashMap<>(), TRACKED = new HashMap<>();
    private static final Map<UUID, Long> REQUESTS = new HashMap<>();
    private static final GuideUndoHistory UNDO = new GuideUndoHistory();
    private static MinecraftServer server;
    private static long definitionRevision = -1, sequence;
    private static int ticks;
    private GuideBookManager() {}

    public static void initialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(value -> { server = value; refreshDefinitions(); });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((value, resources, successful) -> {
            if (successful && server == value) refreshDefinitions();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(value -> {
            server = null; PLAYERS.clear(); STORES.clear(); NAMES.clear(); TRACKED.clear(); REQUESTS.clear(); UNDO.clear();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, value) -> {
            ServerPlayer player = handler.getPlayer();
            progress(player.getUUID()); NAMES.put(player.getUUID(), player.getScoreboardName()); save(player.getUUID()); sync(player, List.of());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, value) -> REQUESTS.remove(handler.getPlayer().getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(value -> {
            if (server != value || ++ticks % 20 != 0) return;
            if (definitionRevision != GuideDefinitions.revision()) refreshDefinitions();
            for (ServerPlayer player : value.getPlayerList().getPlayers()) if (eligible(player)) poll(player);
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, position, state, blockEntity) -> {
            if (player instanceof ServerPlayer target) GuideConditions.trigger(target,
                    net.minecraft.resources.Identifier.withDefaultNamespace("break_block"), BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        });
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, attacker, killed, source) -> {
            if (attacker instanceof ServerPlayer target) GuideConditions.trigger(target,
                    net.minecraft.resources.Identifier.withDefaultNamespace("kill_entity"), BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()));
        });
        DebugLogger.SERVER.notice("GuideBook", "指引手册服务端框架已注册");
    }

    private static boolean eligible(ServerPlayer player) {
        return server != null && !player.hasDisconnected() && !AuthPlayerHelper.shouldBlockActions(player);
    }
    private static void refreshDefinitions() {
        definitionRevision = GuideDefinitions.revision(); UNDO.clear();
        for (var node : GuideDefinitions.get().nodes.values()) {
            stack(node.icon());
            for (JsonObject reward : node.rewards()) {
                if (GuideDefinitions.string(reward, "type").equals("item")) stack(reward);
                if (GuideDefinitions.string(reward, "type").equals("effect")) effect(reward);
            }
        }
        if (server != null) for (ServerPlayer player : server.getPlayerList().getPlayers()) sync(player, List.of());
    }
    public static GuidePlayerProgress progress(UUID id) {
        if (!PLAYERS.containsKey(id)) {
            if (server == null) throw new IllegalStateException("手册服务端尚未启动");
            JsonFileStore store = new JsonFileStore(ModPaths.worldData(server, GlobalSettings.GUIDE_BOOK_MODULE).resolve(id + ".json"));
            store.setDefaultsWriter(() -> {
                JsonObject root = store.section(GlobalSettings.GUIDE_BOOK_MODULE).raw();
                root.addProperty("schema", 1); root.addProperty("name", ""); root.addProperty("tracked", "");
                root.add("progress", GSON.toJsonTree(GuidePlayerProgress.EMPTY));
            });
            store.loadOrCreateDefaults();
            JsonObject json = store.section(GlobalSettings.GUIDE_BOOK_MODULE).raw();
            try {
                if (GuideDefinitions.integer(json, "schema", -1, 1, 1) != 1) throw new IllegalArgumentException("不支持的存储版本");
                validateProgress(GuideDefinitions.object(json, "progress"));
                GuidePlayerProgress progress = Objects.requireNonNull(GSON.fromJson(GuideDefinitions.required(json, "progress"), GuidePlayerProgress.class));
                NAMES.put(id, json.get("name").getAsString()); TRACKED.put(id, json.get("tracked").getAsString());
                PLAYERS.put(id, progress); STORES.put(id, store);
            } catch (RuntimeException error) { store.fail(GlobalSettings.GUIDE_BOOK_MODULE, "玩家指引数据无效", error); }
        }
        return PLAYERS.get(id);
    }
    private static void save(UUID id) {
        JsonObject json = STORES.get(id).section(GlobalSettings.GUIDE_BOOK_MODULE).raw();
        json.add("progress", GSON.toJsonTree(PLAYERS.get(id))); json.addProperty("name", NAMES.getOrDefault(id, ""));
        json.addProperty("tracked", TRACKED.getOrDefault(id, "")); STORES.get(id).saveAtomically();
    }
    private static void validateProgress(JsonObject progress) {
        for (var entry : GuideDefinitions.object(progress, "nodes").entrySet()) {
            JsonObject node = entry.getValue().getAsJsonObject();
            GuideDefinitions.required(node, "completed"); GuideDefinitions.bool(node, "completed", false);
            GuideDefinitions.required(node, "achievedCriteria").getAsJsonArray();
            GuideDefinitions.object(node, "observations");
            GuideDefinitions.required(node, "freshObservationRequired"); GuideDefinitions.bool(node, "freshObservationRequired", false);
            JsonObject rewards = GuideDefinitions.object(node, "rewards");
            for (String field : List.of("manualEnabled", "experienceIssued", "manualClaimed")) {
                GuideDefinitions.required(rewards, field); GuideDefinitions.bool(rewards, field, false);
            }
        }
    }
    private static void update(UUID id, GuidePlayerProgress updated) { progress(id); PLAYERS.put(id, updated); save(id); }
    private static void poll(ServerPlayer player) {
        GuidePlayerProgress current = progress(player.getUUID()), updated = current;
        for (var node : GuideDefinitions.get().nodes.values()) {
            if (current.node(node.id()).completed()) continue;
            Map<String, String> observations = new LinkedHashMap<>(); Set<String> satisfied = new HashSet<>();
            for (var criterion : node.criteria().entrySet()) {
                var observation = GuideConditions.observe(player, criterion.getValue());
                observations.put(criterion.getKey(), observation.value());
                if (observation.satisfied()) satisfied.add(criterion.getKey());
            }
            updated = updated.withNode(node.id(), updated.node(node.id()).observe(observations, satisfied));
        }
        finish(player, current, updated);
    }
    private static void finish(ServerPlayer player, GuidePlayerProgress previous, GuidePlayerProgress updated) {
        updated = updated.completeEligible(GuideDefinitions.get().graph, GuideDefinitions.get().completionConditions);
        List<String> completed = new ArrayList<>();
        for (String id : GuideDefinitions.get().graph.topologicalOrder()) {
            GuideNodeProgress node = updated.node(id);
            if (node.completed() && !previous.node(id).completed()) completed.add(id);
        }
        if (!updated.equals(previous)) update(player.getUUID(), updated);
        awardExperience(player);
        if (!updated.equals(previous) || !completed.isEmpty()) sync(player, completed);
    }
    private static void awardExperience(ServerPlayer player) {
        UUID uuid = player.getUUID();
        Map<String, GuideNodeProgress> updated = new LinkedHashMap<>(progress(uuid).nodes()); int experience = 0;
        for (var node : GuideDefinitions.get().nodes.values()) {
            GuideNodeProgress state = progress(uuid).node(node.id());
            if (state.rewards().canIssueExperience(state.completed())) {
                // 先持久化发放标记，领取请求重放或中途退出不能再次触发同一奖励。
                updated.put(node.id(), state.withRewards(state.rewards().markExperienceIssued()));
                experience = Math.addExact(experience, node.experience());
            }
        }
        if (experience > 0) { update(uuid, new GuidePlayerProgress(updated)); player.giveExperiencePoints(experience); }
    }
    public static void recordEvent(ServerPlayer player, String event, String subject) {
        if (!eligible(player)) return;
        GuidePlayerProgress previous = progress(player.getUUID()), updated = previous;
        for (var node : GuideDefinitions.get().nodes.values()) for (var criterion : node.criteria().entrySet()) {
            JsonObject json = criterion.getValue();
            if (event.equals("minecraft:advancement_completed") && GuideDefinitions.string(json, "type").equals("minecraft:advancement")
                    && GuideDefinitions.string(json, "id").equals(subject)) updated = updated.recordCriterion(node.id(), criterion.getKey());
            if (GuideDefinitions.string(json, "type").equals("minecraft:event") && GuideDefinitions.string(json, "event").equals(event)
                    && (!json.has("subject") || GuideDefinitions.string(json, "subject").equals(subject)))
                updated = updated.recordCriterion(node.id(), criterion.getKey());
        }
        finish(player, previous, updated);
    }
    /** 原版物品栏更新和成功拾取的实时入口，仅处理持物条件。 */
    public static void captureInventory(ServerPlayer player) {
        if (!eligible(player)) return;
        GuidePlayerProgress before = progress(player.getUUID()), after = before;
        for (var node : GuideDefinitions.get().nodes.values()) {
            if (after.node(node.id()).completed()) continue;
            for (var criterion : node.criteria().entrySet()) if (GuideDefinitions.string(criterion.getValue(), "type").equals("minecraft:inventory")
                    && !after.node(node.id()).achievedCriteria().contains(criterion.getKey()) && GuideConditions.test(player, criterion.getValue()))
                after = after.recordCriterion(node.id(), criterion.getKey());
        }
        if (!after.equals(before)) finish(player, before, after);
    }
    public static void recordCriterion(UUID uuid, String node, String criterion) {
        var definition = requireNode(node);
        if (!definition.criteria().containsKey(criterion)) throw new IllegalArgumentException("节点未定义此条件：" + criterion);
        GuidePlayerProgress before = progress(uuid), after = before.recordCriterion(node, criterion);
        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
        if (online != null) finish(online, before, after);
        else update(uuid, after.completeEligible(GuideDefinitions.get().graph, GuideDefinitions.get().completionConditions));
    }
    public static GuideDefinitions.Node requireNode(String id) {
        var node = GuideDefinitions.get().nodes.get(id);
        if (node == null) throw new IllegalArgumentException("不存在的指引节点：" + id);
        return node;
    }
    public static Collection<UUID> allPlayers() {
        Set<UUID> result = new LinkedHashSet<>(PLAYERS.keySet());
        server.getPlayerList().getPlayers().forEach(player -> result.add(player.getUUID()));
        var directory = ModPaths.worldData(server, GlobalSettings.GUIDE_BOOK_MODULE);
        if (Files.isDirectory(directory)) try (var files = Files.list(directory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".json")).forEach(path -> {
                String file = path.getFileName().toString();
                try { result.add(UUID.fromString(file.substring(0, file.length() - 5))); }
                catch (IllegalArgumentException error) { DebugLogger.SERVER.warn("GuideBook", "忽略非玩家数据文件：{}", path); }
            });
        } catch (IOException error) { throw new IllegalStateException("无法读取手册玩家目录", error); }
        result.forEach(GuideBookManager::progress); return List.copyOf(result);
    }
    public static UUID resolvePlayer(String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return online.getUUID();
        for (UUID id : allPlayers()) if (id.toString().equals(name) || NAMES.getOrDefault(id, "").equalsIgnoreCase(name)) return id;
        throw new IllegalArgumentException("没有该玩家的手册记录：" + name);
    }
    /** 对一条管理指令的全部目标先采集快照，再统一修改；撤销记录归属于指令执行者。 */
    public static int manage(CommandSourceStack source, Collection<UUID> targets, String action, String node, boolean value) {
        Map<UUID, Map<String, GuideNodeProgress>> before = new LinkedHashMap<>();
        var graph = GuideDefinitions.get().graph;
        if (!action.equals("reset")) requireNode(node);
        for (UUID id : targets) {
            var current = progress(id);
            Iterable<String> affected = switch (action) {
                case "reset" -> current.nodes().keySet();
                case "reward" -> List.of(node);
                default -> value ? graph.completionOrder(node) : graph.invalidationOrder(node);
            };
            before.put(id, current.capture(affected));
        }
        for (UUID id : targets) {
            var current = progress(id);
            var updated = switch (action) {
                case "reset" -> current.reset();
                case "reward" -> current.withNode(node, current.node(node).withRewards(current.node(node).rewards().withManualEnabled(value)));
                default -> current.setCompleted(graph, node, value);
            };
            update(id, updated);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                awardExperience(player);
                List<String> newly = updated.nodes().entrySet().stream().filter(entry -> entry.getValue().completed()
                        && !current.node(entry.getKey()).completed()).map(Map.Entry::getKey).toList();
                sync(player, newly);
            }
        }
        UNDO.remember(operator(source), new GuideUndoHistory.Operation(before));
        DebugLogger.SERVER.notice("GuideBook", "管理员 {} 执行 {}：{} 个玩家，节点 {}，状态 {}", source.getTextName(), action, targets.size(), node, value);
        return targets.size();
    }
    private static UUID operator(CommandSourceStack source) {
        return source.getEntity() == null ? new UUID(0, 0) : source.getEntity().getUUID();
    }
    public static int undo(CommandSourceStack source) {
        var operation = UNDO.peek(operator(source)).orElseThrow(() -> new IllegalArgumentException("没有可撤销的管理指令"));
        for (var entry : operation.previous().entrySet()) {
            var restored = progress(entry.getKey()).restoreNodes(entry.getValue());
            // 指令之后自然完成的新后继可能依赖本次被撤销的父节点，恢复时保持依赖一致。
            for (String id : GuideDefinitions.get().graph.topologicalOrder()) {
                var current = restored;
                if (current.node(id).completed() && !GuideDefinitions.get().graph.isUnlocked(id, parent -> current.node(parent).completed()))
                    restored = restored.withNode(id, restored.node(id).invalidate());
            }
            update(entry.getKey(), restored);
            ServerPlayer online = server.getPlayerList().getPlayer(entry.getKey());
            if (online != null) sync(online, List.of());
        }
        UNDO.consume(operator(source));
        DebugLogger.SERVER.notice("GuideBook", "管理员 {} 撤销上一条指令，恢复 {} 个玩家", source.getTextName(), operation.previous().size());
        return operation.previous().size();
    }
    public static void receive(ServerPlayer player, GuideBookPackets.Action packet) {
        if (!eligible(player)) return;
        long now = System.nanoTime(); Long last = REQUESTS.get(player.getUUID());
        if (last != null && now - last < 100_000_000L) return;
        REQUESTS.put(player.getUUID(), now);
        try {
            switch (packet.action()) {
                case "sync" -> {
                    GuideConditions.trigger(player, net.minecraft.resources.Identifier.fromNamespaceAndPath("youzaiworldcore", "open_guide_book"), null);
                    sync(player, List.of());
                }
                case "track" -> {
                    if (!packet.node().isEmpty()) requireNode(packet.node());
                    TRACKED.put(player.getUUID(), packet.node()); progress(player.getUUID()); save(player.getUUID()); sync(player, List.of());
                }
                case "claim" -> claim(player, packet.node());
                default -> throw new IllegalArgumentException("未知手册请求");
            }
        } catch (IllegalArgumentException error) {
            player.sendSystemMessage(Component.translatable("guide_book.youzaiworldcore.error", error.getMessage()));
            sync(player, List.of());
        }
    }
    private static ItemStack stack(JsonObject json) {
        JsonObject item = json.deepCopy();
        if (item.has("type")) { item.remove("type"); item.addProperty("count", 1); }
        return ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), item).getOrThrow();
    }
    private static MobEffectInstance effect(JsonObject json) {
        var holder = BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse(GuideDefinitions.string(json, "id")))
                .orElseThrow(() -> new IllegalArgumentException("不存在的效果"));
        return new MobEffectInstance(holder, GuideDefinitions.integer(json, "duration", 1200, 1, 72_000),
                GuideDefinitions.integer(json, "amplifier", 0, 0, 255));
    }
    private static void claim(ServerPlayer player, String id) {
        var definition = requireNode(id); var current = progress(player.getUUID()); var state = current.node(id);
        if (!state.rewards().canClaimManual(state.completed(), !definition.rewards().isEmpty()))
            throw new IllegalArgumentException("该节点没有可领取的奖励");
        List<ItemStack> items = new ArrayList<>(); List<MobEffectInstance> effects = new ArrayList<>(); int levels = 0;
        for (JsonObject reward : definition.rewards()) switch (GuideDefinitions.string(reward, "type")) {
            case "item" -> {
                ItemStack item = stack(reward); int count = GuideDefinitions.integer(reward, "count", 1, 1, 256);
                while (count > 0) { var copy = item.copy(); int amount = Math.min(count, copy.getMaxStackSize()); copy.setCount(amount); items.add(copy); count -= amount; }
            }
            case "effect" -> effects.add(effect(reward));
            case "levels" -> levels += GuideDefinitions.integer(reward, "amount", 1, 1, 100);
            default -> throw new IllegalArgumentException("未知奖励类型");
        }
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < Math.min(36, player.getInventory().getContainerSize()); i++) slots.add(player.getInventory().getItem(i).copy());
        for (ItemStack item : items) {
            int remaining = item.getCount();
            for (ItemStack slot : slots) if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(item, slot)) {
                int amount = Math.min(remaining, Math.max(0, slot.getMaxStackSize() - slot.getCount())); slot.grow(amount); remaining -= amount;
            }
            for (int i = 0; i < slots.size() && remaining > 0; i++) if (slots.get(i).isEmpty()) {
                var copy = item.copy(); int amount = Math.min(remaining, copy.getMaxStackSize()); copy.setCount(amount); slots.set(i, copy); remaining -= amount;
            }
            if (remaining > 0) throw new IllegalArgumentException("背包空间不足，请整理后领取");
        }
        update(player.getUUID(), current.withNode(id, state.withRewards(state.rewards().markManualClaimed())));
        items.forEach(item -> player.getInventory().add(item)); if (levels > 0) player.giveExperienceLevels(levels); effects.forEach(player::addEffect);
        player.inventoryMenu.broadcastChanges(); sync(player, List.of());
    }
    public static void sync(ServerPlayer player, List<String> completed) {
        if (!ServerPlayNetworking.canSend(player, GuideBookPackets.Snapshot.ID)) return;
        JsonObject result = GuideDefinitions.get().json(); result.add("progress", GSON.toJsonTree(progress(player.getUUID())));
        result.addProperty("tracked", TRACKED.getOrDefault(player.getUUID(), "")); result.add("completed", GSON.toJsonTree(completed));
        Set<String> inserted = new HashSet<>();
        for (var node : GuideDefinitions.get().nodes.values()) for (var condition : node.criteria().values())
            if (GuideDefinitions.string(condition, "type").equals("minecraft:advancement")) inserted.add(GuideDefinitions.string(condition, "id"));
        JsonArray other = new JsonArray();
        for (var holder : server.getAdvancements().getAllAdvancements()) if (!inserted.contains(holder.id().toString()) && holder.value().display().isPresent()) {
            var display = holder.value().display().get(); JsonObject entry = new JsonObject(); entry.addProperty("id", holder.id().toString());
            entry.add("title", ComponentSerializationHelper.encode(display.title())); entry.add("description", ComponentSerializationHelper.encode(display.description()));
            entry.addProperty("completed", player.getAdvancements().getOrStartProgress(holder).isDone()); other.add(entry);
        }
        result.add("advancements", other);
        List<String> chunks = GuideSnapshotAssembler.split(GSON.toJson(result)); int parts = chunks.size();
        long revision = ++sequence;
        for (int index = 0; index < parts; index++) ServerPlayNetworking.send(player, new GuideBookPackets.Snapshot(revision, index, parts,
                chunks.get(index)));
    }
    private static final class ComponentSerializationHelper {
        static JsonElement encode(Component text) { return net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, text).getOrThrow(); }
    }
}
