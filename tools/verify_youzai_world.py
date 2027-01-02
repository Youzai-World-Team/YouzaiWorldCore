"""离线核对悠哉世界的资源引用、矿脉范围、配方、模板与本地化。"""

import gzip
import json
from pathlib import Path
import struct

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
MOD = "youzaiworldcore"
DATA = ROOT / "data" / MOD
ASSETS = ROOT / "assets" / MOD
WORLDGEN = DATA / "worldgen"
PREFIX = MOD + ":"
GEN = PREFIX + "youzai/"
SPIRITS = {"starbell_bud", "pearl_snail", "cloud_ray"}
SHADES = {"mask_sentinel", "dusk_bloom", "wick_wraith"}
SPAWN_EGGS = {name + "_spawn_egg" for name in SPIRITS | SHADES}
MILLET_ITEMS = {"star_millet_seeds", "star_millet"}
FRUIT_TREES = {
    "cloud_peach": ("apricot", {"apricot_hills", "drifting_isles"}),
    "jade_pear": ("jade", {"jade_basin", "silver_meadow"}),
    "sun_orange": ("saffron", {"saffron_steps", "pearl_coast"}),
    "dusk_plum": ("mistpine", {"dusk_vale", "mistwood"}),
}
RUINS = {"rain_apothecary", "moon_archive", "wind_post"}
DUNGEONS = {"bell_crypt", "star_mine", "tide_prison"}
AIRSHIPS = {"sun_freighter", "twin_moon_airship"}
LODGE = "canopy_lodge"
SINKHOLES = "cloud_sinkholes"
CAVE_RUINS = {
    "vine_cistern": ("glowvine_grotto", -23, {"fern_beds", "grotto_vines"}),
    "crystal_oratory": ("rose_crystal_caves", -23, {"crystal_spires", "crystal_pendants"}),
    "ember_forge": ("inkstone_depths", -46, {"ember_stalactites"}),
}
CAVES = {biome for biome, _, _ in CAVE_RUINS.values()}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def path_of(name):
    assert name.startswith(PREFIX), name
    return name.removeprefix(PREFIX)


def material_ids():
    stones = read(DATA / "tags/block/youzai_rocks.json")["values"]
    assert stones == read(DATA / "tags/item/youzai_rocks.json")["values"]
    blocks = {"homeward_stone", "loam", "pearl_sand", "tide_clay", "starbell", "dawn_lily",
              "golden_reed", "moon_fern", "snowdrop", "dusk_orchid", "silk_grass", "sea_thistle", "wild_star_millet"}
    for stone in map(path_of, stones):
        blocks.update((stone, stone + "_bricks", stone + "_pillar", stone + "_brick_slab", "chiseled_" + stone))
    for tree in ("jade", "apricot", "saffron", "mistpine"):
        blocks.update(tree + "_" + part for part in ("log", "planks", "leaves", "sapling"))
        feature = read(WORLDGEN / f"feature/youzai/{tree}.json")
        for part, suffix in (("trunk", "_log"), ("foliage", "_leaves")):
            assert feature[part + "_provider"]["id"] == PREFIX + tree + suffix
    for color in ("verdigris", "coral", "indigo"):
        blocks.update((color + "_tiles", color + "_tile_slab"))
    blocks.update(c + "_sod" for c in ("jade", "apricot", "mist", "sun", "violet", "cloud"))
    blocks.update(c + "_lantern" for c in ("jade", "lotus", "moon", "honey"))
    blocks.add("cloud_vine")
    blocks.update(("cloud_block", "yunfu_ore", "yunfu_block", "yunfu_lantern"))
    blocks.update(tree + suffix for tree in FRUIT_TREES for suffix in ("_leaves", "_sapling"))
    assert len(blocks) == 88
    return blocks


def check_models(blocks):
    models = set()
    for key in blocks:
        loot = read(DATA / f"loot_table/blocks/{key}.json")
        assert PREFIX + key in json.dumps(loot["pools"]), key
        states = read(ASSETS / f"blockstates/{key}.json")["variants"]
        if key == "cloud_vine":
            assert set(states) == {"tip=false", "tip=true"}
        if key.endswith("_slab"):
            assert set(states) == {"type=bottom", "type=top", "type=double"}
        if key.endswith(("_pillar", "_log")):
            assert set(states) == {"axis=x", "axis=y", "axis=z"}
        models.update(entry["model"] for entry in states.values())
    for key in blocks | {"cloud_compass"}:
        models.add(read(ASSETS / f"items/{key}.json")["model"]["model"])
    for item in SPAWN_EGGS | FRUIT_TREES.keys() | MILLET_ITEMS | {"yunfu"}:
        name = PREFIX + "item/" + item
        assert read(ASSETS / f"items/{item}.json")["model"] == {"type": "minecraft:model", "model": name}, item
        assert read(ASSETS / f"models/item/{item}.json")["textures"]["layer0"] == name, item
        models.add(name)
    stages = read(ASSETS / "blockstates/star_millet_crop.json")["variants"]
    assert set(stages) == {f"age={age}" for age in range(8)}
    for age in range(8):
        model = stages[f"age={age}"]["model"]
        assert model == PREFIX + f"block/star_millet_stage{age}"
        assert read(ASSETS / f"models/{path_of(model)}.json")["textures"]["crop"] == model
        models.add(model)
    for tree in FRUIT_TREES:
        states = read(ASSETS / f"blockstates/hanging_{tree}.json")["variants"]
        assert set(states) == {"age=0", "age=1", "age=2"}
        for age, stage in enumerate(("bloom", "green", "ripe")):
            name = states[f"age={age}"]["model"]
            assert name == PREFIX + f"block/hanging_{tree}_{stage}"
            model = read(ASSETS / f"models/{path_of(name)}.json")
            assert model["textures"]["fruit"] == PREFIX + f"block/hanging_{tree}"
            geometry = model if "elements" in model else read(ASSETS / f"models/{path_of(model['parent'])}.json")
            assert geometry["elements"], name
            models.add(name)
    for name in models:
        model = read(ASSETS / f"models/{path_of(name)}.json")
        for texture in model["textures"].values():
            if texture.startswith("#"):
                assert texture[1:] in model["textures"], name
                continue
            data = (ASSETS / f"textures/{path_of(texture)}.png").read_bytes()
            assert data[:8] == b"\x89PNG\r\n\x1a\n" and struct.unpack(">II", data[16:24]) == (16, 16), texture


def check_fruit_trees(biomes):
    tags = DATA.parent / "minecraft/tags"
    plants = {b: read(WORLDGEN / f"biome/{b}.json")["features"][9] for b in biomes}
    for tree, (wood, habitats) in FRUIT_TREES.items():
        assert {b for b, entries in plants.items() if GEN + tree in entries} == habitats, tree
        placed = read(WORLDGEN / f"placed_feature/youzai/{tree}.json")
        assert placed["feature"] == GEN + tree and {"type": "minecraft:biome"} in placed["placement"]
        feature = read(WORLDGEN / f"feature/youzai/{tree}.json")
        assert feature["trunk_provider"]["id"] == PREFIX + wood + "_log"
        assert feature["foliage_provider"]["id"] == PREFIX + tree + "_leaves"
        hanging = f"hanging_{tree}"
        decorator, = feature["decorators"]
        assert decorator["type"] == "minecraft:attached_to_leaves" and decorator["directions"] == ["down"]
        assert decorator["block_provider"] == {"id": PREFIX + hanging, "properties": {"age": "2"}}
        pool, = read(DATA / f"loot_table/blocks/{hanging}.json")["pools"]
        entry, = pool["entries"]
        assert entry["name"] == PREFIX + tree
        assert entry["condition"] == {"type": "minecraft:match_block", "blocks": PREFIX + hanging, "state": {"age": "2"}}
        leaves = read(DATA / f"loot_table/blocks/{tree}_leaves.json")["pools"]
        assert PREFIX + tree + "_sapling" in json.dumps(leaves), tree
        for category in ("block", "item"):
            assert PREFIX + tree + "_sapling" in read(tags / category / "saplings.json")["values"]
            assert PREFIX + tree + "_leaves" in read(tags / category / "leaves.json")["values"]
        assert PREFIX + tree + "_leaves" in read(tags / "block/mineable/hoe.json")["values"]


def check_star_millet(biomes):
    wild, crop, seeds = (PREFIX + name for name in ("wild_star_millet", "star_millet_crop", "star_millet_seeds"))
    for biome in biomes:
        plants = read(WORLDGEN / f"biome/{biome}.json")["features"][9]
        assert plants.count(GEN + "wild_star_millet") == 1, biome
    placed = read(WORLDGEN / "placed_feature/youzai/wild_star_millet.json")
    assert placed["feature"] == GEN + "wild_star_millet" and {"type": "minecraft:biome"} in placed["placement"]
    assert read(WORLDGEN / "feature/youzai/wild_star_millet.json")["to_place"]["id"] == wild
    tags = DATA.parent / "minecraft/tags/block"
    soil = set(read(tags / "grass_blocks.json")["values"]) | {PREFIX + "loam"}
    assert soil <= set(read(tags / "turns_into_farmland.json")["values"])
    for tag in ("crops", "maintains_farmland"):
        assert crop in read(tags / f"{tag}.json")["values"]
    grass, = read(DATA / "loot_table/blocks/wild_star_millet.json")["pools"]
    sheared, normal = grass["entries"][0]["children"]
    assert sheared["condition"] == "minecraft:tool/can_shear" and sheared["name"] == wild
    assert normal["name"] == seeds and "condition" not in normal
    seed_pool, grain_pool = read(DATA / "loot_table/blocks/star_millet_crop.json")["pools"]
    ripe, young = seed_pool["entries"][0]["children"]
    assert ripe["name"] == young["name"] == seeds and "condition" not in young
    assert ripe["condition"] == grain_pool["condition"] == {
        "type": "minecraft:match_block", "blocks": crop, "state": {"age": "7"}}
    assert grain_pool["entries"][0]["name"] == PREFIX + "star_millet"


def check_world():
    world = read(DATA / "dimension/youzai_world.json")
    generator = world["generator"]
    settings = read(WORLDGEN / f"noise_settings/{path_of(generator['settings'])}.json")
    assert settings["default_block"] == PREFIX + "cloudstone"
    assert settings["material_rule"] == GEN + "strata"
    entries = generator["biome_source"]["biomes"]
    biomes = {path_of(entry["biome"]) for entry in entries}
    assert len(entries) == len(biomes) == 12 and CAVES | {SINKHOLES} <= biomes
    landmarks = biomes - CAVES - {SINKHOLES}
    pools = read(WORLDGEN / "structure_set/youzai/pavilions.json")["structures"]
    assert {entry["structure"] for entry in pools} == {GEN + b for b in landmarks}
    templates = set()
    for biome in biomes:
        data = read(WORLDGEN / f"biome/{biome}.json")
        assert data["features"][6] == [GEN + "ore_yz"], biome
        for step in data["features"]:
            for placed in step:
                if placed == "minecraft:seagrass_normal":
                    continue
                feature = read(WORLDGEN / f"placed_feature/{path_of(placed)}.json")["feature"]
                config = read(WORLDGEN / f"feature/{path_of(feature)}.json")
                if config["type"] == "minecraft:ore":
                    assert placed == feature == GEN + "ore_yz"
                    assert [t["state"] for t in config["targets"]] == [PREFIX + "yz_ore"]
                    assert config["targets"][0]["target"]["tag"] == PREFIX + "youzai_rocks"
                    assert config["size"] <= 4
        if biome not in landmarks:
            continue
        structure = read(WORLDGEN / f"structure/youzai/{biome}.json")
        assert structure["biomes"] == [PREFIX + biome]
        pool = read(WORLDGEN / f"template_pool/{path_of(structure['start_pool'])}.json")
        assert len(pool["elements"]) == 3
        for entry in pool["elements"]:
            template = path_of(entry["element"]["location"])
            assert template.startswith(f"youzai/{biome}/") and template not in templates
            raw = gzip.decompress((DATA / f"structure/{template}.nbt").read_bytes())
            assert b"youzaiworldcore:homeward_stone" in raw, template
            templates.add(template)
    assert len(landmarks) == 8 and len(templates) == 24
    height = read(WORLDGEN / "placed_feature/youzai/ore_yz.json")["placement"]
    assert height[0] == {"type": "minecraft:rarity_filter", "chance": 2}
    assert height[2]["height"]["min_inclusive"] == {"absolute": -48}
    assert height[2]["height"]["max_inclusive"] == {"absolute": 32}
    return biomes


def check_gates():
    gate = PREFIX + "cloud_gate"
    assert gate in read(DATA.parent / "minecraft/tags/block/portals.json")["values"]
    assert "#" + PREFIX + "youzai_rocks" in read(DATA / "tags/block/cloud_gate_ground.json")["values"]
    variants = read(ASSETS / "blockstates/cloud_gate.json")["variants"]
    assert len(variants) == 48
    for part in range(12):
        for index, facing in enumerate(("south", "west", "north", "east")):
            state = variants[f"facing={facing},tile={part}"]
            assert state["model"] == PREFIX + f"block/cloud_gate/{part}"
            assert state.get("y", 0) == 90 * index
        model = read(ASSETS / f"models/block/cloud_gate/{part}.json")
        assert model["textures"]["gate"] == PREFIX + "block/cloud_gate"
        faces = model["elements"][0]["faces"]
        y = 12 - 4 * (part // 3)
        for side, column in (("south", part % 3), ("north", 2 - part % 3)):
            x = 2 + 4 * column
            assert faces[side]["uv"] == [x, y, x + 4, y + 4]
    image = ASSETS / "textures/block/cloud_gate.png"
    assert struct.unpack(">II", image.read_bytes()[16:24]) == (64, 64 * 32)
    assert read(image.with_suffix(".png.mcmeta"))["animation"]["frametime"] == 2
    ruin = read(WORLDGEN / "structure/cloud_gate_ruins.json")
    assert ruin["biomes"] == "#youzaiworldcore:has_structure/cloud_gate_ruins"
    assert read(WORLDGEN / "structure_set/cloud_gate_ruins.json")["structures"][0]["structure"] == gate + "_ruins"
    pool = read(WORLDGEN / f"template_pool/{path_of(ruin['start_pool'])}.json")
    locations = {path_of(e["element"]["location"]) for e in pool["elements"]}
    assert locations == {"cloud_gate/" + s for s in ("moss_court", "apricot_moon", "sun_spires")}
    for location in locations | {"cloud_gate/return_gate"}:
        raw = gzip.decompress((DATA / f"structure/{location}.nbt").read_bytes())
        assert raw.count(gate.encode()) == 12, location


def check_terrain():
    settings = read(WORLDGEN / "noise_settings/youzai_world.json")
    density = {f.stem: read(f) for f in (WORLDGEN / "density_function/youzai").glob("*.json")}
    visited = set()

    def visit(node, path):
        if isinstance(node, dict):
            if node.get("type") == "minecraft:noise":
                assert (WORLDGEN / f"noise/{path_of(node['noise'])}.json").is_file()
            for key, value in node.items():
                if key not in ("noise", "type"):
                    visit(value, path)
        elif isinstance(node, str) and node.startswith(GEN):
            key = node[len(GEN):]
            assert key not in path, (key, path)
            if key not in visited:
                visit(density[key], path | {key})
                visited.add(key)

    visit(settings["noise_router"], set())
    assert visited == set(density), set(density) - visited
    assert {"ring_distance", "arches", "buttress", "crowns", "ring_shelf", "gallery", "tideway"} <= visited
    assert {"sinkhole_distance", "sinkholes", "deep_halls"} <= visited
    for tree in (settings["noise_router"]["erosion"], settings["aquifers"]["exclusion"], density["sinkholes"]):
        assert GEN + "sinkhole_distance" in json.dumps(tree)
    check_biome_layers(settings["noise_router"]["depth"])
    ring = density["ring_distance"]["input"]["left"]
    assert ring["type"] == PREFIX + "cloud_ring_distance" and 96 <= ring["spacing"] <= 512
    assert PREFIX + "cloud_vine" in read(DATA.parent / "minecraft/tags/block/climbable.json")["values"]
    feature = read(WORLDGEN / "feature/youzai/cloud_vine.json")
    assert feature["direction"] == "down" and feature["prioritize_tip"]
    assert [layer["provider"]["properties"]["tip"] for layer in feature["layers"]] == ["false", "true"]


def check_biome_layers(depth):
    """在洞底、地表和云环采样，核对气候区间只命中一个群系。"""
    def sample(node, y):
        if node["type"] == "minecraft:add":
            return sample(node["left"], y) + sample(node["right"], y)
        assert node["type"] == "minecraft:gradient" and node["axis"] == "y"
        t = (y - node["from_coordinate"]) / (node["to_coordinate"] - node["from_coordinate"])
        return node["from_value"] + min(1, max(0, t)) * (node["to_value"] - node["from_value"])

    entries = read(DATA / "dimension/youzai_world.json")["generator"]["biome_source"]["biomes"]
    for wet in (0.4, -0.4):
        for erosion in (-0.5, 0.8):
            surface = SINKHOLES if erosion < 0 else ("jade_basin" if wet > 0 else "silver_meadow")
            cave = "glowvine_grotto" if wet > 0 else "rose_crystal_caves"
            for y, expected in [(-46, "inkstone_depths"), (-23, cave), (16, cave), (36, surface),
                                (82, surface), (130, surface), (180, "drifting_isles")]:
                climate = dict(depth=sample(depth, y), erosion=erosion, humidity=wet, temperature=0,
                               continentalness=0.4, weirdness=0)
                matches = [path_of(e["biome"]) for e in entries if all(
                    e["parameters"][k][0] <= v <= e["parameters"][k][1] for k, v in climate.items())]
                assert matches == [expected], (y, climate, matches)


def check_clouds(biomes):
    name = GEN + "floating_cloud"
    for biome in biomes:
        steps = read(WORLDGEN / f"biome/{biome}.json")["features"]
        assert [i for i, step in enumerate(steps) if name in step] == ([10] if biome == "drifting_isles" else [])
    placed = read(WORLDGEN / "placed_feature/youzai/floating_cloud.json")
    assert placed["feature"] == name
    assert read(WORLDGEN / "feature/youzai/floating_cloud.json")["type"] == PREFIX + "floating_cloud"
    rarity, square, height, biome_filter = placed["placement"]
    assert rarity["type"] == "minecraft:rarity_filter" and rarity["chance"] > 1
    assert square["type"] == "minecraft:in_square" and biome_filter["type"] == "minecraft:biome"
    assert height["height"]["min_inclusive"] == {"absolute": 196}
    assert height["height"]["max_inclusive"] == {"absolute": 236}

    cloud, ore, gem, storage = (PREFIX + key for key in ("cloud_block", "yunfu_ore", "yunfu", "yunfu_block"))
    tags = DATA.parent / "minecraft/tags/block"
    assert cloud in read(tags / "mineable/shovel.json")["values"]
    assert ore in read(tags / "ores.json")["values"]
    for tag in ("mineable/pickaxe", "needs_stone_tool"):
        assert {ore, storage} <= set(read(tags / f"{tag}.json")["values"])
    silk, normal = read(DATA / "loot_table/blocks/yunfu_ore.json")["pools"][0]["entries"][0]["children"]
    assert silk["condition"] == "minecraft:tool/can_silk_touch" and silk["name"] == ore
    assert normal["name"] == gem and normal["modifier"][0]["enchantment"] == "minecraft:fortune"

    lamp = read(DATA / "recipe/youzai/yunfu_lantern.json")
    assert lamp["pattern"] == [" # ", "#Y#", " # "] and lamp["key"] == {"#": cloud, "Y": gem}
    assert lamp["result"] == {"id": PREFIX + "yunfu_lantern", "count": 4}
    pack = read(DATA / "recipe/youzai/yunfu_block.json")
    unpack = read(DATA / "recipe/youzai/yunfu_from_block.json")
    assert pack["pattern"] == ["###"] * 3 and pack["key"] == {"#": gem} and pack["result"] == {"id": storage, "count": 1}
    assert unpack["ingredients"] == [storage] and unpack["result"] == {"id": gem, "count": 9}
    for recipe, item in (("yunfu_block", gem), ("yunfu_lantern", gem), ("yunfu_from_block", storage)):
        unlock = read(DATA / f"advancement/recipes/youzai/{recipe}.json")
        assert unlock["criteria"]["has_material"]["conditions"]["items"] == [{"items": [item]}]


def check_creatures(biomes):
    dimension = read(DATA / "dimension_type/youzai_world.json")
    assert dimension["has_skylight"] and dimension["default_clock"] == "minecraft:overworld"
    assert dimension["timelines"] == "#minecraft:in_overworld"
    assert dimension["monster_spawn_block_light_limit"] == 0
    assert dimension["monster_spawn_light_level"]["max_inclusive"] == 7
    assert not read(WORLDGEN / "noise_settings/youzai_world.json")["disable_mob_generation"]
    expected = {"creature": SPIRITS, "monster": SHADES}
    seen = set()
    for biome in biomes:
        data = read(WORLDGEN / f"biome/{biome}.json")
        spawns = data["attributes"]["minecraft:gameplay/natural_mob_spawns"]["argument"]["spawns_by_category"]
        assert {key for key, group in spawns.items() if group} == ({"monster"} if biome in CAVES else set(expected))
        for category, names in expected.items():
            for group in spawns[category]:
                name = path_of(group["type"])
                assert name in names and group["count"] > 0 and group["weight"] > 0
                seen.add(name)
        if biome in CAVES:
            assert not data["features"][9]
        else:
            assert {GEN + "cloud_vine", GEN + "shaded_banks"} <= set(data["features"][9])
    assert seen == SPIRITS | SHADES
    for key in seen:
        png = (ASSETS / f"textures/entity/youzai/{key}.png").read_bytes()
        assert struct.unpack(">II", png[16:24]) == (64, 64)
        assert read(DATA / f"loot_table/entities/{key}.json")["type"] == "minecraft:entity"


def read_template(name):
    """解析新旧结构模板及其方块实体。"""
    with gzip.open(DATA / f"structure/{name}.nbt", "rb") as stream:
        def number(fmt):
            return struct.unpack(">" + fmt, stream.read(struct.calcsize(">" + fmt)))[0]

        def string():
            return stream.read(number("H")).decode("utf-8")

        def unpack(tag):
            if tag == 10:
                obj = {}
                while (kind := number("B")):
                    key = string()
                    obj[key] = unpack(kind)
                return obj
            if tag == 9:
                kind = number("B")
                return [unpack(kind) for _ in range(number("i"))]
            if tag == 8:
                return string()
            if tag in (7, 11, 12):
                return stream.read(number("i") * {7: 1, 11: 4, 12: 8}[tag])
            return number({1: "b", 2: "h", 3: "i", 4: "q", 5: "f", 6: "d"}[tag])

        assert number("B") == 10
        string()
        return unpack(10)


def check_foundations(blocks):
    """模板池只给地面建筑配地基，飞船和高空云原神遗迹不接入。"""
    floating = {GEN + ship for ship in AIRSHIPS} | {PREFIX + "cloud_genshin_ruins"}
    templates = set()
    for path in (WORLDGEN / "template_pool").rglob("*.json"):
        for entry in read(path)["elements"]:
            element = entry["element"]
            location = element["location"]
            assert element["projection"] == "rigid" and location not in templates, path
            templates.add(location)
            if location in floating:
                assert element["processors"] == "minecraft:empty", path
                continue
            processor = path_of(element["processors"])
            data, = read(WORLDGEN / f"processor_list/{processor}.json")["processors"]
            assert data["processor_type"] == PREFIX + "foundation", path
            if data["material"].startswith(PREFIX):
                assert path_of(data["material"]) in blocks
            template = read_template(path_of(location))
            assert any(e["pos"][1] == 0 for e in template["blocks"]), location
            for e in template["blocks"]:
                nbt = e.get("nbt", {})
                if nbt.get("id") == "minecraft:jigsaw":
                    assert nbt["final_state"].count(":") == 1, (location, e["pos"])
    assert floating <= templates and len(templates) == 84
    anchor = read(WORLDGEN / "structure/the_nerther_teleport_anchor_ruins.json")
    assert anchor["start_height"] == {"absolute": 0} and anchor["ledge_offset_y"] == 0


def check_routes(name, blocks, size, chests, start=None):
    """从入口搜索有两格净空的路线，允许一级台阶和驿站的梯子。"""
    def clear(x, y, z):
        block = blocks.get((x, y, z), "air")
        return block in ("air", "rail", "ladder") or block.endswith("_carpet")

    def stand(x, y, z):
        return (0 <= x < size[0] and 0 <= z < size[2] and clear(x, y, z) and clear(x, y + 1, z)
                and (not clear(x, y - 1, z) or blocks.get((x, y, z)) == "ladder"
                     or blocks.get((x, y - 1, z)) == "ladder"))

    if start is None:
        start = (size[0] // 2 - (3 if name == "rain_apothecary" else 0), 13 if name in DUNGEONS else 2, 0)
    assert stand(*start), name
    reached = {start}
    todo = [start]
    while todo:
        x, y, z = todo.pop()
        for dx, dz in ((1, 0), (0, 1), (-1, 0), (0, -1), (0, 0)):
            for dy in (0, 1, -1):
                step = x + dx, y + dy, z + dz
                if step in reached or not stand(*step):
                    continue
                if dy == 1 and not clear(x, y + 2, z) or dy == -1 and not clear(x + dx, y + 1, z + dz):
                    continue
                reached.add(step)
                todo.append(step)
    for x, y, z in chests:
        assert clear(x, y + 1, z), (name, "箱盖被挡", x, y, z)
        assert any(abs(i - x) + abs(k - z) == 1 and abs(j - y) <= 1 for i, j, k in reached), (name, x, y, z)
    if name in CAVE_RUINS:
        w, _, d = size
        assert {(0, 2, d // 2), (w - 1, 2, d // 2), (w // 2, 2, d - 1)} <= reached, name


def check_expeditions(biomes):
    group = read(WORLDGEN / "structure_set/youzai/expeditions.json")
    assert {entry["structure"] for entry in group["structures"]} == {GEN + s for s in RUINS | DUNGEONS}
    assert group["placement"]["exclusion_zone"]["other_set"] == GEN + "pavilions"
    loot = DATA / "loot_table/chests/youzai"
    rare, = read(loot / "rare_wands.json")["pools"]
    assert rare["rolls"] == 1
    assert rare["entries"] == [{"type": "minecraft:empty", "weight": 998}] + [
        {"type": "minecraft:item", "weight": 1, "name": PREFIX + wand} for wand in ("67_staff", "gay_staff")]
    cave_set = read(WORLDGEN / "structure_set/youzai/cave_ruins.json")
    assert {e["structure"] for e in cave_set["structures"]} == {GEN + s for s in CAVE_RUINS}
    assert cave_set["placement"]["separation"] < cave_set["placement"]["spacing"]
    for name in RUINS | DUNGEONS | CAVE_RUINS.keys():
        config = read(WORLDGEN / f"structure/youzai/{name}.json")
        assert set(map(path_of, config["biomes"])) <= biomes
        assert config["start_pool"] == GEN + name
        pool = read(WORLDGEN / f"template_pool/youzai/{name}.json")
        assert [entry["element"]["location"] for entry in pool["elements"]] == [GEN + name]
        pools = read(loot / f"{name}.json")["pools"]
        if name in CAVE_RUINS:
            habitat, y, decorations = CAVE_RUINS[name]
            assert config["type"] == "minecraft:jigsaw" and config["step"] == "underground_structures"
            assert config["start_height"] == {"absolute": y} and "project_start_to_heightmap" not in config
            assert config["biomes"] == [PREFIX + habitat]
            assert len(pools) == 2 and all(p["rolls"] > 0 and p["entries"] for p in pools)
            assert "rare_wands" not in json.dumps(pools)
            check_decorations(habitat, decorations)
        else:
            assert config["project_start_to_heightmap"] == "WORLD_SURFACE_WG"
            assert len(pools) == 3 and pools[-1] == {"rolls": 1, "entries": [
                {"type": "minecraft:loot_table", "value": PREFIX + "chests/youzai/rare_wands"}]}
        template = read_template("youzai/" + name)
        palette = [state["id"].split(":")[1] for state in template["palette"]]
        blocks, chests, guards = {}, [], set()
        for entry in template["blocks"]:
            pos = tuple(entry["pos"])
            block = palette[entry["state"]]
            blocks[pos] = block
            if block == "chest":
                assert entry["nbt"]["LootTable"] == PREFIX + "chests/youzai/" + name
                assert "LootTableSeed" not in entry["nbt"]
                chests.append(pos)
            elif block == "spawner":
                assert entry["nbt"]["id"] == "minecraft:mob_spawner"
                guards.add(path_of(entry["nbt"]["SpawnData"]["entity"]["id"]))
        underground = name in DUNGEONS
        assert len(chests) == (3 if underground else 2)
        assert guards <= SHADES and len(guards) == (2 if underground else 0)
        if underground:
            assert config["start_height"]["absolute"] == -12 and "drifting_isles" not in map(path_of, config["biomes"])
            assert list(blocks.values()).count("deepslate_tile_stairs") == 36
        check_routes(name, blocks, template["size"], chests)


def check_exploration():
    """比较独立结构集的候选密度，核对入口、船舱、树屋阁楼与宝箱。"""
    voyages = read(WORLDGEN / "structure_set/youzai/airships.json")
    assert {e["structure"] for e in voyages["structures"]} == {GEN + ship for ship in AIRSHIPS}
    lodge = read(WORLDGEN / "structure_set/youzai/canopy_lodge.json")
    expeditions = read(WORLDGEN / "structure_set/youzai/expeditions.json")
    assert lodge["structures"] == [{"structure": GEN + LODGE, "weight": 1}]
    assert lodge["placement"]["spacing"] >= 8 * expeditions["placement"]["spacing"]
    assert lodge["placement"]["exclusion_zone"]["other_set"] == GEN + "expeditions"
    for name, start in (("sun_freighter", (0, 6, 8)), ("twin_moon_airship", (0, 5, 12)), (LODGE, (12, 2, 0))):
        data = read(WORLDGEN / f"structure/youzai/{name}.json")
        assert data["start_pool"] == GEN + name
        template = read_template("youzai/" + name)
        if name in AIRSHIPS:
            assert data["biomes"] == [PREFIX + "drifting_isles"] and "project_start_to_heightmap" not in data
            assert data["start_height"]["min_inclusive"]["absolute"] >= 246
            assert data["start_height"]["max_inclusive"]["absolute"] + template["size"][1] <= 320
        else:
            assert data["project_start_to_heightmap"] == "WORLD_SURFACE_WG"
        palette = [state["id"].split(":")[1] for state in template["palette"]]
        blocks = {tuple(e["pos"]): palette[e["state"]] for e in template["blocks"]}
        chests = [e for e in template["blocks"] if palette[e["state"]] == "chest"]
        assert len(chests) == 2
        for chest in chests:
            assert chest["nbt"] == {"id": "minecraft:chest", "LootTable": PREFIX + "chests/youzai/" + name}
        loot = read(DATA / f"loot_table/chests/youzai/{name}.json")
        assert loot["type"] == "minecraft:chest" and len(loot["pools"]) == 2
        assert all(p["rolls"] > 0 and p["entries"] for p in loot["pools"]) and "rare_wands" not in json.dumps(loot)
        check_routes(name, blocks, template["size"], [tuple(e["pos"]) for e in chests], start)
        if name in AIRSHIPS:
            other_side = (template["size"][0] - 1, start[1], start[2])
            check_routes(name, blocks, template["size"], [tuple(e["pos"]) for e in chests], other_side)


def check_decorations(biome, decorations):
    features = read(WORLDGEN / f"biome/{biome}.json")["features"][7]
    rule = "cave_strata" if biome in CAVES else "surface"
    assert PREFIX + biome in json.dumps(read(WORLDGEN / f"material_rule/youzai/{rule}.json"))
    for name in decorations:
        assert GEN + name in features
        placement = read(WORLDGEN / f"placed_feature/youzai/{name}.json")["placement"]
        assert placement[-1] == {"type": "minecraft:biome"}
        scan, = (p for p in placement if p["type"] == "minecraft:environment_scan")
        assert scan["target_condition"]["tag"] == PREFIX + "youzai_rocks"
        assert scan["allowed_search_condition"]["tag"] == "minecraft:air"


def check_languages(blocks, biomes):
    keys = {f"block.{MOD}.{b}" for b in blocks} | {f"biome.{MOD}.{b}" for b in biomes}
    keys.update((f"dimension.{MOD}.youzai_world", f"map.{MOD}.dimension.{MOD}.youzai_world",
                 f"tag.item.{MOD}.glowing_plants", f"tag.item.{MOD}.youzai_rocks", f"tag.block.{MOD}.youzai_rocks"))
    keys.update((f"item.{MOD}.homeward_pickaxe", f"screen.{MOD}.navigation.youzai_world", f"block.{MOD}.cloud_gate",
                 f"structure.{MOD}.cloud_gate_ruins", f"tag.block.{MOD}.cloud_gate_ground"))
    keys.update(f"item.{MOD}.cloud_compass{s}" for s in ("", ".tooltip", ".homeward"))
    keys.update(f"message.{MOD}.cloud_compass.{s}" for s in
                ("wrong_dimension", "cancelled", "unavailable", "loading", "unsafe", "arrived", "returned",
                 "gate_loading", "gate_unsafe", "gate_cooldown", "gate_arrived"))
    keys.update(f"entity.{MOD}.{name}" for name in SPIRITS | SHADES)
    keys.update(f"item.{MOD}.{egg}" for egg in SPAWN_EGGS)
    keys.update(f"item.{MOD}.{tree}" for tree in FRUIT_TREES)
    keys.update(f"block.{MOD}.hanging_{tree}" for tree in FRUIT_TREES)
    keys.update(f"item.{MOD}.{name}" for name in MILLET_ITEMS | {"yunfu"})
    keys.add(f"block.{MOD}.star_millet_crop")
    keys.update(f"structure.{MOD}.youzai.{name}" for name in RUINS | DUNGEONS | CAVE_RUINS.keys() | AIRSHIPS | {LODGE})
    keys.add(f"tag.block.{MOD}.youzai_habitat")
    langs = list((ASSETS / "lang").glob("*.json"))
    assert len(langs) == 10
    for file in langs:
        translations = read(file)
        assert all(translations.get(key) for key in keys), file
        groups = read(ASSETS.parent / "youzaiworldcore_item_groups/lang" / file.name)
        prefix = f"group.{MOD}.inventory_item_groups.youzai_"
        assert {k.removeprefix(prefix) for k, v in groups.items() if k.startswith(prefix) and v} == {
            "blocks", "tools_weapons", "materials", "food", "utilities", "spawn_eggs",
            "paintings", "kits", "enchantments"}, file
        assert f"itemGroup.{MOD}.youzai_realm" not in translations, file


def main():
    blocks = material_ids()
    check_models(blocks)
    check_gates()
    check_foundations(blocks)
    biomes = check_world()
    check_fruit_trees(biomes)
    check_star_millet(biomes - CAVES)
    check_terrain()
    check_decorations(SINKHOLES, {"sinkhole_vines"})
    check_clouds(biomes)
    check_creatures(biomes)
    check_expeditions(biomes)
    check_exploration()
    check_languages(blocks, biomes)
    recipes = list((DATA / "recipe/youzai").glob("*.json"))
    for file in recipes:
        result = read(file)["result"]
        if file.stem == "homeward_pickaxe":
            assert result["id"] == "minecraft:stone_pickaxe"
            rules = result["components"]["minecraft:tool"]["rules"]
            assert rules[0]["blocks"] == PREFIX + "yz_ore" and rules[0]["correct_for_drops"]
            assert rules[1] == {"blocks": "#minecraft:incorrect_for_stone_tool", "correct_for_drops": False}
        elif file.stem == "blast_furnace":
            assert result["id"] == "minecraft:blast_furnace"
        else:
            assert path_of(result["id"]) in blocks | {"cloud_compass", "yunfu"}, file
        unlock = read(DATA / "advancement/recipes/youzai" / file.name)
        assert unlock["rewards"]["recipes"] == [GEN + file.stem], file
    assert len(recipes) == 72
    print(f"悠哉世界资源验证通过，覆盖云环、天坑与地下洞厅、实体云与云浮、{len(biomes)} 个群系、星粟草与耕作、4 种果树、6 种生物及其刷怪蛋、36 种建筑、27 个箱子、4 座云渡门、{len(blocks)} 种方块、{len(recipes)} 条配方和 10 种语言。")


if __name__ == "__main__":
    main()
