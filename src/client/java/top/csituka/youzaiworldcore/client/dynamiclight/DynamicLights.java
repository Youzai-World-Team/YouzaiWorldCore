package top.csituka.youzaiworldcore.client.dynamiclight;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockAndLightGetter;
import top.csituka.youzaiworldcore.client.config.DynamicLightsConfig;
import top.csituka.youzaiworldcore.item.ModItems;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 客户端动态光源；使用原版同步的位置、装备和燃烧状态，不向服务端发送光照数据。 */
@SuppressWarnings("null")
public final class DynamicLights {
    private static final String MODULE = "DynamicLights";
    private static final Snapshot EMPTY = new Snapshot(null, DynamicLightField.EMPTY);
    private static volatile Snapshot snapshot = EMPTY;
    private static Map<Integer, DynamicLightField.Source> sources = Map.of();
    private static int ticks;

    /** 世界身份和不可变光场一起发布，防止换维度后套用旧世界的光源。 */
    public record Snapshot(ClientLevel level, DynamicLightField field) {
    }

    private DynamicLights() {
    }

    /** 加载本机配置并注册每 2 tick 的更新与断线清理。 */
    public static void initialize() {
        DynamicLightsConfig.load();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != snapshot.level()) {
                refresh(client);
            } else if (DynamicLightsConfig.isEnabled() && ++ticks >= 2) {
                ticks = 0;
                refresh(client);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        DebugLogger.CLIENT.info(MODULE, "动态光源初始化完成，启用状态：{}", DynamicLightsConfig.isEnabled());
    }

    /** 开关立即生效；先发布新快照，再请求原版刷新有变化的区块分节。 */
    public static void refresh(Minecraft client) {
        ClientLevel level = client.level;
        Map<Integer, DynamicLightField.Source> previous = sources;
        ClientLevel previousLevel = snapshot.level();
        if (level != previousLevel) {
            previous = Map.of();
        }
        Map<Integer, DynamicLightField.Source> current = new HashMap<>();
        if (DynamicLightsConfig.isEnabled() && level != null) {
            for (Entity entity : level.entitiesForRendering()) {
                collect(entity, level, current);
            }
            // 兼容未把本机玩家列入渲染实体集合的客户端扩展。
            if (client.player != null) {
                collect(client.player, level, current);
            }
        }
        if (level == previousLevel && previous.equals(current)) {
            return;
        }
        sources = Map.copyOf(current);
        snapshot = new Snapshot(level, current.isEmpty() ? DynamicLightField.EMPTY : new DynamicLightField(current));
        if (level != null) {
            for (DynamicLightField.Section section : DynamicLightField.changedSections(previous, current)) {
                if (section.y() >= level.getMinSectionY() && section.y() <= level.getMaxSectionY()) {
                    client.levelExtractor.setSectionDirty(section.x(), section.y(), section.z());
                }
            }
        }
    }

    /** 为新建的区块编译区域获取同一世界的快照。 */
    public static Snapshot snapshotFor(ClientLevel level) {
        Snapshot current = snapshot;
        return current.level() == level ? current : EMPTY;
    }

    /** 方块、流体及方块实体的渲染采样入口；其他世界与预览场景保留原值。 */
    public static int apply(BlockAndLightGetter view, BlockPos pos, int packedLight) {
        if (!DynamicLightsConfig.isEnabled()) {
            return packedLight;
        }
        Snapshot current;
        if (view instanceof DynamicLightRegion region) {
            current = region.youzaiworldcore$dynamicLightSnapshot();
            if (current.level() != snapshot.level()) {
                return packedLight;
            }
        } else if (view instanceof ClientLevel level) {
            current = snapshotFor(level);
        } else {
            return packedLight;
        }
        return current.field().apply(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, packedLight);
    }

    /** 实体使用原版光照探测位置，保留原版或其他模组已经提供的更高亮度。 */
    public static int apply(Entity entity, float partialTick, int packedLight) {
        if (!DynamicLightsConfig.isEnabled() || !(entity.level() instanceof ClientLevel level)) {
            return packedLight;
        }
        var position = entity.getLightProbePosition(partialTick);
        return snapshotFor(level).field().apply(position.x, position.y, position.z, packedLight);
    }

    /** 原版光源方块按默认状态亮度发光；补充无方块形态的常见光源物品和烈焰法杖。 */
    public static int itemLuminance(ItemStack stack) {
        if (stack.isEmpty())
            return 0;
        if (stack.getItem() instanceof BlockItem block)
            return block.getBlock().defaultBlockState().getLightEmission();
        if (stack.is(Items.LAVA_BUCKET) || stack.is(ModItems.FLAME_STAFF))
            return 15;
        if (stack.is(Items.GLOWSTONE_DUST))
            return 14;
        if (stack.is(Items.BLAZE_ROD) || stack.is(Items.BLAZE_POWDER))
            return 10;
        if (stack.is(Items.GLOW_INK_SAC))
            return 8;
        return 0;
    }

    private static void collect(Entity entity, ClientLevel level, Map<Integer, DynamicLightField.Source> target) {
        // 不以动态光暴露旁观者和隐身玩家的位置。
        if (entity.level() != level || entity.isRemoved() || entity.isSpectator() || entity.isInvisible())
            return;
        int light = entity.isOnFire() ? 15 : 0;
        if (entity instanceof LivingEntity living) {
            light = Math.max(light, itemLuminance(living.getMainHandItem()));
            light = Math.max(light, itemLuminance(living.getOffhandItem()));
            light = Math.max(light, itemLuminance(living.getItemBySlot(EquipmentSlot.HEAD)));
        } else if (entity instanceof ItemEntity item) {
            light = Math.max(light, itemLuminance(item.getItem()));
        }
        if (light == 0)
            return;
        double y = entity.getY() + entity.getBbHeight() * 0.5;
        target.put(entity.getId(), new DynamicLightField.Source(quantize(entity.getX()), quantize(y),
                quantize(entity.getZ()), light));
    }

    private static double quantize(double position) {
        return Math.floor(position * 2) * 0.5;
    }

    private static void clear() {
        snapshot = EMPTY;
        sources = Map.of();
        ticks = 0;
    }
}
