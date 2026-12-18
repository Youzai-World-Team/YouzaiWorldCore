package top.csituka.youzaiworldcore.enchlevellangpatch.impl;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Map;
import top.csituka.youzaiworldcore.enchlevellangpatch.api.EnchantmentLevelLangPatch;

/** 检查警告修复后缓存和注册表的真实序列化，以及原版布尔方块状态的初始值。 */
public final class EnchantmentWarningChecks {
    private static int checks;
    private static void check(boolean value, String description) {
        checks++;
        if (!value) throw new AssertionError(description);
    }

    private static <T> T roundTrip(T value, Class<T> type) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var output = new ObjectOutputStream(bytes)) { output.writeObject(value); }
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return type.cast(input.readObject());
        }
    }

    private static final class Patch implements EnchantmentLevelLangPatch, Serializable {
        @Serial private static final long serialVersionUID = 1L;
        @Override public String apply(Map<String, String> values, String key) { return "patch:" + key; }
    }

    public static void main(String[] args) throws Exception {
        var cache = new NumResultCacheMap();
        for (int i = 0; i < 64; i++) cache.computeIfAbsent(i, number -> "value:" + number);
        var restored = roundTrip(cache, NumResultCacheMap.class);
        check(restored.size() == 64, "缓存序列化保留条目");
        for (int i = 0; i < 64; i++) check(restored.get(i).equals("value:" + i), "缓存保留键值");
        check(restored.computeIfAbsent(64, number -> "new").equals("new"), "恢复后仍可计算新键");

        var registry = IndependentLangPatchRegistry.of("warning-check");
        var patch = new Patch();
        var extra = NamespacedKey.of("test:extra");
        registry.add(IndependentLangPatchRegistry.LP_DEFAULT, patch);
        registry.add(extra, new Patch());
        registry.freeze();
        var copy = roundTrip(registry, IndependentLangPatchRegistry.class);
        check(copy.isFrozen(), "注册表恢复冻结状态");
        check(copy.get(extra).apply(Map.of(), "key").equals("patch:key"), "冻结快照在反序列化后重建");
        check(copy.get(NamespacedKey.of("test:missing")).apply(Map.of(), "key").equals("patch:key"), "默认实现恢复");
        copy.unfreeze();
        copy.remove(extra);
        check(copy.get(extra) != null, "解冻和删除后仍回退默认实现");
        check(copy.asImmutableBiMap().size() == 1, "恢复后的读写锁和快照仍可使用");
        check(net.minecraft.world.level.block.state.properties.BooleanProperty.create("powered")
                .getPossibleValues().getFirst(), "原版布尔首值为 true，无线红石必须保留显式 false 初始化");
        System.out.println("警告修复行为检查通过：" + checks + " 项断言。");
    }
}
