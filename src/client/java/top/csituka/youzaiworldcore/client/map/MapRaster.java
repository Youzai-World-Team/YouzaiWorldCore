package top.csituka.youzaiworldcore.client.map;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.map.MapSampler;
import top.csituka.youzaiworldcore.map.MapTile;
import top.csituka.youzaiworldcore.map.MapTileKey;

import java.util.Map;

/** 地图纹理使用的纯快照着色逻辑，不访问 Minecraft 世界或 GPU。 */
public final class MapRaster {
    /** 可安全传入后台合成线程的着色参数。 */
    public record Style(MapSettings.Overlay overlay, boolean lighting, int skyDarken, double gamma,
                        int unknown, int empty, Map<Long, Integer> loadLevels) { }

    private final Long2ObjectMap<MapTile> tiles;
    private final Long2ObjectMap<MapTile> surface;
    private final Style style;
    private final int unknownShade;
    private final Long2BooleanOpenHashMap underground;

    MapRaster(Long2ObjectMap<MapTile> tiles, Long2ObjectMap<MapTile> surface, Style style) {
        this.tiles = tiles;
        this.surface = surface;
        this.style = style;
        unknownShade = MapSampler.shade(style.unknown(), 0.95);
        underground = surface == null ? null : new Long2BooleanOpenHashMap();
    }

    /** 缺失洞穴瓦片时显示地表；已采样的虚空仍用空地形颜色。 */
    int color(double blockX, double blockZ, double outline) {
        int x = (int) Math.floor(blockX), z = (int) Math.floor(blockZ);
        int chunkX = x >> 4, chunkZ = z >> 4;
        long position = MapTileCache.position(chunkX, chunkZ);
        if (style.overlay() == MapSettings.Overlay.LOAD_STATE) {
            Integer level = style.loadLevels().get(position);
            if (level == null) return style.unknown();
            if (level <= 31) return 0xFF59B98B;
            if (level == 32) return 0xFF5D9BC5;
            if (level == 33) return 0xFFE1BB6B;
            return 0xFF957FAA;
        }
        MapTile tile = tiles.get(position);
        boolean cave = surface != null && tile != null;
        var neighbors = tiles;
        if (tile == null && surface != null) {
            tile = surface.get(position);
            neighbors = surface;
        }
        if (tile == null) return ((chunkX + chunkZ) & 1) == 0 ? style.unknown() : unknownShade;

        int localX = x & 15, localZ = z & 15;
        int pixel = MapTileKey.pixelIndex(x, z);
        int color = style.overlay() == MapSettings.Overlay.BIOME
                ? tile.biomeColor(pixel) : terrain(tile, neighbors, pixel, x, z, localX, localZ);
        if (cave) {
            double dx = blockX - (chunkX << 4), dz = blockZ - (chunkZ << 4);
            if (Math.min(Math.min(dx, 16 - dx), Math.min(dz, 16 - dz)) < outline
                    && underground(position) && exposedEdge(chunkX, chunkZ, dx, dz, outline))
                color = outline(color);
        }
        return color;
    }

    private int terrain(MapTile tile, Long2ObjectMap<MapTile> neighbors, int pixel, int x, int z, int localX, int localZ) {
        int color = tile.colors()[pixel];
        if ((color >>> 24) == 0) return style.empty();
        int elevation = tile.heights()[pixel];
        int west = localX == 0 ? height(neighbors, x - 1, z, elevation) : height(tile, pixel - 1, elevation);
        int north = localZ == 0 ? height(neighbors, x, z - 1, elevation) : height(tile, pixel - 16, elevation);
        double shade = 0.93 + Math.clamp(west + north - 2 * elevation, -6, 6) * 0.022;
        if (style.lighting()) {
            int light = Byte.toUnsignedInt(tile.lights()[pixel]);
            int brightness = Math.max(light & 15, Math.max(0, (light >>> 4) - style.skyDarken()));
            double ambient = tile.key().dimension().equals("minecraft:the_nether") ? 0.48 : 0.25;
            shade *= Math.min(1, ambient + brightness / 15.0 * (1 - ambient) + style.gamma() * 0.3);
        }
        return MapSampler.shade(color, shade);
    }

    // 仅在地下区域与外部相接的边上绘制，两块地下瓦片之间不描线。
    private boolean exposedEdge(int chunkX, int chunkZ, double x, double z, double width) {
        return (x < width && !underground(MapTileCache.position(chunkX - 1, chunkZ)))
                || (16 - x < width && !underground(MapTileCache.position(chunkX + 1, chunkZ)))
                || (z < width && !underground(MapTileCache.position(chunkX, chunkZ - 1)))
                || (16 - z < width && !underground(MapTileCache.position(chunkX, chunkZ + 1)));
    }

    private boolean underground(long position) {
        if (underground.containsKey(position)) return underground.get(position);
        var tile = tiles.get(position);
        var above = surface.get(position);
        boolean found = false;
        if (tile != null) {
            for (int pixel = 0; pixel < MapTile.PIXELS; pixel++) {
                int y = tile.heights()[pixel];
                if (y != MapTile.VOID_HEIGHT && (above == null || above.heights()[pixel] > y)) {
                    found = true;
                    break;
                }
            }
        }
        underground.put(position, found);
        return found;
    }

    private static int outline(int color) {
        int red = (((color >>> 16 & 255) * 5) + 173 * 3) / 8;
        int green = (((color >>> 8 & 255) * 5) + 154 * 3) / 8;
        int blue = (((color & 255) * 5) + 219 * 3) / 8;
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int height(Long2ObjectMap<MapTile> tiles, int x, int z, int fallback) {
        var tile = tiles.get(MapTileCache.position(x >> 4, z >> 4));
        return tile == null ? fallback : height(tile, MapTileKey.pixelIndex(x, z), fallback);
    }

    private static int height(MapTile tile, int pixel, int fallback) {
        int height = tile.heights()[pixel];
        return height == MapTile.VOID_HEIGHT ? fallback : height;
    }
}
