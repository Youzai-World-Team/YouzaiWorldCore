package top.csituka.youzaiworldcore.worldgen;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.mixin.StructureTemplatePoolAccessor;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 用带传送锚点和地基的中心广场替换原版村庄中心，保留道路与房屋的拼图连接。 */
@SuppressWarnings("null")
public final class VillageStructureInjector {
    private static final DebugLogger.ModuleLogger MOD_LOG = DebugLogger.SERVER.module("VillageStructureInjector");
    private static final List<String> VILLAGES = List.of("plains", "desert", "savanna", "snowy", "taiga");

    private VillageStructureInjector() {}

    /** 读取数据包中的模板及其处理器，原版中心池的回退规则保持不变。 */
    public static void inject(RegistryAccess registryAccess) {
        var pools = registryAccess.lookupOrThrow(Registries.TEMPLATE_POOL);
        for (String village : VILLAGES) {
            String path = "village/" + village + "/";
            var targetId = Identifier.withDefaultNamespace(path + "town_centers");
            var sourceId = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, path + "tp_anchor");
            var target = pools.getOptional(targetId).orElse(null);
            var source = pools.getOptional(sourceId).orElse(null);
            if (target == null || source == null || source.size() == 0) {
                MOD_LOG.warn("无法用 {} 替换 {}，模板池缺失或为空", sourceId, targetId);
                continue;
            }

            var weighted = new ArrayList<>(source.getTemplates());
            var flat = new ObjectArrayList<StructurePoolElement>(source.size());
            for (var entry : weighted) {
                flat.addAll(Collections.nCopies(entry.getSecond(), entry.getFirst()));
            }
            var accessor = (StructureTemplatePoolAccessor) target;
            accessor.setRawTemplates(weighted);
            accessor.setTemplates(flat);
            MOD_LOG.debug("已用 {} 替换村庄中心 {}", sourceId, targetId);
        }
    }
}
