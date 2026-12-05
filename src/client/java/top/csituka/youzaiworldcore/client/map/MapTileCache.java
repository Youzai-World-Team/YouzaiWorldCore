package top.csituka.youzaiworldcore.client.map;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.map.MapBinaryCodec;
import top.csituka.youzaiworldcore.map.MapDatabase;
import top.csituka.youzaiworldcore.map.MapLayer;
import top.csituka.youzaiworldcore.map.MapTile;
import top.csituka.youzaiworldcore.map.MapTileKey;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 只读取画布附近的 SQLite 瓦片；磁盘数据按存档隔离并长期保留。 */
public final class MapTileCache {
    private static final int PAGE_SIZE = 8;
    private static final int WRITE_BATCH = 128;
    private static final String PAGE_COLUMNS = "?,".repeat(PAGE_SIZE - 1) + "?";

    private record Slice(String dimension, MapLayer layer, int height) { }
    private record PageKey(Slice slice, int x, int z) { }
    private record ReadArea(Slice slice, Region region, boolean withSurface) { }
    private record Saved(String world, MapTileKey key) { }
    private record StoredTile(MapTileKey key, long revision, byte[] data) { }

    private static final class Page {
        private final Long2ObjectOpenHashMap<MapTile> tiles = new Long2ObjectOpenHashMap<>();
        private long revision;
        private boolean loaded;
    }

    /** 覆盖画布和边缘取样所需的区块范围。 */
    record Region(int minX, int minZ, int maxX, int maxZ) {
        static Region of(MapView view, int padding) {
            double cos = Math.abs(Math.cos(view.angle())), sin = Math.abs(Math.sin(view.angle()));
            double rx = (view.width() * cos + view.height() * sin) / (2 * view.scale()) + padding;
            double rz = (view.width() * sin + view.height() * cos) / (2 * view.scale()) + padding;
            return new Region(chunk(view.centerX() - rx), chunk(view.centerZ() - rz),
                    chunk(view.centerX() + rx), chunk(view.centerZ() + rz));
        }

        private static int chunk(double block) {
            return (int) Math.clamp(Math.floor(block / 16), -MapTileKey.CHUNK_LIMIT, MapTileKey.CHUNK_LIMIT);
        }
    }

    private final Map<Slice, Long2ObjectOpenHashMap<Page>> slices = new HashMap<>();
    private ReadArea lastLoaded;
    private final ExecutorService io = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("yzwc-client-map-db").factory());
    private final ConcurrentHashMap<Saved, MapTile> dirty = new ConcurrentHashMap<>();
    private final AtomicBoolean writing = new AtomicBoolean();
    private volatile RuntimeException failure;
    private volatile boolean closing;
    private volatile long epoch;
    private boolean reading;
    private String world = "";
    private long revision;

    public static long position(int x, int z) { return (x & 0xFFFFFFFFL) | ((long) z << 32); }

    public void put(MapTile tile) {
        checkFailure();
        if (tile.sameContents(get(tile.key()))) return;
        remember(tile);
        if (!world.isEmpty()) {
            dirty.put(new Saved(world, tile.key()), tile);
            flush();
        }
    }

    private void remember(MapTile tile) {
        var key = tile.key();
        var page = pageForWrite(new Slice(key.dimension(), key.layer(), key.height()),
                page(key.chunkX()), page(key.chunkZ()));
        page.tiles.put(position(key.chunkX(), key.chunkZ()), tile);
        page.revision = ++revision;
    }

    /** 只切换内存视图；旧世界数据留在数据库，后台结果按代号隔离。 */
    public void selectWorld(String identity) {
        clear();
        world = identity;
    }

    /** 每次只提交离视口中心最近的未读页，拖动或切层时无需清理后台请求队列。 */
    void load(String dimension, MapLayer layer, int height, Region region, boolean withSurface) {
        if (reading || world.isEmpty() || closing || failure != null) return;
        var slice = new Slice(dimension, layer, height);
        var area = new ReadArea(slice, region, withSurface);
        if (area.equals(lastLoaded)) return;
        var surfaceSlice = new Slice(dimension, MapLayer.SURFACE, 0);
        var active = slices.get(slice);
        var above = withSurface ? slices.get(surfaceSlice) : null;
        PageKey requested = null;
        PageKey surface = null;
        double nearest = Double.POSITIVE_INFINITY;
        double centerX = (region.minX + region.maxX) / 2.0, centerZ = (region.minZ + region.maxZ) / 2.0;
        for (int z = page(region.minZ); z <= page(region.maxZ); z++) {
            for (int x = page(region.minX); x <= page(region.maxX); x++) {
                double dx = x * PAGE_SIZE + (PAGE_SIZE - 1) / 2.0 - centerX;
                double dz = z * PAGE_SIZE + (PAGE_SIZE - 1) / 2.0 - centerZ;
                double distance = dx * dx + dz * dz;
                if (distance >= nearest) continue;
                long position = position(x, z);
                boolean needsTile = !loaded(active, position);
                boolean needsSurface = withSurface && !loaded(above, position);
                if (needsTile || needsSurface) {
                    requested = needsTile ? new PageKey(slice, x, z) : null;
                    surface = needsSurface ? new PageKey(surfaceSlice, x, z) : null;
                    nearest = distance;
                }
            }
        }
        if (requested == null && surface == null) {
            lastLoaded = area;
            return;
        }
        var keys = requested == null ? List.of(surface) : surface == null ? List.of(requested) : List.of(requested, surface);
        String identity = world;
        long ticket = epoch;
        var database = MapSettings.database();
        reading = true;
        io.execute(() -> {
            var batch = new HashMap<MapTileKey, MapTile>();
            try {
                if (epoch == ticket) {
                    var rows = database.read(db -> {
                        var stored = new ArrayList<StoredTile>();
                        try (var sql = db.prepareStatement("""
                                SELECT x,z,revision,data FROM client_tiles
                                WHERE world=? AND dimension=? AND layer=? AND height=?
                                    AND x IN (%s) AND z BETWEEN ? AND ?
                                """.formatted(PAGE_COLUMNS))) {
                            for (var key : keys) {
                                int x = key.x * PAGE_SIZE, z = key.z * PAGE_SIZE;
                                sql.setString(1, identity);
                                sql.setString(2, key.slice.dimension);
                                sql.setString(3, key.slice.layer.name());
                                sql.setInt(4, key.slice.height);
                                // 每列单独查找，复合索引可同时约束 X 与 Z。
                                for (int column = 0; column < PAGE_SIZE; column++)
                                    sql.setInt(5 + column, x + column);
                                sql.setInt(5 + PAGE_SIZE, z);
                                sql.setInt(6 + PAGE_SIZE, z + PAGE_SIZE - 1);
                                try (var result = sql.executeQuery()) {
                                    while (result.next()) {
                                        var tileKey = new MapTileKey(key.slice.dimension, key.slice.layer, key.slice.height,
                                                result.getInt(1), result.getInt(2));
                                        stored.add(new StoredTile(tileKey, result.getLong(3), result.getBytes(4)));
                                    }
                                }
                            }
                        }
                        return stored;
                    });
                    for (var row : rows) {
                        if (epoch != ticket) break;
                        batch.put(row.key, MapBinaryCodec.tile(row.key, row.revision, row.data));
                    }
                    // 刷新或快速重连时，尚在写入队列中的瓦片也属于本页。
                    dirty.forEach((saved, tile) -> {
                        if (!identity.equals(saved.world)) return;
                        for (var key : keys) {
                            var tileKey = saved.key;
                            if (key.slice.dimension.equals(tileKey.dimension()) && key.slice.layer == tileKey.layer()
                                    && key.slice.height == tileKey.height() && key.x == page(tileKey.chunkX())
                                    && key.z == page(tileKey.chunkZ())) {
                                batch.put(tileKey, tile);
                                break;
                            }
                        }
                    });
                }
            } catch (RuntimeException error) {
                fail(error);
            }
            Minecraft.getInstance().execute(() -> {
                reading = false;
                if (epoch != ticket || failure != null) return;
                for (var tile : batch.values()) {
                    if (get(tile.key()) == null) remember(tile);
                }
                for (var key : keys) pageForWrite(key.slice, key.x, key.z).loaded = true;
            });
        });
    }

    private static boolean loaded(Long2ObjectMap<Page> pages, long position) {
        var page = pages == null ? null : pages.get(position);
        return page != null && page.loaded;
    }

    private Page pageForWrite(Slice slice, int x, int z) {
        var pages = slices.computeIfAbsent(slice, ignored -> new Long2ObjectOpenHashMap<>());
        return pages.computeIfAbsent(position(x, z), ignored -> new Page());
    }

    private synchronized void flush() {
        if (closing || dirty.isEmpty() || !writing.compareAndSet(false, true)) return;
        var database = MapSettings.database();
        io.execute(() -> {
            try {
                writeBatch(database);
            } catch (RuntimeException error) {
                fail(error);
            } finally {
                writing.set(false);
                // 每批给已排队的视口读取让路。
                if (failure == null) flush();
            }
        });
    }

    private void writeBatch(MapDatabase database) {
        var batch = dirty.entrySet().stream().limit(WRITE_BATCH)
                .map(entry -> Map.entry(entry.getKey(), entry.getValue())).toList();
        if (batch.isEmpty()) return;
        var data = batch.stream().map(entry -> MapBinaryCodec.tile(entry.getValue())).toList();
        database.transaction(db -> {
            try (var sql = db.prepareStatement("INSERT INTO client_tiles VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(world,dimension,layer,height,x,z) DO UPDATE SET revision=excluded.revision,data=excluded.data")) {
                for (int i = 0; i < batch.size(); i++) {
                    var entry = batch.get(i);
                    var saved = entry.getKey();
                    var key = saved.key;
                    sql.setString(1, saved.world);
                    sql.setString(2, key.dimension());
                    sql.setString(3, key.layer().name());
                    sql.setInt(4, key.height());
                    sql.setInt(5, key.chunkX());
                    sql.setInt(6, key.chunkZ());
                    sql.setLong(7, entry.getValue().revision());
                    sql.setBytes(8, data.get(i));
                    sql.addBatch();
                }
                sql.executeBatch();
            }
            return null;
        });
        batch.forEach(entry -> dirty.remove(entry.getKey(), entry.getValue()));
    }

    Long2ObjectMap<MapTile> snapshot(String dimension, MapLayer layer, int height, Region region) {
        var snapshot = new Long2ObjectOpenHashMap<MapTile>();
        var pages = slices.get(new Slice(dimension, layer, height));
        if (pages == null) return snapshot;
        for (int z = page(region.minZ); z <= page(region.maxZ); z++) {
            for (int x = page(region.minX); x <= page(region.maxX); x++) {
                var page = pages.get(position(x, z));
                if (page != null) snapshot.putAll(page.tiles);
            }
        }
        return snapshot;
    }

    long revision(String dimension, MapLayer layer, int height, Region region) {
        var pages = slices.get(new Slice(dimension, layer, height));
        if (pages == null) return 0;
        long latest = 0;
        for (int z = page(region.minZ); z <= page(region.maxZ); z++) {
            for (int x = page(region.minX); x <= page(region.maxX); x++) {
                var page = pages.get(position(x, z));
                if (page != null) latest = Math.max(latest, page.revision);
            }
        }
        return latest;
    }

    public MapTile get(MapTileKey key) {
        var pages = slices.get(new Slice(key.dimension(), key.layer(), key.height()));
        var page = pages == null ? null : pages.get(position(page(key.chunkX()), page(key.chunkZ())));
        return page == null ? null : page.tiles.get(position(key.chunkX(), key.chunkZ()));
    }

    long epoch() { return epoch; }
    public void clear() { epoch++; slices.clear(); lastLoaded = null; }
    public void checkFailure() { if (failure != null) throw failure; }
    private void fail(RuntimeException error) {
        failure = error;
        DebugLogger.CLIENT.exception("MapTileCache", "读写客户端地图 SQLite", error);
    }

    /** 退出游戏时等待已接收瓦片落盘；断线不停止存储线程。 */
    public void close() {
        synchronized (this) {
            closing = true;
            var database = MapSettings.database();
            io.execute(() -> {
                try {
                    while (failure == null && !dirty.isEmpty()) writeBatch(database);
                } catch (RuntimeException error) {
                    fail(error);
                }
            });
            io.shutdown();
        }
        try {
            if (!io.awaitTermination(30, TimeUnit.SECONDS)) throw new IllegalStateException("地图 SQLite 写入未完成");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(error);
        }
        checkFailure();
    }

    private static int page(int chunk) { return Math.floorDiv(chunk, PAGE_SIZE); }
}
