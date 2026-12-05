package top.csituka.youzaiworldcore.client.dynamiclight;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 不可变的动态光场；区块编译线程只读取快照，不访问活动实体或世界光照数据。 */
public final class DynamicLightField {
    public static final DynamicLightField EMPTY = new DynamicLightField(Map.of());
    private final Map<Long, List<Source>> sections;

    /** 光源使用半格精度的位置，亮度范围为原版的 1–15。 */
    public record Source(double x, double y, double z, int luminance) {
        public Source {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || luminance < 1 || luminance > 15) {
                throw new IllegalArgumentException("动态光源的位置必须有限，亮度必须为 1–15");
            }
        }

        /** 包含一格边界余量，覆盖相邻方块的环境光遮蔽采样。 */
        public void collectSections(Set<Section> target) {
            int radius = luminance + 1;
            for (int sx = sectionCoordinate(x - radius); sx <= sectionCoordinate(x + radius); sx++) {
                for (int sy = sectionCoordinate(y - radius); sy <= sectionCoordinate(y + radius); sy++) {
                    for (int sz = sectionCoordinate(z - radius); sz <= sectionCoordinate(z + radius); sz++) {
                        target.add(new Section(sx, sy, sz));
                    }
                }
            }
        }
    }

    /** 需要重新编译的区块分节坐标，与原版 SectionPos 的坐标单位一致。 */
    public record Section(int x, int y, int z) {
    }

    /** 按 16 格分节建立只读索引，避免每次采样遍历全部光源。 */
    public DynamicLightField(Map<Integer, Source> sources) {
        Map<Long, List<Source>> index = new HashMap<>();
        Set<Section> affected = new HashSet<>();
        for (Source source : sources.values()) {
            affected.clear();
            source.collectSections(affected);
            for (Section section : affected) {
                index.computeIfAbsent(sectionKey(section.x(), section.y(), section.z()),
                        key -> new ArrayList<>()).add(source);
            }
        }
        index.replaceAll((key, value) -> List.copyOf(value));
        sections = Map.copyOf(index);
    }

    /**
     * 仅提高打包光照的方块光分量，保留天空光与其他位。
     * 使用球形距离衰减和原版 1/16 级精度；多个光源取最大值，不叠加超出 15 级。
     */
    public int apply(double x, double y, double z, int packedLight) {
        if (sections.isEmpty() || (packedLight & 0xff) >= 240) {
            return packedLight;
        }
        List<Source> nearby = sections.get(sectionKey(sectionCoordinate(x), sectionCoordinate(y), sectionCoordinate(z)));
        if (nearby == null) {
            return packedLight;
        }
        int blockLight = packedLight & 0xff;
        for (Source source : nearby) {
            double dx = x - source.x(), dy = y - source.y(), dz = z - source.z();
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared < source.luminance() * source.luminance()) {
                int light = (int) ((source.luminance() - Math.sqrt(distanceSquared)) * 16);
                blockLight = Math.max(blockLight, light);
            }
        }
        return (packedLight & ~0xff) | blockLight;
    }

    /** 移动、变亮、移除或新增光源时，同时刷新原位置和新位置；静止光源不触发重编译。 */
    public static Set<Section> changedSections(Map<Integer, Source> previous, Map<Integer, Source> current) {
        Set<Section> changed = new HashSet<>();
        previous.forEach((id, source) -> {
            if (!source.equals(current.get(id))) {
                source.collectSections(changed);
            }
        });
        current.forEach((id, source) -> {
            if (!source.equals(previous.get(id))) {
                source.collectSections(changed);
            }
        });
        return changed;
    }

    private static int sectionCoordinate(double coordinate) {
        return ((int) Math.floor(coordinate)) >> 4;
    }

    // 与 SectionPos.asLong 的 22/20/22 位布局一致；采样热路径不分配坐标对象。
    private static long sectionKey(int x, int y, int z) {
        return ((x & 0x3fffffL) << 42) | ((z & 0x3fffffL) << 20) | (y & 0xfffffL);
    }
}
