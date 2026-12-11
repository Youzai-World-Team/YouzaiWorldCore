"""从实际 Minecraft/模组 JAR 编写首批指引数据，保留可核验的进度、配方与物品来源。"""
import argparse
import json
from pathlib import Path
import re
from urllib.parse import quote
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
NS = "youzaiworldcore"

ROUTES = {
    "vanilla": ("生存主线与原版拓展", 0, []),
    "sophisticatedbackpacks": ("精妙背包：携带与自动整理", 15, ["sophisticatedbackpacks"]),
    "farmersdelight": ("农夫乐事：从田地到餐桌", 20, ["farmersdelight"]),
    "kaleidoscope_cookery": ("森罗物语：农耕与中式烹饪", 30, ["kaleidoscope_cookery"]),
    "culturaldelights": ("文化乐事：拓展作物与料理", 35, ["culturaldelights", "farmersdelight"]),
    "rusticdelight": ("乡野乐事：新的田园生活", 36, ["rusticdelight", "farmersdelight"]),
    "displaydelight": ("陈列乐事：把餐食摆上桌", 37, ["displaydelight", "farmersdelight"]),
    "kaleidoscope_compat": ("森罗联动：两种厨房的交汇", 38, ["kaleidoscope_compat", "kaleidoscope_cookery", "farmersdelight"]),
    "croptopiadelight": ("作物乐事：联动食材", 39, ["croptopiadelight", "croptopia", "farmersdelight"]),
    "alloyed": ("合金拓展：熔炉与金属工艺", 45, ["alloyed"]),
    "kaleidoscope_nether": ("森罗下界：探索与新食材", 65, ["kaleidoscope_nether", "kaleidoscope_cookery"]),
    "mynethersdelight": ("下界乐事：在烈焰中烹饪", 66, ["mynethersdelight", "farmersdelight"]),
    "kaleidoscope_end": ("森罗末地：远方的新发现", 85, ["kaleidoscope_end", "kaleidoscope_cookery"]),
    "create": ("机械动力：工厂、物流与列车", 100, ["create"]),
    "twilightforest": ("暮色森林：地图与首领之路", 120, ["twilightforest"]),
}
MACAW = {
    "mcwfurnitures": ("家具与收纳", ["oak_table", "oak_chair", "oak_kitchen_cabinet", "oak_bookshelf"]),
    "mcwbridges": ("桥梁与跨越", ["oak_log_bridge_middle", "oak_rail_bridge", "oak_rope_bridge"]),
    "mcwdoors": ("门与入口", ["oak_barn_door", "oak_japanese_door", "oak_modern_door"]),
    "mcwfences": ("围栏与庭院", ["oak_picket_fence", "oak_stockade_fence", "oak_horse_fence"]),
    "mcwlights": ("照明与氛围", ["iron_ceiling_light", "iron_wall_lantern", "white_lamp"]),
    "mcwroofs": ("屋顶与造型", ["oak_roof", "oak_top_roof", "oak_attic_roof", "roofing_hammer"]),
    "mcwstairs": ("楼梯与阳台", ["oak_balcony", "oak_bulk_stairs", "oak_loft_stairs"]),
    "mcwtrpdoors": ("活板门与装饰", ["oak_barn_trapdoor", "oak_cottage_trapdoor", "oak_classic_trapdoor"]),
    "mcwwindows": ("窗户与采光", ["oak_window", "oak_four_window", "oak_window2"]),
    "mcwpaths": ("道路与铺装", ["oak_planks_path", "cobblestone_path", "stone_path"]),
    "mcwholidays": ("节日与布景", ["carved_pumpkin", "christmas_tree", "present"]),
    "mcwpaintings": ("绘画与墙面", []),
    "mcwbetters": ("跨模组木材装饰", []),
}

VANILLA_TITLES = {
    "story/root": "合成工作台", "story/mine_stone": "收集圆石", "story/upgrade_tools": "制作石制工具",
    "story/smelt_iron": "冶炼铁锭", "story/obtain_armor": "准备铁制防具", "story/lava_bucket": "使用岩浆桶",
    "story/iron_tools": "制作铁镐", "story/deflect_arrow": "学会使用盾牌", "story/form_obsidian": "获得黑曜石",
    "story/mine_diamond": "寻找钻石", "story/enter_the_nether": "点燃并进入下界门", "story/shiny_gear": "升级钻石装备",
    "story/enchant_item": "学习附魔", "story/follow_ender_eye": "制作末影之眼并寻找要塞", "story/enter_the_end": "抵达末地",
    "story/cure_zombie_villager": "治愈僵尸村民", "nether/root": "认识下界", "end/root": "探索末地",
    "end/kill_dragon": "挑战末影龙", "end/elytra": "取得并使用鞘翅", "nether/find_fortress": "探索下界要塞",
    "nether/obtain_blaze_rod": "收集烈焰棒", "nether/brew_potion": "学习酿造药水", "nether/create_beacon": "搭建信标",
    "husbandry/root": "认识食物与农耕", "husbandry/plant_seed": "种植第一片农田", "husbandry/breed_an_animal": "繁殖动物",
    "adventure/root": "探索与自我保护",
}
VANILLA_HELP = {
    "story/root": "把原木转换成木板，再用四块木板制作工作台。放下工作台后，点击配方入口学习三乘三的合成布局。",
    "story/mine_stone": "先制作木镐，用镐采集石头获得圆石。工具种类决定能否正确获取方块掉落物。",
    "story/upgrade_tools": "用圆石和木棍制作石制工具。优先准备石镐，再按采矿、伐木和挖土需求补充工具。",
    "story/smelt_iron": "寻找铁矿，用石镐或更好的镐开采，再在熔炉中熔炼粗铁。注意准备照明、燃料和返程路线。",
    "story/obtain_armor": "用铁锭制作并穿戴防具。进入深洞、下界或新的模组维度之前，补齐食物、盾牌和备用工具。",
    "story/lava_bucket": "用铁锭制作桶，收集岩浆源。岩浆可以供熔炼，也可与水配合形成黑曜石；操作前留出安全退路。",
    "story/iron_tools": "铁镐能开采更多矿物。准备备用工具和足够火把，沿洞穴逐步探索，留意岩浆与高处落差。",
    "story/deflect_arrow": "装备盾牌，在攻击到来之前举盾。面对远程敌人时利用墙壁和转角，避免同时暴露在多个方向。",
    "story/form_obsidian": "让水接触岩浆源形成黑曜石。用合适的镐获取方块，也可以利用桶直接浇筑门框。",
    "story/mine_diamond": "在深层探索钻石矿，使用铁镐或更好的镐开采。挖掘前检查周围岩浆，获取后及时存放重要资源。",
    "story/enter_the_nether": "按自己的资源选择门框浇筑、遗迹修复或直接摆放黑曜石。点燃门框后进入下界，记下入口位置并保护传送门。",
    "story/enchant_item": "准备附魔台、青金石和等级，按需要增加书架。先阅读附魔效果，再为常用工具和防具选择升级。",
    "story/follow_ender_eye": "末影珍珠和烈焰粉汇合后可以合成末影之眼。投掷观察方向，分段前进并回收掉落的眼，准备足够材料补齐末地门。",
    "story/enter_the_end": "出发前准备食物、弓箭、方块和防具。进入末地后先建立安全落脚点，再观察黑曜石柱和末影龙的行动。",
    "end/kill_dragon": "先处理末影水晶，再选择合适时机攻击末影龙。注意爆炸、龙息和落差，保留安全移动路线。",
    "end/elytra": "探索末地城与末地船，注意潜影贝和虚空。使用鞘翅前准备烟花火箭，先在安全区域练习起飞和着陆。",
    "nether/find_fortress": "从入口分段探索，留下明显路标。准备盾牌和食物，寻找烈焰人以及下界疣，并记录返回传送门的路线。",
    "nether/obtain_blaze_rod": "在下界要塞寻找烈焰人，利用掩体减少火焰伤害。烈焰棒可以转换成烈焰粉，用于酿造和末影之眼。",
    "nether/brew_potion": "把酿造台、烈焰粉、水瓶和所需材料准备齐全。先查看配方，再按基础药水、效果材料和修饰材料的顺序操作。",
    "nether/create_beacon": "取得下界之星并制作信标，按原版规则搭建矿物底座并保持光柱通畅。选择符合当前活动的效果。",
    "husbandry/plant_seed": "在水源附近耕地并播种，保证光照和生长空间。收获后留出种子，逐渐扩大稳定的食物来源。",
    "husbandry/breed_an_animal": "为动物准备合适食物和围栏。留意不同动物需要的食物，繁殖后保留一部分成年动物维持生产。",
}
CREATE_HELP = {
    "andesite_alloy": "先从安山合金开始，再制作传动杆、齿轮和基础机壳。配方入口会展示当前整合环境的实际材料。",
    "andesite_casing": "对去皮原木使用安山合金制作机壳。基础机壳是许多机械的外壳，按用途逐步建设生产线。",
    "water_wheel": "让水流推动水车，再沿转轴连接传动杆。检查旋转方向，先给一台基础机械提供稳定动力。",
    "windmill": "使用风车轴承和合适的帆面组装风车。把旋转结构与固定传动连接，观察风车提供的应力容量。",
    "mechanical_press": "把辊压机安装在置物台、传送带或置物盆上方，为它提供旋转动力。单件压板与压块工艺使用不同配方。",
    "mechanical_mixer": "按思索演示把搅拌器与置物盆搭配，连接动力后放入配方材料。部分配方还需要下方热源。",
    "burner": "制作空的烈焰人燃烧室，到下界要塞捕获烈焰人。按配方需要供给燃料，观察加热状态。",
    "brass": "让搅拌器、置物盆和热源共同工作。黄铜会开启更丰富的物流、自动化和精密部件。",
    "belt": "把传送带连接到位置合适的传动杆上。先测试物品运输，再加入漏斗、加工设备和筛选。",
    "funnel": "使用漏斗连接库存与传送带，观察输入输出方向。处理多种物品时加入筛选，避免生产线被杂物占满。",
    "chute": "把溜槽作为竖直输送的一部分，检查上游供料与下游空间。与传送带和库存配合可以减少人工搬运。",
    "mechanical_arm": "按物品提示设置输入、输出和交互位置。先用少量物品测试，再接入完整生产线。",
    "arm_blaze_burner": "把燃料来源和燃烧室设为动力臂的交互目标，测试连续供给。确认燃料消耗、补货和停机条件。",
    "deployer": "把使用物品放入机械手，按思索演示调整朝向和作用距离。机械手可以参与加工，也能模拟多种交互。",
    "precision_mechanism": "按照序列组装配方，让半成品依次经过所需工序。保留回流路径，并确认循环次数与输出筛选。",
    "mechanical_crafter": "把动力合成器按配方形状布置并设置连接方向。为每格供料，先测试一次完整合成，再设计持续补给。",
    "stressometer": "检查整条动力网络的应力使用情况。增加负载或转速前，确认动力源还有足够容量。",
    "shifting_gears": "利用大小齿轮、齿轮箱和离合器调整传动。改变转速时同时观察方向和应力，避免机械停机。",
    "speed_controller": "设置需要的转速，并检查网络是否过载。根据工艺需求调速，不必让所有机器都运行在最高速度。",
    "mechanical_pump_0": "为动力泵提供旋转动力，检查管道方向和连通性。先运输一种流体，再加入阀门和分流。",
    "hose_pulley": "把软管滑轮放在流体上方，逐步放下软管。检查抽取或填充的范围，再连接储罐和加工设备。",
    "steam_engine": "给锅炉持续供水并提供热源，按思索演示连接蒸汽引擎与传动杆。先保证水、热和输出都稳定。",
    "super_glue": "把需要一起运动的方块用强力胶粘合。组装前检查范围和固定结构，避免把无关方块一起带走。",
    "contraption_actors": "在移动结构上安装采掘、耕作或其他工作部件。先小规模测试，再准备存储和卸货接口。",
    "portable_storage_interface": "让移动结构与固定端接口在停靠时对接，测试库存交换。把卸货站与筛选、运输系统配合使用。",
    "train": "准备连通的轨道、车站、车体与控制器，在车站按提示组装列车。先做短距离往返，再加入时刻表和自动停靠。",
    "track_signal": "用信号划分轨道区段，并检查列车是否能够安全通行。先测试单车，再逐渐增加交会和多车运行。",
    "packager": "把打包机接到库存，准备可用包裹并测试打包。理解打包、运输和拆包后，再设计跨仓库物流。",
    "stock_ticker": "将库存和物流网络关联，用订单申请需要的物品。检查供货、运输与拆包端，避免订单停在中途。",
    "factory_gauge": "为生产线设置合理目标和补货方式，观察实际库存变化。先测试一个物品的持续生产，再扩展到多种材料。",
}
FARM_HELP = {
    "main/craft_knife": "先用配方制作刀。刀可以处理植物和动物资源，再与砧板配合进行食材加工。",
    "main/get_fd_seed": "从野生作物、村庄物资或其他途径取得新作物。按物品说明种植，收获后保留种子。",
    "main/use_cutting_board": "把物品放到砧板上，拿正确工具处理。先看切割配方，确认产物、工具和处理方式。",
    "main/place_campfire": "准备稳定的热源，并为操作和补料留出空间。按照烹饪设备的说明安排上方器具。",
    "main/place_cooking_pot": "把烹饪锅放在合适热源上，按配方加入食材。准备所需碗或其他容器，等待烹饪完成后取餐。",
    "main/place_skillet": "把煎锅作为烹饪工具使用，按配方安排热源和食材。先试做一份，再扩大备餐规模。",
    "main/use_skillet": "根据煎锅的物品提示选择手持或放置操作，保持热源有效。取餐前确认料理已经完成。",
    "main/plant_rice": "按水稻的生长要求安排水域和空间，成熟后收获并保留下一轮种植所需材料。",
    "main/harvest_ropelogged_tomato": "给番茄上方设置绳子，为继续生长留出空间。观察植株变化，成熟后逐步收获。",
    "main/place_organic_compost": "把有机堆肥放到合适环境中等待转化。结合周围条件观察分解，转化后的沃土可以改善种植。",
    "main/get_mushroom_colony": "在适合的沃土与光照条件下培养蘑菇，按物品提示采集菌落，保留继续生产的部分。",
    "main/place_feast": "制作能够放置分享的盛宴，为餐桌留出空间和取餐位置。确认取用方式再邀请伙伴共享。",
}
TF_HELP = {
    "root": "准备防具、食物、照明和返程记录。按照暮色森林的入口规则布置水池与周围环境，使用对应激活物品进入；服务器可以调整入口规则。",
    "magic_map_focus": "收集制作魔法地图核心的材料，查看配方确认组合。乌鸦、洞穴植物和矿山物资会帮助你推进探索。",
    "magic_map": "魔法地图会标记主要地标。结合地图与实地观察寻找入口，记录返回传送门的位置。",
    "maze_map": "迷宫地图适合追踪地下通道。边探索边标记分岔和资源，留出安全返程路线。",
    "progress_naga": "先寻找娜迦庭院，准备能应对近战的装备。观察冲刺和转向，利用攻击空档推进战斗。",
    "progress_lich": "在护盾阶段反弹巫妖的远程攻击，观察护盾变化；随后处理召唤物并寻找攻击本体的机会。",
    "progress_labyrinth": "按地图探索地下迷宫，准备足够照明与食物。关注首领战利品和区域要求的特殊食物。",
    "progress_hydra": "进入火焰区域前完成对应前置。观察九头蛇张嘴与喷火的时机，控制距离并留意多头攻击。",
    "progress_trophy_pedestal": "在黑暗森林入口处寻找战利品基座，按其规则放置已取得的战利品，再探索地下要塞。",
    "progress_knights": "准备照明和防具，应对多名幻影骑士的攻击。利用走位分散压力，确保整个首领战完成。",
    "ghast_trap": "在黑暗高塔寻找恶魂陷阱，观察充能和激活方式。先理解装置，再用于后续首领战。",
    "progress_ur_ghast": "利用小恶魂为陷阱充能，在合适时机激活陷阱。观察暮色恶魂的攻击与落点，逐步完成战斗。",
    "progress_yeti": "进入雪地区域前做好准备。注意雪怪投掷、冰块与落差，处理战利品并为冰川探索准备装备。",
    "progress_glacier": "沿冰川探索极光宫殿，留意冰晶屏障与俯冲攻击。利用首领攻击后的空档，完成冰雪女王挑战。",
    "progress_merge": "沼泽、黑暗森林与雪地区域在此汇合。完成三条区域路线后，再推进高地、洞穴和云上建筑。",
    "beanstalk": "在巨魔洞穴寻找魔豆等关键材料，按规则种植巨大豆茎。前往高处前准备安全下落与返程方式。",
    "progression_end": "结合前置战利品与地图继续探索最终区域。按当前模组版本已提供的内容安排目标，保留坐标用于后续建设和研究。",
}


def read_jar(path, mid=None):
    with ZipFile(path) as archive:
        metadata = json.loads(archive.read("fabric.mod.json")) if "fabric.mod.json" in archive.namelist() else {"id": "minecraft", "name": "Minecraft", "version": "26.3"}
        result = {"meta": metadata, "advancements": {}, "recipes": {}, "items": set(), "lang": {}, "structures": set()}
        # 英文为缺少中文时的物品名称回退，中文最后覆盖。
        for language in ("en_us", "zh_cn"):
            for name in archive.namelist():
                if name.endswith(f"/lang/{language}.json"):
                    try: result["lang"].update(json.loads(archive.read(name)))
                    except (ValueError, UnicodeDecodeError): pass
        for name in archive.namelist():
            pieces = name.split("/")
            if len(pieces) < 4 or not name.endswith(".json"): continue
            if name.startswith("assets/") and pieces[2] == "items": result["items"].add(pieces[1] + ":" + "/".join(pieces[3:])[:-5])
            if not name.startswith("data/"): continue
            if pieces[2] in ("advancement", "recipe"):
                try: result["advancements" if pieces[2] == "advancement" else "recipes"][pieces[1] + ":" + "/".join(pieces[3:])[:-5]] = json.loads(archive.read(name))
                except (ValueError, UnicodeDecodeError): pass
            if pieces[2:4] == ["worldgen", "structure"]: result["structures"].add(pieces[1] + ":" + "/".join(pieces[4:])[:-5])
        return result


def outputs(recipe):
    result = set()
    def collect(value):
        if isinstance(value, list):
            for child in value: collect(child)
            return
        if isinstance(value, str) and ":" in value and not value.startswith("#"): result.add(value)
        if isinstance(value, dict):
            if isinstance(value.get("id"), str): result.add(value["id"])
            elif "item" in value: collect(value["item"])
    for key in ("result", "results", "output", "outputs"): collect(recipe.get(key))
    return result


def generate(mods, output):
    catalog = {"minecraft": read_jar(ROOT / "minecraft_jar/26.3/26.3.jar")}
    for path in sorted(mods.glob("*.jar")):
        data = read_jar(path); catalog[data["meta"]["id"]] = data
    language = {}
    for data in catalog.values(): language.update(data["lang"])
    index = Path.home() / ".gradle/caches/fabric-loom/assets/indexes/26.3-34.json"
    if index.exists():
        entry = json.loads(index.read_text())["objects"].get("minecraft/lang/zh_cn.json")
        if entry:
            file = index.parent.parent / "objects" / entry["hash"][:2] / entry["hash"]
            if file.exists(): language.update(json.loads(file.read_text()))
    available = set(catalog) | {"minecraft"}
    craftable = {item for data in catalog.values() for recipe in data["recipes"].values() for item in outputs(recipe)}
    nodes, routes, mapping, sources = {}, {}, {}, {}
    def gid(value): return NS + ":" + value
    def item_name(item):
        namespace, name = item.split(":", 1); path = name.replace("/", ".")
        return language.get(f"item.{namespace}.{path}", language.get(f"block.{namespace}.{path}", name.replace("_", " ").title()))
    def route(name):
        title, order, required = ROUTES[name]
        routes[gid(name)] = {"title": title, "order": order, "required_mods": required}
    def refs(item, owner):
        result = []
        if item in craftable: result.append({"type": "recipe", "item": item, "title": "制作途径与工作方块"})
        if item.startswith("minecraft:"):
            result.append({"type": "wiki", "title": "原版机制与物品资料", "url": "https://zh.minecraft.wiki/w/" + quote(item_name(item), safe="")})
        elif owner in catalog:
            contact = catalog[owner]["meta"].get("contact", {})
            url = contact.get("homepage") or contact.get("sources")
            if url and url.startswith("https://"): result.append({"type": "wiki", "title": "模组资料", "url": url})
        return result
    def put(path, owner, title, description, icon, criteria, parents=(), requirements=None, main=False, experience=5, rewards=()):
        id = gid(path)
        nodes[id] = {"id": id, "route": gid(owner), "title": title, "description": description,
                     "icon": {"id": icon} if isinstance(icon, str) else icon, "criteria": criteria,
                     "parents": [[parent] for parent in parents], "main": main, "experience": experience,
                     "rewards": list(rewards), "references": refs(icon if isinstance(icon, str) else icon["id"], owner),
                     "order": ROUTES[owner][1] * 1000 + len(nodes)}
        if requirements is not None: nodes[id]["requirements"] = requirements
        return id
    def own(item): return {"type": "minecraft:inventory", "item": item, "title": "拥有" + item_name(item)}
    def event(name, subject=None):
        value = {"type": "minecraft:event", "event": name}
        if subject: value["subject"] = subject
        return value
    def native(id): return {"type": "minecraft:advancement", "id": id, "title": "完成对应游玩目标"}
    def acquire(path, owner, item, description, parents, title=None, main=False):
        return put(path, owner, title or "获得" + item_name(item), description, item,
                   {"own": own(item), "craft": event("minecraft:craft_item", item)}, parents, [["own", "craft"]], main)

    route("vanilla")
    book = put("vanilla/open_book", "vanilla", "启程：认识游玩指引", "按默认 L 打开手册，点击节点阅读目标与做法。拖动空白区域移动树图，滚轮缩放；可以追踪节点，也可以采用自动推荐。红点表示有手动奖励，自动经验不列入奖励列表。", "minecraft:book", {"open": event("youzaiworldcore:open_guide_book")}, main=True)
    move = put("vanilla/move", "vanilla", "熟悉移动与观察", "使用移动按键观察周围，至少走十格。默认使用 W/A/S/D 移动、Ctrl 冲刺、Shift 潜行；可在控制设置中修改。先观察落差与敌人，再选择采集地点。", "minecraft:leather_boots", {"walk": {"type": "minecraft:statistic", "stat": "minecraft:custom", "value": "minecraft:walk_one_cm", "count": 1000, "title": "行走十格"}}, [book], main=True)
    wood = put("vanilla/wood", "vanilla", "采集第一份原木", "寻找树木并采集原木。原木可以转换成木板与木棍，木材会支持工具、工作台和最初的庇护所。", "minecraft:oak_log", {"wood": {"type": "minecraft:inventory", "tag": "minecraft:logs", "title": "获得任意原木"}}, [move], main=True)
    essential = {"minecraft:end/kill_dragon", "minecraft:end/elytra", "minecraft:nether/create_beacon", "minecraft:nether/summon_wither"}
    skipped = {"burn_hand", "burn_hand_soup", "dark_cuisine", "nitrogen_300", "nitrogen_1000", "anvil_plough", "potato_cannon_collide", "long_travel", "long_train", "arm_many_targets"}
    for owner in ["minecraft", *[key for key in ROUTES if key in catalog and key not in {"vanilla", "sophisticatedbackpacks", "displaydelight", "croptopiadelight", "mynethersdelight"}]]:
        name = "vanilla" if owner == "minecraft" else owner
        if name != "vanilla": route(name)
        for id, data in sorted(catalog[owner]["advancements"].items()):
            display = data.get("display")
            if not display or display.get("hidden") or (display.get("frame") == "challenge" and id not in essential): continue
            path = id.split(":", 1)[1]
            if path in skipped or id in mapping: continue
            icon = display["icon"].copy()
            if "id" not in icon and "item" in icon: icon["id"] = icon.pop("item")
            if owner == "minecraft" and path == "story/root": icon = {"id": "minecraft:crafting_table"}
            title = VANILLA_TITLES.get(path, display["title"]) if owner == "minecraft" else display["title"]
            help = VANILLA_HELP.get(path, "根据目标逐步探索与实践。准备所需工具、食物和返程方式，配方入口会显示当前游戏中的实际制作途径。") if owner == "minecraft" else (
                CREATE_HELP.get(path, "在物品栏中按物品提示的思索按键查看操作演示，再结合配方入口完成目标。先做小规模测试，确认动力、材料与输出都正常后再扩大规模。") if owner == "create" else
                FARM_HELP.get(path, "观察物品提示与配方，把种植、加工和取餐流程逐步连接起来。收获后保留继续生产的材料。") if owner == "farmersdelight" else
                TF_HELP.get(path, "结合地图与区域前置寻找目标，准备食物、防具和照明，记录入口及返程路线。") if owner == "twilightforest" else
                "先阅读目标与物品说明，再查看实际配方、处理工具和获取途径。按当前阶段少量试做，观察结果后逐步扩展。")
            description = {"text": "目标：", "extra": [display["description"], {"text": "\n\n" + help}]}
            main = owner == "minecraft" and (path.startswith("story/") or path in {"end/root", "end/kill_dragon", "end/elytra", "nether/find_fortress", "nether/obtain_blaze_rod"})
            main |= owner == "twilightforest" and (path == "root" or path.startswith("progress"))
            main |= owner == "create" and path in {"root", "andesite_alloy", "andesite_casing", "water_wheel", "mechanical_press", "mechanical_mixer", "burner", "brass", "deployer", "precision_mechanism", "mechanical_crafter", "steam_engine", "train", "packager", "factory_gauge"}
            rewards = []
            if len(mapping) % 15 == 0: rewards = [{"type": "item", "id": "minecraft:bread", "count": 1}]
            if id == "minecraft:end/kill_dragon": rewards = [{"type": "levels", "amount": 1}]
            if id == "minecraft:nether/brew_potion": rewards = [{"type": "effect", "id": "minecraft:night_vision", "duration": 600}]
            value = put(name + "/" + path, name, title, description, icon, {"native": native(id)}, main=main, experience=8 if owner != "minecraft" else 5, rewards=rewards)
            mapping[id] = value; sources[id] = (owner, data)
    workshop = mapping["minecraft:story/root"]
    fallback = {"minecraft": book, "create": workshop, "farmersdelight": workshop, "kaleidoscope_cookery": workshop,
                "twilightforest": mapping["minecraft:story/obtain_armor"], "alloyed": mapping["minecraft:story/smelt_iron"],
                "kaleidoscope_nether": mapping["minecraft:story/enter_the_nether"], "kaleidoscope_end": mapping["minecraft:story/enter_the_end"]}
    def nearest(owner, parent):
        seen = set()
        while parent and parent not in seen:
            if parent in mapping: return mapping[parent]
            seen.add(parent); data = catalog.get(owner, {}).get("advancements", {}).get(parent, {})
            if not data and parent.startswith("minecraft:"): data = catalog["minecraft"]["advancements"].get(parent, {})
            parent = data.get("parent")
        return fallback.get(owner, workshop)
    for native_id, value in mapping.items():
        owner, data = sources[native_id]; parent = nearest(owner, data.get("parent"))
        if native_id == "minecraft:story/root": parent = wood
        if native_id == "minecraft:nether/root": parent = mapping["minecraft:story/enter_the_nether"]
        if native_id == "minecraft:end/root": parent = mapping["minecraft:story/enter_the_end"]
        nodes[value]["parents"] = [[parent]]
    # 关键材料用直接持物和合成/统计证据补充原版进度，兼容提前取得与已有存档。
    for native_id, item in {"minecraft:story/root": "minecraft:crafting_table", "minecraft:story/upgrade_tools": "minecraft:stone_pickaxe", "minecraft:story/iron_tools": "minecraft:iron_pickaxe", "minecraft:story/lava_bucket": "minecraft:lava_bucket", "minecraft:story/form_obsidian": "minecraft:obsidian", "minecraft:story/mine_diamond": "minecraft:diamond", "minecraft:nether/obtain_blaze_rod": "minecraft:blaze_rod"}.items():
        node = nodes[mapping[native_id]]; node["criteria"]["own"] = own(item)
        node["requirements"] = [["native", "own"]]
    # 森罗联动内置包会覆盖 farmersdelight 的原有进度；包名不是新的命名空间。
    if "kaleidoscope_compat" in catalog:
        parent = mapping.get("farmersdelight:main/craft_knife", workshop)
        put("kaleidoscope_compat/seeds", "kaleidoscope_compat", "认识联动作物", "森罗联动把农夫乐事与森罗的部分作物路线统一起来。查看种子和食材的实际获取方式，并比较同一食材在不同加工设备中的用途。", "farmersdelight:tomato", {"native": native("farmersdelight:main/get_fd_seed")}, [parent])
        put("kaleidoscope_compat/kitchens", "kaleidoscope_compat", "连接两种加工方式", "分别掌握农夫乐事的刀和森罗菜刀，再查看联动切割、烹饪和种植配方。根据实际材料选择合适的加工设备，保留继续生产的种子。", "kaleidoscope_cookery:iron_kitchen_knife", {"farm": native("farmersdelight:main/craft_knife"), "cookery": native("kaleidoscope_cookery:iron_knife")}, [parent, mapping["kaleidoscope_cookery:iron_knife"]])
    for item, title, text in [("minecraft:wooden_pickaxe", "制作木镐", "用工作台制作木镐，开始采集石头。"), ("minecraft:wooden_axe", "制作木斧", "用木斧提高伐木效率，再按资源逐步升级工具。"), ("minecraft:torch", "准备照明", "制作火把照亮工作区域与洞穴，为返程留下路标。"), ("minecraft:furnace", "制作熔炉", "用圆石制作熔炉，分别放入材料与燃料，观察加工结果。"), ("minecraft:chest", "建立资源收纳", "制作箱子，把建材、食物和重要物资分类存放，留出随身采集空间。")]:
        acquire("vanilla/basics/" + item.split(":")[1], "vanilla", item, text, [workshop], title)
    lava = put("vanilla/portal/lava", "vanilla", "准备浇筑传送门", "准备岩浆桶和水桶，用水接触岩浆源逐块形成门框。留出安全站位，按照原版规则保持门框完整。", "minecraft:lava_bucket", {"own": own("minecraft:lava_bucket"), "used": {"type": "minecraft:statistic", "stat": "minecraft:used", "value": "minecraft:lava_bucket", "count": 1}}, [mapping["minecraft:story/smelt_iron"]], [["own", "used"]])
    ruin_ids = [id for id in catalog["minecraft"]["structures"] if id.split(":")[1].startswith("ruined_portal")]
    ruins = put("vanilla/portal/ruins", "vanilla", "寻找传送门遗迹", "探索传送门遗迹，检查已有框架和周围物资。准备材料修复门框，再选择合适方式点燃。", "minecraft:crying_obsidian", {"place_" + str(i): {"type": "minecraft:structure", "id": id, "title": "发现传送门遗迹"} for i, id in enumerate(sorted(ruin_ids))}, [mapping["minecraft:story/smelt_iron"]], [["place_" + str(i) for i in range(len(ruin_ids))]])
    nodes[mapping["minecraft:story/enter_the_nether"]]["parents"] = [[lava, ruins, mapping["minecraft:story/form_obsidian"]]]
    pearl = put("vanilla/end/pearl", "vanilla", "准备末影珍珠", "通过末影人、交易或其他实际途径获得末影珍珠，留出一部分用于末影之眼。与烈焰粉分支汇合后再出发。", "minecraft:ender_pearl", {"own": own("minecraft:ender_pearl"), "past": native("minecraft:story/follow_ender_eye")}, [mapping["minecraft:story/iron_tools"]], [["own", "past"]], True)
    powder = put("vanilla/end/powder", "vanilla", "把烈焰棒转成烈焰粉", "查看配方把烈焰棒转成烈焰粉。留出酿造用燃料，再与末影珍珠一起准备末影之眼。", "minecraft:blaze_powder", {"own": own("minecraft:blaze_powder"), "craft": event("minecraft:craft_item", "minecraft:blaze_powder"), "past": native("minecraft:story/follow_ender_eye")}, [mapping["minecraft:nether/obtain_blaze_rod"]], [["own", "craft", "past"]], True)
    nodes[mapping["minecraft:story/follow_ender_eye"]]["parents"] = [[pearl], [powder]]
    if "create" in catalog:
        def cp(name): return mapping.get("create:" + name)
        shaft = acquire("create/basics/shaft", "create", "create:shaft", "传动杆沿转轴传递动力。先连接水车与一台基础机器，观察是否旋转以及方向是否正确。", [cp("water_wheel")], "连接基础传动杆", True)
        acquire("create/basics/cogwheel", "create", "create:cogwheel", "大小齿轮可以改变方向和转速，齿轮箱也能调整传动。先用一组齿轮观察变化，再连接生产设备。", [shaft], "认识齿轮传动")
        overrides = {"mechanical_press": [shaft, cp("andesite_casing")], "mechanical_mixer": [cp("mechanical_press")], "brass": [cp("mechanical_mixer"), cp("burner")], "mechanical_arm": [cp("brass")], "arm_blaze_burner": [cp("mechanical_arm"), cp("burner")], "deployer": [cp("brass")], "precision_mechanism": [cp("deployer"), cp("mechanical_press")], "mechanical_crafter": [cp("brass")], "train": [cp("track_0"), cp("train_casing_00")], "steam_engine": [cp("mechanical_pump_0"), cp("andesite_casing")], "packager": [cp("cardboard"), cp("brass_casing")], "stock_ticker": [cp("packager")], "factory_gauge": [cp("packager"), cp("display_link")]}
        for name, parents in overrides.items():
            if cp(name): nodes[cp(name)]["parents"] = [[id] for id in parents if id]
    if "twilightforest" in catalog:
        merge = mapping.get("twilightforest:progress_merge")
        if merge: nodes[merge]["parents"] = [[mapping["twilightforest:" + name]] for name in ["progress_hydra", "progress_ur_ghast", "progress_glacier"]]
    if "sophisticatedbackpacks" in catalog:
        route("sophisticatedbackpacks"); previous = workshop
        for item in ["backpack", "copper_backpack", "iron_backpack", "gold_backpack", "diamond_backpack", "netherite_backpack"]:
            id = "sophisticatedbackpacks:" + item
            if id not in catalog["sophisticatedbackpacks"]["items"]: continue
            previous = acquire("sophisticatedbackpacks/" + item, "sophisticatedbackpacks", id, "按配方取得或升级背包。升级前阅读说明并检查已有物品与升级件，使用背包界面整理资源；佩戴与打开方式以当前按键和装备槽说明为准。", [previous])
        base = gid("sophisticatedbackpacks/backpack")
        for item in ["pickup_upgrade", "filter_upgrade", "magnet_upgrade", "feeding_upgrade", "crafting_upgrade", "smelting_upgrade", "compacting_upgrade", "restock_upgrade", "refill_upgrade", "deposit_upgrade", "void_upgrade", "stack_upgrade_tier_1"]:
            id = "sophisticatedbackpacks:" + item
            if id in catalog["sophisticatedbackpacks"]["items"]: acquire("sophisticatedbackpacks/" + item, "sophisticatedbackpacks", id, "先查看升级说明，再装入背包升级槽。按需要设置筛选和开关，少量测试后再用于日常采集；会删除物品的升级应先明确保留规则。", [base])
    for mid, (label, preferred) in MACAW.items():
        if mid not in catalog: continue
        ROUTES[mid] = ("Macaw：" + label, 50 + len(routes), [mid]); route(mid)
        if mid == "mcwbetters":
            routes.pop(gid(mid))
            for provider, stage in [("betternether", "minecraft:story/enter_the_nether"), ("betterend", "minecraft:story/enter_the_end")]:
                name = mid + "_" + provider
                examples = []
                required = {mid, provider}
                for recipe in catalog[mid]["recipes"].values():
                    conditions = recipe.get("fabric:load_conditions", [])
                    needs = {mod for condition in conditions if condition.get("condition") == "fabric:all_mods_loaded" for mod in condition.get("values", [])}
                    if provider in needs and needs <= available | {provider}:
                        items = [item for item in outputs(recipe) if item in catalog[mid]["items"]]
                        if items: examples.append(items[0]); required |= needs
                    if len(examples) == 3: break
                if not examples: continue
                ROUTES[name] = ("Macaw：" + ("下界" if provider == "betternether" else "末地") + "木材联动", ROUTES[mid][1], sorted(required)); route(name)
                for i, item in enumerate(examples): acquire(name + "/example_" + str(i), name, item, "在对应维度取得拓展木材，查看 Macaw 联动配方，试做一个装饰样品。观察材质、连接和放置方向，再纳入完整建筑。此路线需要对应木材模组与 Macaw 组件同时存在。", [mapping[stage]], "使用拓展木材装饰")
            continue
        if mid == "mcwpaintings":
            acquire(mid + "/painting", mid, "minecraft:painting", "准备画与合适的墙面，尝试模组新增画作。通过墙面可用空间控制画幅，再与室内布局、照明和家具配合。", [workshop], "使用新的画作")
            continue
        candidates = []
        for id, recipe in catalog[mid]["recipes"].items():
            conditions = recipe.get("fabric:load_conditions", [])
            if any(condition.get("condition") == "fabric:all_mods_loaded" and not set(condition.get("values", [])) <= available for condition in conditions): continue
            candidates += sorted(item for item in outputs(recipe) if item.startswith(mid + ":") and item in catalog[mid]["items"])
        selected = [mid + ":" + item for item in preferred if mid + ":" + item in candidates]
        if not selected: selected = list(dict.fromkeys(candidates))[:3]
        for i, item in enumerate(selected):
            acquire(mid + "/example_" + str(i), mid, item, "查看实际配方，选择适合建筑风格的材料。先做一个样品，观察放置朝向、连接和交互，再扩展到整套" + label + "。同一系列的其他木材与颜色款式可按需要替换。", [workshop], "布置" + item_name(item))
    for mid in ["displaydelight", "mynethersdelight", "croptopiadelight"]:
        if mid not in catalog: continue
        route(mid)
        candidates = list(dict.fromkeys(item for recipe in catalog[mid]["recipes"].values() for item in sorted(outputs(recipe))))
        if mid == "displaydelight": candidates = ["displaydelight:food_plate", "displaydelight:small_food_plate"]
        if mid == "mynethersdelight": candidates = ["mynethersdelight:" + item for item in ["blazier", "bullet_pepper", "hotdog", "nether_burger", "hoglin_sirloin"] if "mynethersdelight:" + item in catalog[mid]["items"]]
        if mid == "croptopiadelight": candidates = [item for item in candidates if item.startswith("farmersdelight:")][:3]
        parent = mapping.get("farmersdelight:main/place_cooking_pot", workshop)
        if mid == "mynethersdelight": parent = mapping["minecraft:story/enter_the_nether"]
        for i, item in enumerate(candidates[:5]):
            description = "查看当前联动配方，把新食材纳入备餐。先确认加工设备、热源和所需容器，再尝试持续生产。"
            if mid == "displaydelight": description = "先制作餐盘，再按物品与模组提示将合适的餐食陈列到桌面。安排取用空间、照明和家具，逐步布置共享餐桌。"
            acquire(mid + "/example_" + str(i), mid, item, description, [parent])
    # 到访结构与战利品/首领目标分开，补充实际存在的额外地标。
    if "twilightforest" in catalog:
        parent = mapping.get("twilightforest:magic_map", mapping["twilightforest:root"])
        for place, title in {"hedge_maze": "树篱迷宫", "hollow_tree": "空心树", "quest_grove": "探索彩羊森林", "mushroom_tower": "蘑菇高塔", "small_hollow_hill": "小型空心矿山", "medium_hollow_hill": "中型空心矿山", "large_hollow_hill": "大型空心矿山", "final_castle": "最终城堡"}.items():
            id = "twilightforest:" + place
            if id not in catalog["twilightforest"]["structures"]: continue
            put("twilightforest/explore/" + place, "twilightforest", "到访" + title, "结合魔法地图寻找地标。准备照明、防具与食物，观察入口和内部路线；遇到区域限制时先完成首领主线。发现位置后保留坐标。", "minecraft:filled_map", {"visit": {"type": "minecraft:structure", "id": id, "title": "进入" + title}}, [parent], experience=8)
    # 数据生成前校验所有路线、引用与依赖环。
    visiting, visited = set(), set()
    def visit(id):
        if id in visiting: raise ValueError("循环依赖：" + id)
        if id in visited: return
        if id not in nodes: raise ValueError("缺少前置节点：" + id)
        visiting.add(id)
        for group in nodes[id]["parents"]:
            if not group: raise ValueError("空前置组：" + id)
            for parent in group: visit(parent)
        visiting.remove(id); visited.add(id)
    for id, node in nodes.items():
        visit(id)
        assert node["route"] in routes and node["experience"] > 0 and node["criteria"], id
        if "requirements" in node: assert {key for group in node["requirements"] for key in group} == set(node["criteria"]), id
    for id, value in routes.items():
        path = output / "route" / (id.split(":", 1)[1] + ".json"); path.parent.mkdir(parents=True, exist_ok=True); path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n")
    for id, value in nodes.items():
        path = output / "node" / (id.split(":", 1)[1] + ".json"); path.parent.mkdir(parents=True, exist_ok=True); path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n")
    summary = {"routes": len(routes), "nodes": len(nodes), "coverage": {id.split(":", 1)[1]: sum(node["route"] == id for node in nodes.values()) for id in routes}, "sources": {key: value["meta"].get("version") for key, value in catalog.items()}}
    (ROOT / "docs/GUIDE_BOOK_COVERAGE.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n")
    print(json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mods", type=Path, default=Path("/home/zxabinbina/下载/mods"))
    parser.add_argument("--output", type=Path, default=ROOT / "src/main/resources/data/youzaiworldcore/guide_book")
    args = parser.parse_args(); generate(args.mods, args.output)
