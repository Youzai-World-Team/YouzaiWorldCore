"""设置中心离线检查：执行路由、统计与进度页、开关/下拉框、设置模型、公共分页栏与配方书初始化，核验接口和翻译。

不启动 Minecraft，不运行 Gradle，也不访问网络。测试替身提供客户端环境、原版列表坐标与绘制空实现；
真实控件绘制、网络服务和模组组合的视觉交互仍需按 docs/YZUI_SETTINGS.md 手动验收。
"""

from pathlib import Path
import argparse
import os
import io
import json
import re
import struct
import subprocess
import sys
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
MINECRAFT_VERSION = dict(re.findall(r"^(\w+)=(.+)$", (ROOT / "gradle.properties").read_text(encoding="utf-8"),
                                    re.M))["minecraft_version"]
PACKAGE = "top.csituka.youzaiworldcore"
CLIENT = ROOT / "src/client/java" / PACKAGE.replace(".", "/")
OPTIONS = CLIENT / "client/screen/options"
SCREEN = "net/minecraft/client/gui/screens/Screen"
LOCALES = ("zh_cn", "zh_hk", "zh_tw", "lzh", "en_us", "en_gb", "de_de", "es_es", "fr_fr", "ru_ru")


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise AssertionError(f"JSON 重复键：{key}")
        result[key] = value
    return result


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8-sig"), object_pairs_hook=unique_object)


def check_core_entry_mixin():
    """核验物品分组入口依赖的无参实例方法和影子字段，不执行 Mixin 变换。"""
    config_name = "youzaiworldcore.item_groups.client.mixins.json"
    metadata = read_json(ROOT / "src/main/resources/fabric.mod.json")
    registered = [entry if isinstance(entry, str) else entry["config"] for entry in metadata["mixins"]]
    assert config_name in registered, "物品分组 Mixin 配置未注册"
    config = read_json(ROOT / "src/client/resources" / config_name)
    assert config["client"].count("ItemGroupsSettingsEntryMixin") == 1, "分组设置入口必须且只能注册一次"
    mixin_path = ROOT / "src/client/java" / config["package"].replace(".", "/") / "ItemGroupsSettingsEntryMixin.java"
    mixin = mixin_path.read_text(encoding="utf-8")
    screen = (CLIENT / "client/screen/YouzaiWorldCoreSettingsScreen.java").read_text(encoding="utf-8")
    assert re.search(r"@Mixin\(value\s*=\s*YouzaiWorldCoreSettingsScreen\.class", mixin), "分组入口目标类已改变"
    targets = re.findall(r'@Inject\(\s*method\s*=\s*"([^"]+)"', mixin)
    assert targets, "未找到分组入口的注入目标"
    for target in targets:
        selector = re.fullmatch(r"(\w+)(?:\(\)V)?", target)
        assert selector, f"注入选择器需要扩展检查：{target}"
        declarations = re.findall(r"\b(?:private|protected|public)\s+(static\s+)?void\s+"
                                  + re.escape(selector[1]) + r"\(\s*\)\s*\{", screen)
        assert declarations == [""], f"Mixin 注入目标缺失或签名改变：{target}（应为无参 void 实例方法）"
    shadows = re.findall(r"@Shadow\s+private\s+(\w+)\s+(\w+)\s*;", mixin)
    assert shadows, "未找到分组入口的影子字段"
    for kind, name in shadows:
        assert re.search(r"\bprivate\s+" + re.escape(kind) + r"\s+" + re.escape(name)
                         + r"\s*(?:;|=)", screen), f"Mixin 影子字段缺失或类型改变：{kind} {name}"
    print(f"PASS Core 分组入口 Mixin：注册、{len(targets)} 个注入方法与 {len(shadows)} 个影子字段（源码核验）")


def check_resources():
    prefix = "screen.youzaiworldcore.options."
    source = "\n".join(path.read_text(encoding="utf-8") for path in OPTIONS.glob("*.java"))
    required = {prefix + key for key in re.findall(r'(?:YzuiOptionsScreen\.|(?<![\w.]))text\("([a-z_.]+)"(?:\)|,)', source)}
    assert required, "没有找到设置中心的语言引用"
    section_source = (CLIENT / "client/screen/CoreSettingsSection.java").read_text(encoding="utf-8")
    section_keys = {"screen.youzaiworldcore.settings.sidebar_" + suffix
                    for suffix in re.findall(r'\w+\(\d+, "([a-z_]+)"\)', section_source)}
    assert len(section_keys) == 6, "Core 应提供六个共用分类"
    preference_keys = {"screen.youzaiworldcore.settings.ui_preference" + suffix
                       for suffix in ("", ".new_layout", ".vanilla_layout", ".vanilla_ui", ".apply")}
    advancements = {"none_found": 0, "complete": 0, "incomplete": 0, "summary": 2,
                    "parent": 1, "task": 1, "goal": 1, "challenge": 1}
    for locale in LOCALES:
        values = read_json(ROOT / f"src/main/resources/assets/youzaiworldcore/lang/{locale}.json")
        supplied = {key for key in values if key.startswith(prefix)}
        assert supplied == required, f"{locale} 设置翻译键不一致：{supplied ^ required}"
        assert all(isinstance(values[key], str) and values[key].strip() for key in required), locale
        assert all(isinstance(values.get(key), str) and values[key].strip() for key in section_keys), f"{locale} 分类翻译缺失"
        assert all(values.get(key, "").strip() for key in preference_keys), f"{locale} 界面偏好翻译缺失"
        assert values["screen.youzaiworldcore.settings.oppo_sans"].strip(), f"{locale} 字体开关缺少名称"
        for key in ("summary_yzui", "summary_font"):
            assert values["screen.youzaiworldcore.welcome_guide." + key].count("%s") == 1, f"{locale} 导览摘要缺少状态：{key}"
        for key, count in advancements.items():
            text = values["screen.youzaiworldcore.advancements." + key]
            assert text.strip() and text.count("%s") == count, f"{locale} 进度页翻译或占位符错误：{key}"
    config = read_json(ROOT / "src/client/resources/youzaiworldcore.client.mixins.json")
    entries = config.get("client", []) + config.get("mixins", [])
    assert entries.count("YzuiSettingsScreenSwitchMixin") == 1, "设置路由 Mixin 必须且只能注册一次"
    assert (CLIENT / "mixin/client/YzuiSettingsScreenSwitchMixin.java").is_file()
    print(f"PASS 资源：{len(LOCALES)} 种语言 × {len(required)} 个设置中心键、{len(section_keys)} 个分类名称和 {len(advancements)} 个进度键，路由注册完整")


class ClassFile:
    """只读取 JVM 类结构，不加载或执行游戏和模组代码。"""

    def __init__(self, data):
        stream = io.BytesIO(data)

        def take(size):
            value = stream.read(size)
            if len(value) != size:
                raise AssertionError("class 文件截断")
            return value

        def u2():
            return struct.unpack(">H", take(2))[0]

        def u4():
            return struct.unpack(">I", take(4))[0]

        assert u4() == 0xCAFEBABE
        take(4)
        pool = [None] * u2()
        index = 1
        while index < len(pool):
            tag = take(1)[0]
            if tag == 1:
                pool[index] = take(u2()).decode("utf-8", errors="replace")
            elif tag in (7, 8, 16, 19, 20):
                pool[index] = u2()
            elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
                take(4)
            elif tag in (5, 6):
                take(8)
                index += 1
            elif tag == 15:
                take(3)
            else:
                raise AssertionError(f"未知常量池类型：{tag}")
            index += 1
        self.access = u2()
        self.name = pool[pool[u2()]]
        parent = u2()
        self.parent = pool[pool[parent]] if parent else None
        take(u2() * 2)

        def members():
            result = {}
            for _ in range(u2()):
                access, name, descriptor = u2(), pool[u2()], pool[u2()]
                result[(name, descriptor)] = access
                for _ in range(u2()):
                    u2()
                    take(u4())
            return result

        self.fields = members()
        self.methods = members()


def check_vanilla(jar):
    base = "net/minecraft/client/gui/screens/"
    component = "Lnet/minecraft/network/chat/Component;"
    fields = {
        "achievement/StatsScreen": {"lastScreen": f"L{SCREEN};", "stats": "Lnet/minecraft/stats/StatsCounter;"},
        "advancements/AdvancementsScreen": {"lastScreen": f"L{SCREEN};",
                                            "advancements": "Lnet/minecraft/client/multiplayer/ClientAdvancements;"},
        "options/OptionsSubScreen": {"lastScreen": f"L{SCREEN};"},
        "WorldOptionsScreen": {"lastScreen": f"L{SCREEN};"},
        "options/LanguageSelectScreen": {"languageSelectionList": f"L{base}options/LanguageSelectScreen$LanguageSelectionList;"},
        "options/LanguageSelectScreen$LanguageSelectionList$Entry": {"code": "Ljava/lang/String;"},
        "options/controls/KeyBindsScreen": {"resetButton": "Lnet/minecraft/client/gui/components/Button;"},
        "packs/PackSelectionScreen": {"model": f"L{base}packs/PackSelectionModel;"},
        "telemetry/TelemetryInfoScreen": {"checkbox": "Lnet/minecraft/client/gui/components/Checkbox;"},
        "options/VideoSettingsScreen": {"WARNING_MESSAGE": component},
        "ConfirmScreen": {"noButton": "Lnet/minecraft/client/gui/components/Button;"},
        "options/UnsupportedGraphicsWarningScreen": {"message": "Ljava/util/List;"},
        "WinScreen": {"poem": "Z", "lines": "Ljava/util/List;", "centeredLines": "Lit/unimi/dsi/fastutil/ints/IntSet;"},
        "worldselection/AbstractGameRulesScreen$GameRuleEntry": {"label": "Ljava/util/List;", "tooltip": "Ljava/util/List;"},
    }
    with zipfile.ZipFile(jar) as archive:
        cache = {}

        def load(name):
            if name not in cache:
                cache[name] = ClassFile(archive.read(name + ".class"))
            return cache[name]

        for owner, expected in fields.items():
            for name, descriptor in expected.items():
                current = load(base + owner)
                while (name, descriptor) not in current.fields:
                    assert current.parent and current.parent != "java/lang/Object", f"字段失配：{owner}.{name} {descriptor}"
                    current = load(current.parent)
        for simple in ("SkinCustomizationScreen", "SoundOptionsScreen", "LanguageSelectScreen", "FontOptionsScreen",
                       "VideoSettingsScreen", "ChatOptionsScreen", "AccessibilityOptionsScreen", "OnlineOptionsScreen",
                       "MouseSettingsScreen", "controls/ControlsScreen", "controls/KeyBindsScreen"):
            current = load(base + "options/" + simple)
            while current.name != base + "options/OptionsSubScreen":
                assert current.parent != SCREEN, f"原版子页的继承关系发生变化：{simple}"
                current = load(current.parent)
        assert ("onStatsUpdated", "()V") in load(base + "achievement/StatsScreen").methods
        listener = load("net/minecraft/client/multiplayer/ClientAdvancements$Listener")
        assert {("onAdvancementsUpdated", "()V"), ("onAdvancementsCleared", "()V"),
                ("onSelectedTabChanged", "(Lnet/minecraft/advancements/AdvancementHolder;)V")} <= listener.methods.keys()
        assert {("x", "()F"), ("y", "()F")} <= load("net/minecraft/advancements/AdvancementNode").methods.keys()
        frames = load(base + "advancements/AdvancementWidgetType")
        assert ("frameSprite", "(Lnet/minecraft/advancements/AdvancementType;)Lnet/minecraft/resources/Identifier;") in frames.methods
        assert load(base + "friends/FriendsListConfirmScreen").parent == base + "ConfirmScreen"
        assert load(base + "ConfirmLinkScreen").parent == base + "ConfirmScreen"
        entries = load("net/minecraft/client/gui/components/OptionsList$Entry")
        assert ("children", "Ljava/util/List;") in entries.fields, "原版选项与控件对应关系失配"
        slider = load("net/minecraft/client/OptionInstance$OptionInstanceSliderButton")
        assert ("delayedApplyAt", "Ljava/lang/Long;") in slider.fields, "原版滑条的待应用标记失配"
        cycle = load("net/minecraft/client/gui/components/CycleButton")
        for field in (("name", component), ("values", "Lnet/minecraft/client/gui/components/CycleButton$ValueListSupplier;"),
                      ("valueStringifier", "Ljava/util/function/Function;"),
                      ("onValueChange", "Lnet/minecraft/client/gui/components/CycleButton$OnValueChange;")):
            assert field in cycle.fields, f"原版选择控件字段失配：{field}"
        assert ("tooltip", "Lnet/minecraft/client/gui/components/WidgetTooltipHolder;") in load("net/minecraft/client/gui/components/AbstractWidget").fields
        assert ("get", "()Lnet/minecraft/client/gui/components/Tooltip;") in load("net/minecraft/client/gui/components/WidgetTooltipHolder").methods
        header = load("net/minecraft/client/gui/components/OptionsList$HeaderEntry")
        assert header.parent == "net/minecraft/client/gui/components/OptionsList$AbstractEntry"
        assert ("children", "()Ljava/util/List;") in header.methods, "原版分组标题未提供子控件"
        assert load("net/minecraft/client/gui/components/FocusableTextWidget").parent == "net/minecraft/client/gui/components/MultiLineTextWidget"
        assert ("visitLines", "(Lnet/minecraft/client/gui/ActiveTextCollector;)V") in load("net/minecraft/client/gui/components/MultiLineTextWidget").methods
        assert ("textRendererForWidget", "(Lnet/minecraft/client/gui/components/AbstractWidget;Lnet/minecraft/client/gui/GuiGraphicsExtractor$HoveredTextEffects;)Lnet/minecraft/client/gui/ActiveTextCollector;") in load("net/minecraft/client/gui/GuiGraphicsExtractor").methods
    print(f"PASS 原版接口：{sum(map(len, fields.values())) + 7} 个反射字段、11 类设置子页、好友确认页与分组标题接口")


def check_mods(directory):
    patterns = {"modmenu": "*modmenu-*.jar", "sodium": "*sodium-fabric-*.jar",
                "sodium-extra": "*sodium-extra-fabric-*.jar", "reeses-sodium-options": "*reeses-sodium-options-fabric-*.jar",
                "iris": "iris-fabric-*.jar", "sodium-fullbright": "sodium-fullbright-*.jar"}
    signatures = {
        "modmenu": ("com/terraformersmc/modmenu/ModMenu", (
            ("hasConfigScreen", "(Ljava/lang/String;)Z"),
            ("getConfigScreen", f"(Ljava/lang/String;L{SCREEN};)L{SCREEN};"))),
        "sodium": ("net/caffeinemc/mods/sodium/client/gui/VideoSettingsScreen", (
            ("createScreen", f"(L{SCREEN};)L{SCREEN};"),)),
    }
    for mod_id, pattern in patterns.items():
        matches = list(directory.glob(pattern))
        assert len(matches) == 1, f"{mod_id} 应有一个匹配 jar，实际 {len(matches)} 个"
        with zipfile.ZipFile(matches[0]) as archive:
            metadata = json.loads(archive.read("fabric.mod.json"))
            assert metadata["id"] == mod_id
            if mod_id in signatures:
                owner, methods = signatures[mod_id]
                info = ClassFile(archive.read(owner + ".class"))
                for method in methods:
                    assert info.methods.get(method, 0) & 0x0009 == 0x0009, f"公开静态接口失配：{mod_id} {method}"
            if mod_id == "reeses-sodium-options":
                owner = "me/flashyreese/mods/reeses_sodium_options/client/gui/SodiumVideoOptionsScreen"
                info = ClassFile(archive.read(owner + ".class"))
                assert ("<init>", f"(L{SCREEN};)V") in info.methods, "Reese 返回屏幕接口失配"
            print(f"PASS 兼容依赖：{mod_id} {metadata['version']}")


def add_stats_checks(stub):
    """只替换游戏侧数据、收包环境和绘制接口，实际运行统计页、分页栏及三种列表。"""
    stub("net.minecraft.client.gui.screens.achievement.StatsScreen", """
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.stats.StatsCounter;
public class StatsScreen extends Screen {
    protected final Screen lastScreen;
    private final StatsCounter stats;
    private boolean initialized;
    public StatsScreen(Screen parent, StatsCounter counter) { lastScreen = parent; stats = counter; }
    public void init(int w, int h) {
        super.init(w, h);
        if (initialized) repositionElements(); else init();
        initialized = true;
    }
    public void onStatsUpdated() {}
    public void onClose() { minecraft.gui.setScreen(lastScreen); }
}
""")
    stub("net.minecraft.network.protocol.game.ServerboundClientCommandPacket", """
public record ServerboundClientCommandPacket(Action action) { public enum Action { REQUEST_STATS } }
""")
    stub("net.minecraft.client.gui.components.ObjectSelectionList", """
import net.minecraft.client.Minecraft;
public abstract class ObjectSelectionList<E extends ObjectSelectionList.Entry<E>> extends AbstractSelectionList<E> {
    protected final Minecraft minecraft;
    protected final int defaultEntryHeight;
    public ObjectSelectionList(Minecraft mc, int w, int h, int y, int step) {
        super(mc, w, h, y, step); minecraft = mc; defaultEntryHeight = step;
    }
    protected boolean entriesCanBeSelected() { return true; }
    protected int getItemCount() { return children().size(); }
    public abstract int getNextY();
    protected int addEntry(E row) {
        int next = getNextY();
        int index = addEntry(row, defaultEntryHeight);
        if (row.getY() != next) throw new AssertionError("统计列表行错位");
        return index;
    }
    public abstract static class Entry<E extends Entry<E>> extends AbstractSelectionList.Entry<E> {
        public abstract net.minecraft.network.chat.Component getNarration();
    }
}
""")
    stub("net.minecraft.network.chat.CommonComponents", """
public class CommonComponents {
    public static final Component GUI_DONE = Component.translatable("gui.done");
    public static Component joinForNarration(Component... parts) {
        return Component.literal(String.join(" ", java.util.Arrays.stream(parts).map(Component::getString).toList()));
    }
}
""")
    stub("net.minecraft.world.item.Item", """
public class Item {
    final int id; final String name;
    public Item(int id, String name) { this.id = id; this.name = name; }
    public static int getId(Item item) { return item.id; }
    public ItemStack getDefaultInstance() { return new ItemStack(this); }
}
""")
    stub("net.minecraft.world.item.ItemStack", """
import net.minecraft.network.chat.Component;
public record ItemStack(Item getItem) { public Component getHoverName() { return Component.literal(getItem.name); } }
""")
    stub("net.minecraft.world.item.Items", """
public class Items {
    public static final Item AIR = new Item(0, "Air"), SWORD = new Item(1, "Sword"), BOOK = new Item(2, "Book");
    public static final BlockItem STONE = new BlockItem(3, "Stone");
}
""")
    stub("net.minecraft.world.item.BlockItem", """
public class BlockItem extends Item {
    public record Block(Item asItem) {}
    private final Block block = new Block(this);
    public BlockItem(int id, String name) { super(id, name); }
    public Block getBlock() { return block; }
}
""")
    stub("net.minecraft.core.registries.BuiltInRegistries", """
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
public class BuiltInRegistries {
    public record Mob(Component getDescription) {}
    public static final List<Mob> ENTITY_TYPE = List.of(new Mob(Component.literal("Zombie")), new Mob(Component.literal("Pig")));
    public static final List<Item> ITEM = List.of(Items.AIR, Items.STONE, Items.SWORD, Items.BOOK);
    public static final List<BlockItem.Block> BLOCK = List.of(Items.STONE.getBlock());
}
""")
    stub("net.minecraft.stats.Stat", """
public record Stat<T>(StatType<T> type, T getValue) {
    public String format(int count) { return type == Stats.CUSTOM ? count + " cm" : String.valueOf(count); }
}
""")
    stub("net.minecraft.stats.StatType", """
import net.minecraft.network.chat.Component;
public class StatType<T> implements Iterable<Stat<T>> {
    final String label;
    final java.util.Map<T, Stat<T>> stats = new java.util.LinkedHashMap<>();
    StatType(String label) { this.label = label; }
    public Component getDisplayName() { return Component.literal(label); }
    public boolean contains(T key) { return stats.containsKey(key); }
    public Stat<T> get(T key) { return stats.computeIfAbsent(key, k -> new Stat<>(this, k)); }
    public java.util.Iterator<Stat<T>> iterator() { return stats.values().iterator(); }
}
""")
    stub("net.minecraft.stats.Stats", """
import net.minecraft.core.registries.BuiltInRegistries.Mob;
import net.minecraft.world.item.*;
public class Stats {
    public static final StatType<String> CUSTOM = new StatType<>("Custom");
    public static final StatType<BlockItem.Block> BLOCK_MINED = new StatType<>("Mined");
    public static final StatType<Item> ITEM_BROKEN = new StatType<>("Broken"), ITEM_CRAFTED = new StatType<>("Crafted"),
        ITEM_USED = new StatType<>("Used"), ITEM_PICKED_UP = new StatType<>("Picked up"), ITEM_DROPPED = new StatType<>("Dropped");
    public static final StatType<Mob> ENTITY_KILLED = new StatType<>("Killed"), ENTITY_KILLED_BY = new StatType<>("Killed by");
}
""")
    stub("net.minecraft.stats.StatsCounter", """
public class StatsCounter {
    public final java.util.Map<Stat<?>, Integer> values = new java.util.HashMap<>();
    public <T> int getValue(StatType<T> type, T value) { return type.contains(value) ? getValue(type.get(value)) : 0; }
    public int getValue(Stat<?> stat) { return values.getOrDefault(stat, 0); }
}
""")
    stub(PACKAGE + ".client.screen.options.SettingsStatsChecks", """
import static com.mojang.blaze3d.platform.InputConstants.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.stats.*;
import net.minecraft.world.item.Items;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.stats.YzuiStatsScreen;
import top.csituka.youzaiworldcore.client.screen.widget.*;
public class SettingsStatsChecks {
    private static int count;
    private static void check(boolean ok, String message) {
        count++;
        if (!ok) throw new AssertionError(message);
    }
    private static <T> T control(Screen page, Class<T> type) {
        return page.children().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }
    private static ObjectSelectionList<?> list(Screen page) { return control(page, ObjectSelectionList.class); }
    private static String first(Screen page) { return list(page).children().getFirst().getNarration().getString(); }
    private static void shortcut(Screen page, int key) { check(page.keyPressed(new KeyEvent(key, 0, 0x40)), "快捷键未处理"); }
    private static GuiGraphicsExtractor draw(Screen page) {
        var g = new GuiGraphicsExtractor();
        page.extractRenderState(g, -1, -1, 0);
        check(g.stack == 0 && !g.inPage && Float.isInfinite(g.clipBottom()), "绘制应还原矩阵和裁剪");
        return g;
    }
    public static void main(String[] args) {
        var mc = Minecraft.getInstance();
        var parent = new net.minecraft.client.gui.screens.PauseScreen();
        var stats = new StatsCounter();
        var nativePage = new StatsScreen(parent, stats);
        ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(nativePage) == nativePage, "关闭时保留原版统计页");
        ClientExternalSettings.enabled = true;
        var other = new StatsScreen(parent, stats) {};
        check(YzuiSettingsRouter.resolve(other) == other, "保留第三方统计页");
        mc.gui.setScreen(nativePage);
        var page = (YzuiStatsScreen) mc.gui.screen();
        check(YzuiSettingsRouter.resolve(page) == page, "重复路由不重建统计页");
        page.init(480, 360);
        check(mc.connection.sent.size() == 1 && mc.connection.sent.getFirst() instanceof ServerboundClientCommandPacket p
                && p.action() == ServerboundClientCommandPacket.Action.REQUEST_STATS, "初始化请求一次原版统计");
        var bar = control(page, YzuiTabBar.class);
        var search = control(page, YzuiSearchBox.class);
        check(!bar.active && !search.active && draw(page).texts.stream().anyMatch(t -> t.value().equals("multiplayer.downloadingStats")), "收包前等待数据");
        stats.values.put(Stats.CUSTOM.get("minecraft:walk"), 12);
        for (int i = 0; i < 30; i++) Stats.CUSTOM.get("minecraft:distance_" + i);
        stats.values.put(Stats.ENTITY_KILLED_BY.get(BuiltInRegistries.ENTITY_TYPE.getFirst()), 4);
        page.onStatsUpdated();
        check(search.active && bar.active && list(page).children().size() == 31 && first(page).endsWith("0 cm"), "常规项按名称排序并保留零值");
        check(page.getFocused() == bar && bar.nextEnabled(0, 1) == 2 && bar.nextEnabled(2, -1) == 0, "首次同步聚焦分页栏并跳过空物品页");
        int itemsX = bar.getX() + mc.font.width("stat.generalButton") + 24, tabY = bar.getY() + 10;
        var hover = new GuiGraphicsExtractor();
        bar.extractRenderState(hover, itemsX, tabY, 0);
        check(hover.tooltip instanceof net.minecraft.network.chat.Component tip && tip.getString().equals("gui.stats.none_found"), "空分类悬停提示");
        var click = new MouseButtonEvent(itemsX, tabY);
        bar.mouseClicked(click, false);
        bar.mouseReleased(click);
        check(bar.selected() == 0, "鼠标不能切换到空分类");
        bar.setFocused(true);
        bar.keyPressed(new KeyEvent(KEY_RIGHT, 0, 0));
        bar.keyPressed(new KeyEvent(KEY_RETURN, 0, 0));
        check(bar.selected() == 2 && list(page).children().size() == 1 && first(page).contains("killed.none Zombie")
                && first(page).contains("killed_by Zombie 4"), "键盘跳过空页，保留只有被杀记录的生物");
        shortcut(page, KEY_2);
        check(bar.selected() == 2, "数字快捷键无法选中空页");
        shortcut(page, KEY_TAB);
        shortcut(page, KEY_F);
        check(bar.selected() == 0 && page.getFocused() == search, "循环换页和查找");
        list(page).setScrollAmount(40);
        search.setValue(" WALK ");
        check(list(page).children().size() == 1 && first(page).equals("stat.minecraft.walk 12 cm"), "忽略大小写和首尾空白，沿用统计格式");
        search.setValue("");
        var scrolled = draw(page);
        check(list(page).scrollAmount() == 40 && scrolled.fadeTop > 0 && scrolled.fadeBottom > 0, "清空筛选恢复浏览位置，滚动列表上下渐隐");
        search.setValue("distance");
        list(page).setScrollAmount(85);
        stats.values.put(Stats.BLOCK_MINED.get(Items.STONE.getBlock()), 17);
        stats.values.put(Stats.ITEM_USED.get(Items.STONE), 9);
        stats.values.put(Stats.ITEM_USED.get(Items.SWORD), 101);
        stats.values.put(Stats.ITEM_CRAFTED.get(Items.BOOK), 8);
        stats.values.put(Stats.ITEM_DROPPED.get(Items.AIR), 1);
        page.onStatsUpdated();
        check(page.getFocused() == search, "后续收包保留输入焦点");
        GuiAnimationController.animated = true;
        shortcut(page, KEY_TAB);
        check(!draw(page).windows.isEmpty(), "换页时恢复筛选词不能打断过渡");
        GuiAnimationController.animated = false;
        check(bar.selected() == 1 && search.getValue().isEmpty() && list(page).children().size() == 3, "合并方块与物品统计，去重并剔除空气");
        check(first(page).startsWith("Sword Mined stats.none"), "非方块物品挖掘数使用原版不可用占位符");
        check(!Stats.ITEM_BROKEN.contains(Items.SWORD) && first(page).contains("Broken 0"), "空计数显示零且不创建新统计");
        var headers = page.children().stream().filter(TransparentButton.class::isInstance).map(TransparentButton.class::cast)
                .filter(b -> b.getY() >= bar.getBottom() && b.getBottom() <= list(page).getY()).toList();
        check(headers.stream().map(b -> b.getMessage().getString()).toList().equals(java.util.List.of(
                "Mined", "Broken", "Crafted", "Used", "Picked up", "Dropped")), "六列表头沿用原版顺序");
        for (int i = 1; i < 6; i++) check(headers.get(i-1).getRight() < headers.get(i).getX(), "小视口下表头互不重叠");
        var used = headers.get(3);
        var cell = new GuiGraphicsExtractor();
        var row = list(page).children().getFirst();
        row.extractContent(cell, used.getX()+4, row.getY()+8, true, 0);
        check(cell.tooltip instanceof java.util.List<?> lines && lines.size() == 2
                && ((net.minecraft.network.chat.Component) lines.get(1)).getString().equals("101"), "悬停显示列名和完整数值");
        row.extractContent(cell, row.getX()+6, row.getY()+8, true, 0);
        check(cell.tooltip instanceof net.minecraft.world.item.ItemStack stack && stack.getItem() == Items.SWORD, "物品名和图标使用原版提示");
        page.mouseClicked(new MouseButtonEvent(used.getX()+1, used.getY()+1), false);
        check(first(page).startsWith("Sword") && first(page).contains("Used 101"), "按原始数值降序");
        used.action.run();
        check(first(page).startsWith("Book"), "切换升序");
        used.action.run();
        check(first(page).startsWith("Sword"), "第三次恢复默认顺序");
        headers.get(0).action.run();
        check(first(page).startsWith("Stone Mined 17"), "挖掘列读方块计数");
        search.setValue("s");
        shortcut(page, KEY_1);
        check(search.getValue().equals("distance") && list(page).scrollAmount() == 85, "按页恢复搜索和滚动位置");
        shortcut(page, KEY_2);
        page.init(1024, 500);
        search = control(page, YzuiSearchBox.class);
        check(mc.connection.sent.size() == 1 && search.getValue().equals("s") && list(page).children().size() == 2
                && first(page).startsWith("Stone"), "调整窗口保留筛选和排序，不重复请求");
        check(page.children().stream().filter(TransparentButton.class::isInstance).map(TransparentButton.class::cast)
                .anyMatch(b -> b.getMessage().getString().equals("gui.done") && b.getTabOrderGroup() == 1), "换页后页脚仍排在列表之后");
        search.setValue("missing");
        check(draw(page).texts.stream().anyMatch(t -> t.value().equals("gui.stats.none_found")), "空搜索结果提示");
        var escape = new KeyEvent(KEY_ESCAPE, 0, 0);
        page.keyPressed(escape);
        check(mc.gui.screen() == page && search.getValue().isEmpty() && list(page).children().size() == 3, "Esc 先清空搜索");
        stats.values.clear();
        page.onStatsUpdated();
        check(control(page, YzuiTabBar.class).selected() == 0 && page.children().stream().noneMatch(headers::contains), "选中分类变空后回到常规页并移除表头");
        check(search.getValue().equals("distance"), "自动返回常规页也保留该页搜索");
        page.keyPressed(escape);
        check(search.getValue().isEmpty() && mc.gui.screen() == page, "自动返回后仍先清空搜索");
        page.keyPressed(escape);
        check(mc.gui.screen() == parent, "Esc 返回原暂停页");
        mc.connection = null;
        var local = new YzuiStatsScreen(parent, stats);
        local.init(480, 360);
        check(control(local, YzuiTabBar.class).nextEnabled(0, 1) == 0 && list(local).children().size() == 31, "无连接时显示现有计数器，空白分类不参与循环");
        ClientExternalSettings.enabled = false;
        var restored = YzuiSettingsRouter.resolve(page);
        check(restored.getClass() == StatsScreen.class && SettingsWidgets.read(restored,"stats", StatsCounter.class) == stats
                && SettingsWidgets.read(restored,"lastScreen", Screen.class) == parent, "关闭 YZUI 后恢复原统计来源与父页");
        System.out.println("PASS 游戏内统计页回归共 " + count + " 项断言");
    }
}
""")


def add_advancement_checks(stub):
    """用原版 26.3 的监听回放顺序驱动实际进度页面、筛选、切页和布局。"""
    base = "net.minecraft.advancements."
    stub(base + "AdvancementHolder", "public record AdvancementHolder(String id, Advancement value) {}")
    stub(base + "Advancement", """
public record Advancement(java.util.Optional<DisplayInfo> display, Requirements requirements) {
    public record Requirements(int size) {}
}
""")
    stub(base + "AdvancementNode", """
public record AdvancementNode(AdvancementHolder holder, AdvancementNode parent, float x, float y) {
    public Advancement advancement() { return holder.value(); }
}
""")
    stub(base + "DisplayInfo", """
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
public record DisplayInfo(Component title, Component description, boolean hidden, Type type, Icon icon) {
    public record Type(String getSerializedName) {}
    public record Icon(ItemStack create) {}
}
""")
    stub(base + "AdvancementProgress", """
import net.minecraft.network.chat.Component;
public record AdvancementProgress(int count, int total) {
    public boolean isDone() { return count == total; }
    public float getPercent() { return (float) count / total; }
    public Component getProgressText() { return total > 1 ? Component.literal(count + "/" + total) : null; }
}
""")
    stub("net.minecraft.client.multiplayer.ClientAdvancements", """
import java.util.*;
import net.minecraft.advancements.*;
public class ClientAdvancements {
    public interface Listener {
        void onAdvancementsUpdated();
        void onAdvancementsCleared();
        void onSelectedTabChanged(AdvancementHolder root);
    }
    public Listener listener;
    public AdvancementHolder selected;
    public final List<AdvancementHolder> opened = new ArrayList<>();
    public final List<AdvancementNode> nodes = new ArrayList<>();
    public final Map<AdvancementHolder, AdvancementProgress> values = new HashMap<>();
    public Map<AdvancementHolder, AdvancementProgress> progress() { return values; }
    public ClientAdvancements tree() { return this; }
    public List<AdvancementNode> roots() { return nodes.stream().filter(n -> n.parent() == null).toList(); }
    public List<AdvancementNode> tasks() { return nodes.stream().filter(n -> n.parent() != null).toList(); }
    public void setSelectedTab(AdvancementHolder root, boolean notify) {
        if (notify && root != null) opened.add(root);
        if (selected == root) return;
        selected = root;
        if (listener != null) listener.onSelectedTabChanged(root);
    }
    public void setListener(Listener next) {
        listener = next;
        if (next != null) {
            next.onAdvancementsUpdated();
            next.onSelectedTabChanged(selected);
        }
    }
}
""")
    stub("net.minecraft.client.gui.screens.advancements.AdvancementsScreen", """
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientAdvancements;
public class AdvancementsScreen extends Screen {
    private final Screen lastScreen;
    private final ClientAdvancements advancements;
    public AdvancementsScreen(ClientAdvancements data, Screen parent) { lastScreen = parent; advancements = data; }
}
""")
    stub("net.minecraft.client.gui.screens.advancements.AdvancementWidgetType", """
import net.minecraft.resources.Identifier;
public enum AdvancementWidgetType {
    OBTAINED, UNOBTAINED;
    public Identifier frameSprite(net.minecraft.advancements.DisplayInfo.Type type) {
        return new Identifier(type.getSerializedName() + "/" + name());
    }
}
""")
    stub("com.mojang.blaze3d.platform.cursor.CursorTypes", "public enum CursorTypes { RESIZE_ALL, RESIZE_EW, RESIZE_NS }")
    stub("net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket", """
public record ServerboundSeenAdvancementsPacket() {
    public static ServerboundSeenAdvancementsPacket closedScreen() { return new ServerboundSeenAdvancementsPacket(); }
}
""")
    stub(PACKAGE + ".client.screen.options.SettingsAdvancementChecks", """
import static com.mojang.blaze3d.platform.InputConstants.*;
import java.util.*;
import net.minecraft.advancements.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket;
import net.minecraft.world.item.Items;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.stats.YzuiAdvancementsScreen;
import top.csituka.youzaiworldcore.client.screen.widget.*;
public class SettingsAdvancementChecks {
    private static final ClientAdvancements data = new ClientAdvancements();
    private static int count;
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        count++;
    }
    private static AdvancementNode add(String name, String detail, AdvancementNode parent, boolean hidden, int size) {
        return add(name, detail, parent, hidden, size, 0, 0);
    }
    private static AdvancementNode add(String name, String detail, AdvancementNode parent, boolean hidden, int size, float x, float y) {
        var display = name == null ? null : new DisplayInfo(Component.literal(name), Component.literal(detail),
                hidden, new DisplayInfo.Type(size > 1 ? "challenge" : "task"), new DisplayInfo.Icon(Items.BOOK.getDefaultInstance()));
        var value = new Advancement(Optional.ofNullable(display), new Advancement.Requirements(size));
        var node = new AdvancementNode(new AdvancementHolder("test:" + data.nodes.size(), value), parent, x, y);
        data.nodes.add(node);
        return node;
    }
    private static <T> T control(Screen page, Class<T> type) {
        return page.children().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }
    private static ObjectSelectionList<?> list(Screen page) { return control(page, ObjectSelectionList.class); }
    private static String row(Screen page, int index) { return list(page).children().get(index).getNarration().getString(); }
    private static AbstractWidget tree(Screen page) {
        return page.children().stream().filter(w -> w.getClass().getSimpleName().equals("AdvancementTreeView"))
                .map(AbstractWidget.class::cast).findFirst().orElseThrow();
    }
    private static GuiGraphicsExtractor draw(Screen page) {
        var g = new GuiGraphicsExtractor();
        page.extractRenderState(g, -1, -1, 0);
        check(g.stack == 0 && !g.inPage && Float.isInfinite(g.clipBottom()), "进度页裁剪与矩阵恢复");
        return g;
    }
    private static boolean text(GuiGraphicsExtractor g, String value) {
        return g.texts.stream().anyMatch(t -> t.value().equals(value));
    }
    private static void shortcut(Screen page, int key) { check(page.keyPressed(new KeyEvent(key, 0, 0x40)), "进度快捷键"); }

    public static void main(String[] args) {
        var mc = Minecraft.getInstance();
        var parent = new PauseScreen();
        var original = new AdvancementsScreen(data, parent);
        ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(original) == original, "关闭 YZUI 保留原版进度");
        ClientExternalSettings.enabled = true;
        var custom = new AdvancementsScreen(data, parent) {};
        check(YzuiSettingsRouter.resolve(custom) == custom, "第三方进度子类不接管");
        var a = add("World", "Start here", null, false, 1);
        var b = add("Caves", "Dig deeper", null, false, 1, 0, 1.5f);
        add(null, "", null, false, 1);
        add("Hidden root", "Must stay hidden", null, true, 1);
        var secret = add("Hidden", "Hidden text", b, true, 1, 1, 0);
        var recipe = add(null, "", secret, false, 1);
        var target = add("Collector", "Gather QUARTZ and diamonds", recipe, false, 4, 2, 0);
        add("Miner", "Gather iron", b, false, 5, 1, 3);
        data.values.put(b.holder(), new AdvancementProgress(1, 1));
        data.values.put(target.holder(), new AdvancementProgress(2, 4));
        data.selected = b.holder();
        mc.gui.setScreen(original);
        var page = (YzuiAdvancementsScreen) mc.gui.screen();
        check(YzuiSettingsRouter.resolve(page) == page, "进度页重复路由保留实例");
        page.openForCheck(480, 360);
        var tabs = control(page, YzuiTabBar.class);
        var search = control(page, YzuiSearchBox.class);
        check(data.listener == page && tabs.selected() == 1 && data.opened.equals(List.of(b.holder())),
                "注册时恢复选中分类，只同步一个打开包");
        var canvas = tree(page);
        check(tabs.nextEnabled(1, 1) == 0 && page.children().stream().noneMatch(ObjectSelectionList.class::isInstance),
                "正常浏览只挂载进度树，过滤无展示与隐藏分类");
        var g = draw(page);
        check(text(g, "screen.youzaiworldcore.advancements.summary 1 3") && g.icons.size() == 3
                && g.progress.equals(List.of(0.5f, 0f)), "可见计数、图标、进度条与零值");
        check(g.frames.equals(List.of(new GuiGraphicsExtractor.NodeFrame("task/OBTAINED",212,194),
                new GuiGraphicsExtractor.NodeFrame("challenge/UNOBTAINED",268,154),
                new GuiGraphicsExtractor.NodeFrame("challenge/UNOBTAINED",240,235))),
                "按原版 28×27 坐标布局，保留半格和任务、挑战边框");
        check(g.fills.contains(new GuiGraphicsExtractor.Rect(226,154,227,195))
                && g.fills.contains(new GuiGraphicsExtractor.Rect(226,154,269,155)),
                "未揭示和无展示节点不单独绘制，连接到最近可见上级");
        var hover = new GuiGraphicsExtractor();
        page.extractRenderState(hover, 268, 154, 0);
        var narration = new NarrationElementOutput();
        canvas.updateNarration(narration);
        var spoken = String.join(" ", narration.messages);
        check(spoken.contains("challenge Collector") && spoken.contains("2/4") && spoken.contains("parent Caves")
                && !spoken.contains("Hidden"), "旁白只包含最近可见上级");
        var lines = ((List<?>) hover.tooltip).stream().map(Object::toString).toList();
        String fullText = String.join("", lines);
        check(fullText.contains("Gather QUARTZ") && fullText.contains("parent Caves")
                && lines.stream().allMatch(line -> mc.font.width(line) <= 260), "完整悬停说明、上级与窄行折行");
        check(hover.cursor == com.mojang.blaze3d.platform.cursor.CursorTypes.RESIZE_ALL
                && !canvas.mouseClicked(new MouseButtonEvent(30, 55), false)
                && !canvas.mouseClicked(new MouseButtonEvent(100, 150, MOUSE_BUTTON_RIGHT), false),
                "仅画布左键可发起拖动");
        var drag = new MouseButtonEvent(268, 154);
        check(page.mouseClicked(drag, false) && page.getFocused() == canvas && page.mouseDragged(drag, 11, -13),
                "点击节点也能拖动画布");
        var moving = new GuiGraphicsExtractor();
        page.extractRenderState(moving, 279, 141, 0);
        check(moving.tooltip == null && moving.frames.get(1).x() == 279 && moving.frames.get(1).y() == 141
                && moving.fills.contains(new GuiGraphicsExtractor.Rect(237,141,238,182)), "节点与折线同步移动，拖动中不弹提示");
        page.mouseReleased(new MouseButtonEvent(10, 10));
        page.mouseDragged(drag, -20, -20);
        var moved = new GuiGraphicsExtractor();
        page.extractRenderState(moved, 279, 141, 0);
        check(moved.frames.equals(moving.frames) && moved.tooltip != null, "画布外松开后停止拖动，新位置可悬停");
        check(page.mouseScrolled(100, 150, 1, 1) && draw(page).frames.get(1).equals(
                new GuiGraphicsExtractor.NodeFrame("challenge/UNOBTAINED",295,157)), "触控板两轴按原版每格 16 移动");
        page.mouseScrolled(100, 150, -1, -1);
        shortcut(page, KEY_F);
        check(page.getFocused() == search, "聚焦搜索");
        page.keyPressed(new KeyEvent(KEY_L, 0, 0));
        check(mc.gui.screen() == page, "搜索中输入进度绑定按键不退出");
        search.setValue("gather");
        check(!page.children().contains(canvas) && list(page).children().size() == 2
                && text(draw(page), "advancements.progress 0 5"), "搜索独占正文并显示多条件完成数");
        check(page.keyPressed(new KeyEvent(KEY_RETURN,0,0)) && page.getFocused() == canvas && search.getValue().isEmpty()
                && draw(page).frames.get(1).equals(new GuiGraphicsExtractor.NodeFrame("challenge/UNOBTAINED",240,195)),
                "回车从搜索结果定位进度树");
        check(canvas.keyPressed(new KeyEvent(KEY_LEFT,0,0)) && draw(page).frames.getFirst().x() == 240,
                "方向键移至邻近可见节点");
        shortcut(page, KEY_F);
        search.setValue("Hidden");
        check(list(page).children().isEmpty() && text(draw(page), "screen.youzaiworldcore.advancements.none_found"),
                "隐藏进度无法通过搜索发现");
        search.setValue("  quartz  ");
        check(list(page).children().size() == 1 && row(page, 0).contains("Collector"), "忽略大小写和空格搜索说明");
        data.values.put(secret.holder(), new AdvancementProgress(1, 1));
        data.values.put(target.holder(), new AdvancementProgress(4, 4));
        data.listener.onAdvancementsUpdated();
        check(page.getFocused() == search && row(page, 0).contains("parent Hidden") && row(page, 0).contains("4/4")
                && text(draw(page), "screen.youzaiworldcore.advancements.summary 3 4"), "实时更新解锁、上级与分组总数");
        GuiAnimationController.animated = true;
        shortcut(page, KEY_1);
        check(!draw(page).windows.isEmpty() && data.opened.equals(List.of(b.holder(), a.holder())), "用户切页发送一次打开包并翻页");
        GuiAnimationController.animated = false;
        data.setSelectedTab(b.holder(), false);
        check(tabs.selected() == 1 && search.getValue().equals("  quartz  ") && data.opened.size() == 2
                && draw(page).windows.isEmpty(), "服务端切页不回发，恢复过滤并尊重静态模式");
        var escape = new KeyEvent(KEY_ESCAPE, 0, 0);
        page.keyPressed(escape);
        var unlocked = draw(page);
        check(search.getValue().isEmpty() && tree(page) == canvas && unlocked.frames.size() == 4
                && unlocked.frames.get(2).sprite().equals("challenge/OBTAINED"), "Esc 清空搜索，新揭示节点与边框已刷新");
        search.setValue("miner");
        check(!page.mouseClicked(new MouseButtonEvent(5,100), false) && !search.getValue().isEmpty(),
                "正文之外不能定位结果");
        check(page.mouseClicked(new MouseButtonEvent(50,100), false) && search.getValue().isEmpty()
                && draw(page).frames.getLast().equals(new GuiGraphicsExtractor.NodeFrame("challenge/UNOBTAINED",240,195)),
                "点击搜索结果清空关键词并定位对应节点");
        for (int i = 0; i < 24; i++) add("Extra " + i, "Detail", b, false, 1, i + 4, i + 4);
        data.listener.onAdvancementsUpdated();
        check(draw(page).frames.size() < 28, "超出画布的节点不提交绘制");
        page.mouseClicked(drag, false);
        page.mouseDragged(drag, -10000, -10000);
        page.mouseReleased(drag);
        var edge = draw(page);
        check(edge.frames.getLast().x() == 240 && edge.frames.getLast().y() == 195, "拖动到远端边界仍能看到末端进度");
        data.listener.onAdvancementsUpdated();
        check(draw(page).frames.equals(edge.frames), "数据更新保留拖动位置");
        shortcut(page, KEY_TAB);
        shortcut(page, KEY_TAB);
        check(tabs.selected() == 1 && draw(page).frames.equals(edge.frames), "切页保留独立拖动位置");
        page.openForCheck(1024, 480);
        var resized = draw(page).frames.getLast();
        check(resized.x() == 512 && resized.y() == 255 && data.opened.size() == 4, "调整窗口保留中心且不重复发包");
        data.nodes.remove(b);
        data.listener.onAdvancementsUpdated();
        check(data.selected == a.holder() && draw(page).frames.size() == 1, "选中分类被移除后回到首个可见分类");
        data.nodes.clear();
        data.values.clear();
        data.listener.onAdvancementsCleared();
        check(text(draw(page), "advancements.empty") && !control(page, YzuiSearchBox.class).active
                && page.children().stream().noneMatch(YzuiTabBar.class::isInstance), "清空进度后不创建无标签分页栏");
        data.listener.onAdvancementsUpdated();
        var restored = add("Reloaded", "New data", null, false, 1);
        data.listener.onAdvancementsUpdated();
        check(data.selected == restored.holder() && tree(page).getMessage().getString().equals("Reloaded"), "重新同步后恢复进度树");
        page.keyPressed(escape);
        check(mc.gui.screen() == parent, "Esc 回到原暂停页");
        page.removed();
        check(data.listener == null && mc.connection.sent.size() == 1
                && mc.connection.sent.getFirst() instanceof ServerboundSeenAdvancementsPacket, "注销监听并沿用原版关闭包");
        mc.gui.setScreen(page);
        page.openForCheck(480, 360);
        check(data.listener == page && tree(page).getMessage().getString().equals("Reloaded"), "旧页面重入时重新监听");
        page.keyPressed(new KeyEvent(KEY_L, 0, 0));
        check(mc.gui.screen() == parent, "进度键返回原父页面");
        mc.connection = null;
        page.removed();
        check(data.listener == null, "断线时只注销监听");
        ClientExternalSettings.enabled = false;
        var vanilla = YzuiSettingsRouter.resolve(page);
        check(vanilla.getClass() == AdvancementsScreen.class
                && SettingsWidgets.read(vanilla, "advancements", ClientAdvancements.class) == data
                && SettingsWidgets.read(vanilla, "lastScreen", Screen.class) == parent, "关闭 YZUI 恢复原版数据来源和父页面");
        System.out.println("PASS 游戏内进度页回归共 " + count + " 项断言");
    }
}
""")


def check_java(java_home):
    sources = {}

    def stub(name, body):
        package, _, _ = name.rpartition(".")
        sources[name.replace(".", "/") + ".java"] = "package " + package + ";\n" + body

    event = "net.minecraft.client.gui.components.events"
    widgets = "net.minecraft.client.gui.components"
    screens = "net.minecraft.client.gui.screens"
    settings = PACKAGE + ".client.screen.options"
    add_stats_checks(stub)
    add_advancement_checks(stub)
    for path in (CLIENT / "client/screen/stats").glob("*.java"):
        sources[path.relative_to(ROOT / "src/client/java").as_posix()] = path.read_text(encoding="utf-8")
    stub("org.jspecify.annotations.Nullable", "public @interface Nullable {}")
    stub(event + ".GuiEventListener", "public interface GuiEventListener {}")
    stub(event + ".ContainerEventHandler", """
public interface ContainerEventHandler extends GuiEventListener {
    java.util.List<? extends GuiEventListener> children();
    GuiEventListener getFocused();
}
""")
    stub("net.minecraft.network.chat.contents.TranslatableContents", """
public record TranslatableContents(String key, java.util.List<Object> arguments) {
    public String getKey() { return key; }
    public Object[] getArgs() { return arguments.toArray(); }
    public String text() {
        StringBuilder result = new StringBuilder(key);
        for (Object arg : arguments) result.append(' ').append(arg instanceof net.minecraft.network.chat.Component c ? c.getString() : arg);
        return result.toString();
    }
}
""")
    stub("net.minecraft.network.chat.Style", """
public record Style(boolean bold, boolean underlined, Object clickEvent, Component.Color color) {
    public Style withFont(Object font) { return this; }
    public Style withColor(int value) { return new Style(bold, underlined, clickEvent, new Component.Color(value)); }
    public static final Style EMPTY = new Style(false, false, null, null);
    public boolean isBold() { return bold; } public boolean isUnderlined() { return underlined; }
    public Style withBold(Boolean value) { return new Style(value, underlined, clickEvent, color); }
    public Style withUnderlined(Boolean value) { return new Style(bold, value, clickEvent, color); }
    public Object getClickEvent() { return clickEvent; }
    public Style withClickEvent(Object value) { return new Style(bold, underlined, value, color); }
    public Component.Color getColor() { return color; }
}
""")
    stub("net.minecraft.network.chat.FormattedText", """
public interface FormattedText {
    interface StyledContentConsumer<T> { java.util.Optional<T> accept(Style style, String text); }
}
""")
    stub("net.minecraft.network.chat.Component", """
public class Component {
    private final Object contents;
    protected Style style = Style.EMPTY;
    private final java.util.List<Component> siblings = new java.util.ArrayList<>();
    public Component(Object contents) { this.contents = contents; }
    public Object getContents() { return contents; }
    public String getString() { return (contents instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.text() : String.valueOf(contents)) + siblings.stream().map(Component::getString).reduce("", String::concat); }
    public static Component literal(String value) { return new Component(value); }
    public static Component empty() { return literal(""); }
    public static Component translatable(String key, Object... args) {
        return new Component(new net.minecraft.network.chat.contents.TranslatableContents(key, java.util.Arrays.asList(args)));
    }
    public Component append(String text) { return literal(getString() + text); }
    public Component append(Component text) { return append(text.getString()); }
    public MutableComponent copy() { var result = new MutableComponent(contents).setStyle(style); result.getSiblings().addAll(siblings); return result; }
    public java.util.List<Component> getSiblings() { return siblings; }
    public <T> java.util.Optional<T> visit(FormattedText.StyledContentConsumer<T> consumer, Style parent) {
        Style inherited = style.getClickEvent() == null ? style.withClickEvent(parent.getClickEvent()) : style;
        var result = consumer.accept(inherited, getString());
        if (result.isPresent()) return result;
        for (Component child : siblings) { result = child.visit(consumer, inherited); if (result.isPresent()) return result; }
        return java.util.Optional.empty();
    }
    public Component withColor(int color) { style = style.withColor(color); return this; }
    public Component withStyle(java.util.function.UnaryOperator<Style> apply) { style = apply.apply(style); return this; }
    public Style getStyle() { return style; }
    public record Color(int value) { public int getValue() { return value; } }
    @Override public boolean equals(Object other) { return other instanceof Component c && java.util.Objects.equals(contents, c.contents); }
    @Override public int hashCode() { return java.util.Objects.hashCode(contents); }
}
""")
    stub("net.minecraft.network.chat.MutableComponent", "public class MutableComponent extends Component { public MutableComponent(Object contents) { super(contents); } public MutableComponent setStyle(Style value) { style = value; return this; } }")
    stub("net.minecraft.util.FormattedCharSequence", """
public interface FormattedCharSequence {
    static FormattedCharSequence codepoint(int code, Object style) { return sink -> sink.accept(0, style, code); }
    boolean accept(Sink sink);
    interface Sink { boolean accept(int index, Object style, int codePoint); }
}
""")
    stub(widgets + ".AbstractWidget", """
public class AbstractWidget implements net.minecraft.client.gui.components.events.GuiEventListener,
        net.minecraft.client.gui.narration.NarratableEntry {
    public boolean visible = true, active = true;
    private int x, y;
    protected int width, height;
    private float alpha = 1;
    private int tabOrderGroup;
    private final WidgetTooltipHolder tooltip = new WidgetTooltipHolder();
    private boolean focused;
    private net.minecraft.network.chat.Component message = net.minecraft.network.chat.Component.empty();
    public AbstractWidget() {}
    public AbstractWidget(net.minecraft.network.chat.Component message) { this.message = message; }
    public AbstractWidget(int x, int y, int width, int height, net.minecraft.network.chat.Component message) { this(message); setRectangle(width, height, x, y); }
    public net.minecraft.network.chat.Component getMessage() { return message; }
    public void setMessage(net.minecraft.network.chat.Component message) { this.message = message; }
    public int getX() { return x; }
    public int getY() { return y; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getRight() { return x + width; }
    public int getBottom() { return y + height; }
    public void setX(int value) { x = value; }
    public void setY(int value) { y = value; }
    public void setWidth(int value) { width = value; }
    public void setHeight(int value) { height = value; }
    public void setRectangle(int width, int height, int x, int y) { setWidth(width); setHeight(height); setX(x); setY(y); }
    public boolean isMouseOver(double x, double y) { return x >= getX() && x < getRight() && y >= getY() && y < getBottom(); }
    public void setTooltip(Tooltip value) { tooltip.set(value); }
    public float getAlpha() { return alpha; }
    public void setAlpha(float value) { alpha = value; }
    public int getTabOrderGroup() { return tabOrderGroup; }
    public void setTabOrderGroup(int value) { tabOrderGroup = value; }
    public void setFocused(boolean value) { focused = value; }
    public boolean isFocused() { return focused; }
    public boolean isHoveredOrFocused() { return focused; }
    public void setDragging(boolean value) {}
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) { extractWidgetRenderState(g, x, y, tick); }
    protected void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) {}
    public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {}
    protected void onDrag(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {}
    public void onRelease(net.minecraft.client.input.MouseButtonEvent event) {}
    protected void handleCursor(net.minecraft.client.gui.GuiGraphicsExtractor g) {}
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        if (event.button() != 1) return false;
        onDrag(event, dx, dy); return true;
    }
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() != 1) return false;
        onRelease(event); return true;
    }
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (!active || !visible || event.button() != 1 || !isMouseOver(event.x(), event.y())) return false;
        onClick(event, doubleClick); return true;
    }
    public boolean mouseScrolled(double x, double y, double dx, double dy) { return false; }
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) { return false; }
    public void playDownSound(Object manager) {}
    protected net.minecraft.network.chat.MutableComponent createNarrationMessage() { return getMessage().copy(); }
    protected void defaultButtonNarrationText(net.minecraft.client.gui.narration.NarrationElementOutput output) { output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE, createNarrationMessage()); }
    protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) { defaultButtonNarrationText(output); }
    public void updateNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) { updateWidgetNarration(output); }
}
""")
    stub("net.minecraft.client.gui.narration.NarratableEntry", "public interface NarratableEntry { enum NarrationPriority { NONE, FOCUSED } default NarrationPriority narrationPriority() { return NarrationPriority.NONE; } default void updateNarration(NarrationElementOutput output) {} }")
    stub("net.minecraft.client.gui.narration.NarratedElementType", "public enum NarratedElementType { TITLE, HINT, POSITION }")
    stub("net.minecraft.client.gui.narration.NarrationElementOutput", """
public class NarrationElementOutput {
    public final java.util.List<String> messages = new java.util.ArrayList<>();
    public NarrationElementOutput nest() { return this; }
    public void add(NarratedElementType type, net.minecraft.network.chat.Component message) { messages.add(message.getString()); }
}
""")
    stub("net.minecraft.resources.Identifier", "public record Identifier(String value) { public static Identifier fromNamespaceAndPath(String ns, String path) { return new Identifier(ns + ':' + path); } }")
    stub("net.minecraft.client.renderer.RenderPipelines", "public class RenderPipelines { public static final Object GUI_TEXTURED = new Object(); }")
    stub("net.minecraft.client.gui.GuiGraphicsExtractor", """
public class GuiGraphicsExtractor implements top.csituka.youzaiworldcore.client.render.YzuiPageWindow.Canvas {
    public int stack;
    public record Edge(int left, int right, int fade) {}
    private final java.util.ArrayDeque<Edge> clips = new java.util.ArrayDeque<>();
    public Edge clip() { return clips.getFirst(); }
    public final java.util.List<Edge> windows = new java.util.ArrayList<>();
    public boolean inPage;
    public int fadeTop, fadeBottom;
    public void youzaiworldcore$pageBoundary(boolean begin, int fade, int top, int bottom) {
        fadeTop = top; fadeBottom = bottom;
        var clip = clips.getFirst();
        if (begin == inPage || originX != 0) throw new AssertionError("翻页边界应固定、成对提交");
        if (begin) windows.add(new Edge(clip.left(), clip.right(), fade));
        inPage = begin;
    }
    public GuiGraphicsExtractor pose() { return this; }
    private final java.util.ArrayDeque<Float> origins = new java.util.ArrayDeque<>();
    private float originX;
    public void pushMatrix() { origins.push(originX); stack++; }
    public void popMatrix() { originX = origins.pop(); if (--stack < 0) throw new AssertionError(); }
    public void translate(float x, float y) { originX += x; }
    public void scale(float x, float y) {}
    public float rotation; public void rotate(float radians) { rotation = radians; }
    public enum HoveredTextEffects { NONE, TOOLTIP_ONLY, TOOLTIP_AND_CURSOR }
    public HoveredTextEffects hoveredTextEffects;
    public ActiveTextCollector textRendererForWidget(net.minecraft.client.gui.components.AbstractWidget widget, HoveredTextEffects effects) {
        hoveredTextEffects = effects;
        return (text, x, y) -> text(null, text, x, y);
    }
    public record Text(String value, int x, int y) {}
    public final java.util.List<Text> texts = new java.util.ArrayList<>();
    public final java.util.List<Integer> glyphs = new java.util.ArrayList<>();
    public void text(Object... args) {
        Object value = args[1];
        if (value instanceof net.minecraft.util.FormattedCharSequence line) {
            boolean[] icon = {false};
            line.accept((i, style, code) -> {
                if (code >= 0xF0000 && code <= 0xFFFFD) icon[0] = glyphs.add(code);
                return true;
            });
            if (icon[0]) return;
        }
        texts.add(new Text(value instanceof net.minecraft.network.chat.Component component ? component.getString() : value.toString(), Math.round((int) args[2] + originX), (int) args[3]));
    }
    public void blit(Object... args) {}
    public final java.util.List<Object> icons = new java.util.ArrayList<>();
    public record NodeFrame(String sprite, int x, int y) {}
    public final java.util.List<NodeFrame> frames = new java.util.ArrayList<>();
    public Object cursor;
    public void requestCursor(Object cursor) { this.cursor = cursor; }
    public void blitSprite(Object pipeline, net.minecraft.resources.Identifier id, int x, int y, int width, int height) {
        if (width != 26 || height != 26) throw new AssertionError("进度节点边框尺寸");
        frames.add(new NodeFrame(id.value(), x + 13 + Math.round(originX), y + 13));
    }
    public void fakeItem(net.minecraft.world.item.ItemStack icon, int x, int y) {
        var frame = frames.getLast();
        if (frame.x() != x + Math.round(originX) + 8 || frame.y() != y + 8)
            throw new AssertionError("物品图标没有居中");
        icons.add(icon);
    }
    public final java.util.List<Float> progress = new java.util.ArrayList<>();
    public void item(Object... args) { icons.add(args[0]); }
    public Object tooltip;
    public void setTooltipForNextFrame(Object... args) { tooltip = args[args.length - 3]; }
    public void setComponentTooltipForNextFrame(Object... args) { tooltip = args[1]; }
    public record Rect(int left, int top, int right, int bottom) {}
    public final java.util.List<Rect> fills = new java.util.ArrayList<>();
    public void fill(int left, int top, int right, int bottom, int color) { fills.add(new Rect(left, top, right, bottom)); }
    public void outline(int x, int y, int width, int height, int color) {}
    // 模拟 ScreenRectangle.transformAxisAligned 对起点和高度分别取整，记录绘制时实际可见的下沿。
    public float clipScale = 1;
    private final java.util.ArrayDeque<Float> clipBottoms = new java.util.ArrayDeque<>();
    public float clipBottom() { return clipBottoms.isEmpty() ? Float.POSITIVE_INFINITY : clipBottoms.peek(); }
    public void enableScissor(int left, int top, int right, int bottom) {
        float edge = (float)(Math.floor(top * clipScale) + Math.floor(bottom * clipScale - top * clipScale));
        clipBottoms.push(Math.min(clipBottom(), edge / clipScale));
        clips.push(new Edge(left, right, 0));
    }
    public void disableScissor() { clips.pop(); clipBottoms.pop(); } public void nextStratum() {}
    public int guiWidth() { return 900; } public int guiHeight() { return 420; }
}
""")
    stub("net.minecraft.client.gui.ActiveTextCollector", "public interface ActiveTextCollector { void accept(net.minecraft.network.chat.Component text, int x, int y); }")
    stub("net.minecraft.client.gui.Font", """
public class Font {
    public final int lineHeight = 9;
    public int advance = 6;
    public int width(String text) { return text.length() * advance; }
    public int width(net.minecraft.util.FormattedCharSequence text) { return width(text.toString()); }
    public int width(net.minecraft.network.chat.Component text) { return width(text.getString()); }
    private record Line(String text) implements net.minecraft.util.FormattedCharSequence {
        public String toString() { return text; }
        public boolean accept(Sink sink) {
            for (int i = 0; i < text.length(); i++) if (!sink.accept(i, null, text.charAt(i))) return false;
            return true;
        }
    }
    public java.util.List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.Component text, int width) {
        String value = text.getString();
        java.util.List<net.minecraft.util.FormattedCharSequence> lines = new java.util.ArrayList<>();
        int size = Math.max(1, width / advance);
        for (int start = 0; start < value.length(); start += size) lines.add(new Line(value.substring(start, Math.min(value.length(), start + size))));
        return lines;
    }
}
""")
    stub("net.minecraft.client.input.KeyEvent", """
public record KeyEvent(int key, int scanCode, int modifiers) {
    public boolean isEscape() { return key == 41; }
    public boolean isCycleFocus() { return key == 43; }
    public boolean hasControlDownWithQuirk() { return (modifiers & 0xC0) != 0; }
    public boolean hasShiftDown() { return (modifiers & 3) != 0; }
}
""")
    # 26.3 改用 SDL：鼠标左键为 1，键值为 SDL 扫描码（数值与原版 InputConstants 一致）。
    stub("net.minecraft.client.input.MouseButtonEvent", "public record MouseButtonEvent(double x, double y, int button) { public int buttonInfo() { return button; } public MouseButtonEvent(double x, double y) { this(x, y, 1); } }")
    stub("com.mojang.blaze3d.platform.InputConstants", """
public class InputConstants {
    public static final int KEY_F=9, KEY_L=15, KEY_1=30, KEY_2=31, KEY_3=32, KEY_ESCAPE=41, KEY_RETURN=40, KEY_NUMPADENTER=88,
        KEY_SPACE=44, KEY_TAB=43, KEY_UP=82, KEY_DOWN=81, KEY_LEFT=80, KEY_RIGHT=79, KEY_HOME=74, KEY_END=77,
        KEY_PAGEUP=75, KEY_PAGEDOWN=78,
        MOUSE_BUTTON_LEFT=1, MOUSE_BUTTON_MIDDLE=2, MOUSE_BUTTON_RIGHT=3, PRESS=1, RELEASE=0, REPEAT=-1;
    public static Key getKey(net.minecraft.client.input.KeyEvent event) { return new Key(event.key()); }
    public record Key(int code) {
        public java.util.OptionalInt getNumericKeyValue() {
            return code >= KEY_1 && code <= KEY_1 + 9 ? java.util.OptionalInt.of((code - KEY_1 + 1) % 10) : java.util.OptionalInt.empty();
        }
    }
}
""")
    stub("net.minecraft.client.gui.narration.NarrationTrigger", "public enum NarrationTrigger { MOUSE, KEYBOARD, SYSTEM }")
    stub(widgets + ".Tooltip", "public record Tooltip(net.minecraft.network.chat.Component message) { public static Tooltip create(net.minecraft.network.chat.Component text) { return new Tooltip(text); } }")
    stub(widgets + ".WidgetTooltipHolder", """
public class WidgetTooltipHolder {
    private Tooltip value;
    public Tooltip get() { return value; }
    public void set(Tooltip value) { this.value = value; }
}
""")
    stub(widgets + ".CycleButton", """
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
public class CycleButton<T> extends Button implements ResettableOptionWidget {
    private final Component name;
    private final ValueListSupplier<T> values;
    private final Function<T, Component> valueStringifier;
    private final OnValueChange<T> onValueChange;
    private T value;
    public int applications;
    public CycleButton(Component name, ValueListSupplier<T> values, Function<T, Component> labels, T value, OnValueChange<T> callback) {
        super(name); this.name = name; this.values = values; valueStringifier = labels; onValueChange = callback; this.value = value;
    }
    public T getValue() { return value; }
    public void setValue(T value) { this.value = value; applications++; }
    public void resetValue() {}
    public net.minecraft.network.chat.MutableComponent createDefaultNarrationMessage() {
        return Component.literal(name.getString() + ": " + valueStringifier.apply(value).getString()).copy();
    }
    public interface ValueListSupplier<T> { List<T> getDefaultList(); List<T> getSelectedList(); }
    public interface OnValueChange<T> { void onValueChange(CycleButton<T> button, T value); }
}
""")
    stub(widgets + ".AbstractSliderButton", """
public abstract class AbstractSliderButton extends AbstractWidget {
    protected double value;
    public AbstractSliderButton(int x, int y, int width, int height, net.minecraft.network.chat.Component label, double value) { super(x, y, width, height, label); this.value = value; }
    protected void setValue(double value) { this.value = Math.max(0, Math.min(1, value)); applyValue(); updateMessage(); }
    public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) { setValue((event.x() - getX() - 4) / (getWidth() - 8)); }
    protected abstract void applyValue();
    protected abstract void updateMessage();
    public void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) {
        var style = top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride.get(this);
        new top.csituka.youzaiworldcore.client.render.YzuiSlider().draw(g, this, value, false,
                style == top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride.STYLE_SETTINGS_SLIDER);
    }
}
""")
    stub(widgets + ".EditBox", """
public class EditBox extends AbstractWidget {
    private String value = "";
    private java.util.function.Consumer<String> responder;
    public EditBox(net.minecraft.client.gui.Font font, int x, int y, int width, int height, net.minecraft.network.chat.Component label) { super(label); setRectangle(width, height, x, y); }
    public void setHint(net.minecraft.network.chat.Component text) {}
    public void setMaxLength(int length) {}
    public void setValue(String value) { this.value = value; if (responder != null) responder.accept(value); }
    public String getValue() { return value; }
    public void setResponder(java.util.function.Consumer<String> responder) { this.responder = responder; }
}
""")
    stub(widgets + ".MultiLineTextWidget", """
public class MultiLineTextWidget extends AbstractWidget {
    public MultiLineTextWidget setMaxWidth(int width) { setWidth(width); setHeight(net.minecraft.client.Minecraft.getInstance().font.split(getMessage(), width).size() * 9); return this; }
    public MultiLineTextWidget setMaxRows(int rows) { return this; }
    public void visitLines(net.minecraft.client.gui.ActiveTextCollector collector) { collector.accept(getMessage(), getX(), getY()); }
}
""")
    stub(widgets + ".FocusableTextWidget", """
public class FocusableTextWidget extends MultiLineTextWidget {
    public int renders;
    private java.util.function.Consumer<net.minecraft.network.chat.Style> clickHandler;
    public FocusableTextWidget(net.minecraft.network.chat.Component label) { setMessage(label); }
    public FocusableTextWidget setComponentClickHandler(java.util.function.Consumer<net.minecraft.network.chat.Style> value) { clickHandler = value; return this; }
    public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (clickHandler != null) getMessage().<net.minecraft.network.chat.Style>visit((style, text) -> java.util.Optional.ofNullable(style.getClickEvent() == null ? null : style), net.minecraft.network.chat.Style.EMPTY).ifPresent(clickHandler);
    }
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) { if (!isFocused() || event.key() != 40) return false; onClick(new net.minecraft.client.input.MouseButtonEvent(getX(), getY()), false); return true; }
    protected void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) { renders++; }
}
""")
    # 26.2 列表替身只提供已核验的坐标、滚动上限和“保证可见”语义；分组算法使用实际源码。
    stub(widgets + ".AbstractSelectionList", """
import net.minecraft.client.gui.components.events.*;
public abstract class AbstractSelectionList<E extends AbstractSelectionList.Entry<E>> extends AbstractWidget implements ContainerEventHandler {
    protected boolean centerListVertically;
    private final java.util.List<E> entries = new java.util.ArrayList<>();
    private E selected, focused;
    private double scroll;
    public AbstractSelectionList(net.minecraft.client.Minecraft minecraft, int width, int height, int y, int entryHeight) { setRectangle(width, height, 0, y); }
    public void updateSizeAndPosition(int w, int h, int x, int y) { setRectangle(w, h, x, y); setScrollAmount(scrollAmount()); }
    public java.util.List<E> children() { return entries; }
    public E getSelected() { return selected; }
    public void setSelected(E value) { selected = value; }
    public E getFocused() { return focused; }
    @SuppressWarnings("unchecked")
    public void setFocused(GuiEventListener value) { focused = (E) value; }
    protected E getHovered() { return null; }
    protected final E getEntryAtPosition(double x, double y) {
        for (var entry : entries) if (entry.isMouseOver(x, y)) return entry;
        return null;
    }
    protected void clearEntries() { entries.clear(); selected = null; }
    protected int addEntry(E entry, int height) { entry.setHeight(height); entries.add(entry); positionEntries(); return entries.size() - 1; }
    public double scrollAmount() { return scroll; }
    public int maxScrollAmount() { return Math.max(0, entries.stream().mapToInt(Entry::getHeight).sum() + 4 - getHeight()); }
    public void setScrollAmount(double value) { scroll = Math.max(0, Math.min(value, maxScrollAmount())); positionEntries(); }
    private void positionEntries() {
        int y = getY() + 2 - (int) scroll;
        for (E entry : entries) { entry.setX(getRowLeft()); entry.setWidth(getRowWidth()); entry.setY(y); y += entry.getHeight(); }
    }
    protected void scrollToEntry(E entry) {
        int above = entry.getY() - getY() - 2;
        if (above < 0) setScrollAmount(scroll + above);
        int below = getBottom() - entry.getY() - entry.getHeight() - 2;
        if (below < 0) setScrollAmount(scroll - below);
    }
    public boolean mouseScrolled(double x, double y, double dx, double dy) { setScrollAmount(scroll - dy * 20); return true; }
    public int getRowWidth() { return getWidth(); }
    public int getRowLeft() { return getX(); }
    protected int scrollBarX() { return getRight(); }
    protected void extractListBackground(net.minecraft.client.gui.GuiGraphicsExtractor g) {}
    protected void extractListSeparators(net.minecraft.client.gui.GuiGraphicsExtractor g) {}
    protected void enableScissor(net.minecraft.client.gui.GuiGraphicsExtractor g) {
        g.enableScissor(getX(), getY(), getRight(), getBottom());
    }
    public void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) {
        enableScissor(g);
        extractListItems(g, x, y, tick);
        g.disableScissor();
    }
    protected void extractListItems(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) {
        for (E row : entries) if (row.getY() <= getBottom() && row.getBottom() >= getY()) row.extractContent(g,x,y,false,tick);
    }
    public void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {}
    public abstract static class Entry<E extends Entry<E>> extends AbstractWidget {
        public abstract void extractContent(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float tick);
    }
}
""")
    stub(widgets + ".ContainerObjectSelectionList", """
import net.minecraft.client.gui.components.events.*;
public abstract class ContainerObjectSelectionList<E extends ContainerObjectSelectionList.Entry<E>> extends AbstractSelectionList<E> {
    public ContainerObjectSelectionList(net.minecraft.client.Minecraft minecraft, int width, int height, int y, int entryHeight) { super(minecraft, width, height, y, entryHeight); }
    public abstract static class Entry<E extends Entry<E>> extends AbstractSelectionList.Entry<E> implements ContainerEventHandler {
        private GuiEventListener focused;
        public GuiEventListener getFocused() { return focused; }
        // 26.3 在子控件处理点击之后分派焦点，原版行即便再次聚焦同一控件也会先令它失焦。
        public void setFocused(GuiEventListener value) {
            if (focused instanceof AbstractWidget previous) previous.setFocused(false);
            if (value instanceof AbstractWidget next) next.setFocused(true);
            focused = value;
        }
        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean actual) {
            for (var child : children()) {
                if (child instanceof AbstractWidget widget && widget.isMouseOver(event.x(), event.y())) {
                    if (widget.mouseClicked(event, actual)) setFocused(widget);
                    return true;
                }
            }
            return false;
        }
        public abstract java.util.List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables();
    }
}
""")
    stub("net.minecraft.client.OptionInstance", """
public class OptionInstance<T> {
    public final String name;
    private T value;
    public OptionInstance(String name, T value) { this.name = name; this.value = value; }
    public T get() { return value; }
    public void set(T value) { this.value = value; }
    public net.minecraft.client.gui.components.AbstractWidget createButton(Object options) { return new net.minecraft.client.gui.components.FixtureOptionWidget(this); }
    public static final class OptionInstanceSliderButton<N> extends net.minecraft.client.gui.components.FixtureOptionWidget {
        private final OptionInstance<N> instance;
        private Long delayedApplyAt;
        private N desired;
        public int commits;
        public OptionInstanceSliderButton(OptionInstance<N> instance) { super(instance); this.instance = instance; desired = instance.get(); }
        public void edit(N value) { desired = value; delayedApplyAt = 1L; }
        public void applyUnsavedValue() { commits++; instance.set(desired); displayed = desired; }
        @Override public void resetValue() { super.resetValue(); desired = instance.get(); delayedApplyAt = null; }
    }
}
""")
    stub("net.minecraft.client.input.InputWithModifiers", "public interface InputWithModifiers {}")
    stub("net.minecraft.network.chat.FontDescription", "public interface FontDescription { record Resource(net.minecraft.resources.Identifier id) {} }")
    stub(PACKAGE + ".YouzaiworldCore", 'public class YouzaiworldCore { public static final String MOD_ID = "youzaiworldcore"; }')
    stub(widgets + ".AbstractButton", """
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
public abstract class AbstractButton extends AbstractWidget {
    public AbstractButton(int x, int y, int w, int h, Component message) { super(x,y,w,h,message); }
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int x, int y, float tick) { extractContents(g,x,y,tick); }
    protected abstract void extractContents(GuiGraphicsExtractor g, int x, int y, float tick);
    public abstract void onPress(InputWithModifiers input);
    public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean actual) { onPress(null); }
}
""")
    stub(widgets + ".Button", """
import net.minecraft.network.chat.Component;
public class Button extends AbstractWidget {
    public Button(Component message) { super(message); }
    public static Builder builder(Component message, java.util.function.Consumer<Button> handler) { return new Builder(new Button(message) {
        public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean actual) { handler.accept(this); }
    }); }
    public record Builder(Button button) {
        public Builder width(int w) { button.setWidth(w); return this; }
        public Builder bounds(int x, int y, int w, int h) { button.setRectangle(w,h,x,y); return this; }
        public Button build() { return button; }
    }
}
""")
    for name in ("StringWidget", "Checkbox"):
        stub(widgets + "." + name, "public class " + name + " extends AbstractWidget { public " + name
             + "(net.minecraft.network.chat.Component message) { super(message); } }")
    stub(widgets + ".ResettableOptionWidget", "public interface ResettableOptionWidget { void resetValue(); }")
    stub(widgets + ".FixtureOptionWidget", """
public class FixtureOptionWidget extends AbstractWidget implements ResettableOptionWidget {
    public final net.minecraft.client.OptionInstance<?> option;
    public Object displayed;
    public FixtureOptionWidget(net.minecraft.client.OptionInstance<?> option) {
        super(net.minecraft.network.chat.Component.literal(option.name)); this.option = option; displayed = option.get();
    }
    public void resetValue() { displayed = option.get(); }
}
""")
    stub(widgets + ".OptionsList", """
import net.minecraft.client.gui.components.events.*;
public class OptionsList extends AbstractWidget implements ContainerEventHandler {
    public record OptionInstanceWidget(AbstractWidget widget, net.minecraft.client.OptionInstance<?> optionInstance) {}
    public abstract static class AbstractEntry implements ContainerEventHandler { public GuiEventListener getFocused() { return null; } }
    protected static class Entry extends AbstractEntry {
        private final java.util.List<OptionInstanceWidget> children;
        Entry(OptionInstanceWidget binding) { children = java.util.List.of(binding); }
        public java.util.List<? extends GuiEventListener> children() { return children.stream().map(OptionInstanceWidget::widget).toList(); }
        public GuiEventListener getFocused() { return null; }
    }
    public static class HeaderEntry extends AbstractEntry {
        private final AbstractWidget widget;
        HeaderEntry(net.minecraft.network.chat.Component label) {
            widget = new FocusableTextWidget(label.copy().setStyle(net.minecraft.network.chat.Style.EMPTY.withBold(true).withUnderlined(true)));
        }
        public java.util.List<? extends GuiEventListener> children() { return java.util.List.of(widget); }
    }
    private final java.util.List<AbstractEntry> rows = new java.util.ArrayList<>();
    public java.util.List<AbstractEntry> children() { return rows; }
    public GuiEventListener getFocused() { return null; }
    public void add(AbstractWidget widget, net.minecraft.client.OptionInstance<?> option) { rows.add(new Entry(new OptionInstanceWidget(widget, option))); }
    public void addHeader(net.minecraft.network.chat.Component label) { rows.add(new HeaderEntry(label)); }
    public int flushes;
    public void applyUnsavedChanges() { flushes++; }
}
""")
    stub(screens + ".Screen", """
import net.minecraft.client.gui.components.events.*;
public class Screen implements ContainerEventHandler {
    public static final java.util.List<Screen> created = new java.util.ArrayList<>();
    public final java.util.List<GuiEventListener> nodes = new java.util.ArrayList<>();
    public GuiEventListener focused;
    public int width = 800, height = 480, additions, removals, ticks;
    public final net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
    public final net.minecraft.client.gui.Font font = minecraft.font;
    protected net.minecraft.network.chat.Component title;
    public Screen() { created.add(this); }
    public Screen(net.minecraft.network.chat.Component title) { this(); this.title = title; }
    protected void init() {}
    protected void repositionElements() {}
    protected void rebuildWidgets() {}
    public void setDragging(boolean active) {}
    public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) {}
    public <T extends net.minecraft.client.gui.components.AbstractWidget> T addWidget(T widget) { nodes.add(widget); return widget; }
    protected void removeWidget(GuiEventListener widget) { nodes.remove(widget); if (focused == widget) clearFocus(); }
    public void clearWidgets() { nodes.clear(); }
    public void clearFocus() { focused = null; }
    public <T extends net.minecraft.client.gui.components.AbstractWidget> T addRenderableWidget(T widget) { nodes.add(widget); return widget; }
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick) {}
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) { if (event.isEscape()) { onClose(); return true; } return false; }
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean actual) {
        for (var node : nodes) {
            if (node instanceof net.minecraft.client.gui.components.AbstractWidget w && w.mouseClicked(event, actual)) {
                setFocused(w); return true;
            }
        }
        return false;
    }
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        return focused instanceof net.minecraft.client.gui.components.AbstractWidget w && w.mouseDragged(event, dx, dy);
    }
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        return focused instanceof net.minecraft.client.gui.components.AbstractWidget w && w.mouseReleased(event);
    }
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        for (var node : nodes)
            if (node instanceof net.minecraft.client.gui.components.AbstractWidget w && w.isMouseOver(x, y))
                return w.mouseScrolled(x, y, dx, dy);
        return false;
    }
    public boolean isPauseScreen() { return false; }
    public net.minecraft.network.chat.Component getTitle() { return title == null ? net.minecraft.network.chat.Component.literal(getClass().getSimpleName()) : title; }
    public void init(int width, int height) { this.width = width; this.height = height; }
    private boolean initializedForCheck;
    public void openForCheck(int w, int h) {
        init(w, h);
        if (initializedForCheck) repositionElements(); else init();
        initializedForCheck = true;
    }
    public void added() { additions++; }
    public void removed() { removals++; }
    public void tick() { ticks++; }
    public void updateNarratorStatus(boolean active, net.minecraft.client.gui.narration.NarrationTrigger trigger) {}
    public java.util.List<GuiEventListener> children() { return nodes; }
    public GuiEventListener getFocused() { return focused; }
    public void setFocused(GuiEventListener value) { focused = value; }
    public void onClose() {}
    public boolean shouldCloseOnEsc() { return true; }
}
""")
    for name in ("TitleScreen", "PauseScreen", "CreditsAndAttributionScreen", "ConfirmScreen",
                 "multiplayer.RestrictionsScreen", "options.InWorldGameRulesScreen",
                 "options.UnsupportedGraphicsWarningScreen", "packs.PackSelectionScreen"):
        stub(screens + "." + name, "public class " + name.rsplit(".", 1)[-1] + " extends " + screens + ".Screen {}")
    stub(screens + ".ConfirmLinkScreen", "public class ConfirmLinkScreen extends ConfirmScreen {}")
    stub("example.CustomConfirmLink", "public class CustomConfirmLink extends net.minecraft.client.gui.screens.ConfirmLinkScreen {}")
    stub(screens + ".WinScreen", """
public class WinScreen extends Screen { private final boolean poem; public WinScreen(boolean poem) { this.poem = poem; } }
""")
    stub(screens + ".options.OptionsSubScreen", """
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;
public class OptionsSubScreen extends Screen {
    public static final OptionInstance<Boolean> SHARED = new OptionInstance<>("shared.control", false);
    public static final OptionInstance<Integer> RANGE = new OptionInstance<>("shared.slider", 1);
    protected final Screen lastScreen;
    public OptionsSubScreen(Screen parent) { lastScreen = parent; }
    public void init(int width, int height) {
        super.init(width, height);
        if (!nodes.isEmpty()) return;
        OptionsList list = new OptionsList();
        String name = getClass().getSimpleName();
        OptionInstance<?> option = name.equals("ControlsScreen") || name.equals("AccessibilityOptionsScreen")
                ? SHARED : new OptionInstance<>(name + ".value", "initial");
        list.add(new FixtureOptionWidget(option), option);
        if (name.equals("VideoSettingsScreen") || name.equals("AccessibilityOptionsScreen")) {
            list.add(new OptionInstance.OptionInstanceSliderButton<>(RANGE), RANGE);
        }
        nodes.add(new StringWidget(getTitle())); nodes.add(list); nodes.add(new Button(Component.translatable("gui.done")));
        if (name.equals("ControlsScreen")) {
            nodes.add(new Button(Component.translatable("options.mouse_settings")));
            nodes.add(new Button(Component.translatable("controls.keybinds")));
        }
    }
}
""")
    for name in ("SkinCustomizationScreen", "SoundOptionsScreen", "FontOptionsScreen", "ChatOptionsScreen",
                 "AccessibilityOptionsScreen", "OnlineOptionsScreen", "MouseSettingsScreen", "controls.ControlsScreen"):
        simple = name.rsplit('.', 1)[-1]
        stub(screens + ".options." + name, "public class " + simple + " extends " + screens + ".options.OptionsSubScreen { public "
             + simple + "(" + screens + ".Screen parent, Object options) { super(parent); } }")
    stub(screens + ".options.AccessibilityOptionsScreen", """
public class AccessibilityOptionsScreen extends OptionsSubScreen {
    private boolean populated;
    public AccessibilityOptionsScreen(net.minecraft.client.gui.screens.Screen parent, Object options) { super(parent); }
    public void init(int width, int height) {
        super.init(width, height); if (populated) return; populated = true;
        var options = net.minecraft.client.Minecraft.getInstance().options;
        var list = (net.minecraft.client.gui.components.OptionsList) nodes.stream().filter(net.minecraft.client.gui.components.OptionsList.class::isInstance).findFirst().orElseThrow();
        for (var option : java.util.List.of(options.highContrast(), options.darkMojangStudiosBackground(), options.narrator(), options.narratorHotkey(), options.highContrastBlockOutline(), options.showSubtitles())) {
            list.add(new net.minecraft.client.gui.components.FixtureOptionWidget(option), option);
        }
        nodes.add(new net.minecraft.client.gui.components.Button(net.minecraft.network.chat.Component.translatable("options.accessibility.link")));
        nodes.add(new net.minecraft.client.gui.components.Button(net.minecraft.network.chat.Component.translatable("options.controls")));
        nodes.add(new net.minecraft.client.gui.components.Button(net.minecraft.network.chat.Component.literal("kept.customAccessibility")));
    }
}
""")
    stub(screens + ".options.VideoSettingsScreen", """
public class VideoSettingsScreen extends OptionsSubScreen {
    private boolean headersAdded;
    public final net.minecraft.client.gui.components.FocusableTextWidget note = new net.minecraft.client.gui.components.FocusableTextWidget(net.minecraft.network.chat.Component.literal("video.note").copy().setStyle(net.minecraft.network.chat.Style.EMPTY.withClickEvent(new Object())));
    public VideoSettingsScreen(net.minecraft.client.gui.screens.Screen parent, net.minecraft.client.Minecraft minecraft, Object options) { super(parent); }
    public void init(int width, int height) {
        super.init(width, height);
        if (headersAdded) return;
        headersAdded = true;
        nodes.add(1, new net.minecraft.client.gui.components.StringWidget(
                net.minecraft.network.chat.Component.translatable("options.restartRequired").withColor(0xDF5050)));
        var list = (net.minecraft.client.gui.components.OptionsList) nodes.stream().filter(net.minecraft.client.gui.components.OptionsList.class::isInstance).findFirst().orElseThrow();
        int index = 0;
        for (String key : java.util.List.of("display", "quality", "preferences")) {
            list.addHeader(net.minecraft.network.chat.Component.translatable("options.video." + key + ".header"));
            var option = new net.minecraft.client.OptionInstance<>("video.section.option." + index++, false);
            list.add(new net.minecraft.client.gui.components.FixtureOptionWidget(option), option);
        }
        nodes.add(note);
    }
}
""")
    stub(screens + ".options.HasDifficultyReaction", "public interface HasDifficultyReaction { void onDifficultyChanged(); }")
    stub(screens + ".WorldOptionsScreen", """
import net.minecraft.client.gui.screens.options.HasDifficultyReaction;
public class WorldOptionsScreen extends net.minecraft.client.gui.screens.Screen implements HasDifficultyReaction {
    private final net.minecraft.client.gui.screens.Screen lastScreen;
    public int difficultyUpdates;
    public WorldOptionsScreen(net.minecraft.client.gui.screens.Screen parent, Object level) { lastScreen = parent; }
    public void onDifficultyChanged() { difficultyUpdates++; }
}
""")
    stub(screens + ".options.OptionsScreen", """
import net.minecraft.client.gui.screens.Screen;
public class OptionsScreen extends Screen {
    private final Screen lastScreen;
    public OptionsScreen(Screen parent, Object options) { lastScreen = parent; }
    public Screen getLastScreen() { return lastScreen; }
    public void init(int width, int height) {
        super.init(width, height);
        if (!nodes.isEmpty()) return;
        nodes.add(new net.minecraft.client.OptionInstance.OptionInstanceSliderButton<>(net.minecraft.client.Minecraft.getInstance().options.fov()));
        for (String key : java.util.List.of("options.video", "options.sounds", "options.controls", "options.chat",
                "options.accessibility", "options.online", "options.skinCustomisation",
                "options.language", "options.resourcepack", "options.telemetry", "options.credits_and_attribution", "thirdparty.entry", "gui.done")) {
            nodes.add(new net.minecraft.client.gui.components.Button(net.minecraft.network.chat.Component.translatable(key)));
        }
    }
}
""")
    stub("example.OtherOptions", """
public class OtherOptions extends net.minecraft.client.gui.screens.options.OptionsSubScreen {
    public OtherOptions(net.minecraft.client.gui.screens.Screen parent) { super(parent); }
}
""")
    stub("example.OtherHome", """
public class OtherHome extends net.minecraft.client.gui.screens.options.OptionsScreen {
    public OtherHome(net.minecraft.client.gui.screens.Screen parent) { super(parent, null); }
}
""")
    stub("example.OtherVideo", """
public class OtherVideo extends net.minecraft.client.gui.screens.options.VideoSettingsScreen {
    public OtherVideo(net.minecraft.client.gui.screens.Screen parent) { super(parent, net.minecraft.client.Minecraft.getInstance(), null); }
}
""")
    stub("example.SodiumScreen", """
public class SodiumScreen extends net.minecraft.client.gui.screens.Screen {
    public static SodiumScreen last;
    public final net.minecraft.client.gui.screens.Screen parent;
    public SodiumScreen(net.minecraft.client.gui.screens.Screen parent) { this.parent = parent; last = this; }
}
""")
    stub("net.minecraft.client.gui.Gui", """
import net.minecraft.client.gui.screens.Screen;
public class Gui {
    public Screen current;
    public Screen screen() { return current; }
    public void setScreen(Screen next) {
        current = top.csituka.youzaiworldcore.client.screen.options.YzuiSettingsRouter.resolve(next);
    }
}
""")
    stub("net.minecraft.client.Minecraft", """
public class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    public final Minecraft mouseHandler = this;
    public boolean pressed;
    public boolean isLeftPressed() { return pressed; }
    public Minecraft getLastInputType() { return this; }
    public boolean isKeyboard() { return true; }
    public final net.minecraft.client.gui.Gui gui = new net.minecraft.client.gui.Gui();
    public final Options options = new Options();
    public final net.minecraft.client.gui.Font font = new net.minecraft.client.gui.Font();
    public Object getSoundManager() { return this; }
    public Minecraft player;
    public Minecraft getUser() { return this; }
    public Object getProfileId() { return null; }
    public net.minecraft.world.entity.player.PlayerSkin getSkin() { return null; }
    public Object level;
    public Connection connection = new Connection();
    public static class Connection {
        public final java.util.List<Object> sent = new java.util.ArrayList<>();
        public void send(Object packet) { sent.add(packet); }
    }
    public static Minecraft getInstance() { return INSTANCE; }
    public final net.minecraft.client.resources.language.LanguageManager languages = new net.minecraft.client.resources.language.LanguageManager();
    public net.minecraft.client.resources.language.LanguageManager getLanguageManager() { return languages; }
    public Connection getConnection() { return connection; }
    public final Window window = new Window();
    public Window getWindow() { return window; }
    public static class Window {
        public int width = 800, height = 480;
        public int getGuiScaledWidth() { return width; } public int getGuiScaledHeight() { return height; }
        public int getGuiScale() { return 2; } public int modeUpdates; public void changeFullscreenVideoMode() { modeUpdates++; } }
}
""")
    stub("net.minecraft.sounds.SoundSource", "public enum SoundSource { MASTER, MUSIC }")
    stub("net.minecraft.client.Options", """
public final class Options {
    public final KeyMapping keyAdvancements = new KeyMapping();
    public static class KeyMapping {
        public boolean matches(net.minecraft.client.input.KeyEvent e) {
            return e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_L;
        }
    }
    private final OptionInstance<Double> master = new OptionInstance<>("soundCategory.master", 1.0);
    private final OptionInstance<Double> music = new OptionInstance<>("soundCategory.music", 1.0);
    public OptionInstance<Double> getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource category) {
        return category == net.minecraft.sounds.SoundSource.MASTER ? master : music;
    }
    private final OptionInstance<Integer> fov = new OptionInstance<>("options.fov", 70);
    public OptionInstance<Integer> fov() { return fov; }
    private final OptionInstance<Boolean> optIn = new OptionInstance<>("telemetry.opt_in", false);
    private final OptionInstance<Boolean> contrast = new OptionInstance<>("hidden.highContrast", true);
    private final OptionInstance<Boolean> logo = new OptionInstance<>("hidden.darkLogo", true);
    private final OptionInstance<Boolean> narrator = new OptionInstance<>("hidden.narrator", true);
    private final OptionInstance<Boolean> hotkey = new OptionInstance<>("hidden.narratorHotkey", true);
    private final OptionInstance<Boolean> outline = new OptionInstance<>("kept.blockOutline", true);
    private final OptionInstance<Boolean> subtitles = new OptionInstance<>("kept.subtitles", true);
    public OptionInstance<Boolean> highContrast() { return contrast; }
    public OptionInstance<Boolean> darkMojangStudiosBackground() { return logo; }
    public OptionInstance<Boolean> narrator() { return narrator; }
    public OptionInstance<Boolean> narratorHotkey() { return hotkey; }
    public OptionInstance<Boolean> highContrastBlockOutline() { return outline; }
    public OptionInstance<Boolean> showSubtitles() { return subtitles; }
    private final OptionInstance<Boolean> secure = new OptionInstance<>("options.onlyShowSecureChat", false);
    public OptionInstance<Boolean> onlyShowSecureChat() { return secure; }
    public OptionInstance<Boolean> telemetryOptInExtra() { return optIn; }
}
""")
    stub(screens + ".telemetry.TelemetryInfoScreen", """
public class TelemetryInfoScreen extends net.minecraft.client.gui.screens.Screen {
    public static boolean available = true;
    private net.minecraft.client.gui.components.Checkbox checkbox;
    public TelemetryInfoScreen() {}
    public TelemetryInfoScreen(net.minecraft.client.gui.screens.Screen parent, Object options) {}
    public void init(int width, int height) {
        super.init(width, height);
        if (available && checkbox == null) { checkbox = new net.minecraft.client.gui.components.Checkbox(net.minecraft.network.chat.Component.literal("opt in")); nodes.add(checkbox); }
    }
}
""")
    stub(PACKAGE + ".client.chat.ChatHudState", "public class ChatHudState { public static void refresh() {} }")
    stub(PACKAGE + ".client.config.ClientExternalSettings", """
public class ClientExternalSettings {
    public static boolean enabled;
    public static boolean hud = true;
    public static int uiSaves, hudSaves, animationSaves, guideSaves;
    public static void completeWelcomeGuide(boolean ui, boolean font) { enabled = ui; oppo = font; guideSaves++; }
    private static YzuiThemeMode theme = YzuiThemeMode.LIGHT;
    private static YzuiVisualStyle style = YzuiVisualStyle.STANDARD;
    public static YzuiThemeMode getYzuiTheme() { return theme; } public static void setYzuiTheme(YzuiThemeMode v) { theme = v; }
    public static YzuiVisualStyle getYzuiVisualStyle() { return style; } public static void setYzuiVisualStyle(YzuiVisualStyle v) { style = v; }
    public static boolean isYzuiEnabled() { return enabled; }
    private static boolean vanillaLayout, oppo;
    public static boolean isOppoSansEnabled() { return oppo; }
    public static void setOppoSansEnabled(boolean value) { oppo = value; }
    public static boolean usesNewLayout() { return enabled && !vanillaLayout; }
    public static UiPreference getUiPreference() { return UiPreference.fromSettings(enabled, vanillaLayout); }
    public static void setUiPreference(UiPreference value) {
        enabled = value != UiPreference.VANILLA_UI;
        vanillaLayout = value == UiPreference.VANILLA_LAYOUT;
        uiSaves++;
    }
    public static void setLeftHudEnabled(boolean value) { hud = value; hudSaves++; }
    public static void setGuiAnimationMode(GuiAnimationMode value) { animationSaves++; }
}
""")
    stub(PACKAGE + ".util.DebugLogger", "public final class DebugLogger { public static final int LEVEL_OFF=0,LEVEL_BASIC=1,LEVEL_DETAILED=2,LEVEL_DEBUG=3; public static final DebugLogger SERVER=new DebugLogger(),CLIENT=new DebugLogger(); private boolean developer; private int level; public void configure(boolean d,int l){developer=d;level=l;} public boolean isDevModeEnabled(){return developer;} public int getLogLevel(){return level;} public static boolean isEnabled(int l){return false;} public static boolean isEnabled(){return false;} public static DebugLogger bootstrap(){return CLIENT;} public static DebugLogger forFile(java.nio.file.Path p){return SERVER;} public ModuleLogger module(String m){return new ModuleLogger();} public static void notice(String m,String s,Object...a){} public static void warn(String m,String s,Object...a){} public static void error(String m,String s,Object...a){} public static void exception(String m,String s,Object...a){} public static void exceptionSummary(String m,String s,Object...a){} public static void info(String m,String s,Object...a){} public static void stateChange(String m,String s,Object...a){} public static void debug(String m,String s,Object...a){} public static void branch(String m,String s,Object...a){} public static void debugStateChange(String m,String s,Object...a){} public static void trace(String m,String s,Object...a){} public static void entering(String m,String s,Object...a){} public static void exiting(String m,String s,Object...a){} public static void traceBranch(String m,String s,Object...a){} public static void traceStateChange(String m,String s,Object...a){} public static final class ModuleLogger { public void notice(String s,Object...a){} public void info(String s,Object...a){} public void debug(String s,Object...a){} public void trace(String s,Object...a){} public void warn(String s,Object...a){} public void error(String s,Object...a){} public boolean isInfoEnabled(){return false;} public boolean isDebugEnabled(){return false;} public boolean isTraceEnabled(){return false;} } }")
    stub(PACKAGE + ".client.screen.widget.TransparentButton", """
public class TransparentButton extends net.minecraft.client.gui.components.Button {
    public final Runnable action;
    public top.csituka.youzaiworldcore.client.render.YzuiTheme.ButtonStyle style;
    public TransparentButton(int x, int y, int width, int height, net.minecraft.network.chat.Component label, Runnable action) {
        super(label); this.action = action; setRectangle(width, height, x, y);
    }
    public TransparentButton setStyle(top.csituka.youzaiworldcore.client.render.YzuiTheme.ButtonStyle value) { style = value; return this; }
    public void setExternalAlpha(float value) {}
    public TransparentButton withoutRipple() { return this; }
    protected void drawBackground(net.minecraft.client.gui.GuiGraphicsExtractor g, float hover, float opacity,
            top.csituka.youzaiworldcore.client.render.YzuiTheme.ButtonStyle style) {}
    public TransparentButton setIcon(top.csituka.youzaiworldcore.client.render.MdiIcon value) { return this; }
    public TransparentButton setTrailingIcon(top.csituka.youzaiworldcore.client.render.MdiIcon value) { return this; }
    public void setTextLeftAligned(boolean value) {}
    public void setTextColor(int color) {}
    public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean actual) { action.run(); }
}
""")
    stub(PACKAGE + ".client.render.YzuiTypography", """
public class YzuiTypography {
    public static final String MDI="mdi";
    public static boolean preview;
    public static void previewFont(boolean oppo, Runnable draw) { preview = oppo; draw.run(); }
}
""")
    stub(PACKAGE + ".client.render.YzuiTheme", """
public class YzuiTheme {
    public static top.csituka.youzaiworldcore.client.config.YzuiVisualStyle visualStyle() {
        return top.csituka.youzaiworldcore.client.config.YzuiVisualStyle.STANDARD;
    }
    public static boolean enabled(){return true;} public static int scrim(){return 0;}
    public static void hudCard(Object... args){} public static void hudCell(Object... args){} public static void hudListRow(Object... args){}
    public static void hudProgress(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int w,
            int h, float progress, int track, int fill) { g.progress.add(progress / w); }
    public enum ButtonStyle { FILLED, TEXT, TONAL }
    public static final java.util.List<int[]> cards = new java.util.ArrayList<>();
    public static void card(Object... args) { cards.add(new int[]{(int) args[1], (int) args[2], (int) args[3], (int) args[4]}); }
    public static void wrapped(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, net.minecraft.network.chat.Component text, int x, int y, int width, int maxLines, int color) {
        int line = 0; for (var value : font.split(text, width)) { if (line >= maxLines) break; g.text(font, value, x, y + line++ * (font.lineHeight + 2)); }
    }
    public static void label(Object... args) {
        ((net.minecraft.client.gui.GuiGraphicsExtractor) args[0]).text(args[1], args[2], args[3], args[4]);
    }
    public static void field(Object... args) {} public static void button(Object... args) {} public static void border(Object... args) {}
    public static boolean minimal() { return true; } public static boolean frosted() { return false; }
    public static int alpha(int color, float alpha) { return (color & 0xFFFFFF) | Math.round(255 * alpha) << 24; } public static int multiplyAlpha(int color, float alpha) { return color; }
    public static int buttonText(ButtonStyle style, boolean enabled) { return 0; }
    public static int success() { return 0; } public static int onPrimary() { return 0; } public static int outlineVariant() { return 0; }
    public static int surface() { return 0; } public static int slotHover() { return 0; }
    public static int text() { return 0; }
    public static int textMuted() { return 0; }
    public static int primary() { return 0; }
    public static int primaryContainer() { return 0; }
    public static int onPrimaryContainer() { return 0; }
    public static int surfaceLow() { return 0; }
    public static int surfaceHigh() { return 0; }
    public static int error() { return 0xFFB3261E; }
    // 绘制边界替身同步当前主题接口，不替代生产控件的状态与输入逻辑。
    public static boolean dark;
    public static boolean light() { return !dark; }
    public static YzuiPalette palette() { return dark ? YzuiPalette.DARK : YzuiPalette.LIGHT; }
    public static int outline() { return 0; }
    public static int secondaryContainer() { return 0xFFDCEDC1; }
    public static int pageAccent() { return 0; }
    public static int mix(int before, int after, float progress) { return before; }
}
""")
    stub(PACKAGE + ".client.config.TelemetryClientSettings", "public class TelemetryClientSettings { public static boolean hideButton() { return false; } }")
    stub(PACKAGE + ".client.config.ChatPrivacyClientSettings", "public class ChatPrivacyClientSettings { public static boolean enabled() { return true; } }")
    stub(PACKAGE + ".client.render.RoundedRect", """public class RoundedRect {
        public record Texture(net.minecraft.resources.Identifier id, float u, float v, float ux, float uy, float vx, float vy) {}
        public interface Canvas { void youzaiworldcore$shape(float x,float y,float w,float h,float tl,float tr,
                float bl,float br,float stroke,float rotation,int ink,Texture tex); }
        public static void stroke(Object... args) {}
        public static void fillWithBorder(Object... args) {}
        public record Track(float left, float right, float cy, float h, float r1, float r2, int color) {}
        public static final java.util.List<Track> tracks = new java.util.ArrayList<>();
        public static void track(net.minecraft.client.gui.GuiGraphicsExtractor g, float left, float right, float cy,
                float height, float r1, float r2, int color) {
            tracks.add(new Track(left, right, cy, height, r1, r2, color));
        }
        public record Pill(float x, float y, float w, float h, int color, float clipBottom) {}
        public static final java.util.List<Pill> pills = new java.util.ArrayList<>();
        public static void pill(net.minecraft.client.gui.GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
            pills.add(new Pill(x, y, w, h, color, g.clipBottom()));
        }
        public static void fill(Object... args) {
            if ((int)args[5] == 14) {
                if (((int)args[6] >>> 24) != 255) throw new AssertionError("弹窗本体必须不透明");
                YzuiTheme.card(args);
            }
        }
        public static void texture(Object... args) {}
        public record Panel(float x, float y, float w, float h, float top, float bottom, float stroke, int color) {}
        public static final java.util.List<Panel> panels = new java.util.ArrayList<>();
        public static void panel(net.minecraft.client.gui.GuiGraphicsExtractor g, float x, float y, float w, float h,
                float tl, float tr, float bl, float br, float stroke, int color) {
            if ((tl != tr || bl != br) && !(tr == 0 && br == 0 && tl == bl && tl >= 14))
                throw new AssertionError("只有右侧栏使用左圆右直的轮廓");
            panel(g, x, y, w, h, tl, bl, stroke, color);
        }
        public static void panel(net.minecraft.client.gui.GuiGraphicsExtractor g, float x, float y, float w, float h,
                float top, float bottom, float stroke, int color) {
            panels.add(new Panel(x, y, w, h, top, bottom, stroke, color));
        }
        public static void line(net.minecraft.client.gui.GuiGraphicsExtractor g, float x, float y,
                                float x2, float y2, float width, int color) {}
    }""")
    stub(PACKAGE + ".client.animation.GuiAnimationController", """public class GuiAnimationController {
        public static boolean animated;
        public static boolean isEnabled() { return animated; }
        public static boolean prefersStaticVisuals() { return !animated; }
        public static YzuiMotion.Frame content = YzuiMotion.Frame.IDENTITY;
        public static YzuiMotion.Frame pushContent(YzuiMotion.Frame value) { var old = content; content = value; return old; }
        public static void restoreContent(YzuiMotion.Frame value) { content = value; }
    }""")
    stub(PACKAGE + ".client.config.YzuiThemeMode", "public enum YzuiThemeMode { LIGHT, DARK }")
    stub(PACKAGE + ".client.config.YzuiVisualStyle", "public enum YzuiVisualStyle { STANDARD, FROSTED, MINIMAL }")
    stub(PACKAGE + ".client.map.MapTexts", "public class MapTexts { public static net.minecraft.network.chat.Component text(String key, Object... args) { return net.minecraft.network.chat.Component.translatable(\"map.youzaiworldcore.\" + key, args); } }")
    stub(PACKAGE + ".map.MapLayer", "public enum MapLayer { AUTO, SURFACE, CAVE, FIXED, ROOF }")
    stub(PACKAGE + ".client.map.MapClient", "import top.csituka.youzaiworldcore.map.MapLayer; import top.csituka.youzaiworldcore.client.config.MapSettings; public class MapClient { public static Object sampling = new Object(); public static int scanCursor = 42;" + '    public static void selectLayer(MapLayer layer) {\n        MapSettings.setLayer(layer);\n        sampling = null;\n        scanCursor = 0;\n    }' + "}")
    stub(PACKAGE + ".client.screen.map.YzWorldMapScreen", "public class YzWorldMapScreen extends net.minecraft.client.gui.screens.Screen { public final net.minecraft.client.gui.screens.Screen parent; public YzWorldMapScreen(net.minecraft.client.gui.screens.Screen parent) { this.parent = parent; } }")
    # 运行真实编辑器、坐标换算及快照，只替换磁盘、地图和世界数据入口。
    for name in ('screen/YzHudSettingsScreen', 'hud/YzHudLayout', 'config/YzHudSettings', 'config/YzHudComponent'):
        sources[PACKAGE.replace('.', '/') + '/client/' + name + '.java'] = (CLIENT / ('client/' + name + '.java')).read_text()
    stub('net.minecraft.util.Mth', '''public class Mth {
        public static double clamp(double n,double a,double b){return Math.clamp(n,a,b);}
        public static float clamp(float n,float a,float b){return Math.clamp(n,a,b);}
    }''')
    stub(PACKAGE + '.config.ConfigSection', '''public class ConfigSection {
        public void set(String key,Object value){} public void remove(String key){} public boolean isEmpty(){return false;}
        public double getDouble(String key,double fallback,double... bounds){return fallback;}
        public boolean getBoolean(String key,boolean value){return value;}
    }''')
    stub(PACKAGE + '.client.config.ClientGlobalSettings', '''public class ClientGlobalSettings {
        public static final String YZHUD_MODULE = "yzhud"; public static int saves;
        public static top.csituka.youzaiworldcore.config.ConfigSection section(String key){return new top.csituka.youzaiworldcore.config.ConfigSection();}
        public static void save(){saves++;}
    }''')
    stub(PACKAGE + '.map.MapSqlSettings', '''public class MapSqlSettings extends top.csituka.youzaiworldcore.config.ConfigSection {
        public MapSqlSettings(Object db,String name){} public void save(){}
    }''')
    stub(PACKAGE + '.client.config.ChatHudSettings', '''public class ChatHudSettings {
        public static int width(){return 240;} public static int height(){return 140;}
    }''')
    for name, extra in {
            'guidebook.GuideBookHud': '', 'chat.YzuiChatRenderer': '', 'netmusic.MusicHudRenderer': '',
            'map.MapRenderer': 'public static int cardWidth(){return 124;} public static int cardHeight(){return 150;}',
            'hud.ScoreboardSidebarRenderer': '''public static boolean unlocked = true; public static boolean isYzuiStyleEnabled(){return unlocked;}
                public static int previewWidth(){return 180;} public static int previewHeight(){return 221;}''',
    }.items():
        stub(PACKAGE + '.client.' + name, 'public class ' + name.split('.')[-1] + '{' + extra + ' public static void preview(Object... args){} }')
    stub(PACKAGE + '.client.screen.HudEditorChecks', '''
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import top.csituka.youzaiworldcore.client.config.*;
import top.csituka.youzaiworldcore.client.hud.*;
import top.csituka.youzaiworldcore.client.screen.widget.*;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import static top.csituka.youzaiworldcore.client.config.YzHudComponent.*;
public final class HudEditorChecks {
    static void check(boolean test,String message) { if (!test) throw new AssertionError(message); }
    public static void run() {
        var window = Minecraft.getInstance().window;
        for (int[] size : new int[][]{{320,180}, {320,240}, {426,240}, {480,320}, {854,480}, {960,540}, {1200,360}, {440,760}}) {
            for (boolean locked : new boolean[]{false, true}) {
                int w = window.width = size[0], h = window.height = size[1];
                ScoreboardSidebarRenderer.unlocked = !locked;
                YzHudSettings.resetPreview();
                YzHudSettings.setOpacityPreview(.81);
                int startY = YzHudLayout.componentTop(INVENTORY,h);
                int effects = YzHudLayout.componentTop(EFFECTS,h);
                int right = YzHudLayout.componentLeft(INVENTORY,w) + YzHudLayout.scaledWidth(INVENTORY);
                int bottom = startY + YzHudLayout.scaledHeight(INVENTORY);
                check(YzHudLayout.componentLeft(MUSIC,w) == YzHudLayout.componentLeft(INVENTORY,w)
                        && YzHudLayout.componentTop(MUSIC,h) == YzHudLayout.SCREEN_MARGIN, "歌曲左上角沿用背包的屏幕边距");
                YzHudSettings.setPositionPreview(MUSIC, YzHudLayout.positionXFromLeft(MUSIC,w,32),
                        YzHudLayout.positionYFromTop(MUSIC,h,24));
                check(YzHudLayout.componentLeft(MUSIC,w) == 32 && YzHudLayout.componentTop(MUSIC,h) == 24,
                        "拖动歌曲组件时不重复叠加边距");
                check(right + 4 <= w / 2 - 120 || bottom + 4 <= h - 73, "默认背包避开副手及状态条");
                if (w >= 854 && h >= 480)
                    check(bottom == h - 2 && YzHudLayout.componentScale(INVENTORY) == 1, "宽屏保留原始字号和底边锚点");
                check(effects >= 2 && YzHudLayout.componentTop(ARMOR,h) >= 2, "左侧 HUD 顶部越界");
                check(effects + YzHudLayout.scaledHeight(EFFECTS) + 4 == startY &&
                        YzHudLayout.componentTop(ARMOR,h) + YzHudLayout.scaledHeight(ARMOR) + 4 == startY,
                        "上方两块与背包保留一致间距");
                check(YzHudLayout.componentLeft(ARMOR,w) + YzHudLayout.scaledWidth(ARMOR) + 4
                        == YzHudLayout.componentLeft(EFFECTS,w), "装备与效果面板不重叠");
                var before = YzHudSettings.capture();
                var parent = new Screen();
                var editor = new YzHudSettingsScreen(parent);
                editor.width = w; editor.height = h; editor.init();
                var bar = (YzuiTabBar) editor.nodes.getFirst();
                bar.setFocused(true);
                for (int i=0;i<(locked?7:8);i++) {
                    bar.keyPressed(new KeyEvent(79,0,0)); bar.keyPressed(new KeyEvent(40,0,0));
                    check(editor.nodes.getFirst() == bar, "切页不重建分页栏");
                }
                check(bar.selected()==0 && before.equals(YzHudSettings.capture()), "切页不改变配置或触发缩放锁定");
                var g = new GuiGraphicsExtractor();
                RoundedRect.panels.clear(); editor.extractRenderState(g,0,0,0);
                var frame = RoundedRect.panels.getFirst();
                var box = RoundedRect.panels.getLast();
                var slider = (AbstractSliderButton) editor.nodes.get(2);
                var save = (TransparentButton) editor.nodes.getLast();
                check(frame.y() > slider.getBottom() && frame.y()+frame.h() < save.getY() && g.stack==0,
                        "工具区与预览分离且矩阵恢复");
                check(Math.abs((frame.w()-6)*h/w - (frame.h()-6))<2, "预览保持实际宽高比");
                float scale = (frame.h()-6) / h;
                double x = box.x()+3, y = box.y()+3;
                check(!editor.mouseClicked(new MouseButtonEvent(x,y,3),false), "右键不能误拖");
                check(editor.mouseClicked(new MouseButtonEvent(x,y),false), "左键命中选中组件");
                var drag = new MouseButtonEvent(x+32*scale,y-21*scale);
                editor.mouseDragged(drag,0,0); editor.mouseReleased(drag);
                check(Math.abs(YzHudLayout.componentLeft(INVENTORY,w)-34)<=2 && Math.abs(YzHudLayout.componentTop(INVENTORY,h)-(startY-21))<=2,
                        "预览拖动映射到实际坐标");
                slider.onClick(new MouseButtonEvent(slider.getX()+4,slider.getY()),false);
                check(YzHudSettings.isScaleLocked(INVENTORY), "拖动缩放条启用像素锁定");
                RoundedRect.panels.clear(); editor.extractRenderState(g,0,0,0); box = RoundedRect.panels.getLast();
                x=box.x()+1; y=box.y()+1;
                editor.mouseClicked(new MouseButtonEvent(x,y),false);
                drag=new MouseButtonEvent(x+15*scale,y-13*scale);
                editor.mouseDragged(drag,0,0); editor.mouseReleased(drag);
                check(Math.abs(YzHudLayout.componentLeft(INVENTORY,w)-49)<=4,"像素锁定后仍能拖动");
                ((TransparentButton)editor.nodes.get(5)).action.run();
                check(!YzHudSettings.isScaleLocked(INVENTORY),"重置恢复默认定位");
                check(YzHudLayout.componentLeft(MUSIC,w) == YzHudLayout.SCREEN_MARGIN
                        && YzHudLayout.componentTop(MUSIC,h) == YzHudLayout.SCREEN_MARGIN, "重置歌曲组件恢复左上边距");
                editor.keyPressed(new KeyEvent(41,0,0));
                check(before.equals(YzHudSettings.capture()) && Minecraft.getInstance().gui.current == parent,
                        "取消恢复原始设置并返回父页");
            }
        }
        check(ClientGlobalSettings.saves == 0, "预览期间没有持久化");
        var editor = new YzHudSettingsScreen(new Screen()); editor.init(); editor.keyPressed(new KeyEvent(40,0,0));
        check(ClientGlobalSettings.saves == 1,"回车保存一次");
        System.out.println("PASS YZHUD 编辑器：16 组窗口与锁定组合，分页、拖动、缩放、重置、取消及保存");
    }
}''')
    stub(PACKAGE + ".client.config.MapSettings", """
public class MapSettings {
    public static void writeDefaults() { saves++; }
    public static Object database(){return null;}
    public enum Shape { ROUNDED, CIRCLE, SQUARE }
    public enum MarkerDisplay { HIDDEN, ICONS, ICONS_AND_LABELS }
    public enum Overlay { TERRAIN, BIOME, LOAD_STATE }
    public enum Toggle { MINIMAP, ROTATE, COORDINATES, BIOME_LABEL, LAYER_LABEL, WAYPOINTS, WAYPOINT_HUD, PORTAL_PROJECTION,
        RADAR_PLAYERS, RADAR_HOSTILE, RADAR_FRIENDLY, RADAR_OTHER, ANCHORS, REMEMBER_VIEW, GRID, EXACT_LOAD_LEVEL;
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static int saves;
    private static final java.util.EnumMap<Toggle, Boolean> toggles = new java.util.EnumMap<>(Toggle.class);
    public static boolean enabled(Toggle toggle) { return toggles.getOrDefault(toggle, true); }
    public static void toggle(Toggle toggle) { toggles.put(toggle, !enabled(toggle)); saves++; }
    private static int size = 144, height = 64, deaths = 5, distance = 10000;
    private static double zoom = 1;
    private static Shape shape = Shape.ROUNDED;
    private static MarkerDisplay markers = MarkerDisplay.ICONS_AND_LABELS;
    private static Overlay overlay = Overlay.TERRAIN;
    private static top.csituka.youzaiworldcore.map.MapLayer layer = top.csituka.youzaiworldcore.map.MapLayer.AUTO;
    public static int size() { return size; } public static void setSize(int v) { size = v; saves++; }
    public static int fixedHeight() { return height; } public static void setFixedHeight(int v) { height = v; saves++; }
    public static int deathLimit() { return deaths; } public static void setDeathLimit(int v) { deaths = v; saves++; }
    public static int waypointDistance() { return distance; } public static void setWaypointDistance(int v) { distance = v; saves++; }
    public static double zoom() { return zoom; } public static void setZoom(double v) { zoom = v; saves++; }
    public static Shape shape() { return shape; } public static void setShape(Shape v) { shape = v; saves++; }
    public static MarkerDisplay markerDisplay() { return markers; } public static void setMarkerDisplay(MarkerDisplay v) { markers = v; saves++; }
    public static Overlay overlay() { return overlay; } public static void setOverlay(Overlay v) { overlay = v; saves++; }
    public static top.csituka.youzaiworldcore.map.MapLayer layer() { return layer; }
    public static void setLayer(top.csituka.youzaiworldcore.map.MapLayer v) { layer = v; saves++; }
}
""")
    stub(PACKAGE + ".client.screen.YouzaiWorldCoreSettingsScreen", """
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
public class YouzaiWorldCoreSettingsScreen extends net.minecraft.client.gui.screens.Screen {
    private int section;
    public boolean operating;
    private final net.minecraft.client.gui.screens.Screen parent;
    public YouzaiWorldCoreSettingsScreen(net.minecraft.client.gui.screens.Screen parent) { this.parent = parent; }
    public static YouzaiWorldCoreSettingsScreen appearance(net.minecraft.client.gui.screens.Screen parent) {
        return new YouzaiWorldCoreSettingsScreen(parent);
    }
    public net.minecraft.client.gui.screens.Screen parentScreen() { return parent; }
    public void configureEmbedded(int x, int y, int width, int height, int section) { this.section = section; }
    public int getSelectedSection() { return section; }
    public void init(int width, int height) {
        super.init(width, height);
        if (nodes.isEmpty()) nodes.add(new AbstractWidget(Component.literal("core." + section)));
    }
    public record EmbeddedOption(Component label, Component description, AbstractWidget control) {}
    public java.util.List<EmbeddedOption> embeddedOptions() {
        return java.util.List.of(new EmbeddedOption(Component.empty(), Component.empty(), (AbstractWidget) nodes.getFirst()));
    }
    public boolean isConfigOperationActive() { return operating; }
    public Component embeddedOperationMessage() { return operating ? Component.literal("working") : null; }
}
""")
    stub("net.fabricmc.loader.api.ModContainer", """
public record ModContainer(Metadata getMetadata) {
    public record Metadata(String getId, String getName, Version getVersion) {}
    public record Version(String getFriendlyString) {}
    public ModContainer(String id, String name) { this(new Metadata(id, name, new Version("1.0"))); }
}
""")
    stub("net.fabricmc.loader.api.FabricLoader", """
public class FabricLoader {
    public static boolean sodium;
    public static final java.util.List<ModContainer> mods = new java.util.ArrayList<>();
    private static final FabricLoader INSTANCE = new FabricLoader();
    public static FabricLoader getInstance() { return INSTANCE; }
    public boolean isModLoaded(String id) { return id.equals("sodium") && sodium; }
    public java.util.List<ModContainer> getAllMods() { return mods; }
}
""")
    stub("com.terraformersmc.modmenu.ModMenu", """
public class ModMenu {
    public static final java.util.Set<String> configurable = new java.util.HashSet<>();
    public static String opened;
    public static net.minecraft.client.gui.screens.Screen parent;
    public static boolean hasConfigScreen(String id) { return configurable.contains(id); }
    public static net.minecraft.client.gui.screens.Screen getConfigScreen(String id, net.minecraft.client.gui.screens.Screen origin) {
        opened = id; parent = origin; return new net.minecraft.client.gui.screens.Screen();
    }
}
""")
    stub("com.terraformersmc.modmenu.gui.ModsScreen", """
import net.minecraft.client.gui.screens.Screen;
public class ModsScreen extends Screen {
    public final Screen parent;
    public ModsScreen(Screen parent) { this.parent = parent; }
}
""")
    stub("net.minecraft.client.gui.layouts.LinearLayout", """
import net.minecraft.client.gui.components.AbstractWidget;
public class LinearLayout {
    public int gap, y;
    public final java.util.List<Object> children = new java.util.ArrayList<>();
    public static LinearLayout horizontal() { return new LinearLayout(); }
    public LinearLayout spacing(int gap) { this.gap = gap; return this; }
    public <T> T addChild(T child) { children.add(child); return child; }
    public int getHeight() { return 9 + (children.size() - 1) * (20 + gap); }
    public void setY(int value) { y = value; }
}
""")
    stub("net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen", "public class VideoSettingsScreen { public static net.minecraft.client.gui.screens.Screen createScreen(net.minecraft.client.gui.screens.Screen parent) { return new example.SodiumScreen(parent); } }")
    stub(settings + ".YzuiOptionsScreen", """
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
public class YzuiOptionsScreen extends Screen {
    final Screen source, origin;
    final boolean inWorld;
    private final YzuiOptionsScreen root;
    String revealed;
    YzuiOptionsScreen(Screen source, Screen origin, boolean inWorld) {
        this(source, origin, inWorld, null);
    }
    YzuiOptionsScreen(Screen source, Screen origin, boolean inWorld, YzuiOptionsScreen root) {
        this.source = source; this.origin = origin; this.inWorld = inWorld;
        this.root = root;
        if (source != null) YzuiSettingsRouter.remember(source, this);
    }
    Screen origin() { return origin; }
    boolean inWorld() { return inWorld; }
    boolean isCoreOnly() { return source instanceof top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen; }
    boolean isUnified() { return source instanceof OptionsScreen || isCoreOnly(); }
    boolean isLinkConfirmation() { return source != null && source.getClass() == net.minecraft.client.gui.screens.ConfirmLinkScreen.class; }
    public boolean isPopup() { return source instanceof net.minecraft.client.gui.screens.ConfirmScreen || source instanceof net.minecraft.client.gui.screens.options.UnsupportedGraphicsWarningScreen; }
    YzuiOptionsScreen rootSettings() { return source instanceof OptionsScreen ? this : root == null ? null : root.rootSettings(); }
    void reveal(String anchor) { revealed = anchor; }
    static net.minecraft.network.chat.Component text(String key, Object... args) { return net.minecraft.network.chat.Component.translatable("screen.youzaiworldcore.options." + key, args); }
    Screen legacyScreen() { return new OptionsScreen(origin, null); }
}
""")
    stub(settings + ".YzuiGameRulesScreen", """
public class YzuiGameRulesScreen extends net.minecraft.client.gui.screens.options.InWorldGameRulesScreen {
    private final YzuiOptionsScreen parent;
    YzuiGameRulesScreen(YzuiOptionsScreen parent) { this.parent = parent; }
    YzuiOptionsScreen settingsParent() { return parent; }
}
""")
    stub(settings + ".SettingsRouterChecks", r"""
import java.lang.ref.WeakReference;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.options.*;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;

public final class SettingsRouterChecks {
    private static int count;
    private static void check(boolean value, String message) {
        count++;
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        var client = Minecraft.getInstance();
        Screen origin = new Screen();
        client.level = new Object();
        OptionsScreen nativeHome = new OptionsScreen(origin, client.options);
        ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(null) == null, "null destination");
        check(YzuiSettingsRouter.resolve(nativeHome) == nativeHome, "disabled native home");
        var header = new net.minecraft.client.gui.layouts.LinearLayout();
        var row = new net.minecraft.client.gui.layouts.LinearLayout();
        header.addChild(new AbstractWidget());
        OptionsSettingsButtonPlacer.addSettings(nativeHome, header);
        header.addChild(row);
        OptionsSettingsButtonPlacer.addVolume(header);
        row.addChild(client.options.fov().createButton(client.options));row.addChild(new AbstractWidget());
        var entry = (Button)header.children.get(1);
        check(header.gap == 4 && header.children.size() == 4 && entry.getWidth() == 308
                && SettingsWidgets.key(entry.getMessage(), "options.youzaiworldcore.settings"),
                "标题下缺少通栏模组设置入口");
        check(header.children.get(2) == row && row.children.size() == 2, "视场角或在线选项行丢失");
        var volume = (net.minecraft.client.gui.layouts.LinearLayout)header.children.get(3);
        check(volume.gap == 8 && volume.children.size() == 2, "音量行的两列未对齐");
        for (var category : net.minecraft.sounds.SoundSource.values())
            check(((FixtureOptionWidget)volume.children.get(category.ordinal())).option == client.options.getSoundSourceOptionInstance(category),
                    "音量滑轨未复用对应的原版设置");
        for (int height : new int[]{240,252,270,480,1080}) for (int rows : new int[]{4,5,6}) {
            int gridTop = Math.min(111, height - 33 - rows * 24);
            OptionsSettingsButtonPlacer.align(header, gridTop);
            if (gridTop >= header.getHeight() + 2)
                check(header.y > 0 && header.y + header.getHeight() < gridTop, "音量行与下方网格重叠");
            else check(header.y == 0, "空间不足时页眉越过窗口顶部");
        }
        entry.onClick(null, false);
        check(client.gui.screen() instanceof YzuiOptionsScreen coreHome && coreHome.isCoreOnly()
                && coreHome.origin() == nativeHome, "模组设置保留原版选项父页");
        client.gui.current = nativeHome;
        ClientExternalSettings.enabled = true;
        var home = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(nativeHome);
        check(home.origin() == origin && home.inWorld(), "home return context");
        check(YzuiSettingsRouter.resolve(nativeHome) == home, "native callback returns to host");
        check(YzuiSettingsRouter.resolve(home) == home, "routing is idempotent");
        client.gui.current = home;
        for (Screen page : new Screen[]{new OptionsSubScreen(nativeHome),
                new net.minecraft.client.gui.screens.packs.PackSelectionScreen(),
                new net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen(),
                new CreditsAndAttributionScreen(), new net.minecraft.client.gui.screens.multiplayer.RestrictionsScreen(),
                new ConfirmScreen(), new UnsupportedGraphicsWarningScreen(), new WinScreen(false)}) {
            var host = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(page);
            check(host.source == page && host.origin() == origin, "settings child context: " + page.getClass());
            check(host.rootSettings() == home, "dedicated workflow keeps unified parent");
        }
        for (Screen page : new Screen[]{new VideoSettingsScreen(home, client, client.options), new SoundOptionsScreen(home, client.options),
                new SkinCustomizationScreen(home, client.options), new ChatOptionsScreen(home, client.options),
                new MouseSettingsScreen(home, client.options), new FontOptionsScreen(home, client.options),
                new AccessibilityOptionsScreen(home, client.options), new OnlineOptionsScreen(home, client.options),
                new net.minecraft.client.gui.screens.options.controls.ControlsScreen(home, client.options), new WorldOptionsScreen(home, client.level)}) {
            check(YzuiSettingsRouter.resolve(page) == home && home.revealed.equals(page.getClass().getName()),
                    "ordinary settings navigate within one screen: " + page.getClass());
        }
        net.fabricmc.loader.api.FabricLoader.sodium = true;
        Screen vanillaVideo = new VideoSettingsScreen(home, client, client.options);
        Screen sodiumVideo = YzuiSettingsRouter.resolve(vanillaVideo);
        check(sodiumVideo instanceof example.SodiumScreen sodium && sodium.parent == home, "installed Sodium receives video navigation and the original parent");
        check(client.gui.current == home, "resolving Sodium does not recursively change the current screen");
        check(YzuiSettingsRouter.resolve(sodiumVideo) == sodiumVideo, "Sodium and addon screens remain native");
        Screen otherVideo = new example.OtherVideo(home);
        check(YzuiSettingsRouter.resolve(otherVideo) == otherVideo, "third-party video subclass remains native");
        ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(vanillaVideo) == vanillaVideo, "YZUI-disabled video routing is unchanged");
        ClientExternalSettings.enabled = true;
        client.gui.current = new TitleScreen();
        Screen directVideo = YzuiSettingsRouter.resolve(new VideoSettingsScreen(nativeHome, client, client.options));
        check(directVideo instanceof example.SodiumScreen sodium && sodium.parent == nativeHome, "direct video shortcut keeps its native parent");
        client.gui.current = home;
        net.fabricmc.loader.api.FabricLoader.sodium = false;
        check(YzuiSettingsRouter.resolve(new VideoSettingsScreen(home, client, client.options)) == home,
                "without Sodium video settings remain inline");
        Screen poem = new WinScreen(true);
        check(YzuiSettingsRouter.resolve(poem) == poem, "end poem is outside settings");
        Screen other = new example.OtherOptions(home);
        check(YzuiSettingsRouter.resolve(other) == other, "third-party subclass remains native");
        Screen otherHome = new example.OtherHome(home);
        check(YzuiSettingsRouter.resolve(otherHome) == otherHome, "third-party options home remains native");

        client.gui.current = new TitleScreen();
        client.level = null;
        var shortcut = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(new AccessibilityOptionsScreen(origin, client.options));
        check(shortcut.origin() == origin && !shortcut.inWorld() && shortcut.isUnified()
                && shortcut.revealed.equals(AccessibilityOptionsScreen.class.getName()), "direct accessibility shortcut reveals unified section");
        OptionsScreen initialized = new OptionsScreen(origin, client.options);
        initialized.nodes.add(new AbstractWidget());
        var refreshed = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(initialized);
        check(refreshed.source != initialized && refreshed.origin() == origin, "hot-enable refreshes old hidden options");

        client.gui.current = home;
        Screen source = new OptionsSubScreen(nativeHome);
        var firstHost = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(source);
        client.gui.current = other;
        check(YzuiSettingsRouter.resolve(source) == firstHost, "third-party return uses existing host");
        var hostsField = YzuiSettingsRouter.class.getDeclaredField("HOSTS");
        hostsField.setAccessible(true);
        Object link = ((Map<?, ?>) hostsField.get(null)).get(source);
        var referenceField = link.getClass().getDeclaredField("screen");
        referenceField.setAccessible(true);
        ((WeakReference<?>) referenceField.get(link)).clear();
        var restored = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(source);
        check(restored != firstHost && restored.source == source && restored.origin() == origin && restored.inWorld(),
                "collected host is restored with return context");
        client.gui.current = home;
        Screen inlineSource = new SoundOptionsScreen(home, client.options);
        YzuiSettingsRouter.resolve(inlineSource);
        Object inlineLink = ((Map<?, ?>) hostsField.get(null)).get(inlineSource);
        ((WeakReference<?>) referenceField.get(inlineLink)).clear();
        var restoredRoot = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(inlineSource);
        check(restoredRoot.isUnified() && restoredRoot.origin() == origin
                && restoredRoot.revealed.equals(SoundOptionsScreen.class.getName()), "collected unified parent restores the whole settings page");

        var mod = new top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen(origin);
        var appearance = top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen.appearance(origin);
        for (var page : new Screen[]{mod, appearance}) {
            var standalone = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(page);
            check(standalone.isCoreOnly() && standalone.origin() == origin && YzuiSettingsRouter.resolve(page) == standalone,
                    "独立模组入口和外观入口复用设置中心并保留原父屏幕");
            ClientExternalSettings.enabled = false;
            check(YzuiSettingsRouter.resolve(page) == standalone && YzuiSettingsRouter.resolve(standalone) == standalone,
                    "关闭 YZUI 后模组设置与外观页保留同一外壳及当前分区");
            ClientExternalSettings.enabled = true;
        }
        YzuiSettingsRouter.openCompatibility(home);
        Screen legacy = client.gui.current;
        check(legacy.getClass() == OptionsScreen.class, "explicit compatibility home");
        net.fabricmc.loader.api.FabricLoader.sodium = true;
        Screen compatibilityVideo = new VideoSettingsScreen(legacy, client, client.options);
        check(YzuiSettingsRouter.resolve(compatibilityVideo) == compatibilityVideo, "explicit compatibility flow retains native mod routing");
        net.fabricmc.loader.api.FabricLoader.sodium = false;
        Screen compatibilityChild = new OptionsSubScreen(legacy);
        client.gui.setScreen(compatibilityChild);
        check(client.gui.current == compatibilityChild, "compatibility propagates into native children");
        Screen compatibilitySound = new SoundOptionsScreen(compatibilityChild, client.options);
        client.gui.setScreen(compatibilitySound);
        check(client.gui.current == compatibilitySound, "compatibility bypasses ordinary-page flattening");
        client.gui.setScreen(origin);
        check(client.gui.current == origin, "compatibility returns to custom origin");
        check(YzuiSettingsRouter.resolve(new OptionsScreen(origin, null)) instanceof YzuiOptionsScreen,
                "compatibility does not leak after returning to origin");
        client.gui.current = legacy;
        check(YzuiSettingsRouter.resolve(home) == home, "compatibility returns to MD3 parent");
        ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(home) instanceof OptionsScreen, "hot-disable returns to native options");
        Screen disabledLegacy = YzuiSettingsRouter.resolve(legacy);
        check(disabledLegacy != legacy && ((OptionsScreen) disabledLegacy).getLastScreen() == origin,
                "disabled compatibility rebuilds original behavior");
        ClientExternalSettings.enabled = true;

        client.gui.current = home;
        client.connection = null;
        Screen nativeRules = new InWorldGameRulesScreen();
        check(YzuiSettingsRouter.resolve(nativeRules) == nativeRules, "no rules protocol without a connection");
        client.connection = new Minecraft.Connection();
        var rules = (YzuiGameRulesScreen) YzuiSettingsRouter.resolve(nativeRules);
        check(rules.settingsParent() == home, "rules screen preserves packet listener type and parent");
        client.gui.current = rules;
        check(YzuiSettingsRouter.resolve(new ConfirmScreen()) instanceof YzuiOptionsScreen, "rules discard confirmation");
        ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(rules) instanceof OptionsScreen, "disabled rules return chain");

        Screen tree = new Screen(), nested = new Screen();
        AbstractWidget visible = new AbstractWidget(), hidden = new AbstractWidget();
        hidden.visible = false;
        tree.nodes.add(nested); nested.nodes.add(tree); nested.nodes.add(visible); tree.nodes.add(visible); tree.nodes.add(hidden);
        check(SettingsWidgets.flatten(tree).equals(java.util.List.of(visible)), "widget capture ignores cycles, duplicates and hidden entries");
        tree.focused = nested; nested.focused = visible;
        check(SettingsWidgets.focused(tree) == visible, "nested keyboard focus");
        OptionsList pending = new OptionsList(); tree.nodes.add(pending);
        SettingsWidgets.flush(tree);
        check(pending.flushes == 1, "pending vanilla slider values are committed");
        check(SettingsWidgets.read(new WinScreen(true), "poem", Boolean.class), "private primitive data access");
        net.minecraft.util.FormattedCharSequence unicode = sink -> sink.accept(0, null, 0x1F600);
        check(SettingsWidgets.plainText(unicode).equals("\uD83D\uDE00"), "narration conversion preserves code points");
        System.out.println("PASS Java routing and widget contracts: " + count + " assertions");
    }
}
""")
    stub(settings + ".UnifiedSettingsChecks", r"""
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.client.gui.screens.options.*;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.CoreSettingsSection;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen;

public final class UnifiedSettingsChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        var client = Minecraft.getInstance();
        client.level = new Object();
        ClientExternalSettings.enabled = true;
        var home = new OptionsScreen(new Screen(), client.options);
        var host = new YzuiOptionsScreen(home, home.getLastScreen(), true);
        home.init(host.width, host.height);
        var model = new UnifiedSettingsPage(host, home);
        List<SettingsList.Row> rows = new ArrayList<>();
        List<AbstractWidget> footer = new ArrayList<>();
        int before = Screen.created.size();
        model.appendRows(rows, footer);
        List<Screen> models = List.copyOf(Screen.created.subList(before, Screen.created.size()));
        List<AbstractWidget> widgets = rows.stream().flatMap(row -> row.widgets.stream()).toList();
        check(models.size() == 16 && models.stream().allMatch(screen -> screen.additions == 1), "all vanilla, telemetry and Core models are initialized once");
        check(model.video() != null, "without Sodium a native video model is available");
        check(model.anchorRow(OptionsScreen.class.getName()) == null
                && rows.stream().noneMatch(row -> row.navigation && row.label.equals(YzuiOptionsScreen.text("game"))), "empty general category is absent");
        var initialList = new SettingsList(0, 0, 700, 400);
        initialList.setRows(rows, "", true, null);
        check(initialList.selectedSection() == model.anchorRow(VideoSettingsScreen.class.getName())
                && initialList.children().stream().noneMatch(row -> row.navigation), "默认视频页不重复绘制分页标题");
        check(models.stream().noneMatch(OnlineOptionsScreen.class::isInstance) && model.anchorRow(OnlineOptionsScreen.class.getName()) == null, "online model and category are entirely absent");
        for (String hidden : List.of("hidden.highContrast", "hidden.darkLogo", "hidden.narrator", "hidden.narratorHotkey", "options.accessibility.link", "options.telemetry", "OnlineOptionsScreen")) {
            check(widgets.stream().noneMatch(widget -> widget.getMessage().getString().equals(hidden)), "removed option or entry absent: " + hidden);
            var hiddenSearch = new SettingsList(0, 0, 700, 400); hiddenSearch.setRows(rows, hidden);
            check(hiddenSearch.children().isEmpty(), "removed item cannot reappear through global search: " + hidden);
        }
        for (String kept : List.of("kept.blockOutline", "kept.subtitles", "kept.customAccessibility")) {
            check(widgets.stream().anyMatch(widget -> widget.getMessage().getString().equals(kept)), "other accessibility option retained: " + kept);
        }
        var accessibility = models.stream().filter(AccessibilityOptionsScreen.class::isInstance).findFirst().orElseThrow();
        var hiddenNative = (FixtureOptionWidget) SettingsWidgets.flatten(accessibility).stream().filter(widget -> widget.getMessage().getString().equals("hidden.highContrast")).findFirst().orElseThrow();
        client.options.highContrast().set(false); model.tick();
        check(Boolean.TRUE.equals(hiddenNative.displayed), "hidden controls are not retained in synchronization bindings");
        model.flush();
        check(!client.options.highContrast().get() && client.options.darkMojangStudiosBackground().get()
                && client.options.narrator().get() && client.options.narratorHotkey().get(), "removing UI does not reset configuration values");

        check(SettingsWidgets.key(model.anchorRow(FontOptionsScreen.class.getName()).label, "options.language"), "language category title omits the font suffix");
        var videoSubheadings = rows.stream().filter(row -> row.label.getString().startsWith("options.video.")
                && row.label.getString().endsWith(".header")).toList();
        check(videoSubheadings.size() == 3 && videoSubheadings.stream().allMatch(row -> row.heading && !row.navigation
                && row.widgets.isEmpty() && row.children().isEmpty()), "video subcategories are static theme headings without focusable native widgets");
        var nativeVideoHeaders = SettingsWidgets.flatten(model.video()).stream().filter(widget -> widget instanceof net.minecraft.client.gui.components.FocusableTextWidget
                && widget.getMessage().getString().endsWith(".header")).toList();
        check(nativeVideoHeaders.size() == 3 && nativeVideoHeaders.stream().noneMatch(widgets::contains), "all native header widgets are removed from displayed controls");
        check(videoSubheadings.stream().allMatch(row -> !row.label.getStyle().isBold() && !row.label.getStyle().isUnderlined()),
                "theme headings omit native bold and underline formatting");
        check(nativeVideoHeaders.stream().allMatch(widget -> widget.getMessage().getStyle().isBold() && widget.getMessage().getStyle().isUnderlined()),
                "extracting a clean heading does not mutate the native model's text");
        check(widgets.contains(model.video().note), "focusable rich text outside a native header keeps its interaction");
        var headerGraphics = new net.minecraft.client.gui.GuiGraphicsExtractor();
        nativeVideoHeaders.forEach(widget -> widget.setFocused(true));
        videoSubheadings.forEach(row -> { row.setWidth(600); row.setHeight(row.heightFor(600)); row.extractContent(headerGraphics, 0, 0, false, 0); });
        check(nativeVideoHeaders.stream().allMatch(widget -> ((net.minecraft.client.gui.components.FocusableTextWidget) widget).renders == 0), "focusing the original headers never invokes their black-background renderer");
        check(headerGraphics.texts.stream().map(net.minecraft.client.gui.GuiGraphicsExtractor.Text::value).toList()
                .equals(List.of("options.video.display.header", "options.video.quality.header", "options.video.preferences.header")), "theme renderer retains all video subgroup names and order");
        var videoSearch = new SettingsList(0, 0, 700, 400);
        videoSearch.setRows(rows, "", true, model.anchorRow(VideoSettingsScreen.class.getName()));
        var restartRow = videoSearch.children().stream().filter(row -> SettingsWidgets.key(row.label, "options.restartRequired"))
                .findFirst().orElseThrow();
        check(!restartRow.heading && !restartRow.navigation && restartRow.widgets.isEmpty() && restartRow.label.getStyle().getColor() == null,
                "重启提示使用独立只读行，清除原版内联颜色");
        for (boolean dark : List.of(false, true)) {
            top.csituka.youzaiworldcore.client.render.YzuiTheme.dark = dark;
            var palette = top.csituka.youzaiworldcore.client.render.YzuiTheme.palette();
            check(top.csituka.youzaiworldcore.client.render.YzuiPalette.contrast(palette.warning(), palette.warningContainer()) >= 4.5,
                    "两种主题下警告文字与底色对比度达标");
            var warning = new net.minecraft.client.gui.GuiGraphicsExtractor();
            restartRow.setWidth(100);
            restartRow.setHeight(restartRow.heightFor(100));
            restartRow.extractContent(warning, 0, 0, false, 0);
            var panel = top.csituka.youzaiworldcore.client.render.RoundedRect.panels.getLast();
            check(panel.color() == palette.warningContainer() && panel.top() == panel.bottom() && warning.glyphs.size() == 1,
                    "独立黄色卡片保留警告图标");
            check(warning.texts.size() > 1 && warning.texts.stream().map(net.minecraft.client.gui.GuiGraphicsExtractor.Text::value)
                    .reduce("", String::concat).equals(restartRow.label.getString()), "窄屏警告完整换行");
        }
        top.csituka.youzaiworldcore.client.render.YzuiTheme.dark = false;
        videoSearch.filter("options.restartRequired");
        check(videoSearch.children().equals(List.of(restartRow)), "重启提示不会成为相邻选项的分组名");
        videoSearch.filter("options.video.quality.header");
        check(videoSearch.children().size() == 1 && videoSearch.children().getFirst().widgets.getFirst().getMessage().getString().equals("video.section.option.1"),
                "subgroup search still finds its associated options");
        check(footer.size() == 1 && SettingsWidgets.key(footer.getFirst().getMessage(), "gui.done"), "one shared footer");
        check(widgets.stream().noneMatch(widget -> widget instanceof net.minecraft.client.OptionInstance.OptionInstanceSliderButton<?> slider
                && SettingsWidgets.read(slider, "instance", net.minecraft.client.OptionInstance.class) == client.options.fov()), "general category excludes the FOV slider");
        for (String hidden : List.of("options.video", "options.sounds", "options.controls", "options.chat", "options.accessibility",
                "options.online", "options.skinCustomisation", "options.worldOptions.button", "options.mouse_settings")) {
            check(widgets.stream().noneMatch(widget -> SettingsWidgets.key(widget.getMessage(), hidden)), "ordinary category button removed: " + hidden);
        }
        for (String kept : List.of("options.language", "options.resourcepack", "options.credits_and_attribution", "thirdparty.entry", "controls.keybinds")) {
            check(widgets.stream().anyMatch(widget -> SettingsWidgets.key(widget.getMessage(), kept)), "special workflow or third-party entry retained: " + kept);
        }
        for (String value : List.of("VideoSettingsScreen.value", "SoundOptionsScreen.value", "MouseSettingsScreen.value",
                "SkinCustomizationScreen.value", "FontOptionsScreen.value", "ChatOptionsScreen.value",
                "core.0", "core.1", "core.2", "core.3", "core.4", "map.youzaiworldcore.option.coordinates", "telemetry.opt_in")) {
            check(widgets.stream().anyMatch(widget -> widget.getMessage().getString().equals(value)), "actual setting is present on root: " + value);
        }
        List<SettingsList.Row> coreHeadings = rows.stream().filter(row -> row.navigation
                && row.key().startsWith("core.")).toList();
        check(coreHeadings.stream().map(SettingsList.Row::key).toList()
                .equals(List.of("core.0", "core.4", "core.5", "core.1", "core.2", "core.3")),
                "Core categories have the shared player-first order");
        check(coreHeadings.getFirst() == model.anchorRow("core.0"), "首个模组分页为界面外观");
        check(rows.indexOf(model.anchorRow("resources")) < rows.indexOf(model.anchorRow("core.0"))
                && rows.indexOf(model.anchorRow("mods")) < rows.indexOf(model.anchorRow("core.0")),
                "resources and mod settings belong before the Core group");
        for (CoreSettingsSection section : CoreSettingsSection.values()) {
            var anchor = model.anchorRow("core." + section.id());
            check(anchor != null && anchor.label.equals(section.title()) && anchor != model.anchorRow(VideoSettingsScreen.class.getName()),
                    "Core category has its own name and navigation anchor: " + section);
            var categoryList = new SettingsList(0, 0, 700, 400);
            categoryList.setRows(rows, "", true, anchor);
            var names = categoryList.children().stream().flatMap(row -> row.widgets.stream()).map(widget -> widget.getMessage().getString()).toList();
            check(section == CoreSettingsSection.MAP ? names.contains("map.youzaiworldcore.option.coordinates")
                    : section == CoreSettingsSection.APPEARANCE ? names.contains("core.0") && names.contains("screen.youzaiworldcore.appearance.theme")
                    : names.equals(List.of("core." + section.id())), "selecting a Core category excludes other categories: " + section);
            categoryList.filter(section == CoreSettingsSection.MAP ? "map.youzaiworldcore.option.coordinates" : "core." + section.id());
            check(categoryList.children().size() == 1 && categoryList.activeSection() == anchor, "search retains the category owner: " + section);
        }
        var nativeVideoList = new SettingsList(0, 0, 700, 400);
        nativeVideoList.setRows(rows, "", true, model.anchorRow(VideoSettingsScreen.class.getName()));
        check(nativeVideoList.children().stream().flatMap(row -> row.widgets.stream())
                .noneMatch(widget -> widget.getMessage().getString().startsWith("core.")), "native video excludes Core settings");
        List<SettingsList.Row> shared = rows.stream().filter(row -> row.widgets.stream()
                .anyMatch(widget -> widget.getMessage().getString().equals("shared.control"))).toList();
        check(shared.size() == 1, "duplicate native option is shown once");
        var searchList = new SettingsList(0, 0, 700, 400);
        searchList.setRows(rows, "ControlsScreen");
        check(searchList.children().contains(shared.getFirst()), "deduplicated option is searchable in controls");
        searchList.filter("AccessibilityOptionsScreen");
        check(searchList.children().contains(shared.getFirst()), "deduplicated option is searchable in accessibility");
        check(!model.structureChanged(), "initial option structure is stable");
        OptionsSubScreen.SHARED.set(true);
        model.tick();
        check(shared.getFirst().widgets.getFirst() instanceof FixtureOptionWidget widget && Boolean.TRUE.equals(widget.displayed),
                "option changes synchronize the displayed control");
        check(models.stream().allMatch(screen -> screen.ticks == 2), "native tick callbacks keep running");
        @SuppressWarnings("unchecked")
        var slider = (net.minecraft.client.OptionInstance.OptionInstanceSliderButton<Integer>) widgets.stream()
                .filter(widget -> widget.getMessage().getString().equals("shared.slider")).findFirst().orElseThrow();
        slider.edit(7);
        model.flush();
        check(OptionsSubScreen.RANGE.get() == 7 && slider.commits == 1, "pending visible slider is committed exactly once without a stale duplicate overwriting it");
        OptionsSubScreen.RANGE.set(9);
        model.flush();
        check(OptionsSubScreen.RANGE.get() == 9 && slider.commits == 1, "external option updates are not overwritten by inactive slider copies");
        slider.edit(11);
        OptionsSubScreen.RANGE.set(13);
        model.flush();
        check(OptionsSubScreen.RANGE.get() == 13, "a newer preset cancels an older pending slider value");
        var core = (YouzaiWorldCoreSettingsScreen) models.stream().filter(screen -> screen instanceof YouzaiWorldCoreSettingsScreen c
                && c.getSelectedSection() == 1).findFirst().orElseThrow();
        core.operating = true;
        check(model.busyMessage() != null, "Core export locks the unified page");
        core.operating = false;
        check(model.busyMessage() == null, "Core completion releases the lock");
        Screen dynamic = models.stream().filter(screen -> screen instanceof ChatOptionsScreen).findFirst().orElseThrow();
        dynamic.nodes.add(new AbstractWidget(net.minecraft.network.chat.Component.literal("new mod setting")));
        check(model.structureChanged(), "dynamic native or mod controls trigger a refresh");
        rows.clear(); footer.clear(); model.appendRows(rows, footer);
        check(rows.stream().flatMap(row -> row.widgets.stream()).anyMatch(widget -> widget.getMessage().getString().equals("new mod setting")),
                "refresh includes a newly registered control");
        var world = (WorldOptionsScreen) models.stream().filter(screen -> screen instanceof WorldOptionsScreen).findFirst().orElseThrow();
        model.difficultyChanged();
        check(world.difficultyUpdates == 1, "difficulty updates reach native controls");
        model.permissionsChanged();
        check(model.structureChanged(), "permission change requests native control refresh");
        rows.clear(); footer.clear(); model.appendRows(rows, footer);
        check(world.removals == 1 && model.anchorRow(WorldOptionsScreen.class.getName()) != null, "permission refresh replaces only the world model");
        model.removed();
        check(models.stream().allMatch(screen -> screen.removals == 1), "every retained native model is removed exactly once");
        check(client.window.modeUpdates == 1, "leaving commits the fullscreen video mode");
        check(models.stream().flatMap(screen -> screen.children().stream()).filter(OptionsList.class::isInstance)
                .map(OptionsList.class::cast).allMatch(list -> list.flushes == 0), "unified commit does not blindly flush hidden native copies");
        int restart = Screen.created.size();
        OptionsSubScreen.RANGE.set(17);
        net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen.available = false;
        model.added(); model.flush(); rows.clear(); footer.clear(); model.appendRows(rows, footer);
        check(Screen.created.size() - restart == 16, "returning recreates models from current settings");
        check(OptionsSubScreen.RANGE.get() == 17, "returning from Sodium preserves its latest value");
        check(rows.stream().flatMap(row -> row.widgets.stream()).noneMatch(widget -> widget.getMessage().getString().equals("telemetry.opt_in")),
                "unavailable optional telemetry is not exposed as an editable setting");
        model.removed();
        net.fabricmc.loader.api.FabricLoader.sodium = true;
        int sodiumStart = Screen.created.size();
        model.added(); rows.clear(); footer.clear(); model.appendRows(rows, footer);
        List<Screen> sodiumModels = List.copyOf(Screen.created.subList(sodiumStart, Screen.created.size()));
        check(model.video() == null && sodiumModels.size() == 15, "Sodium replaces the native video model");
        check(sodiumModels.stream().noneMatch(VideoSettingsScreen.class::isInstance), "no native video screen is even constructed with Sodium");
        check(rows.stream().flatMap(row -> row.widgets.stream()).noneMatch(widget -> widget.getMessage().getString().equals("VideoSettingsScreen.value")),
                "native video controls are absent when Sodium is installed");
        var videoAnchor = model.anchorRow(VideoSettingsScreen.class.getName());
        check(videoAnchor != null && rows.contains(videoAnchor) && SettingsWidgets.key(videoAnchor.label, "options.video"),
                "video navigation still has a section for the Sodium entry");
        check(model.anchorRow(OptionsScreen.class.getName()) == null && rows.getFirst() == videoAnchor,
                "安装 Sodium 后仍以视频分页开头");
        var sodiumEntries = rows.stream().filter(row -> row.label.equals(YzuiOptionsScreen.text("sodium"))).toList();
        check(sodiumEntries.size() == 1, "video section contains one Sodium entry");
        var sodiumVideoList = new SettingsList(0, 0, 700, 400);
        sodiumVideoList.setRows(rows, "", true, videoAnchor);
        check(sodiumVideoList.children().size() == 1 && sodiumVideoList.children().getLast() == sodiumEntries.getFirst(),
                "Sodium 视频分页只展示入口，不重复标题");
        check(model.anchorRow("core.0") != videoAnchor && model.anchorRow("core.4") != null && model.anchorRow("core.5") != null,
                "Sodium installation retains independent appearance, HUD and map categories");
        ((top.csituka.youzaiworldcore.client.screen.widget.TransparentButton) sodiumEntries.getFirst().widgets.getFirst()).action.run();
        check(client.gui.current == example.SodiumScreen.last && example.SodiumScreen.last.parent == host,
                "Sodium entry opens the native screen with a return path to unified settings");
        int modeUpdates = client.window.modeUpdates;
        var retiredVideo = models.stream().filter(VideoSettingsScreen.class::isInstance).findFirst().orElseThrow();
        int oldTicks = retiredVideo.ticks;
        model.tick();
        check(retiredVideo.ticks == oldTicks, "retired vanilla video controls no longer receive ticks");
        OptionsSubScreen.RANGE.set(23);
        model.removed();
        check(client.window.modeUpdates == modeUpdates, "Sodium owns fullscreen application without a vanilla duplicate");
        model.added(); OptionsSubScreen.RANGE.set(31); model.flush(); rows.clear(); footer.clear(); model.appendRows(rows, footer);
        check(OptionsSubScreen.RANGE.get() == 31 && model.video() == null, "return from Sodium keeps its saved settings and the replacement entry");
        var standalone = new YzuiOptionsScreen(new YouzaiWorldCoreSettingsScreen(home), home, false);
        var coreOnly = new UnifiedSettingsPage(standalone, null);
        rows.clear(); footer.clear(); before = Screen.created.size(); coreOnly.appendRows(rows, footer);
        check(Screen.created.size() == before + 6 && coreOnly.video() == null && footer.isEmpty(), "独立配置只创建六个模组内容模型");
        check(rows.stream().filter(row -> row.navigation).map(row -> row.key()).toList()
                .equals(List.of("core.0", "core.4", "core.5", "core.1", "core.2", "core.3")), "独立入口与设置中心使用同一组分页和顺序");
        var embedded = (YouzaiWorldCoreSettingsScreen) Screen.created.getLast();
        check(YzuiSettingsRouter.resolve(embedded) == standalone, "嵌入页的回调返回原配置窗口");
        embedded.operating = true; check(coreOnly.busyMessage() != null, "独立配置页沿用操作锁");
        System.out.println("PASS Unified settings: " + count + " assertions");
    }
}
""")
    stub(settings + ".SettingsStaticTextChecks", r"""
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.*;
public class SettingsStaticTextChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        var worldTitle = new FocusableTextWidget(Component.literal("World general").copy().setStyle(Style.EMPTY.withBold(true).withUnderlined(true)));
        var heading = SettingsList.Row.widget(worldTitle);
        check(heading.heading && !heading.navigation && heading.widgets.isEmpty(), "direct layout category headers are static subheadings");
        check(!heading.label.getStyle().isBold() && !heading.label.getStyle().isUnderlined(), "native category formatting is removed");
        var explanation = new FocusableTextWidget(Component.literal("Read only explanation ".repeat(10)));
        var plain = SettingsList.Row.widget(explanation);
        check(plain.widgets.isEmpty() && !plain.heading && plain.children().isEmpty(), "plain explanations have no clickable or focusable controls");
        var list = new SettingsList(20, 30, 260, 400); list.setRows(List.of(heading, plain), "");
        var g = new GuiGraphicsExtractor(); explanation.setFocused(true); plain.extractContent(g, 0, 0, false, 0);
        check(explanation.renders == 0 && g.texts.stream().map(GuiGraphicsExtractor.Text::value).reduce("", String::concat).equals(explanation.getMessage().getString()),
                "all explanation text renders without its native focus background");
        var message = Component.literal("Read ");
        message.getSiblings().add(Component.literal("privacy information").copy().setStyle(Style.EMPTY.withClickEvent(new Object())));
        check(SettingsWidgets.hasClickableText(message) && !SettingsWidgets.hasClickableText(explanation.getMessage()), "links are detected in nested components");
        int[] clicks = {0};
        var linked = new FocusableTextWidget(message).setComponentClickHandler(style -> clicks[0]++);
        var rich = SettingsList.Row.widget(linked); list.setRows(List.of(rich), "");
        check(rich.widgets.equals(List.of(linked)), "rich text keeps the original interactive control");
        linked.setFocused(true); g.texts.clear(); rich.extractContent(g, linked.getX() + 2, linked.getY() + 2, false, 0);
        check(linked.renders == 0 && g.texts.stream().anyMatch(text -> text.value().equals(message.getString())), "rich text renders through the text collector without native boxes");
        check(g.hoveredTextEffects == GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR, "link hover tooltip and cursor effects are retained");
        linked.mouseClicked(new MouseButtonEvent(linked.getX() + 2, linked.getY() + 2), false);
        linked.keyPressed(new KeyEvent(40, 0, 0));
        check(clicks[0] == 2, "mouse and keyboard still invoke the original link callback");
        var narration = new NarrationElementOutput(); linked.updateNarration(narration);
        check(narration.messages.contains(message.getString()), "interactive text retains narration");
        var action = new Button(Component.literal("Confirm"));
        check(SettingsList.Row.widget(action).widgets.equals(List.of(action)), "action buttons retain their behavior");
        var rules = SettingsList.Row.heading(worldTitle.getMessage());
        check(!rules.label.getStyle().isUnderlined() && rules.widgets.isEmpty(), "game-rule style category titles also use static clean text");
        System.out.println("PASS Actual static and linked settings text: " + count + " assertions (native text layout and callbacks stubbed)");
    }
}
""")
    stub(settings + ".SettingsRowLayoutChecks", r"""
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiSlider;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
import top.csituka.youzaiworldcore.client.screen.widget.UiPreferenceDropdown;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
public class SettingsRowLayoutChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        int[] changes = {0};
        var toggle = new CheckboxButton(0, 0, 160, 24, Component.literal("Show HUD"), false, () -> changes[0]++);
        var dropdown = new DropdownButton(0, 0, 160, 160, 24, Component.literal("Animation"), List.of("Basic", "Full"), 0, false, index -> {}, null);
        var toggleRow = SettingsList.Row.widget(toggle);
        var choiceRow = SettingsList.Row.controls(Component.empty(), Component.literal("Changes the screen animation"), dropdown);
        var wide = new SettingsList(20, 30, 640, 300); wide.setRows(List.of(toggleRow, choiceRow), "");
        check(toggleRow.label.getString().equals("Show HUD") && choiceRow.label.getString().equals("Animation"), "native and Core option names are separate row labels");
        check(toggle.getWidth() == 44 && toggle.getRight() == toggleRow.getX() + toggleRow.getWidth() - 8, "wide switches are compact and right aligned");
        check(dropdown.getWidth() >= 140 && dropdown.getWidth() <= 216 && dropdown.getRight() == toggle.getRight(), "wide dropdowns share the right column");
        var g = new GuiGraphicsExtractor();
        toggleRow.extractContent(g, 0, 0, false, 0); choiceRow.extractContent(g, 0, 0, false, 0);
        check(g.texts.stream().filter(text -> text.value().equals("Show HUD")).count() == 1
                && g.texts.stream().filter(text -> text.value().equals("Animation")).count() == 1, "names render once rather than inside controls as well");
        check(g.texts.stream().anyMatch(text -> text.value().equals("Basic")), "dropdown current value remains visible");
        check(g.glyphs.contains(top.csituka.youzaiworldcore.client.render.MdiFont.codepoint("chevron-down")), "下拉框绘制 MDI 箭头");
        check(g.texts.stream().filter(text -> !text.value().equals("Basic"))
                .allMatch(text -> text.x() < dropdown.getX() && text.y() + 9 < choiceRow.getY() + choiceRow.getHeight() - 5), "label and description stay in the text column and row bounds");
        var narration = new NarrationElementOutput(); toggle.updateNarration(narration); dropdown.updateNarration(narration);
        check(narration.messages.contains("Show HUD") && narration.messages.stream().anyMatch(value -> value.contains("Animation")), "hiding visual labels retains narration");
        toggle.mouseClicked(new MouseButtonEvent(toggle.getX() + 10, toggle.getY() + 10), false);
        check(toggle.isChecked() && changes[0] == 1, "compact control remains clickable with one callback");
        toggleRow.mouseClicked(new MouseButtonEvent(toggleRow.getX() + 8, toggle.getY() + 5), false);
        check(!toggle.isChecked() && changes[0] == 2, "点击开关名称只提交一次");
        toggle.active = false;
        toggleRow.mouseClicked(new MouseButtonEvent(toggleRow.getX() + 8, toggle.getY() + 5), false);
        check(changes[0] == 2, "禁用开关的文字不接受点击");
        toggle.active = true;
        var narrow = new SettingsList(20, 30, 260, 300); narrow.setRows(List.of(toggleRow, choiceRow), "");
        g.texts.clear(); g.glyphs.clear(); choiceRow.extractContent(g, 0, 0, false, 0);
        check(dropdown.getWidth() < choiceRow.getWidth() / 2 && dropdown.getRight() == toggle.getRight(), "窄屏选择值保持在右侧");
        check(g.glyphs.contains(top.csituka.youzaiworldcore.client.render.MdiFont.codepoint("chevron-down")), "下拉框绘制 MDI 箭头");
        check(g.texts.stream().filter(text -> !text.value().equals("Basic"))
                .allMatch(text -> text.x() + text.value().length() * 6 <= dropdown.getX() - 8), "窄屏名称与说明自动换行，与右栏保持间距");
        var longLabel = Component.literal("Long translated setting ".repeat(15));
        var longToggle = new CheckboxButton(0, 0, 160, 24, longLabel, false, () -> {});
        var longRow = SettingsList.Row.widget(longToggle);
        narrow.setRows(List.of(longRow), ""); g.texts.clear(); longRow.extractContent(g, 0, 0, false, 0);
        check(g.texts.stream().map(GuiGraphicsExtractor.Text::value).reduce("", String::concat).equals(longLabel.getString()), "long translations render completely without duplicate or clipped text");
        check(g.texts.stream().allMatch(t -> t.x() + t.value().length() * 6 <= longToggle.getX() - 8)
                && Math.abs(longToggle.getY() + 12 - longRow.getY() - longRow.getHeight() / 2) <= 1, "长文字不断行溢出，右侧开关垂直居中");
        var a = SettingsList.Row.text(Component.literal("First"), Component.empty());
        var b = SettingsList.Row.text(Component.literal("Middle"), Component.empty());
        var c = SettingsList.Row.text(Component.literal("Last"), Component.empty());
        var d = SettingsList.Row.text(Component.literal("Only"), Component.empty());
        narrow.setRows(List.of(a, b, c, SettingsList.Row.subheading(Component.literal("Group")), d), "");
        RoundedRect.panels.clear();
        for (var item : narrow.children()) item.extractContent(g, 0, 0, item == b, 0);
        var cards = RoundedRect.panels;
        check(cards.size() == 4 && cards.getFirst().top() == 8 && cards.getFirst().bottom() == 2
                && cards.get(1).top() == 2 && cards.get(1).bottom() == 2 && cards.get(2).top() == 2 && cards.get(2).bottom() == 8
                && cards.get(3).top() == 8 && cards.get(3).bottom() == 8, "组外大圆角、组内小圆角，标题和悬停不添加额外底色");
        check(cards.getFirst().h() >= 36 && cards.getFirst().y() + cards.getFirst().h() + 1 == cards.get(1).y(), "最小行高 36，间距 1");
        narrow.filter("middle"); cards.clear(); b.extractContent(g, 0, 0, false, 0);
        check(cards.size() == 1 && cards.getFirst().top() == 8 && cards.getFirst().bottom() == 8, "筛选后按结果重新计算整组圆角");
        var legacy = new CheckboxButton(0, 0, 200, 24, Component.literal("Legacy label"), false, () -> {});
        g.texts.clear(); legacy.extractRenderState(g, 0, 0, 0);
        check(g.texts.stream().anyMatch(text -> text.value().equals("Legacy label")), "standalone controls retain their default label rendering");
        var message = Component.translatable("options.generic_value", Component.literal("最大帧率"), Component.literal("120 FPS"));
        var slider = new AbstractSliderButton(0, 0, 160, 20, message, 0.5) {
            protected void applyValue() {}
            protected void updateMessage() {}
        };
        var row = SettingsList.Row.widget(slider);
        for (var list : List.of(wide, narrow)) {
            list.setRows(List.of(row), "");
            slider.onClick(new MouseButtonEvent(slider.getX() + slider.getWidth() / 2d, slider.getY() + 12), false);
            g.texts.clear(); RoundedRect.tracks.clear(); RoundedRect.pills.clear();
            row.extractContent(g, -1, -1, false, 0);
            int left = row.getX() + 8, right = left + row.getWidth() - 16;
            check(g.texts.size() == 2 && g.texts.stream().allMatch(t -> t.y() + 9 < slider.getY()
                    && !slider.isMouseOver(t.x(), t.y()) && t.y() >= row.getY()), "标题行在轨道外且不响应拖动");
            check(g.texts.stream().anyMatch(t -> t.x() == left && t.value().equals("最大帧率"))
                    && g.texts.stream().anyMatch(t -> t.x() + 42 == right && t.value().equals("120 FPS"))
                    && slider.getMessage() == message, "名称和当前值左右对齐，原版消息供搜索和旁白继续使用");
            var active = RoundedRect.tracks.getFirst(); var rest = RoundedRect.tracks.getLast();
            float center = (left + right) / 2f;
            check(active.left() == left + 11 && rest.right() == right - 11 && active.h() == 8 && rest.h() == 8
                    && active.r1() == 4 && active.r2() == 1 && rest.r1() == 1 && rest.r2() == 4, "前端轨道边距和内外圆角");
            var thumb = RoundedRect.pills.getLast(); var stop = RoundedRect.pills.getFirst();
            check(thumb.w() == 2 && thumb.h() == 22 && thumb.x() == center - 1 && thumb.y() == slider.getY() + 1
                    && active.right() == center - 4 && rest.left() == center + 4, "手柄在两段轨道中间且各留 3 个 GUI 单位");
            check(stop.w() == 2 && stop.h() == 2 && stop.x() + 2 == rest.right() - 3, "终点圆点内缩 6 dp");
            for (float end : new float[]{active.left(), rest.right()}) {
                RoundedRect.tracks.clear(); RoundedRect.pills.clear();
                row.mouseClicked(new MouseButtonEvent(end, active.cy()), false);
                row.extractContent(g, -1, -1, false, 0);
                var handle = RoundedRect.pills.getLast();
                check(handle.x() + handle.w() / 2 == end && RoundedRect.tracks.size() == 1,
                        "两端点击位置和手柄中心一致且空段消失");
                check(RoundedRect.pills.size() == (end == active.left() ? 2 : 1), "最大值不在手柄下显示圆点");
            }
            slider.setFocused(false);
        }
        RoundedRect.tracks.clear(); RoundedRect.pills.clear(); g.texts.clear();
        slider.setMessage(Component.literal("音量：80%"));
        new YzuiSlider().draw(g, slider, 0.8, true, true);
        check(RoundedRect.pills.getLast().w() == 1 && g.texts.stream().anyMatch(t -> t.value().equals("80%")),
                "按压缩细手柄，百分比单位仍可见");
        var pref = new UiPreferenceDropdown(0, 0, 200, 24);
        var prefRow = SettingsList.Row.widget(pref);
        wide.setRows(List.of(prefRow), "");
        var apply = pref.applyButton();
        check(prefRow.children().contains(apply) && !apply.visible, "应用按钮属于同一设置行，未修改时隐藏");
        pref.setFocused(true);
        for (int key : new int[]{40, 82, 40}) pref.keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, 0));
        prefRow.extractContent(g, 0, 0, false, 0);
        check(apply.visible && apply.active && apply.getX() > pref.getRight() && apply.getY() == pref.getY(),
                "原版 UI 下也能选择原版布局，勾号和下拉框互不重叠");
        ClientExternalSettings.setOppoSansEnabled(true);
        wide.refreshFont();
        check(wide.children().contains(prefRow) && pref.getSelectedIndex() == 1 && apply.active
                && ClientExternalSettings.uiSaves == 0, "字体重排保留待应用的 UI 偏好");
        int beforeScroll = apply.getY();
        prefRow.setY(prefRow.getY() - 11);
        check(apply.getY() == beforeScroll - 11 && pref.getY() == apply.getY(), "滚动后两个控件同步定位");
        check(ClientExternalSettings.uiSaves == 0, "展开和滚动均不会保存偏好");
        prefRow.mouseClicked(new MouseButtonEvent(apply.getX() + 5, apply.getY() + 5), false);
        check(ClientExternalSettings.uiSaves == 1 && ClientExternalSettings.enabled && !ClientExternalSettings.usesNewLayout(),
                "行内点击勾号只提交一次");
        System.out.println("PASS Actual settings row layout: " + count + " assertions (drawing commands recorded, game rendering stubbed)");
    }
}
""")
    stub(settings + ".SettingsModEntryChecks", r"""
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.*;
import com.terraformersmc.modmenu.ModMenu;
import net.minecraft.client.gui.screens.Screen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
public class SettingsModEntryChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        var parent = new Screen(); FabricLoader.sodium = false;
        for (var mod : List.of(new ModContainer("minecraft", "Renamed game"), new ModContainer("moogs_structures", "Renamed library"),
                new ModContainer("youzaiworldcore", "Core"), new ModContainer("other", "Minecraft"),
                new ModContainer("modmenu", "Mod Menu"), new ModContainer("no_config", "No Config"))) {
            FabricLoader.mods.add(mod);
            if (!mod.getMetadata().getId().equals("no_config")) ModMenu.configurable.add(mod.getMetadata().getId());
        }
        List<SettingsList.Row> rows = new ArrayList<>(); SettingsCompatibility.addModRows(parent, rows);
        check(rows.size() == 3, "installed-mods entry and exactly two eligible config buttons");
        check(rows.getFirst().widgets.size() == 1, "installed-mods browser remains available");
        check(rows.stream().map(row -> row.label.getString()).toList().equals(List.of("", "Mod Menu", "Minecraft")), "IDs filter renamed libraries while preserving another mod with the same display name");
        ((TransparentButton) rows.getLast().widgets.getFirst()).action.run();
        check(ModMenu.opened.equals("other") && ModMenu.parent == parent, "retained config button invokes its own factory with the original parent");
        ((TransparentButton) rows.getFirst().widgets.getFirst()).action.run();
        check(net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof com.terraformersmc.modmenu.gui.ModsScreen, "installed-mods button opens the full browser");
        FabricLoader.sodium = true; rows.clear(); SettingsCompatibility.addModRows(parent, rows);
        check(rows.stream().anyMatch(row -> row.label.getString().startsWith("Sodium /")), "Sodium group remains independent of the hidden IDs");
        System.out.println("PASS Mod settings entries: " + count + " assertions (actual compatibility class, factories stubbed)");
    }
}
""")
    link_source = (OPTIONS / "YzuiOptionsScreen.java").read_text(encoding="utf-8")
    link_methods = []
    for name in ("buildDialog", "isTitle", "addWidgetRow"):
        match = re.search(r"    private [^\n]+\b" + name + r"\([^\n]*\) \{[\s\S]*?\n    \}", link_source)
        assert match, f"未找到链接确认真实方法：{name}"
        link_methods.append(match.group())
    link_predicate = re.search(r"    boolean isLinkConfirmation\(\) \{[\s\S]*?\n    \}", link_source)
    assert link_predicate
    stub(settings + ".SettingsLinkDialogChecks", r"""
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.options.UnsupportedGraphicsWarningScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
public class SettingsLinkDialogChecks {
    private final Screen source;
    private SettingsLinkDialogChecks(Screen source) { this.source = source; }
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        var client = net.minecraft.client.Minecraft.getInstance(); var parent = new TitleScreen(); client.gui.current = parent;
        var source = new ConfirmLinkScreen(); ClientExternalSettings.enabled = false;
        check(YzuiSettingsRouter.resolve(source) == source, "disabled YZUI keeps native link confirmation");
        ClientExternalSettings.enabled = true;
        var screen = (YzuiOptionsScreen) YzuiSettingsRouter.resolve(source);
        check(screen.source == source && screen.origin() == parent && screen.isLinkConfirmation(), "link from title page gets the compact popup without requiring a settings parent");
        check(YzuiSettingsRouter.resolve(source) == screen, "native callbacks preserve the existing popup host");
        check(YzuiSettingsRouter.resolve(new example.CustomConfirmLink()) instanceof example.CustomConfirmLink, "custom third-party confirmation screens keep their own layout");
        String url = "https://example.invalid/settings?section=privacy", warning = "Only open links from sources you trust.";
        source.nodes.add(new StringWidget(source.getTitle())); source.nodes.add(new StringWidget(Component.literal(url)));
        source.nodes.add(new StringWidget(Component.literal(warning)));
        int[] callbacks = new int[3]; var buttons = new ArrayList<AbstractWidget>();
        for (int index = 0; index < 3; index++) {
            final int action = index;
            buttons.add(new Button(Component.literal(List.of("Open", "Copy", "Cancel").get(index))) {
                public void onClick(MouseButtonEvent event, boolean doubleClick) { callbacks[action]++; }
            });
        }
        source.nodes.addAll(buttons); var rows = new ArrayList<SettingsList.Row>(); var footer = new ArrayList<AbstractWidget>();
        new SettingsLinkDialogChecks(source).buildDialog(rows, footer);
        check(rows.size() == 2 && rows.stream().allMatch(row -> !row.heading && row.widgets.isEmpty()), "URL and native warning become static wrapped theme text, excluding the duplicate title");
        check(rows.getFirst().detail.getString().equals(url) && rows.getLast().detail.getString().equals(warning), "full URL and security notice are retained");
        check(footer.equals(buttons), "open, copy and cancel retain original native button instances and callbacks");
        screen.width = 900; screen.height = 480; var widgets = new ArrayList<AbstractWidget>();
        var frame = new SettingsFrame(screen, rows, footer, widgets::add, "", 0, false);
        YzuiTheme.cards.clear(); var graphics = new GuiGraphicsExtractor(); frame.render(graphics); var card = YzuiTheme.cards.getLast();
        check(card[2] == 280 && card[3] >= 100 && card[3] < screen.height - 24 && card[0] * 2 + card[2] == screen.width
                && Math.abs(card[1] * 2 + card[3] - screen.height) <= 1, "compact dialog is centered and matches the quit card width and padding");
        check(!widgets.contains(frame.search) && widgets.stream().filter(SettingsList.class::isInstance).count() == 1
                && widgets.size() == 4, "dialog has no search, sidebar or redundant back arrow");
        for (int index = 0; index < buttons.size(); index++) {
            var button = buttons.get(index);
            check(button.getHeight() == 22 && button.getY() == card[1] + card[3] - 34 && button.getX() >= card[0] + 12
                    && button.getRight() <= card[0] + card[2] - 12 && frame.content.getBottom() < button.getY(), "footer button has quit-style dimensions without overlapping content: " + index);
            button.mouseClicked(new MouseButtonEvent(button.getX() + 1, button.getY() + 1), false);
            check(callbacks[index] == 1, "original callback fires once after repositioning: " + index);
        }
        check(buttons.getFirst().getRight() == card[0] + card[2] - 12 && buttons.getLast().getRight() < buttons.getFirst().getX(), "肯定操作在右，取消在左");
        check(graphics.texts.stream().anyMatch(text -> text.value().equals(screen.getTitle().getString())), "wrapped title is rendered within the card");
        rows.clear(); rows.add(SettingsList.Row.text(Component.empty(), Component.literal(url.repeat(50))));
        screen.width = 300; screen.height = 240; widgets.clear();
        var narrow = new SettingsFrame(screen, rows, footer, widgets::add, "", 0, false);
        YzuiTheme.cards.clear(); narrow.render(graphics); card = YzuiTheme.cards.getLast();
        check(card[0] >= 12 && card[1] >= 12 && card[0] + card[2] <= screen.width - 12 && card[1] + card[3] <= screen.height - 12,
                "narrow dialog stays inside the viewport");
        check(narrow.content.maxScrollAmount() > 0 && narrow.content.getBottom() < footer.getFirst().getY(), "long URL scrolls while action buttons remain visible");
        check(footer.stream().allMatch(button -> button.getX() >= 24 && button.getRight() <= screen.width - 24), "all three actions fit the narrow card");
        System.out.println("PASS External link dialog: " + count + " assertions (actual routing, text extraction and frame; native callbacks stubbed)");
    }
""" + "\n".join(link_methods) + "\n" + link_predicate.group() + "\n}\n")
    stub("org.jspecify.annotations.NonNull", "public @interface NonNull {}")
    stub("net.minecraft.client.gui.components.Renderable", "public interface Renderable { void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float tick); }")
    stub("net.minecraft.client.gui.navigation.ScreenRectangle", "public record ScreenRectangle(int left, int top, int width, int height) {}")
    stub("net.minecraft.client.gui.components.events.AbstractContainerEventHandler", """
public abstract class AbstractContainerEventHandler implements ContainerEventHandler {
    private GuiEventListener focused;
    public GuiEventListener getFocused() { return focused; }
    public void setFocused(GuiEventListener value) { focused = value; }
    public void setDragging(boolean value) {}
    public boolean isMouseOver(double x, double y) { return false; }
    public net.minecraft.client.gui.navigation.ScreenRectangle getRectangle() { return null; }
    public java.util.Optional<GuiEventListener> getChildAt(double x, double y) {
        for (var child : children()) if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.isMouseOver(x, y)) return java.util.Optional.of(widget);
        return java.util.Optional.empty();
    }
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean actual) {
        if (getChildAt(event.x(), event.y()).orElse(null) instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.mouseClicked(event, actual)) { focused = widget; widget.setFocused(true); return true; }
        return false;
    }
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) { return false; }
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) { return false; }
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) { return false; }
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) { return focused instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.keyPressed(event); }
}
""")
    stub("net.minecraft.world.entity.EntityType", """
public record EntityType<T>(int index) {
    public net.minecraft.network.chat.Component getDescription() { return net.minecraft.network.chat.Component.literal("生物" + index); }
    public static String getKey(EntityType<?> type) { return "test:mob_" + type.index; }
}
""")
    stub(PACKAGE + ".client.map.MapMobIcons", """
import net.minecraft.world.entity.EntityType;
public class MapMobIcons {
    private static final java.util.List<EntityType<?>> types = new java.util.ArrayList<>();
    static { for (int i = 0; i < 41; i++) types.add(new EntityType<>(i)); }
    public static java.util.List<EntityType<?>> types() { return types; }
    public static final java.util.List<Integer> drawn = new java.util.ArrayList<>();
    public static void draw(net.minecraft.client.gui.GuiGraphicsExtractor g, EntityType<?> type, int x, int y, int size, float opacity) {
        if (Float.isInfinite(g.clipBottom()) || !g.windows.isEmpty() && !g.inPage) throw new AssertionError("生物图标越出列表图层");
        drawn.add(type.index());
    }
}
""")
    stub(PACKAGE + ".client.map.MapMobRadar", """
import net.minecraft.world.entity.EntityType;
public class MapMobRadar {
    private static EntityType<?> selected;
    public static EntityType<?> selected() { return selected; }
    public static void select(EntityType<?> value) { selected = value; }
    public static boolean serverSearch() { return true; }
    public static boolean waiting() { return false; }
    public static int radius() { return 128; }
}
""")
    stub(PACKAGE + ".client.screen.map.MapPanelChecks", r"""
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.*;
import top.csituka.youzaiworldcore.client.map.MapMobIcons;
import top.csituka.youzaiworldcore.client.map.MapMobRadar;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
public class MapPanelChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    private static class Canvas extends GuiGraphicsExtractor {
        int scrim, layers;
        @Override public void fill(int x, int y, int right, int bottom, int color) {
            if (x == 0 && y == 0 && right == 800 && bottom == 480) { scrim = color >>> 24; layers++; }
        }
    }

    private static Canvas drawRadar(MapRadarPanel panel) {
        var g = new Canvas();
        MapMobIcons.drawn.clear();
        panel.extractRenderState(g, -1, -1, 0);
        check(!g.inPage && Float.isInfinite(g.clipBottom()), "生物列表绘制后释放裁剪和遮罩");
        return g;
    }

    private static void radar(YzWorldMapScreen owner) {
        var panel = new MapRadarPanel(owner);
        panel.layout(320, 240);
        var first = drawRadar(panel);
        check(first.windows.size() == 1 && first.fadeTop == 0 && first.fadeBottom == 16
                && MapMobIcons.drawn.size() == 6, "小窗口显示一整行和部分下一行，仅下沿渐隐");
        panel.mouseScrolled(130, 45, 0, -1);
        check(drawRadar(panel).fadeTop == 0, "搜索框上滚动不移动列表");
        panel.mouseScrolled(130, 140, 0, -0.25);
        var small = drawRadar(panel);
        check(small.fadeTop > 0 && small.fadeTop < 16, "触控板小幅滚动时渐隐跟随实际位移");
        panel.mouseScrolled(130, 140, 0, -1);
        var middle = drawRadar(panel);
        check(middle.fadeTop == 16 && middle.fadeBottom == 16, "滚动中段上下均渐隐");
        check(panel.getChildAt(130, 82).isEmpty() && panel.getChildAt(130, 190).isEmpty(), "裁剪外的图标不会拦截范围提示与状态栏");
        panel.mouseClicked(new MouseButtonEvent(130, 88), false);
        check(MapMobRadar.selected() == MapMobIcons.types().getFirst(), "部分可见的首行可选中");
        panel.keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN, 0, 0));
        drawRadar(panel);
        check(MapMobIcons.drawn.getFirst() > 0 && panel.getFocused() == null, "键盘滚动后移除屏外焦点");
        check(panel.mouseClicked(new MouseButtonEvent(315, 120), false)
                && panel.mouseDragged(new MouseButtonEvent(320, 210), 5, 90)
                && panel.mouseReleased(new MouseButtonEvent(320, 210)), "滚动条可拖出列表后松开");
        var last = drawRadar(panel);
        check(last.fadeTop == 16 && last.fadeBottom == 0 && MapMobIcons.drawn.getLast() == 40, "末行在底部完全显示");
        panel.mouseClicked(new MouseButtonEvent(186, 175), false);
        check(MapMobRadar.selected() == MapMobIcons.types().getLast(), "滚动后点击命中末行最后一种生物");
        var search = (net.minecraft.client.gui.components.EditBox)panel.getChildAt(130, 45).orElseThrow();
        search.setValue("TEST:MOB_40"); panel.tick();
        check(drawRadar(panel).windows.isEmpty() && MapMobIcons.drawn.equals(java.util.List.of(40)), "按注册名过滤后短列表不渐隐");
        search.setValue("无结果"); panel.tick();
        check(drawRadar(panel).windows.isEmpty() && panel.getChildAt(130, 100).isEmpty(), "空结果无残留图标或遮罩");
        search.setValue(""); panel.tick();
        check(drawRadar(panel).fadeTop == 0 && MapMobIcons.drawn.getFirst() == 0, "清空筛选返回列表顶部");
        panel.mouseClicked(new MouseButtonEvent(130, 218), false);
        check(MapMobRadar.selected() == null, "底部取消定位按钮保持可用");
    }

    private static void sheet(YzWorldMapScreen owner, MapSettingsPanel panel) {
        var rect = panel.getRectangle();
        check(rect.left() == 576 && rect.top() == 0 && rect.width() == 224 && rect.height() == 480, "右侧栏全高贴边");
        check(MapPanel.sheetWidth(320, MapPanel.TWO_COLUMNS) == 304, "小窗口双列布局仍留有遮罩点击区");
        var motion = new MapPanelAnimation();
        motion.layout(800, 480);
        GuiAnimationController.animated = true;
        motion.show(panel, 0);
        check(motion.offsetX() == 224, "右侧栏从屏幕外开始");
        motion.update(60_000_000);
        int dx = motion.offsetX();
        var event = motion.local(new MouseButtonEvent(694.5, 63, 3));
        check(dx > 0 && dx < 224 && event.x() == 694.5 - dx && event.y() == 63 && event.button() == 3,
                "滑入中的右键按绘制位移反算，保留亚像素、按键和纵坐标");
        var g = new Canvas();
        RoundedRect.panels.clear();
        motion.draw(g, 694, 63, 0);
        var body = RoundedRect.panels.stream().filter(p -> p.x() == 576 && p.y() == 0 && p.h() == 480).findFirst().orElseThrow();
        check(g.scrim > 0 && g.scrim < 82 && g.layers == 1 && g.stack == 0 && body.w() >= 224 + 4
                && body.top() == 14 && body.bottom() == 14 && (body.color() >>> 24) == 255, "遮罩独立淡入，侧栏不透明，右侧补齐回弹空隙");
        check(g.texts.getFirst().x() == 576 + 36 + dx, "标题跟随侧栏滑动");
        motion.show(panel, 80_000_000);
        motion.update(212_000_000);
        motion.draw(g, 0, 0, 0);
        check(motion.offsetX() == 1 && g.scrim == 82, "列表刷新不重启动画，遮罩先到 32%");
        motion.update(269_000_000);
        check(motion.offsetX() == -3, "侧栏轻微回弹");
        check(!motion.onScrim(799) && motion.onScrim(572),
                "回弹时右边的延伸区域不触发遮罩关闭");
        motion.update(412_000_000);
        check(motion.offsetX() == 0, "412 毫秒停靠");
        motion.hide(412_000_000);
        motion.update(450_000_000);
        g = new Canvas(); motion.draw(g, 0, 0, 0);
        int closingX = g.texts.getFirst().x();
        check(closingX > 612 && closingX < 836 && g.scrim < 82, "侧栏右移，遮罩渐隐");
        motion.show(panel, 450_000_000);
        check(motion.offsetX() == closingX - 612, "反向打开接续上一帧的位置");
        motion.hide(450_000_000);
        motion.update(588_000_000);
        g = new Canvas(); motion.draw(g, 0, 0, 0);
        check(motion.isClosing() && g.texts.isEmpty(), "138 毫秒面板离场，遮罩仍拦截输入");
        motion.update(662_000_000);
        check(!motion.isClosing(), "212 毫秒遮罩退完后放行输入");
        motion.show(panel, 700_000_000);
        motion.update(780_000_000);
        motion.hide(780_000_000);
        var another = new MapSettingsPanel(owner); another.layout(800,480);
        motion.show(another, 780_000_000);
        motion.update(830_000_000);
        g = new Canvas(); motion.draw(g, 0, 0, 0);
        check(g.layers == 1 && g.stack == 0, "切换侧栏不叠加两层遮罩");
        GuiAnimationController.animated = false;
        motion.update(831_000_000);
        check(!motion.isClosing() && motion.offsetX() == 0, "途中关动画立即到位");
        motion.hide(832_000_000);
        check(!motion.isClosing(), "静态模式关闭不滞留");
        GuiAnimationController.animated = true;
        motion.show(panel, 900_000_000);
        motion.update(1_000_000_000);
        motion.hide(1_000_000_000);
        motion.layout(320, 240);
        check(!motion.isClosing(), "窗口缩放时清除旧尺寸的退出层");
        GuiAnimationController.animated = false;
    }

    public static void run() {
        var owner = new YzWorldMapScreen(new net.minecraft.client.gui.screens.Screen());
        var panel = new MapSettingsPanel(owner); panel.layout(800, 480);
        sheet(owner, panel);
        var dropdown = (DropdownButton) panel.children().stream().filter(DropdownButton.class::isInstance).findFirst().orElseThrow();
        var firstRow = (net.minecraft.client.gui.components.AbstractWidget) panel.children().get(1);
        int originalY = firstRow.getY();
        firstRow.setY(originalY - 12);
        check(panel.getChildAt(firstRow.getX() + 3, originalY - 6).isEmpty()
                && panel.getChildAt(firstRow.getX() + 3, originalY + 4).orElse(null) == firstRow,
                "部分滚出列表的首行只在可见区域接收点击");
        firstRow.setY(originalY);
        int baseline = MapSettings.saves;
        dropdown.setFocused(true);
        check(dropdown.keyPressed(new KeyEvent(40, 0, 0)) && dropdown.isOpen() && MapSettings.saves == baseline, "marker picker opens without changing display mode");
        panel.extractRenderState(new GuiGraphicsExtractor(), -1, -1, 0);
        check(MapSettings.saves == baseline, "map overlay render and popup layout are read-only");
        check(panel.keyPressed(new KeyEvent(41, 0, 0)) && !dropdown.isOpen() && owner.closeRequests == 0, "first Escape closes only the picker");
        panel.keyPressed(new KeyEvent(41, 0, 0));
        check(owner.closeRequests == 1, "Escape closes settings once the picker is closed");
        MapSettings.setMarkerDisplay(MapSettings.MarkerDisplay.ICONS_AND_LABELS); baseline = MapSettings.saves;
        dropdown.setFocused(true); dropdown.keyPressed(new KeyEvent(40, 0, 0));
        panel.keyPressed(new KeyEvent(82, 0, 0)); panel.keyPressed(new KeyEvent(82, 0, 0)); panel.keyPressed(new KeyEvent(40, 0, 0));
        check(MapSettings.markerDisplay() == MapSettings.MarkerDisplay.HIDDEN && MapSettings.saves == baseline + 1,
                "marker picker selects the requested mode once instead of cycling intermediate values");
        owner.panel = panel;
        var initial = net.minecraft.client.Minecraft.getInstance().gui.screen();
        var motion = new MapPanelAnimation();
        motion.layout(800, 480);
        motion.show(panel, 0);
        GuiAnimationController.animated = true;
        var esc = new KeyEvent(41, 0, 0);
        var entry = (top.csituka.youzaiworldcore.client.screen.widget.TransparentButton)panel.children().get(2);
        entry.action.run();
        var category = owner.panel;
        check(category.hasParent() && category.getRectangle().width() == 360, "设置分类在当前侧栏内展开");
        motion.show(category, 0);
        check(motion.offsetX() == 360 && motion.onScrim(575) && !motion.onScrim(576), "从旧宽度开始，子页从右进入");
        motion.update(60_000_000);
        int incoming = motion.offsetX();
        check(incoming > 0 && incoming < 360 && !motion.onScrim(575) && motion.onScrim(440), "侧栏宽度没有随翻页动画变化");
        var g = new Canvas();
        RoundedRect.panels.clear();
        motion.draw(g, 0, 0, 0);
        check(g.layers == 1 && g.scrim == 82 && g.stack == 0 && Float.isInfinite(g.clipBottom()), "换页共用遮罩，绘制后恢复裁剪和矩阵");
        var surface = RoundedRect.panels.stream().filter(p -> p.h() == 480 && p.y() == 0).toList();
        check(surface.size() == 1 && surface.getFirst().x() > 440 && surface.getFirst().x() < 576, "只画一层变宽的侧栏");
        check(g.texts.getFirst().x() == 612 + incoming - 360, "父页从当前侧栏向左滑出");
        check(motion.local(new MouseButtonEvent(623.5, 80, 1)).x() == 623.5 - incoming, "子页按已绘制位置命中");
        var search = category.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
        search.setValue("test");
        category.keyPressed(esc);
        check(search.getValue().isEmpty() && owner.panel == category, "第一次 Esc 清除分类搜索");
        category.keyPressed(esc);
        check(owner.panel == panel && panel.children().get(2) == entry, "返回保留原控件和滚动位置");
        motion.show(panel, 60_000_000);
        check(motion.offsetX() == incoming - 360, "中途返回从上一帧的位置折返");
        motion.update(700_000_000);
        check(motion.offsetX() == 0 && motion.onScrim(575), "返回完成恢复原宽度");
        ((top.csituka.youzaiworldcore.client.screen.widget.TransparentButton)panel.children().getLast()).action.run();
        var advanced = owner.panel;
        check(advanced instanceof MapAdvancedSettingsPanel && advanced.hasParent(), "高级设置保留父页");
        ((top.csituka.youzaiworldcore.client.screen.widget.TransparentButton)advanced.children().get(2)).action.run();
        check(owner.panel.hasParent() && owner.panel != advanced, "地形属于高级设置子页");
        owner.panel.keyPressed(esc);
        check(owner.panel == advanced, "地形返回高级设置");
        owner.panel.keyPressed(esc);
        check(owner.panel == panel && net.minecraft.client.Minecraft.getInstance().gui.screen() == initial,
                "返回地图设置期间不替换画布");
        GuiAnimationController.animated = false;
        motion.show(category, 800_000_000);
        check(motion.offsetX() == 0 && !motion.onScrim(440), "关闭动画时宽度与命中立即到位");
        radar(owner);
        System.out.println("PASS 地图右侧栏、开合动画、雷达滚动与渐隐、下拉框与分类适配器，共 " + count + " 项断言");
    }
}
""")
    stub(settings + ".SettingsMapPanelChecks", "public class SettingsMapPanelChecks { public static void main(String[] args) { top.csituka.youzaiworldcore.client.screen.map.MapPanelChecks.run(); } }")
    stub(settings + ".SettingsUsabilityChecks", r"""
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.MapSettings;
import top.csituka.youzaiworldcore.client.map.MapClient;
import top.csituka.youzaiworldcore.client.screen.widget.*;
public class SettingsUsabilityChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    private static AbstractWidget control(List<SettingsList.Row> rows, String key) {
        return rows.stream().flatMap(row -> row.widgets.stream()).filter(widget -> widget.getMessage().getString().contains(key)).findFirst().orElseThrow();
    }
    private static void choose(DropdownButton control, int target) {
        control.setFocused(true); control.keyPressed(new KeyEvent(40, 0, 0));
        int current = control.getSelectedIndex();
        for (int index = 0; index < Math.abs(target - current); index++) control.keyPressed(new KeyEvent(target < current ? 82 : 81, 0, 0));
        control.keyPressed(new KeyEvent(40, 0, 0));
    }
    private static void nav(YzuiTabBar tabs, int index) {
        tabs.setFocused(true);
        tabs.keyPressed(new KeyEvent(74, 0, 0));
        for (int i = 0; i < index; i++) tabs.keyPressed(new KeyEvent(79, 0, 0));
        tabs.keyPressed(new KeyEvent(40, 0, 0));
    }
    public static void main(String[] args) {
        var parent = new Screen(); var rows = new ArrayList<SettingsList.Row>();
        int baseline = MapSettings.saves;
        rows.add(SettingsList.Row.heading(Component.literal("Appearance"))); SettingsDetails.appearance(rows);
        var map = SettingsList.Row.heading(Component.literal("Map")); rows.add(map); SettingsDetails.map(rows, parent, null);
        check(MapSettings.saves == baseline, "building all searchable map settings does not write configuration");
        var list = new SettingsList(10, 10, 640, 350); list.setRows(rows, "option.coordinates", true, map);
        check(list.children().size() == 1 && list.children().getFirst().widgets.getFirst() instanceof CheckboxButton, "coordinate search finds the real editable switch");
        var graphics = new GuiGraphicsExtractor(); var result = list.children().getFirst();
        result.extractContent(graphics, 0, 0, false, 0);
        check(graphics.texts.stream().anyMatch(text -> text.value().equals("Map › map.youzaiworldcore.map_information")), "search displays the full section and subgroup path");
        check(graphics.texts.stream().filter(text -> text.value().startsWith("map.youzaiworldcore.option.coordinates")).count() == 1,
                "breadcrumb does not duplicate the option name or native control text");
        var toggle = (CheckboxButton) result.widgets.getFirst(); boolean original = MapSettings.enabled(MapSettings.Toggle.COORDINATES);
        toggle.onClick(new MouseButtonEvent(toggle.getX() + 1, toggle.getY() + 1), false);
        check(MapSettings.enabled(MapSettings.Toggle.COORDINATES) != original && MapSettings.saves == baseline + 1, "search result toggles and saves exactly once");
        list.filter("appearance.theme.dark");
        check(list.children().size() == 1 && list.children().getFirst().widgets.getFirst() instanceof DropdownButton, "unselected dark theme is indexed and selectable from search");
        choose((DropdownButton) list.children().getFirst().widgets.getFirst(), 1);
        check(top.csituka.youzaiworldcore.client.config.ClientExternalSettings.getYzuiTheme() == top.csituka.youzaiworldcore.client.config.YzuiThemeMode.DARK,
                "theme search result applies the requested target");
        var shape = (DropdownButton) control(rows, "map.youzaiworldcore.shape"); baseline = MapSettings.saves;
        shape.setFocused(true); shape.keyPressed(new KeyEvent(40, 0, 0)); shape.keyPressed(new KeyEvent(81, 0, 0));
        check(MapSettings.saves == baseline && MapSettings.shape() == MapSettings.Shape.ROUNDED, "opening and navigating map choices does not apply intermediate values");
        shape.keyPressed(new KeyEvent(81, 0, 0)); shape.keyPressed(new KeyEvent(40, 0, 0));
        check(MapSettings.shape() == MapSettings.Shape.SQUARE && MapSettings.saves == baseline + 1, "map shape can be selected directly with one save");
        baseline = MapSettings.saves; choose((DropdownButton) control(rows, "map.youzaiworldcore.layer"), 4);
        check(MapSettings.layer() == top.csituka.youzaiworldcore.map.MapLayer.ROOF && MapSettings.saves == baseline + 1
                && MapClient.sampling == null && MapClient.scanCursor == 0, "direct layer selection preserves sampling reset without saving skipped layers");
        var size = control(rows, "map.youzaiworldcore.size"); size.setRectangle(200, 24, 0, 0); baseline = MapSettings.saves;
        size.onClick(new MouseButtonEvent(100, 10), false);
        check(MapSettings.size() == 160 && MapSettings.saves == baseline + 1, "size slider applies the requested position once");
        var zoom = control(rows, "map.youzaiworldcore.zoom"); zoom.setRectangle(200, 24, 0, 0);
        // 原版 26.3 手柄中心的实际行程是 [4, 196]，在行程的 65% 处取值。
        zoom.onClick(new MouseButtonEvent(128.8, 10), false);
        check(Math.abs(MapSettings.zoom() - 2.38) < 0.01, "zoom supports values between the old cycle steps");
        baseline = MapSettings.saves; size.extractRenderState(graphics, -1, -1, 0); zoom.extractRenderState(graphics, -1, -1, 0);
        check(MapSettings.saves == baseline, "drawing and synchronization do not rewrite map settings");
        var height = (EditBox) control(rows, "map.youzaiworldcore.fixed_height"); baseline = MapSettings.saves;
        height.setFocused(true); height.setValue("-"); height.keyPressed(new KeyEvent(40, 0, 0));
        check(MapSettings.fixedHeight() == 64 && MapSettings.saves == baseline && height.getValue().equals("64"), "unfinished numeric input preserves configuration and restores the effective value");
        height.setValue("999999"); height.keyPressed(new KeyEvent(40, 0, 0));
        check(MapSettings.fixedHeight() == 64 && MapSettings.saves == baseline, "out-of-range input never relies on silent clamping");
        height.setValue("-128");
        check(MapSettings.saves == baseline, "typing a valid number does not write each intermediate keystroke");
        height.keyPressed(new KeyEvent(40, 0, 0));
        check(MapSettings.fixedHeight() == -128 && MapSettings.saves == baseline + 1, "Enter applies the entered numeric target once");
        var distance = (EditBox) control(rows, "map.youzaiworldcore.waypoint_distance"); baseline = MapSettings.saves;
        distance.setFocused(true); distance.setValue("640"); distance.setFocused(false);
        check(MapSettings.waypointDistance() == 640 && MapSettings.saves == baseline + 1, "leaving a numeric field commits the complete target");
        baseline = MapSettings.saves; SettingsDetails.commitNumbers(rows.stream().flatMap(row -> row.widgets.stream()).toList());
        check(MapSettings.saves == baseline, "closing after a committed field does not save again");
        var mapPage = new YzuiMapSettingsScreen(parent, "APPEARANCE"); mapPage.init(); mapPage.onClose();
        check(net.minecraft.client.Minecraft.getInstance().gui.screen() == parent, "map categories return to their existing parent screen");
        // 通过真实分页栏验证独立滚动位置。
        var host = new YzuiOptionsScreen(new OptionsScreen(parent, null), parent, false); host.width = 800; host.height = 480;
        var navigationRows = new ArrayList<SettingsList.Row>(); var sound = SettingsList.Row.heading(Component.literal("Sound")); sound.sectionId = "sound";
        var video = SettingsList.Row.heading(Component.literal("Video")); video.sectionId = "video";
        var advanced = SettingsList.Row.heading(Component.literal("Developer")); advanced.sectionId = "dev";
        for (var category : List.of(sound, video, advanced)) {
            navigationRows.add(category);
            for (int index = 0; index < 30; index++) navigationRows.add(SettingsList.Row.widget(new AbstractWidget(Component.literal(category.label.getString() + " value " + index))));
        }
        var view = new SettingsViewState(); var widgets = new ArrayList<AbstractWidget>();
        var frame = new SettingsFrame(host, navigationRows, List.of(), widgets::add, "", 0, true, sound, view);
        top.csituka.youzaiworldcore.client.render.YzuiTheme.cards.clear();
        frame.render(graphics);
        check(top.csituka.youzaiworldcore.client.render.YzuiTheme.cards.isEmpty(), "统一设置全屏遮罩上不重叠绘制卡片");
        var tabs = widgets.stream().filter(YzuiTabBar.class::isInstance).map(YzuiTabBar.class::cast).findFirst().orElseThrow();
        check(tabs.selected() == 0 && widgets.stream().filter(SettingsList.class::isInstance).count() == 1, "初始只展示声音列表，无旧侧栏");
        frame.content.setScrollAmount(220); nav(tabs, 1); frame.content.setScrollAmount(75); nav(tabs, 0);
        check(frame.content.scrollAmount() == 220, "switching back restores Sound's independent scroll position");
        nav(tabs, 1);
        check(frame.content.scrollAmount() == 75, "Video keeps its own position instead of sharing Sound's offset");
        frame.search.setValue("value"); frame.content.setScrollAmount(90); frame.search.setValue("");
        check(frame.content.scrollAmount() == 75 && frame.content.selectedSection() == video, "clearing search restores the original category and position");
        frame.search.setValue("value");
        check(frame.content.scrollAmount() == 90, "repeating the same query restores its search position");
        frame.search.setValue("Developer"); frame.render(graphics);
        check(tabs.selected() == 2, "搜索高亮所属分页");
        nav(tabs, 2);
        check(frame.content.selectedSection() == advanced && frame.search.getValue().isEmpty(), "direct category navigation clears search");
        for (int width : new int[]{320, 480, 1000}) {
            host.width = width;
            var compactWidgets = new ArrayList<AbstractWidget>();
            var resized = new SettingsFrame(host, navigationRows, List.of(), compactWidgets::add, "", 0, true, advanced, view);
            var compactTabs = compactWidgets.stream().filter(YzuiTabBar.class::isInstance).map(YzuiTabBar.class::cast).findFirst().orElseThrow();
            check(compactTabs.selected() == 2 && compactTabs.getWidth() == resized.content.getRowWidth(), "窄屏及宽屏都保留分类：" + width);
        }
        host.width = 800;
        nav(tabs, 0); frame.content.setScrollAmount(220); frame.content.rememberView();
        var renamed = SettingsList.Row.heading(Component.literal("声音")); renamed.sectionId = "sound";
        var rebuiltRows = new ArrayList<SettingsList.Row>(); rebuiltRows.add(renamed);
        for (int index = 0; index < 30; index++) rebuiltRows.add(SettingsList.Row.widget(new AbstractWidget(Component.literal("recreated " + index))));
        var rebuilt = new SettingsFrame(host, rebuiltRows, List.of(), widget -> {}, "", 0, true, renamed, view);
        check(rebuilt.content.scrollAmount() == 220, "rebuilding translated controls restores by stable ID instead of row identity or display name");
        System.out.println("PASS Settings usability: " + count + " assertions (actual details, navigation and drawing commands; storage and slider input stubbed)");
    }
}
""")
    stub(settings + ".SettingsNavigationChecks", r"""
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiTabBar;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;

public final class SettingsNavigationChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    private static YzuiTabBar tabs(List<AbstractWidget> widgets) {
        return widgets.stream().filter(YzuiTabBar.class::isInstance).map(YzuiTabBar.class::cast).findFirst().orElseThrow();
    }
    private static KeyEvent key(int code) { return new KeyEvent(code, 0, 0); }
    public static void main(String[] args) {
        Screen screen = new Screen(); screen.width = 320; screen.height = 240;
        var rows = new ArrayList<SettingsList.Row>();
        var common = SettingsList.Row.text(Component.literal("Shared"), Component.empty()); rows.add(common);
        for (int i = 0; i < 12; i++) {
            rows.add(SettingsList.Row.heading(Component.literal("Tab" + i)));
            for (int j = 0; j < 8; j++) rows.add(SettingsList.Row.text(Component.literal("Item" + i + ":" + j), Component.empty()));
        }
        var chrome = new ArrayList<AbstractWidget>(); var view = new SettingsViewState();
        var frame = new SettingsFrame(screen, rows, List.of(), chrome::add, "", 0, true, null, view);
        var bar = tabs(chrome); var g = new GuiGraphicsExtractor();
        check(bar.getX() == frame.content.getRowLeft() && bar.getBottom() < frame.bodyY && bar.getY() > frame.search.getBottom()
                && bar.getHeight() == 24 && frame.content.getBottom() < screen.height, "小窗口标题、分页、列表依次排列");
        check(frame.content.children().size() == 9 && frame.content.children().getFirst() == common
                && frame.content.children().getLast().label.getString().equals("Item0:7"), "只显示公共操作和当前页，标题不重复");
        g.clipScale = 0.8f;
        bar.extractRenderState(g, -1, -1, 0);
        var line = RoundedRect.pills.getLast();
        check(line.x() == bar.getX() && line.w() == 40 && line.h() == 2 && line.y() + line.h() == bar.getBottom()
                && line.clipBottom() >= bar.getBottom() && line.color() >>> 24 == 255, "缩放后分页柄完整可见并与分隔线齐平");
        int x = bar.getX() + 50, y = bar.getY() + 6;
        var click = new MouseButtonEvent(x, y);
        bar.mouseClicked(click, false); bar.setFocused(true);
        check(bar.selected() == 0, "按下不提前切换");
        bar.mouseReleased(click);
        check(bar.selected() == 1 && frame.content.children().getLast().label.getString().equals("Item1:7"), "抬起后切换到点击的分页");
        bar.extractRenderState(g, x, y, 0);
        check(RoundedRect.pills.getLast().x() == bar.getX() + 40, "关闭动画时分页柄直接跟随点击");
        bar.mouseClicked(click, false); var drag = new MouseButtonEvent(bar.getX() + 3, y);
        bar.mouseDragged(drag, -47, 0); bar.mouseReleased(drag);
        check(bar.selected() == 1 && frame.content.selectedSection().label.getString().equals("Tab1"), "拖动不误选");
        bar.extractRenderState(g, -1, -1, 0);
        line = RoundedRect.pills.getLast();
        check(line.x() == bar.getX() && line.w() == 33, "左侧滚出 7 个单位时只绘制分页柄的可见部分");
        check(bar.mouseScrolled(x, y, 0, -12) && !bar.mouseScrolled(x, frame.bodyY, 0, 1), "横向滚动只拦截栏内滚轮");
        RoundedRect.pills.clear(); g.texts.clear(); frame.render(g); bar.extractRenderState(g, -1, -1, 0);
        check(RoundedRect.pills.isEmpty(), "滚出视口的分页柄不会越界");
        check(g.texts.stream().anyMatch(t -> t.value().equals("Tab11")) && g.texts.stream().noneMatch(t -> t.value().equals("Tab0")),
                "选中项未改变时不抢回用户滚动的视口");
        bar.keyPressed(key(77)); check(bar.selected() == 1, "End 只移焦");
        GuiAnimationController.animated = true;
        bar.keyPressed(key(40)); check(bar.selected() == 11, "回车激活尾页");
        bar.extractRenderState(g, -1, -1, 0);
        line = RoundedRect.pills.getLast();
        check(line.x() + line.w() == bar.getRight() && line.w() == 46, "从视口外跳到尾页时首帧即可见完整分页柄");
        screen.font.advance = 9;
        bar.extractRenderState(g, -1, -1, 0);
        line = RoundedRect.pills.getLast();
        check(bar.selected() == 11 && line.w() == 61 && line.x() + line.w() == bar.getRight(),
                "同一字体对象改用宽字形后自动显示完整尾页，分页柄立即对齐");
        screen.font.advance = 6;
        bar.extractRenderState(g, -1, -1, 0);
        line = RoundedRect.pills.getLast();
        check(line.w() == 46 && line.x() == bar.getRight() - 46, "恢复窄字形时收回超出边界的滚动");
        bar.keyPressed(key(79)); bar.keyPressed(key(44)); check(bar.selected() == 0, "右键循环，空格激活");
        bar.keyPressed(key(80)); bar.keyPressed(key(88)); check(bar.selected() == 11, "左键循环，小键盘回车激活");
        bar.keyPressed(key(74)); bar.setFocused(false); bar.setFocused(true); bar.keyPressed(key(40));
        check(bar.selected() == 11 && !bar.keyPressed(key(43)), "失焦放弃未提交焦点并保留 Tab 导航");
        frame.setBusy(Component.literal("Working"));
        check(!bar.active && !bar.mouseClicked(click, false) && !bar.keyPressed(key(74)) && !bar.mouseScrolled(x, y, 0, 1), "配置操作锁定分页栏");
        frame.setBusy(null);
        frame.search.setValue("Item4:6"); frame.render(g);
        check(bar.selected() == 4 && frame.content.children().size() == 1, "跨页搜索跟随命中所属分页");
        g.texts.clear(); frame.content.children().getFirst().extractContent(g, 0, 0, false, 0);
        check(g.texts.stream().anyMatch(t -> t.value().equals("Tab4")), "搜索保留所属分页路径");
        frame.search.setValue("Missing"); frame.render(g);
        RoundedRect.pills.clear(); bar.extractRenderState(g, -1, -1, 0);
        check(bar.selected() == -1 && frame.content.children().isEmpty() && RoundedRect.pills.isEmpty(), "空结果无误选或残留分页柄");
        frame.search.setValue(""); frame.render(g); frame.content.setScrollAmount(115); frame.content.rememberView();
        bar.extractRenderState(g, -1, -1, 0);
        check(bar.selected() == 11 && RoundedRect.pills.getLast().x() == bar.getRight() - 46, "清空搜索后立即恢复分页柄");
        screen.width = 880; chrome.clear();
        var resized = new SettingsFrame(screen, rows, List.of(), chrome::add, "", 0, true, null, view);
        resized.restoreFocus(bar);
        check(tabs(chrome).selected() == 11 && screen.getFocused() == tabs(chrome) && resized.content.scrollAmount() == 115,
                "重排恢复分页、滚动位置和键盘焦点");
        chrome.clear(); new SettingsFrame(screen, List.of(common), List.of(), chrome::add, "", 0, true);
        check(chrome.stream().noneMatch(YzuiTabBar.class::isInstance), "单组页面不留空分页栏");
        var picks = new ArrayList<Integer>();
        var sample = new YzuiTabBar(0, 0, 90, Component.empty(),
                List.of(Component.literal("Wide"), Component.literal("Next")), 0, picks::add);
        var edge = new MouseButtonEvent(45, 6);
        screen.font.advance = 9;
        sample.mouseClicked(edge, false); sample.mouseReleased(edge);
        check(picks.equals(List.of(0)) && sample.mouseScrolled(45, 6, 0, -1), "首次绘制前就按新字宽命中，并允许横向滚动");
        sample.mouseClicked(edge, false);
        screen.font.advance = 6;
        sample.mouseReleased(edge);
        check(picks.equals(List.of(0)) && !sample.mouseScrolled(45, 6, 0, -1), "重排取消旧按压，内容变短后不拦截滚轮");
        sample.mouseClicked(edge, false); sample.mouseReleased(edge);
        check(picks.equals(List.of(0, 1)), "恢复窄字形后同一位置可以选中第二项");
        System.out.println("PASS 公共分页栏与设置列表：" + count + " 项断言");
    }
}
""")
    stub(PACKAGE + ".client.screen.WelcomeGuideChecks", r"""
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

public final class WelcomeGuideChecks {
    private static final String PREFIX = "screen.youzaiworldcore.welcome_guide.";
    private static int count;
    private static void check(boolean ok, String label) { count++; if (!ok) throw new AssertionError(label); }
    private static void click(WelcomeGuideScreen guide, String key) {
        var item = guide.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(widget -> widget.getMessage().getString().equals(PREFIX + key)).findFirst().orElseThrow();
        check(guide.mouseClicked(new MouseButtonEvent(item.getX() + 2, item.getY() + 2), false), "未处理点击：" + key);
        if (item instanceof TransparentButton && !guide.children().contains(item)) check(guide.getFocused() != item, "已移除按钮不保留焦点");
    }
    private static CheckboxButton fontSwitch(WelcomeGuideScreen guide) {
        return guide.children().stream().filter(CheckboxButton.class::isInstance)
                .map(CheckboxButton.class::cast).findFirst().orElseThrow();
    }
    private static GuiGraphicsExtractor draw(WelcomeGuideScreen guide) {
        var g = new GuiGraphicsExtractor();
        var cards = top.csituka.youzaiworldcore.client.render.YzuiTheme.cards;
        cards.clear();
        guide.extractRenderState(g, 0, 0, 0);
        check(cards.isEmpty(), "引导页只使用设置页的全屏遮罩");
        check(g.stack == 0 && Float.isInfinite(g.clipBottom()), "卡片预览的裁剪和矩阵恢复");
        check(g.texts.stream().filter(t -> t.value().equals(PREFIX + "title")).count() == 1, "框架标题始终只画一次");
        return g;
    }
    private static int center(GuiGraphicsExtractor g, String key) {
        var t = g.texts.stream().filter(line -> line.value().equals(PREFIX + key)).findFirst().orElseThrow();
        return t.x() + t.value().length() * 3;
    }
    public static void run() {
        var parent = new Screen();
        GuiAnimationController.animated = true;
        var guide = new WelcomeGuideScreen(parent); guide.init();
        click(guide, "start"); var start = draw(guide);
        check(center(start, "yzui_title") - center(start, "welcome_title") == 600 && center(start, "title") == guide.width / 2,
                "欢迎页向左退出，选择页从右进入，窗口标题静止");
        check(start.windows.equals(java.util.List.of(new GuiGraphicsExtractor.Edge(100, 700, 48))) && !start.inPage,
                "紧凑向导居中，两端留出翻页渐隐范围");
        click(guide, "yzui");
        check(draw(guide).texts.stream().noneMatch(t -> t.value().equals(PREFIX + "welcome_title")), "操作卡片会收束翻页");
        var toggle = fontSwitch(guide);
        check(!toggle.isChecked() && toggle.getMessage().getString().equals("screen.youzaiworldcore.settings.oppo_sans"),
                "字体开关默认遵守本机配置");
        check(guide.mouseClicked(new MouseButtonEvent(toggle.getRight() - 12, toggle.getY() + 12), false), "首次引导可以切换字体");
        draw(guide);
        check(toggle.isChecked() && YzuiTypography.preview && !ClientExternalSettings.isOppoSansEnabled(), "仅预览字体，不写全局配置");
        var slider = guide.children().stream().filter(AbstractSliderButton.class::isInstance).findFirst().orElseThrow();
        click(guide, "back"); var back = draw(guide);
        check(!guide.children().contains(slider) && !guide.children().contains(toggle)
                && center(back, "yzui_title") - center(back, "welcome_title") == 600,
                "离场卡片可见但不再接收输入");
        click(guide, "start");
        check(guide.children().contains(slider), "折返沿用原预览滑块");
        guide.width = 280; guide.rebuildWidgets();
        var previews = guide.children().stream().filter(AbstractSliderButton.class::isInstance)
                .map(AbstractSliderButton.class::cast).toList();
        check(previews.size() == 2 && previews.getFirst().getY() == previews.getLast().getY()
                && previews.getFirst().getRight() < previews.getLast().getX(), "窄窗口仍可并排比较两套预览控件");
        guide.width = 300; guide.height = 240; guide.rebuildWidgets();
        var compact = fontSwitch(guide);
        check(compact.isChecked() && guide.children().stream().filter(AbstractWidget.class::isInstance)
                .map(AbstractWidget.class::cast).allMatch(w -> w == compact || (w instanceof TransparentButton
                        ? w.getY() > compact.getBottom() : w.getBottom() < compact.getY())), "窄窗口重排保留字体选择，卡片和导航不挤占开关");
        check(draw(guide).texts.stream().noneMatch(t -> t.value().equals(PREFIX + "welcome_title")), "重排丢弃旧页并重建窄屏卡片");
        click(guide, "next");
        var complete = draw(guide);
        check(center(complete, "complete_title") - center(complete, "yzui_title") == 348 && ClientExternalSettings.guideSaves == 0,
                "选择界面后直接进入完成页，尚未保存");
        check(complete.windows.equals(java.util.List.of(new GuiGraphicsExtractor.Edge(0, 300, 12))), "窄窗口缩短渐隐，清晰区覆盖整个向导");
        check(complete.texts.stream().anyMatch(t -> t.value().equals(PREFIX + "summary_font " + PREFIX + "enabled")), "完成页列出所选字体状态");
        click(guide, "close");
        check(ClientExternalSettings.guideSaves == 1 && ClientExternalSettings.enabled
                && ClientExternalSettings.isOppoSansEnabled() && guide.minecraft.gui.screen() == parent, "仅点关闭保存两项选择并返回原屏幕");
        GuiAnimationController.animated = false;
        guide = new WelcomeGuideScreen(parent); guide.init(); click(guide, "start");
        var instant = draw(guide);
        check(instant.windows.isEmpty() && center(instant, "yzui_title") == guide.width / 2 && instant.texts.stream().noneMatch(t -> t.value().equals(PREFIX + "welcome_title")),
                "关闭动画时直接显示新内容");
        check(fontSwitch(guide).isChecked(), "重新引导读取已有字体偏好");
        click(guide, "vanilla_ui"); click(guide, "next"); click(guide, "close");
        check(!ClientExternalSettings.enabled && ClientExternalSettings.isOppoSansEnabled() && ClientExternalSettings.guideSaves == 2,
                "选择原版界面不会关闭字体");
        System.out.println("PASS 欢迎导览翻页：" + count + " 项断言");
    }
}
""")
    stub(PACKAGE + ".client.animation.ScrollChecks", r"""
public class ScrollChecks {
    private static void check(boolean value, String label) { if (!value) throw new AssertionError(label); }
    public static void run() {
        GuiAnimationController.animated = true;
        var list = new YzuiScroll();
        var trackpad = new YzuiScroll();
        for (int i = 0; i < 6; i++) trackpad.by(0.5, 8, i * 4_000_000L);
        check(trackpad.position() == 0 && trackpad.sample(8, 20_000_000) > 0
                && trackpad.sample(8, 220_000_000) == 3, "一帧内连续输入仍推进，点击沿用上一帧位置");
        list.by(1, 8, 0);
        double shown = list.sample(8, 40_000_000);
        check(shown > 0 && shown < 1, "行间位置按时间推进");
        int split = 26 - list.pixels(26);
        check(list.rowAt(split - 0.1, 26) == 0 && list.rowAt(split, 26) == 1, "部分可见行按绘制位置命中");
        list.by(1, 8, 40_000_000);
        check(list.position() == shown && list.sample(8, 230_000_000) == 2, "快速同向滚轮累计到目标行");
        list.by(20, 8, 240_000_000);
        double midway = list.sample(8, 260_000_000);
        list.by(-1, 8, 260_000_000);
        check(list.sample(8, 275_000_000) < midway, "反向输入立即折返");
        list.jump(4);
        check(list.sample(8, 500_000_000) == 4 && !list.moving(), "手动定位取消旧目标");
        list.by(200, 60, 510_000_000);
        list.sample(60, 540_000_000);
        check(list.sample(2, 550_000_000) == 2 && !list.moving(), "内容缩短后不越界");
        list.rows(-1, 10);
        GuiAnimationController.animated = false;
        check(list.sample(10) == 3 && !list.moving(), "关闭动画时立即完成");
        list.rows(1, 10);
        check(list.position() == 2, "无动画模式滚轮即时生效");
    }
}
""")
    stub(settings + ".PageMotionChecks", r"""
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.*;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiTabBar;

public class PageMotionChecks {
    private static int count;
    private static void check(boolean ok, String label) { count++; if (!ok) throw new AssertionError(label); }
    private static int x(GuiGraphicsExtractor g, String key) {
        return g.texts.stream().filter(t -> t.value().equals(key)).findFirst().orElseThrow().x();
    }
    public static void main(String[] args) {
        ScrollChecks.run();
        GuiAnimationController.animated = true;
        var book = new RecipeBookReveal();
        int[] closes = {0};
        book.open();
        check(book.blocks(10, 10, 186) && !book.blocks(196, 10, 186), "首帧只拦截尚未显示的知识书");
        check(book.sample(System.nanoTime() + 80_000_000L) && book.blocks(11, 10, 186)
                && !book.blocks(195, 10, 186), "横向展开，右侧先接受点击");
        int panel = book.position(119, 196);
        var canvas = new GuiGraphicsExtractor();
        book.clip(canvas, 10, 10, 186, 166);
        var clip = canvas.clip();
        canvas.disableScissor();
        check(panel > 119 && panel < 196 && clip.right() == panel && clip.left() < panel,
                "主面板按展开进度让位，知识书紧贴运动中的面板");
        check(book.blocks(clip.left() - 1, 10, 186) && !book.blocks(clip.left(), 10, 186)
                && !book.beyondEdge(panel - 1, 196) && book.beyondEdge(panel, 196), "裁剪区与点击范围一致");
        book.close(() -> closes[0]++);
        check(book.closing() && book.blocks(panel - 1, 10, 186) && !book.blocks(panel, 10, 186)
                && closes[0] == 0, "收起立即停用书内输入，主面板保持可点击");
        book.open();
        check(!book.closing() && book.position(119, 196) == panel && !book.blocks(panel - 1, 10, 186),
                "反向展开从上一帧继续");
        check(!book.sample(System.nanoTime() + 500_000_000L) && !book.blocks(11, 10, 186)
                && closes[0] == 0, "收起被打断后不执行旧回调");
        book.close(() -> closes[0]++);
        book.sample(System.nanoTime() + 500_000_000L);
        book.finish();
        check(closes[0] == 1, "收起完成只提交一次");
        GuiAnimationController.animated = false;
        book.open();
        book.close(() -> closes[0]++);
        check(!book.sample(System.nanoTime()) && closes[0] == 2, "关闭动画后开合同步生效");
        GuiAnimationController.animated = true;
        var motion = new YzuiPageMotion<String>();
        motion.start(0, 1, 468, 240, "A", 0);
        check(motion.sample(40_000_000).equals("A"), "旧页在过渡期间保留");
        float near = motion.offset(true, 0), far = motion.offset(true, 224), next = motion.offset(false, 224);
        check(near < far && far < 0 && next > 0 && Math.abs(next - far - 468) < .01, "向左翻页，上方先行，页间距恒定");
        motion.start(1, 0, 468, 240, "B", 40_000_000);
        check(motion.offset(false, 0) == near && motion.offset(false, 224) == far && motion.offset(true, 224) == next,
                "折返首帧两页各高度均保持原位");
        motion.sample(80_000_000);
        check(motion.offset(false, 0) > near && motion.offset(false, 0) <= 0, "中途掉头平稳回到起始页");
        motion.start(0, 2, 468, 240, "A", 80_000_000);
        check(motion.offset(true, 0) == 0 && motion.sample(503_000_000).equals("A") && motion.sample(504_000_000) == null
                && motion.offset(false, 100) == 0, "第三页从当前页重新出发，424 毫秒后释放旧页");

        var rows = new ArrayList<SettingsList.Row>();
        var shared = new Button(Component.literal("Shared"));
        rows.add(SettingsList.Row.widget(shared));
        for (String name : List.of("A", "B")) {
            rows.add(SettingsList.Row.heading(Component.literal(name)));
            for (int i = 0; i < 16; i++) rows.add(SettingsList.Row.text(Component.literal(name + i), Component.empty()));
        }
        var widgets = new ArrayList<AbstractWidget>();
        var frame = new SettingsFrame(new Screen(), rows, List.of(), widgets::add, "", 0, true);
        var tabs = (YzuiTabBar) widgets.stream().filter(YzuiTabBar.class::isInstance).findFirst().orElseThrow();
        var click = new MouseButtonEvent(tabs.getX() + 36, tabs.getY() + 8);
        tabs.mouseClicked(click, false); tabs.mouseReleased(click);
        var list = frame.content;
        var g = new GuiGraphicsExtractor(); list.extractRenderState(g, 0, 0, 0);
        check(x(g,"B0") - x(g,"A0") == list.getRowWidth() + 120 && g.stack == 0 && Float.isInfinite(g.clipBottom()),
                "两个可见列表同步翻页，绘制后恢复剪裁和矩阵");
        check(g.windows.equals(List.of(new GuiGraphicsExtractor.Edge(list.getRowLeft() - 60,
                list.getRowLeft() + list.getRowWidth() + 60, 48))) && !g.inPage,
                "宽屏只扩展内容列两侧的留白，整页共用一个渐隐区");
        check(g.texts.stream().noneMatch(t -> t.value().equals("A15")) && list.children().stream().noneMatch(r -> r.label.getString().equals("A0")),
                "不绘制屏外旧行，旧页不参与导航");
        list.setScrollAmount(30);
        int sharedY = shared.getY();
        list.showSection(rows.get(1));
        int activeY = shared.getY();
        g.texts.clear(); list.extractRenderState(g, -1, -1, 0);
        check(activeY - sharedY == 30 && shared.getY() == activeY && list.scrollAmount() == 0,
                "绘制公共行不改写新页的控件坐标，独立恢复滚动位置");
        frame.search.setValue("A0"); frame.render(g); g.texts.clear(); list.extractRenderState(g, 0, 0, 0);
        check(g.texts.stream().anyMatch(t -> t.value().equals("A")) && g.texts.stream().noneMatch(t -> t.value().equals("B0")),
                "输入搜索立即结束翻页，显示搜索路径");
        tabs.mouseClicked(click, false); tabs.mouseReleased(click);
        g.texts.clear(); list.extractRenderState(g, 0, 0, 0);
        check(frame.search.getValue().isEmpty() && list.scrollAmount() == 30 && x(g,"A") < x(g,"B0"),
                "从搜索切换标签保留离场面包屑和目标页滚动位置");
        GuiAnimationController.animated = false;
        g.windows.clear(); g.texts.clear(); list.extractRenderState(g, 0, 0, 0);
        check(g.windows.size() == 1 && g.windows.getFirst().fade() == 0 && g.fadeTop == 16 && g.fadeBottom == 16
                && !g.inPage && g.texts.stream().noneMatch(t -> t.value().equals("A0")) && shared.getY() == sharedY,
                "中途禁用动效仅绘制和操作目标页");
        list.setScrollAmount(0); list.extractRenderState(g, 0, 0, 0);
        check(g.fadeTop == 0 && g.fadeBottom > 0, "顶部首行保持清晰");
        list.setScrollAmount(list.maxScrollAmount() - 4); list.extractRenderState(g, 0, 0, 0);
        check(g.fadeTop == 16 && g.fadeBottom == 4, "接近底部时渐隐收窄");
        list.setScrollAmount(list.maxScrollAmount()); list.extractRenderState(g, 0, 0, 0);
        check(g.fadeTop > 0 && g.fadeBottom == 0 && !g.inPage, "底部末行完整显示");
        System.out.println("PASS 设置内容翻页：" + count + " 项断言");
        top.csituka.youzaiworldcore.client.screen.WelcomeGuideChecks.run();
    }
}
""")
    stub(settings + ".SettingsChoiceChecks", r"""
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;

public final class SettingsChoiceChecks {
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    private static final class Values<T> implements CycleButton.ValueListSupplier<T> {
        private final List<T> defaults;
        private List<T> selected;
        @SafeVarargs private Values(T... values) { defaults = List.of(values); selected = defaults; }
        public List<T> getDefaultList() { return defaults; }
        public List<T> getSelectedList() { return selected; }
    }
    private static MouseButtonEvent click(AbstractWidget widget) { return new MouseButtonEvent(widget.getX() + 4, widget.getY() + 4); }
    public static void main(String[] args) {
        var booleanValues = new Values<>(true, false);
        List<Boolean> changes = new ArrayList<>();
        var original = new CycleButton<>(Component.literal("Flag"), booleanValues,
                value -> Component.translatable(value ? "options.on" : "options.off"), false, (button, value) -> changes.add(value));
        var flagRow = SettingsList.Row.widget(original);
        check(flagRow.widgets.getFirst() instanceof CheckboxButton, "on/off options use the same toggle class as Core");
        var toggle = (CheckboxButton) flagRow.widgets.getFirst();
        var qualityValues = new Values<>("low", "medium", "ultra");
        List<String> qualityChanges = new ArrayList<>();
        List<CycleButton<String>> callbackSources = new ArrayList<>();
        var quality = new CycleButton<>(Component.literal("Quality"), qualityValues, Component::literal, "low",
                (button, value) -> { callbackSources.add(button); qualityChanges.add(value); });
        var qualityRow = SettingsList.Row.widget(quality);
        check(qualityRow.widgets.getFirst() instanceof DropdownButton, "multiple values use the Core dropdown class");
        var dropdown = (DropdownButton) qualityRow.widgets.getFirst();
        var list = new SettingsList(20, 30, 640, 320);
        list.setRows(List.of(SettingsList.Row.heading(Component.literal("Settings")), flagRow, qualityRow), "");
        check(!toggle.isChecked() && dropdown.getSelectedIndex() == 0, "initial state is copied without applying settings");
        check(changes.isEmpty() && qualityChanges.isEmpty(), "creating controls has no configuration side effects");
        check(toggle.mouseClicked(click(toggle), false) && original.getValue() && toggle.isChecked(), "mouse toggle updates native and displayed values");
        check(changes.equals(List.of(true)) && original.applications == 1, "toggle invokes exactly one native callback");
        original.setValue(false); flagRow.children();
        check(!toggle.isChecked() && changes.size() == 1, "external reset updates the switch without another callback");
        original.active = false; flagRow.children();
        check(!toggle.active && !toggle.mouseClicked(click(toggle), false) && changes.size() == 1, "disabled options cannot be changed");
        original.active = true; original.visible = false; flagRow.children();
        check(!toggle.visible && !toggle.mouseClicked(click(toggle), false), "native visibility is preserved");
        original.visible = true; original.setAlpha(0.6f); original.setTabOrderGroup(3);
        var tooltip = Tooltip.create(Component.literal("state help")); original.setTooltip(tooltip); flagRow.children();
        check(SettingsWidgets.read(toggle, "tooltip", WidgetTooltipHolder.class).get() == tooltip
                && toggle.getAlpha() == 0.6f && toggle.getTabOrderGroup() == 3, "tooltip, alpha and tab order follow the native control");
        toggle.setFocused(true);
        check(toggle.keyPressed(new KeyEvent(44, 0, 0)) && original.getValue() && changes.equals(List.of(true, true)),
                "Space toggles the setting through its real keyboard handler");
        var narration = new NarrationElementOutput(); toggle.updateNarration(narration);
        check(narration.messages.stream().anyMatch(message -> message.contains("Flag") && message.contains("options.on")),
                "toggle narration includes both option name and current state");
        check(qualityRow.mouseClicked(click(dropdown), false) && dropdown.isOpen() && qualityChanges.isEmpty(),
                "opening a dropdown does not cycle or save a value");
        check(list.popupClicked(click(dropdown), false) && !dropdown.isOpen(), "点击同一触发器收起菜单");
        check(qualityRow.mouseClicked(click(dropdown), false) && dropdown.isOpen() && qualityChanges.isEmpty(),
                "保留焦点的下拉框收起后能再次点击展开");
        list.renderPopups(new GuiGraphicsExtractor(), -1, -1, 0);
        int popupX = SettingsWidgets.read(dropdown, "popupLeft", Integer.class);
        int popupY = SettingsWidgets.read(dropdown, "popupTop", Integer.class);
        check(list.popupClicked(new MouseButtonEvent(popupX + 10, popupY + 3 + 23 * 2 + 11), false),
                "popup hit testing reaches an option outside its source row");
        check(quality.getValue().equals("ultra") && dropdown.getSelectedIndex() == 2 && !dropdown.isOpen(),
                "mouse selection applies the chosen value and closes the menu");
        check(qualityChanges.equals(List.of("ultra")) && quality.applications == 1 && callbackSources.getFirst() == quality,
                "direct selection calls the original callback once without passing through intermediate choices");
        check(qualityRow.mouseClicked(click(dropdown), false) && dropdown.isOpen(), "选中后仍能再次点击展开");
        qualityRow.setFocused(null);
        check(!dropdown.isOpen() && !dropdown.isFocused() && qualityChanges.size() == 1, "真正失焦时关闭菜单且不保存");
        dropdown.setFocused(true); dropdown.keyPressed(new KeyEvent(40, 0, 0)); dropdown.keyPressed(new KeyEvent(40, 0, 0));
        check(qualityChanges.size() == 1, "selecting the existing value does not reapply the setting");
        dropdown.keyPressed(new KeyEvent(40, 0, 0)); dropdown.keyPressed(new KeyEvent(82, 0, 0));
        dropdown.keyPressed(new KeyEvent(82, 0, 0)); dropdown.keyPressed(new KeyEvent(40, 0, 0));
        check(quality.getValue().equals("low") && qualityChanges.equals(List.of("ultra", "low")), "keyboard arrows select a target without intermediate writes");
        dropdown.keyPressed(new KeyEvent(40, 0, 0));
        check(list.popupKeyPressed(new KeyEvent(41, 0, 0)) && !dropdown.isOpen() && qualityChanges.size() == 2,
                "Escape closes a menu without changing the setting");
        quality.setValue("custom"); qualityRow.children();
        check(dropdown.getSelectedIndex() == -1 && SettingsWidgets.read(dropdown, "currentValueLabel", String.class).equals("custom"),
                "a current custom value remains visible even when it is not selectable");
        check(qualityChanges.size() == 2, "synchronizing a preset never calls the native change callback");
        dropdown.keyPressed(new KeyEvent(40, 0, 0)); qualityValues.selected = List.of("medium", "ultra"); qualityRow.children();
        check(!dropdown.isOpen() && SettingsWidgets.read(dropdown, "options", List.class).equals(List.of("medium", "ultra")),
                "dynamic allowed values replace the menu and close stale choices");
        qualityValues.selected = qualityValues.defaults; quality.setValue("low"); qualityRow.children();
        dropdown.keyPressed(new KeyEvent(40, 0, 0)); dropdown.keyPressed(new KeyEvent(81, 0, 0));
        qualityValues.selected = List.of("ultra"); dropdown.keyPressed(new KeyEvent(40, 0, 0));
        check(quality.getValue().equals("low") && qualityChanges.size() == 2, "a stale selection is revalidated before applying");
        qualityValues.selected = List.of(); qualityRow.children();
        check(!dropdown.active && !dropdown.keyPressed(new KeyEvent(40, 0, 0)) && !dropdown.isOpen(), "empty choice ranges are disabled");
        qualityValues.selected = qualityValues.defaults; quality.setValue("ultra"); qualityRow.children(); list.filter("quality ultra");
        check(list.children().equals(List.of(qualityRow)), "search still includes a dropdown's current value");
        var mode = new CycleButton<>(Component.literal("Sneak"), booleanValues, value -> Component.literal(value ? "Toggle" : "Hold"),
                false, (button, value) -> {});
        check(SettingsList.Row.widget(mode).widgets.getFirst() instanceof DropdownButton, "Hold/Toggle is a choice rather than an on/off switch");
        var rejected = new CycleButton<>(Component.literal("Restricted"), booleanValues,
                value -> Component.translatable(value ? "options.on" : "options.off"), false, (button, value) -> button.setValue(false));
        var rejectedToggle = (CheckboxButton) SettingsChoiceControl.adapt(rejected);
        rejectedToggle.setRectangle(100, 24, 0, 0); rejectedToggle.mouseClicked(click(rejectedToggle), false);
        check(!rejectedToggle.isChecked() && !rejected.getValue(), "native callback corrections immediately synchronize the switch");
        var ordinary = new Button(Component.literal("Open screen"));
        var core = new CheckboxButton(0, 0, 100, 24, Component.literal("Core"), false, () -> {});
        check(SettingsChoiceControl.adapt(ordinary) == ordinary && SettingsChoiceControl.adapt(core) == core,
                "action buttons and existing Core switches are preserved");
        var replacement = SettingsList.Row.widget(original);
        var frame = new SettingsFrame(new Screen(), List.of(replacement), List.of(), widget -> {}, "", 0, true);
        frame.restoreFocus(toggle);
        check(replacement.getFocused() == replacement.widgets.getFirst(), "rebuilding an adapter restores focus through the native control identity");
        top.csituka.youzaiworldcore.client.render.YzuiControlChecks.run();
        top.csituka.youzaiworldcore.client.screen.HudEditorChecks.run();
        System.out.println("PASS 开关尺寸、滚动条明暗状态与拖动行程、上下展开的下拉框命中、右键菜单动效与输入");
        System.out.println("PASS Actual settings toggles and dropdowns: " + count + " assertions (native callbacks and rendering stubbed)");
    }
}
""")
    # 执行语言页的真实收集、选择与搜索逻辑；原版应用回调使用替身。
    options_source = (OPTIONS / "YzuiOptionsScreen.java").read_text(encoding="utf-8")
    language_methods = []
    for name in ("collectRows", "isTitle", "takeFooter", "addWidgetRow", "buildLanguages", "action"):
        match = re.search(r"    private [^\n]+\b" + name + r"\([^\n]*\) \{[\s\S]*?\n    \}", options_source)
        assert match, f"未找到语言页真实方法：{name}"
        language_methods.append(match.group())
    stub("net.minecraft.client.resources.language.LanguageManager", """
public class LanguageManager {
    public record LanguageInfo(String name) { public net.minecraft.network.chat.Component toComponent() { return net.minecraft.network.chat.Component.literal(name); } }
    public String selected = "en_us";
    public int applications;
    public java.util.Map<String, LanguageInfo> getLanguages() { return java.util.Map.of("en_us", new LanguageInfo("English"), "zh_cn", new LanguageInfo("简体中文")); }
}
""")
    stub(screens + ".options.LanguageSelectScreen", """
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
public class LanguageSelectScreen extends OptionsSubScreen {
    private LanguageSelectionList languageSelectionList;
    public final Button done = new Button(Component.translatable("gui.done")) {
        public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            var manager = net.minecraft.client.Minecraft.getInstance().getLanguageManager();
            manager.selected = languageSelectionList.getSelected().code; manager.applications++;
        }
    };
    public LanguageSelectScreen() { super(new net.minecraft.client.gui.screens.Screen()); }
    public void init(int width, int height) {
        nodes.clear(); languageSelectionList = new LanguageSelectionList();
        nodes.add(new StringWidget(getTitle())); nodes.add(new EditBox(net.minecraft.client.Minecraft.getInstance().font, 0, 0, 200, 20, Component.empty()));
        nodes.add(languageSelectionList); nodes.add(new StringWidget(Component.translatable("options.languageAccuracyWarning")));
        nodes.add(new Button(Component.translatable("options.font"))); nodes.add(done);
    }
    public static class LanguageSelectionList extends AbstractSelectionList<LanguageEntry> {
        public LanguageSelectionList() {
            super(net.minecraft.client.Minecraft.getInstance(), 400, 250, 40, 24);
            for (String code : java.util.List.of("en_us", "zh_cn", "unknown")) addEntry(new LanguageEntry(code), 24);
            setSelected(children().getFirst());
        }
    }
    public static class LanguageEntry extends AbstractSelectionList.Entry<LanguageEntry> {
        private final String code;
        public LanguageEntry(String code) { this.code = code; }
        public void extractContent(GuiGraphicsExtractor g, int x, int y, boolean hovered, float tick) {}
    }
}
""")
    stub(screens + ".options.controls.KeyBindsScreen", "public class KeyBindsScreen extends net.minecraft.client.gui.screens.Screen {}")
    stub(screens + ".telemetry.TelemetryEventWidget", "public class TelemetryEventWidget extends net.minecraft.client.gui.components.AbstractWidget {}")
    stub(settings + ".LanguagePageChecks", """
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.telemetry.*;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
public class LanguagePageChecks {
    private final Minecraft minecraft = Minecraft.getInstance();
    private final Screen source = new LanguageSelectScreen();
    private String pendingLanguageCode;
    private static int count;
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        var page = new LanguagePageChecks(); page.source.init(800, 480);
        var rows = new ArrayList<SettingsList.Row>(); var footer = new ArrayList<AbstractWidget>();
        page.collectRows(rows, footer);
        var nativePage = (LanguageSelectScreen) page.source;
        check(rows.isEmpty(), "font entry, native search and warning are absent");
        check(footer.equals(List.of(nativePage.done)), "native Done callback is retained exactly once");
        nativePage.done.setMessage(Component.translatable("screen.youzaiworldcore.options.language.apply"));
        page.buildLanguages(rows);
        check(rows.size() == 2 && rows.stream().noneMatch(row -> row.heading), "only known languages, without duplicate title or sidebar");
        check(rows.stream().allMatch(row -> row.label.getString().isEmpty() && row.detail.getString().isEmpty()), "codes are not displayed as separate labels");
        var list = new SettingsList(0, 0, 500, 300); list.setRows(rows, "");
        list.filter("ＥＮ＿ＵＳ"); check(list.children().equals(List.of(rows.getFirst())), "Unicode code search is retained");
        list.filter("简体"); check(list.children().equals(List.of(rows.getLast())), "language name search is retained");
        var english = (TransparentButton) rows.getFirst().widgets.getFirst();
        var chinese = (TransparentButton) rows.getLast().widgets.getFirst();
        check(english.style == YzuiTheme.ButtonStyle.FILLED && chinese.style == YzuiTheme.ButtonStyle.TONAL, "initial selection is highlighted once");
        chinese.action.run();
        check(chinese.style == YzuiTheme.ButtonStyle.FILLED && english.style == YzuiTheme.ButtonStyle.TONAL, "selection updates both styles without rebuilding");
        check(page.minecraft.languages.selected.equals("en_us") && page.minecraft.languages.applications == 0, "choosing a language does not apply it prematurely");
        page.source.init(500, 300); rows.clear(); footer.clear(); page.collectRows(rows, footer);
        check(rows.isEmpty() && footer.equals(List.of(nativePage.done)), "relabeled Apply button remains the native footer after rebuilding");
        page.buildLanguages(rows);
        check(((TransparentButton) rows.getLast().widgets.getFirst()).style == YzuiTheme.ButtonStyle.FILLED, "pending choice survives rebuilding with new native entries");
        nativePage.done.onClick(new net.minecraft.client.input.MouseButtonEvent(0, 0), false);
        check(page.minecraft.languages.selected.equals("zh_cn") && page.minecraft.languages.applications == 1, "Done applies the pending native selection exactly once");
        System.out.println("PASS Actual language page: " + count + " assertions (native application stubbed)");
    }
""" + "\n".join(language_methods) + "\n}")

    # 执行真实分类导航和内容构建方法；配置存储、编辑器与绘制使用替身。
    core_source = (CLIENT / "client/screen/YouzaiWorldCoreSettingsScreen.java").read_text(encoding="utf-8")
    core_methods = []
    for name in ("sectionOptions", "buildSectionNavigation", "selectSection", "configureEmbedded",
                 "buildContentWidgets", "buildVisualSection", "buildHudSection", "buildMapSection"):
        match = re.search(r"    (?:private|public) [^\n]+\b" + name + r"\([^\n]*\) \{[\s\S]*?\n    \}", core_source)
        assert match, f"未找到真实分类方法：{name}"
        core_methods.append(match.group())
    stub(PACKAGE + ".client.config.GuiAnimationMode", "public enum GuiAnimationMode { OFF, BASIC, FULL }")
    stub(PACKAGE + ".client.config.DynamicLightsConfig", """
public class DynamicLightsConfig {
    private static boolean enabled;
    public static int saves;
    public static boolean isEnabled() { return enabled; }
    public static void setEnabled(boolean value) { enabled = value; saves++; }
}
""")
    stub(PACKAGE + ".client.screen.widget.TitleScreenTextButton", """
public class TitleScreenTextButton extends TransparentButton {
    public boolean selected;
    public TitleScreenTextButton(int x, int y, int width, int height, net.minecraft.network.chat.Component label, Runnable action) {
        super(x, y, width, height, label, action);
    }
    public void setSelected(boolean value) { selected = value; }
}
""")
    # 在实际设置框架内运行预览子页。文件读取、模型与纹理由 verify_cosmetic_preview.py 单独验证。
    stub("com.mojang.blaze3d.Blaze3D", "public class Blaze3D { public static void openPath(java.nio.file.Path path) {} }")
    stub(PACKAGE + ".config.ModPaths", "public class ModPaths {public static void ensureDir(java.nio.file.Path path) {}}")
    stub("net.minecraft.world.entity.player.PlayerSkin", """
public record PlayerSkin(Object body, Object model) {
    public static PlayerSkin insecure(Object body, Object cape, Object elytra, Object model) { return new PlayerSkin(body,model); }
}
""")
    stub("net.minecraft.client.resources.DefaultPlayerSkin", """
import net.minecraft.world.entity.player.PlayerSkin;
public class DefaultPlayerSkin { public static PlayerSkin get(Object id) {return new PlayerSkin(null,null);} }
""")
    stub(PACKAGE + ".client.cosmetic.CosmeticPreviewTextures", """
import net.minecraft.world.entity.player.PlayerSkin;
public class CosmeticPreviewTextures {
    public enum Status {MISSING,LOADED,INVALID}
    public record FilePreview(String fileName,Status status) {}
    private boolean hasCloak = true;
    public CosmeticPreviewTextures(PlayerSkin initial) {}
    public PlayerSkin skin() {return new PlayerSkin(null,null);}
    public boolean hasCloak() {return hasCloak;}
    public boolean skinConflict() {return false;}
    public FilePreview skinFile() {return new FilePreview("skin.png",Status.LOADED);}
    public FilePreview cloakFile() {return new FilePreview("cloak.png",hasCloak ? Status.LOADED : Status.MISSING);}
    public static java.nio.file.Path directory() {return null;}
    public void reload(PlayerSkin skin) {hasCloak=false;}
    public void close() {}
}
""")
    stub(PACKAGE + ".client.screen.widget.CosmeticPreviewWidget", """
import net.minecraft.world.entity.player.PlayerSkin;
public class CosmeticPreviewWidget extends net.minecraft.client.gui.components.AbstractWidget {
    public CosmeticPreviewWidget(int x,int y,int w,int h,java.util.function.Supplier<PlayerSkin> source){setRectangle(w,h,x,y);}
    public void face(boolean back) {}
}
""")
    stub(PACKAGE + ".client.map.MapTexts", "public class MapTexts { public static net.minecraft.network.chat.Component text(String key, Object... args) { return net.minecraft.network.chat.Component.translatable(\"map.youzaiworldcore.\" + key, args); } }")
    stub(PACKAGE + ".client.screen.map.YzWorldMapScreen", """
public class YzWorldMapScreen extends net.minecraft.client.gui.screens.Screen {
    public final net.minecraft.client.gui.screens.Screen parent;
    public YzWorldMapScreen(net.minecraft.client.gui.screens.Screen parent) { this.parent = parent; }
    public int closeRequests; void closePanel(MapPanel target) { closeRequests++; }
    void showMobRadar() {}
    MapPanel panel;
    void changePanel(MapPanel source, MapPanel target) {
        if (source != panel) throw new AssertionError("过期的地图面板切换");
        source.leave();
        panel = target;
        panel.resume(800, 480);
    }
    public static YzWorldMapScreen withSettings(net.minecraft.client.gui.screens.Screen parent) { return new YzWorldMapScreen(parent); }
}
""")
    stub(settings + ".CoreCategoryChecks", """
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.GuiAnimationMode;
import top.csituka.youzaiworldcore.client.config.DynamicLightsConfig;
import top.csituka.youzaiworldcore.client.chat.ChatHudState;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.*;
import top.csituka.youzaiworldcore.client.screen.widget.*;
import top.csituka.youzaiworldcore.util.DebugLogger;

public final class CoreCategoryChecks extends Screen {
    private static int count;
    private final Screen parentScreen = new Screen();
    private int selectedSection = CoreSettingsSection.APPEARANCE.id();
    private boolean embedded, compactLayout, configOpActive;
    private int embeddedX, embeddedY, embeddedWidth, embeddedHeight;
    private int contentLeft = 160, contentTop = 80, contentWidth = 320, maxContentY;
    private int sidebarX = 12, sidebarY = 80, sectionNavY = 52;
    private static final int SIDEBAR_WIDTH = 120;
    private final List<TitleScreenTextButton> sectionButtons = new ArrayList<>();
    private DropdownButton sectionDropdown, guiAnimationDropdown;
    private CheckboxButton dynamicLightsToggle;
    private UiPreferenceDropdown uiPreferenceDropdown;
    private boolean leftHudEnabled = true;
    private GuiAnimationMode guiAnimationMode = GuiAnimationMode.FULL;
    private static final List<String> GUI_ANIMATION_OPTIONS = List.of("Off", "Basic", "Full");
    private CoreSettingsSection advanced;
    public <T extends AbstractWidget> T addRenderableWidget(T widget) { nodes.add(widget); return widget; }
    private int wrappedTextHeight(Component text, int width) { return 12; }
    private int checkboxHeight(Component text) { return 24; }
    private void calculateLayout() {}
    @Override protected void rebuildWidgets() {
        nodes.clear(); sectionButtons.clear(); sectionDropdown = null; guiAnimationDropdown = null; advanced = null;
        if (!embedded) buildSectionNavigation();
        buildContentWidgets();
    }
    private void buildConfigIoSection(int x, int y) { advanced = CoreSettingsSection.CONFIG_IO; }
    private void buildAboutSection() { advanced = CoreSettingsSection.ABOUT; }
    private void buildDeveloperSection() { advanced = CoreSettingsSection.DEVELOPER; }
""" + "\n".join(core_methods) + """
    private static void check(boolean value, String message) { count++; if (!value) throw new AssertionError(message); }
    private List<AbstractWidget> content() { return nodes.stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
            .filter(widget -> !sectionButtons.contains(widget) && widget != sectionDropdown).toList(); }
    private AbstractWidget control(String key) { return content().stream().filter(widget -> widget.getMessage().getString().equals(key)).findFirst().orElseThrow(); }
    private static <T> T child(Screen screen, Class<T> type) {
        return screen.children().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }
    private static void checkPreview(CosmeticPreviewScreen preview) {
        CosmeticPreviewWidget model = null;
        String prefix = "screen.youzaiworldcore.cosmetic_preview.";
        for (var size : new int[][]{{320,240},{480,360},{854,480},{1920,1080}}) {
            preview.width = size[0]; preview.height = size[1]; preview.clearWidgets(); preview.init();
            var list = child(preview, SettingsList.class);
            var search = child(preview, YzuiSearchBox.class);
            var current = child(preview, CosmeticPreviewWidget.class);
            var reload = preview.children().stream().filter(TransparentButton.class::isInstance).map(TransparentButton.class::cast)
                    .filter(w -> w.getMessage().getString().equals(prefix + "reload")).findFirst().orElseThrow();
            check((model == null || model == current) && current.getY() > search.getBottom() && current.getBottom() < list.getY()
                    && list.getBottom() < reload.getY() && reload.getBottom() <= preview.height,
                    "预览与语言页共用顶部栏和底部操作，重排保留模型，搜索、模型、列表和按钮不重叠");
            check(current.getX() == list.getRowLeft() && current.getWidth() == list.getRowWidth()
                    && reload.getRight() == current.getRight(), "模型、列表与底部操作对齐");
            model = current;
            check(search.getValue().equals(size[0] == 320 ? "" : "cloak"), "调整窗口保留预览搜索词");
            search.setValue("");
            check(list.children().size() == 2 && list.children().getFirst().widgets.size() == 2
                    && list.children().getLast().widgets.size() == 1, "皮肤和披风各自展示文件状态及操作");
            search.setValue("front");
            check(list.children().size() == 1 && list.children().getFirst().label.getString().equals(prefix + "skin"), "从操作名称找到皮肤");
            search.setValue("cloak");
            check(list.children().size() == 1 && list.children().getFirst().label.getString().equals(prefix + "cloak"), "按披风名称筛选");
            if (size[0] == 1920) {
                reload.action.run();
                check(!list.children().getFirst().widgets.getFirst().active && search.getValue().equals("cloak"),
                        "重新读取后保留筛选，披风文件缺失时禁用对应按钮");
                check(preview.keyPressed(new KeyEvent(41,0,0)) && search.getValue().isEmpty() && list.children().size() == 2,
                        "预览页按 Esc 优先清空搜索");
                search.setValue("absent");
                var g = new GuiGraphicsExtractor(); YzuiTheme.cards.clear(); preview.extractRenderState(g,0,0,0);
                check(YzuiTheme.cards.isEmpty() && g.texts.stream().anyMatch(t -> t.value().endsWith("options.empty")
                        && t.y() >= list.getY() && t.y() < list.getBottom()), "预览页不套独立卡片，空结果提示不覆盖模型");
                var back = child(preview, TransparentButton.class);
                check(back.getMessage().getString().equals("gui.back"), "左上角为统一返回操作");
                back.action.run();
                check(preview.minecraft.gui.current == preview.settingsParent(), "返回实际设置父页");
            }
        }
    }
    private void choose(DropdownButton dropdown, int index) {
        dropdown.setFocused(true);
        dropdown.keyPressed(new KeyEvent(40, 0, 0));
        int current = dropdown.getSelectedIndex();
        for (int i = 0; i < Math.abs(index - current); i++) dropdown.keyPressed(new KeyEvent(index < current ? 82 : 81, 0, 0));
        dropdown.keyPressed(new KeyEvent(40, 0, 0));
    }
    public static void main(String[] args) {
        var page = new CoreCategoryChecks();
        var sections = CoreSettingsSection.values();
        ClientExternalSettings.enabled = false;
        page.rebuildWidgets();
        check(page.sectionButtons.size() == 6, "wide Core page has six categories");
        check(page.sectionButtons.getFirst().selected, "appearance is selected initially");
        for (CoreSettingsSection section : sections) {
            var button = page.sectionButtons.get(section.ordinal());
            check(button.getMessage().equals(section.title()), "sidebar name follows shared categories");
            button.action.run();
            check(page.selectedSection == section.id() && page.sectionButtons.get(section.ordinal()).selected,
                    "sidebar selects the stable ID and highlights its position: " + section);
        }
        page.compactLayout = true;
        page.rebuildWidgets();
        check(page.sectionButtons.isEmpty() && page.sectionDropdown.getSelectedIndex() == 5, "narrow page preserves developer selection by navigation index");
        check(page.sectionOptions().equals(Arrays.stream(sections).map(section -> section.title().getString()).toList()),
                "dropdown uses the same translated names and order");
        for (CoreSettingsSection section : sections) {
            page.choose(page.sectionDropdown, section.ordinal());
            check(page.selectedSection == section.id() && page.sectionDropdown.getSelectedIndex() == section.ordinal(),
                    "keyboard dropdown selection maps to stable category ID: " + section);
        }
        page.selectSection(CoreSettingsSection.APPEARANCE);
        check(page.content().size() == 7, "视觉分栏包含外观、预览、偏好与应用按钮、字体、动态光源及动画");
        var theme = (TransparentButton) page.control("screen.youzaiworldcore.appearance.title");
        theme.action.run();
        check(Minecraft.getInstance().gui.current instanceof YzuiOptionsScreen host && host.isCoreOnly()
                && host.origin() == page && host.source instanceof YouzaiWorldCoreSettingsScreen editor && editor.parentScreen() == page,
                "关闭 YZUI 后外观入口仍使用模组分页并保留原父页面");
        ((TransparentButton) page.control("screen.youzaiworldcore.cosmetic_preview.title")).action.run();
        check(Minecraft.getInstance().gui.current instanceof CosmeticPreviewScreen preview && preview.settingsParent() == page,
                "cosmetic preview returns to the standalone Core page");
        checkPreview((CosmeticPreviewScreen) Minecraft.getInstance().gui.current);
        var ui = (UiPreferenceDropdown) page.control("screen.youzaiworldcore.settings.ui_preference");
        var apply = ui.applyButton();
        var font = (CheckboxButton) page.control("screen.youzaiworldcore.settings.oppo_sans");
        font.onClick(null, false);
        check(ClientExternalSettings.isOppoSansEnabled() && !ClientExternalSettings.enabled, "原版 UI 可单独使用 OPPO Sans");
        check(ui.getSelectedIndex() == 2 && !apply.visible && !apply.active, "旧的禁用配置显示为原版 UI");
        page.choose(ui, 1);
        ui.layout(20, 100, 120, 24);
        check(!ClientExternalSettings.enabled && ClientExternalSettings.uiSaves == 0, "仅选择时不修改当前界面");
        check(apply.active && apply.visible && apply.getX() > ui.getX() + ui.getWidth()
                && apply.getX() + apply.getWidth() == 140, "勾选按钮占据下拉框右侧的独立区域");
        page.choose(ui, 2);
        ui.layout(20, 100, 120, 24);
        check(!apply.visible && ui.getWidth() == 120 && ClientExternalSettings.uiSaves == 0, "选回原值撤销未应用的选择");
        page.choose(ui, 1);
        ui.layout(20, 100, 120, 24);
        apply.action.run();
        ui.layout(20, 100, 120, 24);
        check(ClientExternalSettings.enabled && !ClientExternalSettings.usesNewLayout()
                && !apply.active && !apply.visible && ClientExternalSettings.uiSaves == 1, "应用原版布局只启用控件");
        page.choose(ui, 0);
        ui.layout(20, 100, 120, 24);
        apply.action.run();
        check(ClientExternalSettings.usesNewLayout() && ClientExternalSettings.uiSaves == 2
                && ClientExternalSettings.isOppoSansEnabled(), "应用全新布局不会重置字体偏好");
        font.onClick(null, false);
        check(ClientExternalSettings.usesNewLayout() && !ClientExternalSettings.isOppoSansEnabled(), "全新布局可禁用 OPPO Sans");
        page.choose(ui, 2);
        ui.layout(20, 100, 120, 24);
        apply.action.run();
        check(!ClientExternalSettings.enabled && ClientExternalSettings.uiSaves == 3, "应用原版 UI");
        var lights = (CheckboxButton) page.control("screen.youzaiworldcore.settings.toggle_dynamic_lights");
        check(!lights.isChecked() && !DynamicLightsConfig.isEnabled(), "动态光源默认关闭");
        lights.onClick(null, false);
        check(DynamicLightsConfig.isEnabled() && DynamicLightsConfig.saves == 1, "动态光源点击开启并保存一次");
        lights.onClick(null, false);
        check(!DynamicLightsConfig.isEnabled() && DynamicLightsConfig.saves == 2, "动态光源点击关闭并保存一次");
        page.choose(page.guiAnimationDropdown, 0);
        check(page.guiAnimationMode == GuiAnimationMode.OFF && ClientExternalSettings.animationSaves == 1, "animation selection saves once");
        page.selectSection(CoreSettingsSection.HUD);
        check(page.content().size() == 2, "HUD contains its display toggle and editor entry");
        ((CheckboxButton) page.control("screen.youzaiworldcore.settings.toggle_left_hud")).onClick(null, false);
        check(!ClientExternalSettings.hud && ClientExternalSettings.hudSaves == 1, "HUD toggle applies and saves once");
        ((TransparentButton) page.control("screen.youzaiworldcore.settings.yzhud_customize")).action.run();
        check(Minecraft.getInstance().gui.current instanceof YzHudSettingsScreen, "打开 HUD 编辑器");
        Minecraft.getInstance().gui.current.onClose();
        check(Minecraft.getInstance().gui.current == page, "HUD editor returns to its Core category");
        page.selectSection(CoreSettingsSection.MAP);
        check(page.content().size() == 1, "map entry is isolated from appearance and HUD");
        ((TransparentButton) page.content().getFirst()).action.run();
        check(Minecraft.getInstance().gui.current instanceof top.csituka.youzaiworldcore.client.screen.map.YzWorldMapScreen map && map.parent == page,
                "map settings return to their Core category");
        page.compactLayout = false;
        page.rebuildWidgets();
        check(page.sectionButtons.get(2).selected, "returning to wide navigation preserves map selection");
        page.configOpActive = true;
        page.rebuildWidgets();
        check(page.sectionButtons.stream().noneMatch(button -> button.active), "configuration operation disables every sidebar entry");
        page.sectionButtons.getFirst().action.run();
        check(page.selectedSection == CoreSettingsSection.MAP.id(), "busy navigation callback cannot change category");
        page.compactLayout = true;
        page.rebuildWidgets();
        check(!page.sectionDropdown.active, "configuration operation also disables narrow navigation");
        page.configOpActive = false;
        for (CoreSettingsSection section : List.of(CoreSettingsSection.CONFIG_IO, CoreSettingsSection.ABOUT, CoreSettingsSection.DEVELOPER)) {
            page.selectSection(section);
            check(page.advanced == section, "existing advanced category uses its original content: " + section);
        }
        var embedded = new CoreCategoryChecks();
        embedded.configureEmbedded(0, 0, 400, 300, CoreSettingsSection.HUD.id());
        embedded.rebuildWidgets();
        ((TransparentButton) embedded.control("screen.youzaiworldcore.settings.yzhud_customize")).action.run();
        check(Minecraft.getInstance().gui.current instanceof YzHudSettingsScreen, "打开 HUD 编辑器");
        Minecraft.getInstance().gui.current.onClose();
        check(Minecraft.getInstance().gui.current == embedded.parentScreen,
                "embedded HUD editor returns to the unified settings host");
        embedded = new CoreCategoryChecks(); embedded.configureEmbedded(0, 0, 400, 300, CoreSettingsSection.MAP.id()); embedded.rebuildWidgets();
        ((TransparentButton) embedded.content().getFirst()).action.run();
        check(Minecraft.getInstance().gui.current instanceof top.csituka.youzaiworldcore.client.screen.map.YzWorldMapScreen map && map.parent == embedded.parentScreen,
                "embedded map editor returns to the unified settings host");
        var visual = new CoreCategoryChecks(); visual.configureEmbedded(0, 0, 400, 300, CoreSettingsSection.APPEARANCE.id()); visual.rebuildWidgets();
        check(visual.content().size() == 5, "分页已直接显示主题选项，不重复创建外观入口");
        ((TransparentButton) visual.control("screen.youzaiworldcore.cosmetic_preview.title")).action.run();
        check(Minecraft.getInstance().gui.current instanceof CosmeticPreviewScreen preview && preview.settingsParent() == visual.parentScreen,
                "embedded cosmetic preview returns to the unified settings host");
        embedded.configureEmbedded(0, 0, 200, 300, CoreSettingsSection.APPEARANCE.id());
        check(embedded.selectedSection == CoreSettingsSection.MAP.id(), "resizing embedded content preserves the selected category");
        check(CoreSettingsSection.fromId(-1) == CoreSettingsSection.APPEARANCE && CoreSettingsSection.fromId(99) == CoreSettingsSection.APPEARANCE,
                "unknown category IDs fall back to appearance");
        System.out.println("PASS Actual Core category navigation and content: " + count + " assertions (editors and persistence stubbed)");
    }
}
""")
    mixin = (CLIENT / "mixin/client/ImageButtonYzuiMixin.java").read_text(encoding="utf-8")
    assert "youzaiworldcore$getImageButtonHover().sample(" in mixin, "配方书绘制必须通过初始化入口获取动画"
    field = re.search(r"private YzuiHover youzaiworldcore\$imageButtonHover;", mixin).group()
    method = re.search(r"private YzuiHover youzaiworldcore\$getImageButtonHover\(\) \{[\s\S]*?\n    \}", mixin).group()
    sources[(PACKAGE + ".client.config.UiPreference").replace(".", "/") + ".java"] = (CLIENT / "client/config/UiPreference.java").read_text()
    stub(settings + ".HoverInitializationChecks", """
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.util.DebugLogger;
public final class HoverInitializationChecks {
""" + field + "\n" + method + """
    public static void main(String[] args) {
        var first = new HoverInitializationChecks();
        var hover = first.youzaiworldcore$getImageButtonHover();
        if (hover.sample(false) != 0 || hover.sample(true) != 1) throw new AssertionError("first render without constructor-injected state");
        if (first.youzaiworldcore$getImageButtonHover() != hover) throw new AssertionError("animation state must survive frames");
        if (new HoverInitializationChecks().youzaiworldcore$getImageButtonHover() == hover) throw new AssertionError("buttons must not share animation state");
        System.out.println("PASS Recipe-book hover initialization: 3 assertions (actual initializer, rendering stubbed)");
    }
}
""")
    for name in ("YzuiSettingsRouter", "OptionsSettingsButtonPlacer", "SettingsWidgets", "UnifiedSettingsPage", "SettingsList", "SettingsFrame", "SettingsChoiceControl", "SettingsCompatibility", "SettingsViewState", "SettingsDetails", "YzuiMapSettingsScreen", "MapSettingsCategoryPanel", "CosmeticPreviewScreen"):
        relative = (settings + "." + name).replace(".", "/") + ".java"
        sources[relative] = (OPTIONS / (name + ".java")).read_text(encoding="utf-8")
    for name in ("MapPanel", "MapOverlayPanel", "MapPanelAnimation", "MapSettingsPanel", "MapAdvancedSettingsPanel", "MapRadarPanel"):
        relative = (PACKAGE + ".client.screen.map." + name).replace(".", "/") + ".java"
        sources[relative] = (CLIENT / "client/screen/map" / (name + ".java")).read_text(encoding="utf-8")
    stub(PACKAGE + ".client.render.YzuiControlChecks", """
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMenuMotion;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.MailCheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiContextMenu;

/** 由 verify_yzui_settings.py 记录实际控件发出的绘图命令与回调。 */
public final class YzuiControlChecks {
    private YzuiControlChecks() {}

    private static void check(boolean valid, String reason) {
        if (!valid)
            throw new AssertionError(reason);
    }

    private static final class WaveCanvas extends GuiGraphicsExtractor implements RoundedRect.Canvas {
        RoundedRect.Texture texture;
        public void youzaiworldcore$shape(float x,float y,float w,float h,float tl,float tr,float bl,float br,
                float stroke,float rotation,int ink,RoundedRect.Texture texture) {
            check(x == 64 && y == 30 && w == 96 && h == 20 && tl == 8 && tr == 8 && bl == 2 && br == 2,
                    "涟漪受原控件上下圆角约束");
            this.texture = texture;
        }
    }

    private static void inputs() {
        for (int width : new int[]{20,40,100,188}) {
            int start = YzuiSearchField.leading(width, 20), right = width - YzuiSearchField.trailing(width, 20);
            check(start < right && !YzuiSearchField.overClear(0,0,width,20,right-.5,10), "窄搜索框保留文字空间");
            check(YzuiSearchField.overClear(0,0,width,20,right,10) && !YzuiSearchField.overClear(0,0,width,20,width,10),
                    "清除命中限于尾部操作槽");
        }
        var g = new WaveCanvas(); Object key = new Object();
        RoundedRect.panels.clear();
        YzuiSearchField.draw(g,0,0,86,20,5,0,true,true,1,false,false);
        check(RoundedRect.panels.size() == 2 && RoundedRect.panels.getLast().stroke() == 1
                && RoundedRect.panels.stream().allMatch(p -> p.top() == 5 && p.bottom() == 5),
                "创造物品栏的搜索底色和焦点描边沿用顶栏圆角");
        RoundedRect.panels.clear();
        YzuiSearchField.surface(g,0,0,86,20,0,false,true,1);
        check(RoundedRect.panels.getFirst().top() == 10, "独立搜索框保留胶囊轮廓");
        RoundedRect.panels.clear();
        YzuiRipple.center(key); YzuiRipple.draw(g,key,16,20,96,20,8,2,0,1);
        check(g.texture==null, "关闭动画时不生成涟漪");
        top.csituka.youzaiworldcore.client.animation.GuiAnimationController.animated = true;
        var toggle = new CheckboxButton(16,20,96,20,Component.empty(),false,null);
        var mail = new MailCheckboxButton(16,20,96,Component.empty(),false,null);
        for (var button : List.of(toggle, mail)) {
            button.onClick(new MouseButtonEvent(20,25), true);
            YzuiRipple.draw(g,button,16,20,96,20,8,2,0,1);
            check(g.texture==null && (button == toggle ? toggle.isChecked() : mail.isChecked()),
                    "鼠标打开开关时不产生涟漪");
            button.setFocused(true);
            check(button.keyPressed(new KeyEvent(InputConstants.KEY_SPACE,0,0)), "空格键切换开关");
            YzuiRipple.draw(g,button,16,20,96,20,8,2,0,1);
            check(g.texture==null && !toggle.isChecked() && !mail.isChecked(), "键盘关闭开关时不产生涟漪");
        }
        YzuiRipple.center(key); YzuiRipple.draw(g,key,16,20,96,20,8,2,0,1);
        check(g.texture!=null && g.texture.u()==.5f && g.texture.v()==.5f, "键盘触发从中心扩散");
        YzuiRipple.press(key,6,4,96,20); YzuiRipple.draw(g,key,16,20,96,20,8,2,0,1);
        check(g.texture.u()>.5f && g.texture.v()>.5f, "左上点击的中心采样向右下偏移");
        top.csituka.youzaiworldcore.client.animation.GuiAnimationController.animated = false;
        g.texture=null; YzuiRipple.draw(g,key,16,20,96,20,8,2,0,1);
        check(g.texture==null, "切换低特效后立即停止绘制");
    }

    private static void contextMenus() {
        var hidden = YzuiMenuMotion.HIDDEN;
        var early = hidden.sample(true, true, 60_000_000L);
        var peak = hidden.sample(true, true, 138_000_000L);
        check(early.scale() > 0.6f && early.scale() < 0.7f && early.opacity() > 0.85f && early.ink() == 0,
                "命令菜单从锚点弹开，文字延后 69 毫秒");
        check(peak.scale() > 1.09f && peak.scale() < 1.10f && peak.opacity() == 1 && peak.ink() > 0.9f
                && peak.ink() < 1 && hidden.sample(true, true, 348_000_000L) == YzuiMenuMotion.SHOWN,
                "底板先完成淡入，空间弹簧独立回弹并收束");
        var exit = peak.sample(false, true, 40_000_000L);
        check(peak.sample(false, true, 0) == peak && exit.scale() < 1 && exit.opacity() < 1 && exit.ink() < peak.ink()
                && exit.sample(true, true, 0) == exit && exit.sample(true, true, 20_000_000L).ink() > exit.ink()
                && peak.sample(false, true, 138_000_000L) == hidden, "关闭和反向重开均衔接可见帧");
        check(exit.sample(false, false, 0) == hidden && early.sample(true, false, 0) == YzuiMenuMotion.SHOWN,
                "禁用动效立即到位");

        var events = new java.util.ArrayList<Integer>();
        var menu = new YzuiContextMenu(() -> events.add(-1));
        var items = IntStream.range(0, 10).mapToObj(i -> new YzuiContextMenu.Item(Component.literal("操作" + i),
                MdiIcon.PIN, () -> events.add(i), i != 1, i == 9)).toList();
        var g = new GuiGraphicsExtractor();
        menu.open(160, 60, 320, 240, items.subList(0, 1));
        check(menu.getWidth() == 80 && menu.getHeight() == 28 && menu.getX() == 120 && menu.getY() == 64,
                "单行菜单居中，面板留白与锚点间距分别为 4");
        RoundedRect.panels.clear();
        menu.extractRenderState(g, 145, 75, 0);
        var hover = RoundedRect.panels.getLast();
        check(g.stack == 0 && Float.isInfinite(g.clipBottom()) && g.glyphs.size() == 1 && g.texts.getFirst().x() == 146
                && hover.x() == 4 && hover.y() == 4 && hover.w() == 72 && hover.h() == 20 && hover.top() == 4
                && (hover.color() >>> 24) == 20, "图标、左对齐文字、圆角悬停层和裁切范围");
        check(menu.mouseClicked(new MouseButtonEvent(120, 64), false)
                && menu.mouseClicked(new MouseButtonEvent(145, 75, InputConstants.MOUSE_BUTTON_RIGHT), false)
                && !menu.mouseClicked(new MouseButtonEvent(0, 0), false) && events.isEmpty(), "留白、右键和点外不执行命令");
        menu.mouseClicked(new MouseButtonEvent(145, 75), false);
        check(events.equals(List.of(-1, 0)) && !menu.visible && !menu.isOpen(), "关闭动画时先撤销输入再执行一次");

        menu.open(319, 239, 320, 240, items);
        check(menu.getRight() == 314 && menu.getBottom() == 234 && menu.getHeight() == 144, "右下角向上展开且四边保留安全边距");
        int x = menu.getX() + 10, y = menu.getY() + 4;
        menu.mouseClicked(new MouseButtonEvent(x, y + 20), false);
        menu.mouseClicked(new MouseButtonEvent(x, y + 23), false);
        check(menu.isOpen() && events.size() == 2, "行间距与禁用项均不响应");
        menu.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0));
        check(menu.getMessage().getString().equals("操作2"), "键盘跳过禁用项");
        menu.keyPressed(new KeyEvent(InputConstants.KEY_HOME, 0, 0));
        menu.keyPressed(new KeyEvent(InputConstants.KEY_UP, 0, 0));
        check(menu.getMessage().getString().equals("操作9"), "首尾循环");
        menu.extractRenderState(g, 319, 239, 0);
        check(g.texts.getLast().value().equals("操作9"), "长菜单滚至键盘光标并绘制最后一行");
        menu.keyPressed(new KeyEvent(InputConstants.KEY_SPACE, 0, 0));
        check(events.equals(List.of(-1, 0, -1, 9)), "空格执行焦点命令");

        menu.open(1, 1, 320, 240, items);
        check(menu.getX() == 6 && !menu.mouseScrolled(100, 200, 0, -1)
                && menu.mouseScrolled(10, 12, 0, -2), "滚轮只归菜单可见范围");
        menu.mouseClicked(new MouseButtonEvent(14, 14), false);
        check(events.getLast() == 2, "滚动和点击使用同一偏移");
        menu.open(100, 100, 320, 240, items);
        menu.mouseClicked(new MouseButtonEvent(menu.getRight() - 2, menu.getY() + 8), false);
        var drag = new MouseButtonEvent(0, 300);
        menu.mouseDragged(drag, 0, 200);
        menu.mouseReleased(drag);
        menu.mouseClicked(new MouseButtonEvent(100, menu.getBottom() - 8), false);
        check(events.getLast() == 9, "滚动条支持拖出菜单并定位末行");

        menu.open(40, 40, 320, 240, items);
        GuiAnimationController.animated = true;
        menu.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0));
        check(!menu.isOpen() && menu.visible && !menu.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0))
                && !menu.mouseClicked(new MouseButtonEvent(40, 60), false), "正在离开的菜单立即停止接收输入");
        menu.open(120, 120, 320, 240, items.subList(2, 3));
        GuiAnimationController.animated = false;
        menu.extractRenderState(g, 120, 120, 0);
        check(menu.isOpen() && menu.getMessage().getString().equals("操作2") && menu.getX() == 80,
                "换位置右键替换旧指令和旧锚点，再关闭动效立即到位");
        menu.keyPressed(new KeyEvent(InputConstants.KEY_TAB, 0, 0));
        check(!menu.visible && !menu.covers(120, 132) && g.stack == 0, "Tab 关闭且不遗留命中区或变换");
    }

    /** 记录涟漪映射后关闭动画，比较控件最终尺寸与透明度。 */
    public static void run() {
        inputs();
        contextMenus();
        var g = new GuiGraphicsExtractor();
        for (int state = 0; state < 3; state++) {
            Minecraft.getInstance().pressed = state == 2;
            RoundedRect.pills.clear();
            g.glyphs.clear();
            YzuiControls.toggle(g, 13, 8, 26, 16, state == 0 ? 0 : 1, state == 2, false, 1);
            var track = RoundedRect.pills.getFirst();
            var knob = RoundedRect.pills.getLast();
            check(state == 0 ? g.glyphs.isEmpty() : g.glyphs.equals(java.util.List.of(
                    top.csituka.youzaiworldcore.client.render.MdiFont.codepoint("check-bold"))), "开启与按下共用粗勾，关闭无图标");
            check(track.w() == 26 && track.h() == 16, "开关 52 × 32");
            check(knob.x() + knob.w() / 2 == (state == 0 ? 8 : 18), "滑块行程");
            check(knob.w() == (state == 0 ? 8 : state == 1 ? 12 : 14), "关闭、开启与按压直径");
        }
        Minecraft.getInstance().pressed = false;
        for (var size : YzuiScrollbar.Size.values()) {
            var bar = new YzuiScrollbar(size);
            for (int height : new int[] {8, 15, 26, 80, 200}) {
                var first = bar.geometry(5, height, 7, 600, -100);
                var last = bar.geometry(5, height, 7, 600, 999);
                check(first.start() == first.top() && first.handle() > 0, "首行及短视口");
                check(last.top() + last.handle() == last.start() + last.length(), "末行对齐");
                check(first.travel() > 0 && first.handle() == Math.min(size.minimum, first.length() * 0.75f),
                        "最小手柄和拖动空间");
                check(first.fractionAt(0, 0) == 0 && first.fractionAt(999, 0) == 1, "拖动边界");
                double grab = first.handle() / 2;
                check(Math.abs(first.fractionAt(first.top() + grab + first.travel() * 0.6, grab) - 0.6) < 1e-5,
                        "手柄绘制和拖动共用行程");
            }
            check(!bar.beginDrag(50, 30, 100, 0, 120, 5, 5, 0), "短列表不捕获拖动");
            check(bar.beginDrag(100, 10, 100, 0, 120, 5, 50, 0), "按下手柄");
            check(bar.dragging() && bar.draggedTo(10) == 0 && bar.draggedTo(125) == 1, "按下不跳动且可拖至末尾");
            check(bar.release() && !bar.dragging() && !bar.release(), "松开时仅消费一次");
            check(bar.visibility(0, false, 0) == 1 && bar.visibility(0, false, 900_000_000L) == 1, "首次滚动前保持可见");
            check(bar.visibility(1, false, 1_000_000_000L) == 1
                    && bar.visibility(1, false, 1_649_000_000L) == 1
                    && bar.visibility(1, false, 1_651_000_000L) == 0
                    && bar.visibility(1, true, 2_000_000_000L) == 1, "离开后延时隐藏，移回恢复");
            for (int theme = 0; theme <= 1; theme++) {
                YzuiTheme.dark = theme == 1;
                float[] opacity = YzuiTheme.dark ? new float[]{.28f, .44f, .56f, .74f} : new float[]{.26f, .42f, .52f, .68f};
                var geo = bar.geometry(0, 150, 10, 50, 0);
                for (int i = 0; i < 4; i++) {
                    RoundedRect.pills.clear();
                    bar.draw(g, 0, 100, 0, 150, geo, i == 0 ? 10 : 100, i < 2 ? 80 : 10, 6, i == 3, 1);
                    check(RoundedRect.pills.size() == (i == 0 ? 1 : 2), "静止时轨道透明");
                    var handle = RoundedRect.pills.getLast();
                    check(handle.w() == (i == 0 ? size.idleWidth : size.wideWidth), "悬停加宽");
                    check((handle.color() >>> 24) == Math.round(opacity[i] * 255), "主题与交互透明度");
                    if (i > 0) {
                        float alpha = (i == 3 ? .10f : .06f) + theme * .02f;
                        check((RoundedRect.pills.getFirst().color() >>> 24) == Math.round(alpha * 255), "轨道状态层");
                    }
                }
            }
        }
        YzuiTheme.dark = false;
        var motion = new top.csituka.youzaiworldcore.client.animation.YzuiOptionListMotion();
        motion.sample(true, true, 160, 0);
        check(motion.extent(160) > 0 && motion.extent(160) < 40 && motion.rowOffset(true) > 0
                && motion.rowOffset(false) < 0, "首帧仅露出锚点附近的一段，行跟随展开方向移动");
        motion.sample(true, true, 160, 50_000_000L);
        float middle = motion.extent(160);
        motion.sample(false, true, 160, 50_000_000L);
        check(motion.extent(160) == middle, "中途收起从当前帧开始");
        motion.sample(false, true, 160, 110_000_000L);
        float closing = motion.extent(160);
        motion.sample(true, true, 160, 110_000_000L);
        check(closing < middle && motion.extent(160) == closing, "快速重开连续衔接");
        for (int ms = 111; ms <= 470; ms++) {
            motion.sample(true, true, 160, ms * 1_000_000L);
            check(motion.extent(160) <= 164 && motion.ink() >= 0 && motion.ink() <= 1, "波峰不超界");
        }
        check(motion.extent(160) == 160 && motion.ink() == 1 && motion.turn() == 1, "展开到位");
        motion.sample(false, true, 160, 500_000_000L);
        motion.sample(false, true, 160, 712_000_000L);
        check(motion.extent(160) == 0 && motion.ink() == 0, "收起无残影");
        for (boolean up : List.of(false, true)) {
            int[] selected = {-1};
            int y = up ? 190 : 30;
            var dropdown = new DropdownButton(10, y, 140, 90, 20, Component.literal("范围"),
                    IntStream.range(0, 30).mapToObj(Integer::toString).toList(), 0, false, i -> selected[0] = i, null);
            dropdown.setFocused(true);
            dropdown.keyPressed(new KeyEvent(40, 0, 0));
            dropdown.render(g, -1, -1, 0);
            dropdown.renderPopup(g, -1, -1, 0, 10, 210, 10);
            check(g.stack == 0 && dropdown.isOpen(), "标签缩放与弹窗变换平衡");
            int edge = up ? y - 1 : y + 20;
            check(dropdown.isMouseOver(10, edge) && dropdown.isMouseOver(149, edge)
                    && !dropdown.isMouseOver(150, edge), "上下展开与触发器等宽无间距");
            int firstY = up ? y - (7 * 21 - 1 + 6) : y + 20;
            dropdown.mouseClicked(new MouseButtonEvent(20, firstY + 23), false);
            check(dropdown.isOpen() && selected[0] == -1, "行间距不能误选");
            dropdown.mouseScrolled(20, firstY + 10, 0, -1);
            dropdown.renderPopup(g, -1, -1, 0, 10, 210, 10);
            dropdown.mouseClicked(new MouseButtonEvent(20, firstY + 10), false);
            check(!dropdown.isOpen() && selected[0] == 1, "滚动后命中正确选项");
        }
    }
}
""")
    for name in ("YzuiMotion", "YzuiHover", "RecipeBookReveal", "YzuiSpring", "YzuiMenuMotion", "YzuiOptionListMotion", "YzuiPageMotion", "YzuiScroll"):
        relative = (PACKAGE + ".client.animation." + name).replace(".", "/") + ".java"
        sources[relative] = (CLIENT / "client/animation" / (name + ".java")).read_text(encoding="utf-8")
    for name in ("MdiFont", "MdiIcon", "YzuiControls", "YzuiScrollbar", "YzuiPalette", "YzuiSlider", "YzuiListRow", "YzuiPageWindow", "YzuiSearchField", "YzuiRipple", "YzuiDialog"):
        relative = (PACKAGE + ".client.render." + name).replace(".", "/") + ".java"
        sources[relative] = (CLIENT / "client/render" / (name + ".java")).read_text(encoding="utf-8")
    for name in ("CheckboxButton", "MailCheckboxButton", "DropdownButton", "UiPreferenceDropdown", "YzuiContextMenu", "YzuiStyleOverride", "YzuiTabBar", "YzuiSearchBox", "YzuiScrollButton"):
        relative = (PACKAGE + ".client.screen.widget." + name).replace(".", "/") + ".java"
        sources[relative] = (CLIENT / "client/screen/widget" / (name + ".java")).read_text(encoding="utf-8")
    for name in ("CoreSettingsSection", "WelcomeGuideScreen", "YzuiSettingsPage"):
        relative = (PACKAGE + ".client.screen." + name).replace(".", "/") + ".java"
        sources[relative] = (CLIENT / "client/screen" / (name + ".java")).read_text(encoding="utf-8")
    suffix = ".exe" if sys.platform == "win32" else ""
    javac, java = java_home / ("bin/javac" + suffix), java_home / ("bin/java" + suffix)
    assert javac.is_file() and java.is_file(), "需要 JDK 25"
    with tempfile.TemporaryDirectory(prefix="yzui_settings_checks_") as directory:
        work = Path(directory).resolve()
        assert work.parent == Path(tempfile.gettempdir()).resolve() and work.name.startswith("yzui_settings_checks_")
        files = []
        for relative, source in sources.items():
            path = work / relative
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source, encoding="utf-8")
            files.append(str(path))
        compile_args = work / "sources.args"
        compile_args.write_text("\n".join('"' + path.replace("\\", "/") + '"' for path in files), encoding="utf-8")
        result = subprocess.run([str(javac), "-encoding", "UTF-8", "--release", "25", "-d", str(work / "classes"),
                                 "@" + str(compile_args), str(Path(__file__).resolve().parents[1] / "src/main/java/top/csituka/youzaiworldcore/util/LogValues.java")], capture_output=True)
        assert result.returncode == 0, result.stderr.decode("utf-8", errors="replace")
        for check in ("SettingsRouterChecks", "SettingsStatsChecks", "SettingsAdvancementChecks", "UnifiedSettingsChecks", "SettingsNavigationChecks", "PageMotionChecks", "SettingsChoiceChecks", "SettingsStaticTextChecks", "SettingsRowLayoutChecks", "LanguagePageChecks", "CoreCategoryChecks", "HoverInitializationChecks", "SettingsModEntryChecks", "SettingsLinkDialogChecks", "SettingsUsabilityChecks", "SettingsMapPanelChecks"):
            result = subprocess.run([str(java), "-cp", os.pathsep.join(map(str,[work / "classes",ROOT / "src/client/resources"])), settings + "." + check], capture_output=True)
            assert result.returncode == 0, result.stderr.decode("utf-8", errors="replace")
            print(result.stdout.decode("utf-8").strip())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path, default=Path("C:/Program Files/Java/25"))
    parser.add_argument("--minecraft-jar", type=Path, default=ROOT / f"minecraft_jar/{MINECRAFT_VERSION}/{MINECRAFT_VERSION}.jar")
    parser.add_argument("--mods-dir", type=Path)
    args = parser.parse_args()
    if Path.cwd().resolve() != ROOT:
        raise SystemExit("工作目录不符：请从 YouzaiWorldCore 目录执行")
    check_resources()
    check_core_entry_mixin()
    check_vanilla(args.minecraft_jar)
    if args.mods_dir:
        check_mods(args.mods_dir)
    check_java(args.java_home)


if __name__ == "__main__":
    main()
