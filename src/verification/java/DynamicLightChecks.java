import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockAndLightGetter;
import top.csituka.youzaiworldcore.client.config.ClientGlobalSettings;
import top.csituka.youzaiworldcore.client.config.DynamicLightsConfig;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightField;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightField.Section;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightField.Source;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightRegion;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLights;
import top.csituka.youzaiworldcore.item.ModItems;

/** 执行真实光场、配置及生命周期代码；世界、实体和事件仅提供可控的测试边界。 */
public final class DynamicLightChecks {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition)
            throw new AssertionError(message);
    }

    @SuppressWarnings("null")
    private static void field() {
        var source = new Source(0, 0, 0, 15);
        @SuppressWarnings("null")
        var field = new DynamicLightField(Map.of(1, source));
        check(field.apply(0, 0, 0, 0) == 240, "光源中心为 15 级");
        check(field.apply(1, 0, 0, 0) == 224, "每格距离衰减一级");
        check(field.apply(0.5, 0, 0, 0) == 232, "保留半格平滑亮度");
        check(field.apply(15, 0, 0, 0) == 0, "半径边界无额外光");
        check(field.apply(16, 0, 0, 0) == 0, "半径外无额外光");
        check(field.apply(0, 0, 0, 0x00500040) == 0x005000f0, "完整保留天空光");
        check(field.apply(12, 0, 0, 0x009000b0) == 0x009000b0, "不降低已有光照");
        check(DynamicLightField.EMPTY.apply(-1, -64, 0, 123) == 123, "空快照原样返回");
        @SuppressWarnings("null")
        var overlapping = new DynamicLightField(Map.of(1, source, 2, new Source(0, 0, 0, 10)));
        check(overlapping.apply(0, 0, 0, 0) == 240, "多个光源取最大值");
        var mutable = new HashMap<Integer, Source>();
        mutable.put(1, source);
        var frozen = new DynamicLightField(mutable);
        mutable.clear();
        check(frozen.apply(0, 0, 0, 0) == 240, "快照不随外部集合改变");
        check(DynamicLightField.changedSections(Map.of(1, source), Map.of(1, source)).isEmpty(), "静止光源不刷新");
        var moved = new Source(80, 0, 0, 15);
        @SuppressWarnings("null")
        Set<Section> dirty = DynamicLightField.changedSections(Map.of(1, source), Map.of(1, moved));
        check(dirty.contains(new Section(0, 0, 0)) && dirty.contains(new Section(5, 0, 0)), "传送同时刷新新旧区域");
        check(!DynamicLightField.changedSections(Map.of(1, source), Map.of()).isEmpty(), "移除清理旧区域");
        check(!DynamicLightField.changedSections(Map.of(1, source), Map.of(1, new Source(0, 0, 0, 7))).isEmpty(),
                "光源亮度变化刷新");
        check(DynamicLightField.changedSections(Map.of(), Map.of(1, new Source(-0.5, -64, -16.5, 14)))
                .contains(new Section(-1, -4, -2)), "负坐标按向下取整定位分节");

        // 随机采样比较全量距离参考值，重点覆盖分节索引边界和负高度。
        Random random = new Random(2603);
        Map<Integer, Source> emitters = new HashMap<>();
        for (int i = 0; i < 80; i++) {
            emitters.put(i, new Source(random.nextInt(160) - 80 + 0.5,
                    random.nextInt(160) - 80 + 0.5, random.nextInt(160) - 80 + 0.5, 1 + random.nextInt(15)));
        }
        var indexed = new DynamicLightField(emitters);
        for (int i = 0; i < 3000; i++) {
            double x = random.nextDouble() * 180 - 90, y = random.nextDouble() * 180 - 90,
                    z = random.nextDouble() * 180 - 90;
            int original = (random.nextInt(16) << 20) | (random.nextInt(16) << 4);
            int expected = original & 0xff;
            for (Source emitter : emitters.values()) {
                double distance = Math.sqrt(Math.pow(x - emitter.x(), 2) + Math.pow(y - emitter.y(), 2)
                        + Math.pow(z - emitter.z(), 2));
                expected = Math.max(expected, (int) Math.max(0, (emitter.luminance() - distance) * 16));
            }
            check(indexed.apply(x, y, z, original) == ((original & ~0xff) | expected), "索引采样与距离参考值一致");
        }
    }

    /** 世界和事件替身的扩展字段只存在于验证脚本中，不作为生产 Minecraft API 使用。 */
    private static Object read(Object owner, String name) {
        try {
            return owner.getClass().getField(name).get(owner);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("缺少测试边界字段：" + name, error);
        }
    }

    private static void write(Object owner, String name, Object value) {
        try {
            owner.getClass().getField(name).set(owner, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("不能设置测试边界字段：" + name, error);
        }
    }

    private static <T> T construct(Class<T> type, Class<?>[] parameters, Object... values) {
        try {
            return type.getConstructor(parameters).newInstance(values);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("缺少测试替身构造器：" + type.getName(), error);
        }
    }

    private static void fire(Object event, Minecraft client) {
        try {
            event.getClass().getMethod("fire", Minecraft.class).invoke(event, client);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("测试事件不能触发", error);
        }
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<Entity> entities(ClientLevel level) {
        return (java.util.List<Entity>) read(level, "entities");
    }

    private static Set<?> dirty(ClientLevel level) {
        return (Set<?>) read(level, "dirty");
    }

    private static int scans(ClientLevel level) {
        return (Integer) read(level, "scans");
    }

    private static BlockAndLightGetter region(DynamicLights.Snapshot snapshot) {
        return (BlockAndLightGetter) java.lang.reflect.Proxy.newProxyInstance(DynamicLightChecks.class.getClassLoader(),
                new Class<?>[] { DynamicLightRegion.class, BlockAndLightGetter.class }, (proxy, method, args) -> {
                    if (method.getName().equals("youzaiworldcore$dynamicLightSnapshot"))
                        return snapshot;
                    throw new UnsupportedOperationException(method.toString());
                });
    }

    private static int sample(ClientLevel level, int x) {
        return DynamicLights.apply(level, new BlockPos(x, 1, 0), 0);
    }

    @SuppressWarnings("null")
    private static void lifecycle() {
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = construct(ClientLevel.class, new Class<?>[] {});
        client.level = world;
        var parameters = new Class<?>[] { int.class, ClientLevel.class, double.class, double.class, double.class };
        var local = construct(LivingEntity.class, parameters, 1, world, 0.0, 0.0, 0.0);
        write(local, "offhand", new ItemStack(Items.LAVA_BUCKET));
        write(client, "player", local);
        var remote = construct(LivingEntity.class, parameters, 2, world, 32.0, 0.0, 0.0);
        write(remote, "mainhand", new ItemStack(Items.TORCH));
        entities(world).add(remote);
        DynamicLights.initialize();
        fire(ClientTickEvents.END_CLIENT_TICK, client);
        check(!DynamicLightsConfig.isEnabled(), "首次配置默认关闭");
        check(!ClientGlobalSettings.section(ClientGlobalSettings.DYNAMIC_LIGHTS_MODULE).getBoolean("enabled", true),
                "默认关闭状态已保存");
        check(scans(world) == 0 && sample(world, 0) == 0, "默认关闭不扫描实体、不增加光照");
        DynamicLightsConfig.setEnabled(true);
        check(sample(world, 0) > 0, "自己副手光源可照明");
        check(sample(world, 32) > 0, "其他玩家主手光源可照明，无需额外网络状态");
        check(DynamicLights.apply(remote, 1, 0) == 224, "实体探测位置接受动态照明");
        check(ClientGlobalSettings.section(ClientGlobalSettings.DYNAMIC_LIGHTS_MODULE).getBoolean("enabled", false),
                "开启持久化到本机分节");
        var region = region(DynamicLights.snapshotFor(world));
        dirty(world).clear();
        write(remote, "x", 64.0);
        DynamicLights.refresh(client);
        check(sample(world, 32) == 0 && sample(world, 64) > 0, "移动清除旧位置并点亮新位置");
        check(dirty(world).contains(new Section(2, 0, 0)) && dirty(world).contains(new Section(4, 0, 0)),
                "移动提交新旧分节重编译");
        check(DynamicLights.apply(region, new BlockPos(32, 1, 0), 0) > 0, "一次编译区域保留一致快照");
        dirty(world).clear();
        DynamicLights.refresh(client);
        check(dirty(world).isEmpty(), "静止时不重复请求区块编译");
        write(remote, "mainhand", ItemStack.EMPTY);
        write(remote, "offhand", new ItemStack(Items.TORCH));
        DynamicLights.refresh(client);
        check(sample(world, 64) > 0, "换到副手仍发光");
        write(remote, "offhand", ItemStack.EMPTY);
        DynamicLights.refresh(client);
        check(sample(world, 64) == 0, "收起光源立即清除");
        write(remote, "onFire", true);
        DynamicLights.refresh(client);
        check(sample(world, 64) > 0, "燃烧实体发光");
        write(remote, "invisible", true);
        DynamicLights.refresh(client);
        check(sample(world, 64) == 0, "不暴露隐身实体的位置");
        write(remote, "invisible", false);
        write(remote, "spectator", true);
        DynamicLights.refresh(client);
        check(sample(world, 64) == 0, "旁观者不发光");
        write(remote, "spectator", false);
        write(remote, "onFire", false);
        write(remote, "head", new ItemStack(Items.TORCH));
        DynamicLights.refresh(client);
        check(sample(world, 64) > 0, "头部发光方块装备可照明");
        entities(world).clear();
        var drop = construct(ItemEntity.class,
                new Class<?>[] { int.class, ClientLevel.class, double.class, double.class, double.class,
                        ItemStack.class },
                3, world, 64.0, 0.0, 0.0, new ItemStack(Items.TORCH));
        entities(world).add(drop);
        DynamicLights.refresh(client);
        check(sample(world, 64) > 0, "掉落的发光物品可照明");
        write(drop, "removed", true);
        DynamicLights.refresh(client);
        check(sample(world, 64) == 0, "已移除物品不留光");
        dirty(world).clear();
        DynamicLightsConfig.setEnabled(false);
        check(sample(world, 0) == 0 && !dirty(world).isEmpty(), "关闭清理原照亮区域");
        int scans = scans(world);
        for (int i = 0; i < 100; i++)
            fire(ClientTickEvents.END_CLIENT_TICK, client);
        check(scans(world) == scans, "关闭后停止实体扫描");
        DynamicLightsConfig.setEnabled(true);
        ClientLevel next = construct(ClientLevel.class, new Class<?>[] {});
        client.level = next;
        // 切维度过程中客户端玩家对象可能尚未替换，仍属于旧世界。
        check(sample(next, 0) == 0, "新世界不会套用旧世界光源");
        fire(ClientTickEvents.END_CLIENT_TICK, client);
        check(sample(next, 0) == 0, "不采集尚未替换的旧世界本机玩家");
        check(sample(world, 0) == 0 && DynamicLights.apply(region, new BlockPos(32, 1, 0), 0) == 0,
                "换世界后拒绝旧世界和旧编译区域");
        fire(ClientPlayConnectionEvents.DISCONNECT, client);
        check(DynamicLights.snapshotFor(next).level() == null, "断线释放世界引用");
        check(DynamicLights.itemLuminance(new ItemStack(ModItems.FLAME_STAFF)) == 15, "烈焰法杖光源");
        check(DynamicLights.itemLuminance(new ItemStack(Items.STICK)) == 0, "普通物品不发光");
    }

    public static void main(String[] args) {
        field();
        lifecycle();
        System.out.println("动态光源回归通过：" + checks + " 项断言（测试边界替身，不启动游戏）。");
    }
}
