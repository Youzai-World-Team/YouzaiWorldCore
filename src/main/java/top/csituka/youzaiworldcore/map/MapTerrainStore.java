package top.csituka.youzaiworldcore.map;

import top.csituka.youzaiworldcore.util.DebugLogger;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

/** 世界地形 SQLite；区块数据与处理游标在同一事务提交。 */
public final class MapTerrainStore implements AutoCloseable {
    private static final int READ_LIMIT = 96;
    private final MapDatabase database;
    private final ExecutorService io = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("yzwc-map-read").factory());
    private final LinkedHashMap<MapTileKey, MapTile> cache = new LinkedHashMap<>(128, .75f, true);
    private final Map<MapTileKey, Miss> missing = new HashMap<>();
    private final Set<MapTileKey> interested = ConcurrentHashMap.newKeySet();
    private final Set<MapTileKey> reading = new HashSet<>();
    private final List<MapTileKey> scheduled = new ArrayList<>();
    private final ConcurrentHashMap<MapTileKey, ReadResult> completed = new ConcurrentHashMap<>();
    private volatile boolean closed;
    private record Miss(long retryAt, boolean confirmed) { }
    private record ReadResult(MapTileKey key, MapTile tile, boolean read, boolean captured, boolean failed) { }
    private record StoredTile(MapTileKey key, long revision, byte[] data) { }

    public MapTerrainStore(MapDatabase database) { this.database = database; }

    /** 回收后台结果，然后只为已排队的瓦片开启一个批次。 */
    public List<MapTileKey> tick() {
        var captured = new ArrayList<MapTileKey>();
        long now = System.currentTimeMillis();
        for (var entry : completed.entrySet()) {
            if (!completed.remove(entry.getKey(), entry.getValue())) continue;
            var result = entry.getValue();
            if (result.read()) reading.remove(result.key());
            interested.add(result.key());
            if (result.tile() == null) {
                if (!cache.containsKey(result.key())) missing.put(result.key(), new Miss(now + 10_000, !result.failed()));
            } else {
                missing.remove(result.key());
                var old = cache.get(result.key());
                if (old == null || old.revision() <= result.tile().revision()) cache.put(result.key(), result.tile());
                if (result.captured()) captured.add(result.key());
            }
        }
        while (cache.size() > MapServerSettings.cacheTiles) { var key = cache.keySet().iterator().next(); cache.remove(key); interested.remove(key); }
        if (missing.size() > MapServerSettings.cacheTiles) { missing.keySet().forEach(interested::remove); missing.clear(); }
        missing.entrySet().removeIf(entry -> {
            if (entry.getValue().retryAt() > now) return false;
            interested.remove(entry.getKey()); return true;
        });
        if (!scheduled.isEmpty() && !closed) {
            var batch = List.copyOf(scheduled);
            scheduled.clear();
            io.execute(() -> readBatch(batch));
        }
        return captured;
    }

    MapTile cached(MapTileKey key) { return cache.get(key); }

    boolean knownMissing(MapTileKey key) {
        var miss = missing.get(key);
        return miss != null && miss.confirmed();
    }

    /** 缓存未命中时先查 SQLite，后台读取队列有界。 */
    boolean queueRead(MapTileKey key) {
        if (reading.contains(key) || missing.containsKey(key)) return true;
        if (closed || reading.size() >= READ_LIMIT) return false;
        reading.add(key);
        interested.add(key);
        scheduled.add(key);
        return true;
    }

    private void readBatch(List<MapTileKey> batch) {
        try {
            var rows = database.read(db -> {
                var stored = new ArrayList<StoredTile>();
                try (var sql = db.prepareStatement(
                        "SELECT revision,data FROM tiles WHERE dimension=? AND layer=? AND height=? AND x=? AND z=?")) {
                    for (var key : batch) {
                        bind(sql, key, 1);
                        try (var result = sql.executeQuery()) {
                            stored.add(result.next() ? new StoredTile(key, result.getLong(1), result.getBytes(2))
                                    : new StoredTile(key, 0, null));
                        }
                    }
                }
                return stored;
            });
            for (var row : rows) {
                try {
                    var tile = row.data() == null ? null : MapBinaryCodec.tile(row.key(), row.revision(), row.data());
                    complete(new ReadResult(row.key(), tile, true, false, false));
                } catch (RuntimeException error) {
                    DebugLogger.SERVER.exception("MapTerrainStore", "解码地图瓦片", error);
                    complete(new ReadResult(row.key(), null, true, false, true));
                }
            }
        } catch (RuntimeException error) {
            DebugLogger.SERVER.exception("MapTerrainStore", "批量读取地图 SQLite", error);
            for (var key : batch) complete(new ReadResult(key, null, true, false, true));
        }
    }

    private void complete(ReadResult result) {
        completed.merge(result.key(), result, (old, next) -> {
            var tile = old.tile() != null && (next.tile() == null || old.tile().revision() > next.tile().revision())
                    ? old.tile() : next.tile();
            return new ReadResult(next.key(), tile, old.read() || next.read(),
                    old.captured() || next.captured(), old.failed() || next.failed());
        });
    }
    public List<MapTileKey> savedSlices(String dimension, int x, int z) {
        return database.read(db -> {
            var keys = new ArrayList<MapTileKey>();
            try (var sql = db.prepareStatement("SELECT layer,height FROM tiles WHERE dimension=? AND x=? AND z=? AND layer IN ('CAVE','FIXED')")) {
                sql.setString(1, dimension); sql.setInt(2, x); sql.setInt(3, z);
                try (var rows = sql.executeQuery()) { while (rows.next()) keys.add(new MapTileKey(dimension, MapLayer.valueOf(rows.getString(1)), rows.getInt(2), x, z)); }
            }
            return keys;
        });
    }
    public String sourceStamp(String dimension, int x, int z) {
        return database.read(db -> {
            try (var sql = db.prepareStatement("SELECT stamp FROM source_chunks WHERE dimension=? AND x=? AND z=?")) {
                sql.setString(1, dimension); sql.setInt(2, x); sql.setInt(3, z);
                try (var rows = sql.executeQuery()) { return rows.next() ? rows.getString(1) : ""; }
            }
        });
    }
    /** 仅由磁盘区块采集线程调用；失败不推进区块处理标记。 */
    public void putChunk(String dimension, int x, int z, String stamp, List<MapTile> tiles, boolean requested) {
        var changed = database.transaction(db -> {
            var result = new ArrayList<MapTile>();
            long revision;
            try (var sql = db.createStatement(); var rows = sql.executeQuery("SELECT value FROM sequence WHERE id=1")) { rows.next(); revision = rows.getLong(1); }
            try (var query = db.prepareStatement("SELECT data FROM tiles WHERE dimension=? AND layer=? AND height=? AND x=? AND z=?");
                 var insert = db.prepareStatement("INSERT INTO tiles VALUES(?,?,?,?,?,?,?) ON CONFLICT(dimension,layer,height,x,z) DO UPDATE SET revision=excluded.revision,data=excluded.data")) {
                for (var tile : tiles) {
                    byte[] data = MapBinaryCodec.tile(tile); bind(query, tile.key(), 1);
                    try (var rows = query.executeQuery()) { if (rows.next() && Arrays.equals(data, rows.getBytes(1))) continue; }
                    bind(insert, tile.key(), 1); insert.setLong(6, ++revision); insert.setBytes(7, data); insert.executeUpdate();
                    result.add(new MapTile(tile.key(), revision, tile.colors(), tile.heights(), tile.lights(), tile.biomeIndices(), tile.biomes(), tile.biomeColors()));
                }
            }
            try (var sql = db.prepareStatement("UPDATE sequence SET value=? WHERE id=1")) { sql.setLong(1, revision); sql.executeUpdate(); }
            try (var sql = db.prepareStatement("INSERT INTO source_chunks VALUES(?,?,?,?) ON CONFLICT(dimension,x,z) DO UPDATE SET stamp=excluded.stamp")) {
                sql.setString(1, dimension); sql.setInt(2, x); sql.setInt(3, z); sql.setString(4, stamp); sql.executeUpdate();
            }
            return result;
        });
        for (var tile : changed) {
            if (requested || interested.contains(tile.key())) complete(new ReadResult(tile.key(), tile, false, true, false));
        }
    }
    private static void bind(PreparedStatement sql, MapTileKey key, int index) throws SQLException {
        sql.setString(index, key.dimension()); sql.setString(index + 1, key.layer().name()); sql.setInt(index + 2, key.height());
        sql.setInt(index + 3, key.chunkX()); sql.setInt(index + 4, key.chunkZ());
    }
    @Override public void close() {
        closed = true; io.shutdown();
        try { if (!io.awaitTermination(30, TimeUnit.SECONDS)) throw new IllegalStateException("地图读取线程未结束"); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IllegalStateException(error); }
    }
}
