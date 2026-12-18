package top.csituka.youzaiworldcore.dimension;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.DerivedLevelData;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.JsonFileStore;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.mixin.dimension.MinecraftServerDimensionsAccessor;
import top.csituka.youzaiworldcore.network.DimensionsPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;

/**
 * 动态维度生命周期。配置在世界 data/yzwc/data/dimension_management_module/data.json，
 * 地形、实体和 POI 由原版 ServerLevel 保存；所有权威修改在服务器线程执行。
 */
@SuppressWarnings("null")
public final class DimensionManager {
    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.SERVER.module("DimensionManager");
    private static final Map<MinecraftServer, DimensionManager> MANAGERS = new WeakHashMap<>();
    private final MinecraftServer server;
    private final JsonFileStore store;
    private final Map<Identifier, ManagedDimension> dimensions = new LinkedHashMap<>();
    private final Set<Identifier> busy = new HashSet<>();

    private DimensionManager(MinecraftServer server) {
        this.server = server;
        store = new JsonFileStore(ModPaths.worldDataFile(server, GlobalSettings.DIMENSION_MANAGEMENT_MODULE));
        store.setDefaultsWriter(() -> store.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE).set("dimensions", new JsonArray()));
    }

    public static void initialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            var templates = GlobalSettings.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE);
            if (!templates.has("template")) { templates.set("template", new JsonArray()); GlobalSettings.save(); }
            get(server).load();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> MANAGERS.remove(server));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> get(server).send(handler.player));
    }

    public static DimensionManager get(MinecraftServer server) {
        return MANAGERS.computeIfAbsent(server, DimensionManager::new);
    }

    public static @Nullable ManagedDimension find(ServerLevel level) {
        var manager = MANAGERS.get(level.getServer());
        return manager == null ? null : manager.dimensions.get(level.dimension().identifier());
    }

    public static Identifier parseId(String input) {
        if (input.length() > 128 || input.indexOf(':') <= 0 || input.endsWith(":"))
            throw new IllegalArgumentException("ID 必须包含命名空间，例如 example:world（最长 128 个字符）");
        Identifier id = Identifier.tryParse(input);
        if (id == null || id.getPath().startsWith("/")) throw new IllegalArgumentException("无效的维度或模板 ID：" + input);
        for (String part : id.getPath().split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("ID 路径无效：" + input);
        return id;
    }

    public Collection<ManagedDimension> definitions() { return List.copyOf(dimensions.values()); }
    public boolean manages(Identifier id) { return dimensions.containsKey(id); }
    public @Nullable ManagedDimension definition(Identifier id) { return dimensions.get(id); }

    private void load() {
        store.loadOrCreateDefaults();
        JsonArray entries = store.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE).getArray("dimensions");
        try {
            if (entries == null) throw new IllegalArgumentException("缺少 dimensions 数组");
            for (var entry : entries) {
                var definition = ManagedDimension.fromJson(entry.getAsJsonObject());
                protectVanilla(definition.id);
                if (dimensions.putIfAbsent(definition.id, definition) != null) throw new IllegalArgumentException("维度 ID 重复：" + definition.id);
                DimensionTemplates.decode(server, definition.context);
                if (server.getLevel(key(definition.id)) != null) throw new IllegalArgumentException("维度 ID 被数据包或其他模组占用：" + definition.id);
            }
            validateBindings();
            for (var definition : dimensions.values()) attach(definition);
            save();
            LOGGER.notice("已加载 {} 个受管理维度", dimensions.size());
        } catch (IOException | RuntimeException error) {
            store.fail("dimensions", "维度配置加载失败：" + error.getMessage(), error);
        }
    }

    public ManagedDimension create(Identifier id, Identifier templateId, String seedInput) throws IOException {
        requireAvailable(id);
        var template = DimensionTemplates.require(server, templateId);
        long seed = switch (seedInput) {
            case "random" -> WorldOptions.randomSeed();
            case "world_default" -> server.getWorldGenSettings().options().seed();
            default -> WorldOptions.parseSeed(seedInput).orElseGet(WorldOptions::randomSeed);
        };
        var definition = new ManagedDimension(id, templateId.toString(), template.context(), seed, true);
        install(definition);
        return definition;
    }

    /** 导入期间预留目标 ID，防止多个异步导入或创建抢占同一目录。 */
    public void reserve(Identifier id) {
        requireAvailable(id);
        busy.add(id);
    }

    public void release(Identifier id) { busy.remove(id); }

    public void importPrepared(Identifier id, DimensionImporter.Prepared prepared) throws IOException {
        if (!busy.contains(id)) throw new IllegalArgumentException("导入任务已失效：" + id);
        busy.remove(id);
        requireAvailable(id);
        DimensionTemplates.decode(server, prepared.definition().context);
        var path = storage(id);
        Files.createDirectories(path.getParent());
        Files.move(prepared.directory(), path);
        install(prepared.definition());
    }

    private void install(ManagedDimension definition) throws IOException {
        dimensions.put(definition.id, definition);
        try {
            attach(definition);
            save();
        } catch (IOException | RuntimeException error) {
            var level = server.getLevel(key(definition.id));
            if (level != null) try { detach(level); } catch (IOException closeError) { error.addSuppressed(closeError); }
            dimensions.remove(definition.id);
            DimensionFiles.deleteTree(storage(definition.id));
            throw error;
        }
        changed();
        LOGGER.notice("创建或导入维度 {}，模板 {}，种子 {}", definition.id, definition.template, definition.seed);
    }

    private void attach(ManagedDimension definition) throws IOException {
        var access = (MinecraftServerDimensionsAccessor) server;
        var stem = DimensionTemplates.decode(server, definition.context);
        var data = new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData());
        var level = new ServerLevel(server, access.youzaiworldcore$getExecutor(), access.youzaiworldcore$getStorage(),
                data, key(definition.id), stem, false, BiomeManager.obfuscateSeed(definition.seed), List.of(), false);
        access.youzaiworldcore$getLevels().put(key(definition.id), level);
        level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
        server.getPlayerList().addWorldborderListener(level);
        if (!definition.initialized) {
            DimensionPortals.initialize(level, definition);
            definition.initialized = true;
        }
    }

    private void detach(ServerLevel level) throws IOException {
        level.save(null, true, false);
        try { level.close(); }
        finally {
            // 即使关闭失败，也不能继续 tick 一个已经部分关闭的区块存储；原目录不删除。
            ((MinecraftServerDimensionsAccessor) server).youzaiworldcore$getLevels().remove(level.dimension());
        }
    }

    public void nickname(Identifier id, String nick) {
        var definition = require(id);
        if (nick.isBlank() || nick.length() > 128) throw new IllegalArgumentException("显示名称必须为 1～128 个字符");
        definition.nick = nick;
        save();
        changed();
    }

    public void bind(Identifier childId, Identifier parentId, ManagedDimension.Kind kind) throws IOException {
        var child = require(childId);
        var parent = require(parentId);
        requireIdle(childId, parentId);
        if (childId.equals(parentId)) throw new IllegalArgumentException("不能绑定自身");
        if (parent.parent != null) throw new IllegalArgumentException("子维度不能再拥有子维度：" + parentId + " 已绑定给 " + parent.parent);
        if (child.parent != null) throw new IllegalArgumentException("维度 " + childId + " 已作为 " + child.kind + " 绑定给 " + child.parent);
        if (child.nether != null || child.end != null) throw new IllegalArgumentException("维度 " + childId + " 已拥有子维度，不能再作为子维度");
        Identifier existing = kind == ManagedDimension.Kind.NETHER ? parent.nether : parent.end;
        if (existing != null) throw new IllegalArgumentException("维度 " + parentId + " 的 " + kind + " 已绑定 " + existing + "，请先解绑");
        if (childId.equals(parent.nether) || childId.equals(parent.end)) throw new IllegalArgumentException("下界与末地不能使用同一维度");
        if (kind == ManagedDimension.Kind.END) DimensionPortals.ensureExit(level(childId), child);
        if (kind == ManagedDimension.Kind.NETHER) parent.nether = childId; else parent.end = childId;
        child.parent = parentId;
        child.kind = kind;
        save();
        LOGGER.notice("将 {} 绑定为 {} 的 {}", childId, parentId, kind);
    }

    public void unbind(Identifier id) {
        var definition = require(id);
        var affected = new HashSet<Identifier>();
        affected.add(id);
        if (definition.parent != null) affected.add(definition.parent);
        if (definition.nether != null) affected.add(definition.nether);
        if (definition.end != null) affected.add(definition.end);
        requireIdle(affected.toArray(Identifier[]::new));
        if (!definition.hasBindings()) throw new IllegalArgumentException("维度没有绑定关系：" + id);
        if (definition.parent != null) {
            var parent = require(definition.parent);
            if (id.equals(parent.nether)) parent.nether = null;
            if (id.equals(parent.end)) parent.end = null;
            definition.parent = null;
            definition.kind = null;
        }
        for (var childId : new Identifier[]{definition.nether, definition.end}) if (childId != null) {
            var child = require(childId);
            child.parent = null;
            child.kind = null;
        }
        definition.nether = null;
        definition.end = null;
        save();
        LOGGER.notice("已解除维度 {} 的绑定关系", id);
    }

    public void reset(Identifier id, String reason) throws IOException {
        var definition = require(id);
        requireIdle(id);
        var original = definition.toJson();
        var path = storage(id);
        var staging = transactionPath("reset");
        detach(level(id));
        try {
            Files.move(path, staging);
            definition.initialized = false;
            definition.exit = null;
            attach(definition);
            save();
        } catch (IOException | RuntimeException error) {
            restoreAfterFailure(id, path, staging, original, error);
            throw error;
        }
        cleanup(staging);
        changed();
        LOGGER.notice("已重置维度 {}（区块、实体、POI），备注：{}", id, reason);
    }

    public void delete(Identifier id) throws IOException {
        var definition = require(id);
        requireIdle(id);
        if (definition.hasBindings()) throw new IllegalArgumentException("维度仍有绑定关系，请先使用 unset 手动解绑：" + id);
        var path = storage(id);
        var staging = transactionPath("delete");
        detach(level(id));
        try {
            Files.move(path, staging);
            dimensions.remove(id);
            save();
        } catch (IOException | RuntimeException error) {
            restoreAfterFailure(id, path, staging, definition.toJson(), error);
            throw error;
        }
        cleanup(staging);
        changed();
        LOGGER.notice("已删除维度 {}", id);
    }

    private void restoreAfterFailure(Identifier id, Path path, Path staging, JsonObject original, Throwable failure) {
        try {
            var current = server.getLevel(key(id));
            if (current != null) detach(current);
            if (Files.exists(staging)) {
                DimensionFiles.deleteTree(path);
                Files.move(staging, path);
            }
            var restored = ManagedDimension.fromJson(original);
            dimensions.put(id, restored);
            attach(restored);
            save();
        } catch (IOException | RuntimeException error) {
            failure.addSuppressed(error);
            LOGGER.error("维度 {} 的操作回滚失败，原数据保留于 {}", id, staging, error);
        }
    }

    private Path transactionPath(String operation) throws IOException {
        Path parent = ModPaths.worldTemp(server, GlobalSettings.DIMENSION_MANAGEMENT_MODULE);
        Files.createDirectories(parent);
        return parent.resolve(operation + "-" + UUID.randomUUID());
    }

    private static void cleanup(Path path) {
        CompletableFuture.runAsync(() -> {
            try { DimensionFiles.deleteTree(path); }
            catch (IOException error) { LOGGER.warn("维度操作已完成，但临时目录清理失败：{}", path, error); }
        });
    }

    public void requireIdle(Identifier... ids) {
        for (Identifier id : ids) {
            if (busy.contains(id)) throw new IllegalArgumentException("维度正在执行导入：" + id);
            var level = server.getLevel(key(id));
            if (level != null && !level.players().isEmpty()) throw new IllegalArgumentException("维度 " + id + " 内有在线玩家，拒绝操作");
        }
    }

    private void requireAvailable(Identifier id) {
        protectVanilla(id);
        if (busy.contains(id) || dimensions.containsKey(id) || server.getLevel(key(id)) != null || Files.exists(storage(id), LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("目标维度 ID 已存在或正在导入，拒绝覆盖：" + id);
    }

    private static void protectVanilla(Identifier id) {
        if (key(id).equals(Level.OVERWORLD) || key(id).equals(Level.NETHER) || key(id).equals(Level.END))
            throw new IllegalArgumentException("禁止管理原版三大维度：" + id);
    }

    private ManagedDimension require(Identifier id) {
        var definition = dimensions.get(id);
        if (definition == null) throw new IllegalArgumentException("维度不属于本功能管理范围：" + id);
        return definition;
    }

    public ServerLevel level(Identifier id) {
        var level = server.getLevel(key(id));
        if (level == null) throw new IllegalArgumentException("维度未加载：" + id);
        return level;
    }

    private Path storage(Identifier id) {
        var path = ModPaths.dimensionStorage(server, id).toAbsolutePath().normalize();
        DimensionFiles.requireNoSymlinks(path);
        return path;
    }

    public static ResourceKey<Level> key(Identifier id) { return ResourceKey.create(Registries.DIMENSION, id); }

    private void validateBindings() {
        for (var definition : dimensions.values()) {
            if (definition.parent != null) {
                var parent = require(definition.parent);
                if (definition.kind == null || parent.parent != null || definition.nether != null || definition.end != null
                        || !definition.id.equals(definition.kind == ManagedDimension.Kind.NETHER ? parent.nether : parent.end))
                    throw new IllegalArgumentException("绑定关系不一致或超过一层：" + definition.id);
            } else if (definition.kind != null) throw new IllegalArgumentException("子维度缺少父维度：" + definition.id);
            if (definition.nether != null && definition.nether.equals(definition.end)) throw new IllegalArgumentException("下界和末地重复：" + definition.id);
            for (var kind : ManagedDimension.Kind.values()) {
                Identifier childId = kind == ManagedDimension.Kind.NETHER ? definition.nether : definition.end;
                if (childId != null) {
                    var child = require(childId);
                    if (!definition.id.equals(child.parent) || child.kind != kind || definition.id.equals(childId))
                        throw new IllegalArgumentException("子维度绑定关系不一致：" + childId);
                }
            }
        }
    }

    private void save() {
        var entries = new JsonArray();
        dimensions.values().forEach(definition -> entries.add(definition.toJson()));
        store.section(GlobalSettings.DIMENSION_MANAGEMENT_MODULE).set("dimensions", entries);
        store.saveAtomically();
    }

    public void send(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, DimensionsPayload.ID)) return;
        var entries = server.levelKeys().stream().map(key -> {
            var definition = dimensions.get(key.identifier());
            return new DimensionsPayload.Entry(key.identifier().toString(), definition == null ? "" : definition.nick);
        }).toList();
        ServerPlayNetworking.send(player, new DimensionsPayload(entries));
    }

    private void changed() {
        server.getPlayerList().getPlayers().forEach(this::send);
        top.csituka.youzaiworldcore.map.MapServerManager.refreshDimensions();
    }
}
