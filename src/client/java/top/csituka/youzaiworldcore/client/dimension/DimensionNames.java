package top.csituka.youzaiworldcore.client.dimension;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import top.csituka.youzaiworldcore.mixin.client.dimension.ClientDimensionsAccessor;
import top.csituka.youzaiworldcore.network.DimensionsPayload;

/** 服务端权威维度名称；在线创建后立即更新客户端的维度补全列表。 */
public final class DimensionNames {
    private static Map<String, String> names = Map.of();

    private DimensionNames() {
    }

    @SuppressWarnings("null")
    public static void receive(Minecraft client, DimensionsPayload payload) {
        apply(payload);
        var dimensions = new LinkedHashSet<ResourceKey<net.minecraft.world.level.Level>>();
        for (var entry : payload.entries()) {
            dimensions.add(ResourceKey.create(Registries.DIMENSION, Identifier.parse(entry.id())));
        }
        var connection = client.getConnection();
        if (connection != null)
            ((ClientDimensionsAccessor) connection).youzaiworldcore$setLevels(dimensions);
    }

    /** 原子替换名称快照，地图和弹窗统一读取；不会修改玩家的本地地图设置。 */
    public static void apply(DimensionsPayload payload) {
        var updated = new LinkedHashMap<String, String>();
        for (var entry : payload.entries())
            if (!entry.name().isEmpty())
                updated.put(entry.id(), entry.name());
        names = Map.copyOf(updated);
    }

    public static Component display(String id) {
        var name = names.get(id);
        return name == null
                ? Component.translatableWithFallback(
                        "map.youzaiworldcore.dimension." + id.replace(':', '.').replace('/', '.'), id)
                : Component.literal(name);
    }

    public static void clear() {
        names = Map.of();
    }
}
