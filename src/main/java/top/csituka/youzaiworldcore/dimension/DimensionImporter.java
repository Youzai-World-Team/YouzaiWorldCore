package top.csituka.youzaiworldcore.dimension;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.worldupdate.UpgradeProgress;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelStorageSource;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.ModPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/** 仅导入指定维度；原版文件升级只作用于临时副本，始终保留源存档。 */
@SuppressWarnings("null")
public final class DimensionImporter {
    private static final Pattern REGION = Pattern.compile("r\\.(-?[0-9]+)\\.(-?[0-9]+)\\.mca");
    public record Prepared(ManagedDimension definition, Path directory, Path temporary) implements AutoCloseable {
        @Override public void close() throws IOException { DimensionFiles.deleteTree(temporary); }
    }
    private DimensionImporter() { }

    /** 可在工作线程调用；解码注册表只读，目标注册和配置提交由服务器线程完成。 */
    public static Prepared prepare(MinecraftServer server, String folder, Identifier sourceId, Identifier targetId,
            boolean importEntity) throws IOException {
        if (folder.isBlank() || folder.equals(".") || folder.equals("..") || folder.contains("/") || folder.contains("\\"))
            throw new IllegalArgumentException("存档目录名称必须是 import_saves 下的直接子目录名");
        Path source = ModPaths.dimensionImportRoot().resolve(folder);
        DimensionFiles.requireNoSymlinks(source);
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) throw new IOException("源存档不存在：" + folder);
        if (Files.exists(source.resolve("session.lock")) && net.minecraft.util.DirectoryLock.isLocked(source))
            throw new IOException("源存档正在使用中，不能导入：" + folder);
        Path original = sourceDimension(source, sourceId);
        Path parent = ModPaths.worldTemp(server, GlobalSettings.DIMENSION_MANAGEMENT_MODULE).resolve("import-" + UUID.randomUUID());
        Path copy = parent.resolve("save");
        Files.createDirectories(copy);
        try {
            copyOptionalFile(source.resolve("level.dat"), copy.resolve("level.dat"));
            copyOptionalFile(source.resolve("level.dat_old"), copy.resolve("level.dat_old"));
            if (!Files.exists(copy.resolve("level.dat")) && !Files.exists(copy.resolve("level.dat_old"))) throw new IOException("源存档缺少 level.dat");
            if (Files.isDirectory(source.resolve("data"))) DimensionFiles.copyTree(source.resolve("data"), copy.resolve("data"));
            if (original.equals(source)) {
                for (String name : new String[]{"region", "entities", "poi"}) {
                    if (name.equals("entities") && !importEntity) continue;
                    if (Files.isDirectory(source.resolve(name))) DimensionFiles.copyTree(source.resolve(name), copy.resolve(name));
                }
            } else {
                DimensionFiles.copyTree(original, copy.resolve(source.relativize(original)));
            }
            var storage = LevelStorageSource.createDefault(parent);
            try (var access = storage.createAccess("save")) {
                Dynamic<?> tag = access.getUnfixedDataTagWithFallback();
                int version = NbtUtils.getDataVersion(tag);
                if (version > SharedConstants.getCurrentVersion().dataVersion().version()) throw new IOException("源存档版本高于当前服务器，原版不支持降级");
                DataFixers.getFileFixer().fix(access, tag, new UpgradeProgress.Noop());
            }
            Path directory = sourceDimension(copy, sourceId);
            ManagedDimension definition = readDefinition(server, source, copy, sourceId, targetId);
            if (!importEntity) DimensionFiles.deleteTree(directory.resolve("entities"));
            validateRegions(server, directory, sourceId, importEntity);
            return new Prepared(definition, directory, parent);
        } catch (IOException | RuntimeException error) {
            try { DimensionFiles.deleteTree(parent); } catch (IOException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    private static ManagedDimension readDefinition(MinecraftServer server, Path original, Path copy, Identifier sourceId, Identifier targetId) throws IOException {
        Path metadata = original.resolve("data/yzwc/data/" + GlobalSettings.DIMENSION_MANAGEMENT_MODULE + "/data.json");
        if (Files.isRegularFile(metadata, LinkOption.NOFOLLOW_LINKS)) {
            DimensionFiles.requireNoSymlinks(metadata);
            JsonObject root = JsonParser.parseString(Files.readString(metadata)).getAsJsonObject();
            var section = root.getAsJsonObject(GlobalSettings.DIMENSION_MANAGEMENT_MODULE);
            if (section != null && section.has("dimensions")) for (var entry : section.getAsJsonArray("dimensions")) {
                var source = ManagedDimension.fromJson(entry.getAsJsonObject());
                if (!source.id.equals(sourceId)) continue;
                DimensionTemplates.decode(server, source.context);
                var result = new ManagedDimension(targetId, source.template, source.context, source.seed, source.structures);
                result.nick = source.nick;
                result.spawn = source.spawn;
                result.exit = source.exit;
                result.initialized = source.initialized;
                return result;
            }
        }
        Path settings = WorldGenSettings.TYPE.id().withSuffix(".dat").resolveAgainst(copy.resolve("data"));
        CompoundTag saved = NbtIo.readCompressed(settings, NbtAccounter.unlimitedHeap());
        var fixed = DataFixTypes.SAVED_DATA_WORLD_GEN_SETTINGS.updateToCurrentVersion(server.getFixerUpper(),
                new Dynamic<>(NbtOps.INSTANCE, saved), NbtUtils.getDataVersion(saved));
        var data = fixed.get("data");
        var context = data.get("dimensions").get(sourceId.toString()).result()
                .orElseThrow(() -> new IOException("源存档没有指定维度的生成配置：" + sourceId));
        // NBT 的 ByteTag 布尔值不能直接 convert(JsonOps)，必须经原版 Codec 规范化。
        var stem = LevelStem.CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, server.registryAccess()), context.getValue()).getOrThrow();
        JsonObject json = LevelStem.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), stem).getOrThrow().getAsJsonObject();
        DimensionTemplates.decode(server, json);
        WorldOptions options = WorldOptions.CODEC.codec().parse(data.result().orElseThrow()).getOrThrow();
        return new ManagedDimension(targetId, "imported", json, options.seed(), options.generateStructures());
    }

    private static Path sourceDimension(Path world, Identifier id) throws IOException {
        Path nativePath = DimensionType.getStorageFolder(DimensionManager.key(id), world).normalize();
        DimensionFiles.requireNoSymlinks(nativePath);
        if (Files.isDirectory(nativePath, LinkOption.NOFOLLOW_LINKS)) return nativePath;
        Path old = switch (id.toString()) {
            case "minecraft:overworld" -> world;
            case "minecraft:the_nether" -> world.resolve("DIM-1");
            case "minecraft:the_end" -> world.resolve("DIM1");
            default -> nativePath;
        };
        DimensionFiles.requireNoSymlinks(old);
        if (Files.isDirectory(old, LinkOption.NOFOLLOW_LINKS) && (!old.equals(world) || Files.isDirectory(old.resolve("region")))) return old;
        throw new IOException("源维度目录不存在：" + id);
    }

    private static void copyOptionalFile(Path source, Path target) throws IOException {
        DimensionFiles.requireNoSymlinks(source);
        if (Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) Files.copy(source, target);
    }

    /** 提前检查区块、实体与 POI 的区域文件；不允许实体类型缺失后静默丢弃实体。 */
    private static void validateRegions(MinecraftServer server, Path directory, Identifier id, boolean importEntity) throws IOException {
        for (String kind : importEntity ? new String[]{"region", "entities", "poi"} : new String[]{"region", "poi"}) {
            Path folder = directory.resolve(kind);
            if (!Files.isDirectory(folder)) continue;
            var info = new RegionStorageInfo("dimension-import", DimensionManager.key(id), kind);
            try (var storage = new RegionFileStorage(info, folder, false); var files = Files.list(folder)) {
                for (Path file : files.toList()) {
                    var match = REGION.matcher(file.getFileName().toString());
                    if (!match.matches()) continue;
                    int regionX = Integer.parseInt(match.group(1)), regionZ = Integer.parseInt(match.group(2));
                    for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) {
                        var pos = new ChunkPos(regionX * 32 + x, regionZ * 32 + z);
                        CompoundTag chunk = storage.read(pos);
                        if (chunk == null) continue;
                        if (NbtUtils.getDataVersion(chunk) > SharedConstants.getCurrentVersion().dataVersion().version())
                            throw new IOException("源 " + kind + " 区块数据版本高于当前服务器：" + pos);
                        if (kind.equals("entities")) validateEntities(server, chunk, pos);
                        if (kind.equals("region") && !importEntity) {
                            boolean changed = chunk.contains("Entities") || chunk.contains("entities");
                            chunk.remove("Entities"); chunk.remove("entities");
                            var legacy = chunk.getCompound("Level");
                            if (legacy.isPresent() && legacy.get().contains("Entities")) {
                                legacy.get().remove("Entities"); changed = true;
                            }
                            if (changed) storage.write(pos, chunk);
                        }
                    }
                }
                storage.flush();
            }
        }
    }

    private static void validateEntities(MinecraftServer server, CompoundTag chunk, ChunkPos pos) throws IOException {
        var fixed = DataFixTypes.ENTITY_CHUNK.updateToCurrentVersion(server.getFixerUpper(), new Dynamic<>(NbtOps.INSTANCE, chunk),
                NbtUtils.getDataVersion(chunk)).getValue();
        if (!(fixed instanceof CompoundTag upgraded)) throw new IOException("实体区块不是 NBT 对象：" + pos);
        var stored = upgraded.read("Position", ChunkPos.CODEC);
        if (stored.isEmpty() || !stored.get().equals(pos)) throw new IOException("实体区块坐标错误：" + pos);
        if (upgraded.contains("Entities") && upgraded.getList("Entities").isEmpty()) throw new IOException("Entities 必须为实体列表：" + pos);
        for (var tag : upgraded.getListOrEmpty("Entities")) {
            if (!(tag instanceof CompoundTag entity)) throw new IOException("实体列表包含非法 NBT：" + pos);
            validateEntity(entity);
        }
    }

    private static void validateEntity(CompoundTag entity) throws IOException {
        String type = entity.getString("id").orElse("");
        var id = Identifier.tryParse(type);
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id))
            throw new IOException("源实体类型不存在或对应模组未安装：" + type + "；请安装对应模组，或设置 importEntity=false");
        if (entity.contains("Passengers") && entity.getList("Passengers").isEmpty()) throw new IOException("Passengers 必须为实体列表：" + type);
        for (var tag : entity.getListOrEmpty("Passengers")) {
            if (!(tag instanceof CompoundTag passenger)) throw new IOException("乘客列表包含非法实体：" + type);
            validateEntity(passenger);
        }
    }
}
