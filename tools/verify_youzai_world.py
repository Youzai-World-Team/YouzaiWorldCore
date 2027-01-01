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


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def path_of(name):
    assert name.startswith(PREFIX), name
    return name.removeprefix(PREFIX)


def material_ids():
    stones = read(DATA / "tags/block/youzai_rocks.json")["values"]
    assert stones == read(DATA / "tags/item/youzai_rocks.json")["values"]
    blocks = {"homeward_stone", "loam", "pearl_sand", "tide_clay", "starbell", "dawn_lily",
              "golden_reed", "moon_fern", "snowdrop", "dusk_orchid", "silk_grass", "sea_thistle"}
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
    assert len(blocks) == 74
    return blocks


def check_models(blocks):
    models = set()
    for key in blocks:
        loot = read(DATA / f"loot_table/blocks/{key}.json")
        assert PREFIX + key in json.dumps(loot["pools"]), key
        states = read(ASSETS / f"blockstates/{key}.json")["variants"]
        if key.endswith("_slab"):
            assert set(states) == {"type=bottom", "type=top", "type=double"}
        if key.endswith(("_pillar", "_log")):
            assert set(states) == {"axis=x", "axis=y", "axis=z"}
        models.update(entry["model"] for entry in states.values())
    for key in blocks | {"cloud_compass"}:
        models.add(read(ASSETS / f"items/{key}.json")["model"]["model"])
    for name in models:
        model = read(ASSETS / f"models/{path_of(name)}.json")
        for texture in model["textures"].values():
            data = (ASSETS / f"textures/{path_of(texture)}.png").read_bytes()
            assert data[:8] == b"\x89PNG\r\n\x1a\n" and struct.unpack(">II", data[16:24]) == (16, 16), texture


def check_world():
    world = read(DATA / "dimension/youzai_world.json")
    generator = world["generator"]
    settings = read(WORLDGEN / f"noise_settings/{path_of(generator['settings'])}.json")
    assert settings["default_block"] == PREFIX + "cloudstone"
    assert settings["material_rule"] == GEN + "strata"
    entries = generator["biome_source"]["biomes"]
    biomes = {path_of(entry["biome"]) for entry in entries}
    pools = read(WORLDGEN / "structure_set/youzai/pavilions.json")["structures"]
    assert {entry["structure"] for entry in pools} == {GEN + b for b in biomes}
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
    assert len(biomes) == 8 and len(templates) == 24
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
    langs = list((ASSETS / "lang").glob("*.json"))
    assert len(langs) == 10
    for file in langs:
        translations = read(file)
        assert all(translations.get(key) for key in keys), file
        groups = read(ASSETS.parent / "youzaiworldcore_item_groups/lang" / file.name)
        assert groups.get(f"group.{MOD}.inventory_item_groups.youzai_realm"), file


def main():
    blocks = material_ids()
    check_models(blocks)
    check_gates()
    check_languages(blocks, check_world())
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
            assert path_of(result["id"]) in blocks | {"cloud_compass"}, file
        unlock = read(DATA / "advancement/recipes/youzai" / file.name)
        assert unlock["rewards"]["recipes"] == [GEN + file.stem], file
    assert len(recipes) == 69
    print("悠哉世界资源验证通过，覆盖 8 个群系、24 种建筑、4 座云渡门、74 种可采集方块、69 条配方和 10 种语言。")


if __name__ == "__main__":
    main()
