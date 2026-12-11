"""核对正式手册中的物品、进度、结构、配方与跨路线依赖，依据目标版本及实际模组 JAR。"""
import argparse
import json
from pathlib import Path

from generate_guide_book import ROOT, outputs, read_jar


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mods", type=Path, default=Path("/home/zxabinbina/下载/mods"))
    parser.add_argument("--data", type=Path, default=ROOT / "src/main/resources/data/youzaiworldcore/guide_book")
    args = parser.parse_args()
    catalog = {"minecraft": read_jar(ROOT / "minecraft_jar/26.3/26.3.jar")}
    for path in sorted(args.mods.glob("*.jar")):
        data = read_jar(path)
        catalog[data["meta"]["id"]] = data
    items = set().union(*(data["items"] for data in catalog.values()))
    advancements = {key for data in catalog.values() for key in data["advancements"]}
    structures = set().union(*(data["structures"] for data in catalog.values()))
    craftable = {item for data in catalog.values() for recipe in data["recipes"].values() for item in outputs(recipe)}

    def definitions(folder):
        return {"youzaiworldcore:" + path.relative_to(args.data / folder).as_posix()[:-5]: json.loads(path.read_text())
                for path in sorted((args.data / folder).rglob("*.json"))}

    routes, nodes = definitions("route"), definitions("node")
    errors, checks = [], 0
    for id, node in nodes.items():
        references = [("图标", node["icon"]["id"], items)]
        references += [("配方输出", ref["item"], craftable) for ref in node.get("references", []) if ref["type"] == "recipe"]
        references += [("物品奖励", ref["id"], items) for ref in node.get("rewards", []) if ref["type"] == "item"]
        for condition in node["criteria"].values():
            if condition["type"] == "minecraft:advancement": references.append(("进度", condition["id"], advancements))
            if condition["type"] == "minecraft:structure": references.append(("结构", condition["id"], structures))
            if condition["type"] == "minecraft:inventory" and "item" in condition:
                references.append(("持物", condition["item"], items))
            if condition["type"] == "minecraft:event" and condition.get("event") == "minecraft:craft_item" and "subject" in condition:
                references.append(("合成", condition["subject"], items))
        for kind, value, available in references:
            checks += 1
            if value not in available: errors.append(f"{id}：{kind}引用不存在：{value}")
        own_mods = set(routes[node["route"]].get("required_mods", []))
        for group in node.get("parents", []):
            for parent in group:
                checks += 1
                if parent not in nodes:
                    errors.append(f"{id}：前置节点不存在：{parent}")
                    continue
                needs = set(routes[nodes[parent]["route"]].get("required_mods", []))
                if not needs <= own_mods:
                    errors.append(f"{id}：未声明前置路线所需模组：{sorted(needs - own_mods)}")
    coverage = json.loads((ROOT / "docs/GUIDE_BOOK_COVERAGE.json").read_text())
    actual = {id.split(":", 1)[1]: sum(node["route"] == id for node in nodes.values()) for id in routes}
    if coverage["routes"] != len(routes) or coverage["nodes"] != len(nodes) or coverage["coverage"] != actual:
        errors.append("覆盖清单与正式数据不一致")
    if any(count == 0 for count in actual.values()): errors.append("存在空路线")
    if errors: raise SystemExit("指引来源检查失败：\n" + "\n".join(errors))
    print(f"实际 JAR 引用检查通过：{checks} 项，{len(routes)} 条路线，{len(nodes)} 个节点。")
    print("物品模型、进度、结构和配方输出均有资源证据；模组真实运行注册仍需整合包验收。")


if __name__ == "__main__":
    main()
