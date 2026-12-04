package top.csituka.youzaiworldcore.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 从近到远循环处理已加载区块，避免地图首次打开集中扫描整个视距。 */
public final class MapScanPattern {
    public record Offset(int x, int z) { }
    /** 矩形视口按同心区块边框访问，裁掉超出矩形的边，无需按视口面积分配列表。 */
    static final class Rectangle {
        private final int width, height, centerX, centerZ;
        private final int[] counts;

        Rectangle(int width, int height) {
            this.width = width;
            this.height = height;
            centerX = width / 2;
            centerZ = height / 2;
            counts = new int[Math.max(centerX, centerZ) + 1];
            for (int ring = 0; ring < counts.length; ring++) {
                int columns = Math.min(width - 1, centerX + ring) - Math.max(0, centerX - ring) + 1;
                int rows = Math.min(height - 1, centerZ + ring) - Math.max(0, centerZ - ring) + 1;
                counts[ring] = columns * rows;
            }
        }

        int size() { return width * height; }

        Offset at(int index) {
            if (index == 0) return new Offset(centerX, centerZ);
            int found = java.util.Arrays.binarySearch(counts, index + 1);
            int ring = found < 0 ? -found - 1 : found;
            int slot = index - counts[ring - 1];
            int left = Math.max(0, centerX - ring), right = Math.min(width - 1, centerX + ring);
            int top = centerZ - ring, bottom = centerZ + ring;
            int rowWidth = right - left + 1;
            if (top >= 0) {
                if (slot < rowWidth) return new Offset(left + slot, top);
                slot -= rowWidth;
            }
            if (bottom < height) {
                if (slot < rowWidth) return new Offset(left + slot, bottom);
                slot -= rowWidth;
            }
            int first = centerX - ring >= 0 ? left : right;
            int columns = centerX - ring >= 0 && centerX + ring < width ? 2 : 1;
            return new Offset(slot % columns == 0 ? first : right, Math.max(0, top + 1) + slot / columns);
        }
    }

    private static final Map<Integer, List<Offset>> CACHE = new HashMap<>();
    private MapScanPattern() { }

    /** @return 指定半径内按距离排序的固定偏移表 */
    public static synchronized List<Offset> offsets(int radius) {
        int bounded = Math.clamp(radius, 1, 32);
        return CACHE.computeIfAbsent(bounded, value -> {
            List<Offset> offsets = new ArrayList<>();
            for (int z = -value; z <= value; z++) for (int x = -value; x <= value; x++) offsets.add(new Offset(x, z));
            offsets.sort(Comparator.comparingInt(offset -> offset.x * offset.x + offset.z * offset.z));
            return List.copyOf(offsets);
        });
    }
}
