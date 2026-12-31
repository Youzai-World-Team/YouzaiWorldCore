"""精妙背包离线核验：读取实际 JAR 的签名、继承关系和注入调用。

不编译、不启动游戏、不下载依赖；不能替代实际 Mixin 变换与游戏内验收。
"""

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile

sys.dont_write_bytecode = True
from verify_yzui_workstations import describe, java_types, validate_arguments

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/client/java/top/csituka/youzaiworldcore"
COMPAT = CLIENT / "mixin/client/compat"
MC = "net.minecraft.client.gui.GuiGraphicsExtractor"


def annotations(source):
    """读取完整注解，包括 @At 的嵌套括号；再读取紧随其后的方法声明。"""
    for start in re.finditer(r"@(Inject|WrapOperation|WrapMethod|ModifyVariable)\(", source):
        depth = 1
        quoted = False
        escaped = False
        end = start.end()
        while depth:
            char = source[end]
            if escaped:
                escaped = False
            elif char == "\\" and quoted:
                escaped = True
            elif char == '"':
                quoted = not quoted
            elif not quoted:
                depth += (char == "(") - (char == ")")
            end += 1
        header = re.match(r"\s*private\s+(?:static\s+)?([\w<>?,.]+)\s+([\w$]+)\((.*?)\)\s*\{",
                          source[end:], re.S)
        assert header, f"无法读取注入方法：{source[start.start():end]}"
        yield start[1], source[start.start():end], header[1], header[2], header[3]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path)
    parser.add_argument("--core", type=Path)
    parser.add_argument("--backpacks", type=Path)
    args = parser.parse_args()
    javap = args.java_home / "bin/javap" if args.java_home else shutil.which("javap")
    assert javap and Path(javap).is_file(), "请通过 --java-home 指定含 javap 的 JDK 25"
    core = args.core or next(iter(sorted((ROOT / "run/mods").glob("sophisticatedcore-*.jar"))), None)
    backpacks = args.backpacks or next(iter(sorted((ROOT / "run/mods").glob("sophisticatedbackpacks-*.jar"))), None)
    minecraft = ROOT / "minecraft_jar/26.3/26.3.jar"
    if not minecraft.is_file():
        minecraft = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle')) / 'caches/fabric-loom/26.3/minecraft-client.jar'
    assert core and core.is_file() and backpacks and backpacks.is_file() and minecraft.is_file(), "缺少参考 JAR"
    classpath = os.pathsep.join(map(str, (core, backpacks, minecraft)))
    cache = {}
    parents = {}

    def methods(name):
        if name not in cache:
            cache[name] = describe(javap, classpath, name)
            output = subprocess.run([str(javap), "-p", "-classpath", classpath, name],
                                    capture_output=True, text=True, check=True).stdout
            declaration = next((line for line in output.splitlines() if " class " in line), "")
            while re.search(r"<[^<>]*>", declaration):
                declaration = re.sub(r"<[^<>]*>", "", declaration)
            parent = re.search(r"\bextends ([\w.]+)", declaration)
            parents[name] = parent[1] if parent else None
        return cache[name]

    def entry(name, selector):
        method, sep, suffix = selector.partition("(")
        options = methods(name).get(method, [])
        if sep:
            options = [item for item in options if item[0] == "(" + suffix]
        assert len(options) == 1, f"目标方法缺失或不唯一：{name}.{selector}"
        return options[0]

    def ancestors(name):
        result = {"Object"}
        current = name
        while current:
            methods(current)
            result.add(current.rsplit(".", 1)[-1])
            current = parents[current]
        return result

    config = json.loads((ROOT / "src/client/resources/youzaiworldcore.client.mixins.json").read_text())
    files = sorted(COMPAT.glob("Sophisticated*YzuiMixin.java"))
    files += [COMPAT / "SophisticatedPositionAccessor.java", COMPAT / "SophisticatedWidgetAccessor.java"]
    checks = 0
    for file in files:
        source = file.read_text()
        assert config["client"].count("compat." + file.stem) == 1, f"Mixin 未唯一注册：{file.stem}"
        target_section = source.split("@Mixin(", 1)[1].split("public ", 1)[0]
        targets = re.findall(r'"(net\.[\w.]+)"', target_section)
        if not targets:
            assert "GuiGraphicsExtractor.class" in target_section
            targets = [MC]
        else:
            assert "@Pseudo" in source and "remap = false" in target_section, file.stem
        assert not re.search(r"^import net\.p3pp3rf1y\.", source, re.M), "可选模组不能成为编译依赖"
        for target in targets:
            for kind, annotation, returns, handler, arguments in annotations(source):
                selector = re.search(r'method = "([^"]+)"', annotation)[1]
                descriptor, bytecode = entry(target, selector)
                if kind == "Inject":
                    callback = "CallbackInfo" if descriptor.endswith("V") else "CallbackInfoReturnable"
                    expected = java_types(descriptor.split(")")[0]) + [callback]
                    validate_arguments(arguments, expected, {"Position": {"Object"}}, handler)
                    assert returns == "void", handler
                elif kind == "WrapMethod":
                    expected = java_types(descriptor.split(")")[0]) + ["Operation"]
                    validate_arguments(arguments, expected, {}, handler)
                    assert returns == java_types(descriptor.split(")")[1])[0], handler
                elif kind == "WrapOperation":
                    call = re.search(r'target = "L([^;]+);(\w+)(\([^\"]+)"', annotation)
                    owner, method, call_descriptor = call.groups()
                    reference = "// Method " + owner + "." + method + ":" + call_descriptor
                    hits = [line for line in bytecode.splitlines() if reference in line]
                    ordinal = re.search(r"ordinal = (\d+)", annotation)
                    assert hits and (not ordinal or int(ordinal[1]) < len(hits)), handler
                    receiver = target if all("invokespecial" in line for line in hits) else owner.replace("/", ".")
                    expected = [receiver.rsplit(".", 1)[-1]] + java_types(call_descriptor.split(")")[0]) + ["Operation"]
                    validate_arguments(arguments, expected, {receiver.rsplit(".", 1)[-1]: ancestors(receiver)}, handler)
                    assert returns == java_types(call_descriptor.split(")")[1])[0], handler
                elif kind == "ModifyVariable":
                    types = java_types(descriptor.split(")")[0])
                    assert returns in types and arguments.strip().split()[0] == returns, handler
                    if "ordinal = 2" in annotation:
                        assert types.count("int") == 3, handler
                checks += 1
            for name, return_type in re.findall(r'@Invoker\("([^"]+)"\) (\w+) ', source):
                descriptor, _ = entry(target, name)
                assert java_types(descriptor) == [return_type], name
                checks += 1
            for shadow_type, shadow_name in re.findall(r"@Shadow(?:\([^)]*\))? (?:@Final )?(?:protected|private) (\w+) (\w+);", source):
                output = subprocess.run([str(javap), "-p", "-classpath", classpath, target],
                                        capture_output=True, text=True, check=True).stdout
                assert re.search(r"\b" + shadow_type + " " + shadow_name + r";", output), shadow_name
                checks += 1

    # 两个实际游戏内 Screen 均继承被注入的公共类，避免遗漏设置屏或只给主背包换肤。
    with zipfile.ZipFile(backpacks) as archive:
        screens = [name[:-6].replace("/", ".") for name in archive.namelist()
                   if "/client/" in name and name.endswith("Screen.class")]
    assert set(screens) == {
        "net.p3pp3rf1y.sophisticatedbackpacks.client.gui.BackpackScreen",
        "net.p3pp3rf1y.sophisticatedbackpacks.client.gui.BackpackSettingsScreen"}, screens
    style = (CLIENT / "client/render/YzuiSophisticatedStyle.java").read_text()
    for screen in screens:
        methods(screen)
        assert parents[screen] in {
            "net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase",
            "net.p3pp3rf1y.sophisticatedcore.client.gui.SettingsScreen"}
        assert screen in style, screen

    # 衔接检查依赖真实插件字节码：动态宽度、背景调用、槽位遮盖仍由 Core 执行。
    crafting = "net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeTab"
    _, code = entry(crafting, "renderBg")
    assert "ICraftingUIPart.getWidth:()I" in code
    assert "GuiHelper.renderSlotsBackground:" in code
    assert "slotIsNotCoveredAt" in methods(crafting)
    for owner in ("StorageScreenBase", "SettingsScreen"):
        _, code = entry("net.p3pp3rf1y.sophisticatedcore.client.gui." + owner, "extractBackground")
        assert "settingsTabControl:" in code and "drawSlotBg:" in code
    context = (COMPAT / "SophisticatedScreenYzuiMixin.java").read_text()
    assert "finally" in context and "restore(previous)" in context
    assert "client.player == null || client.level == null" in context
    assert "guiWidth - titleLabelX - 32" in context and "titleLabelY >= 0" in context
    assert "slot.x < -256" in context and "slot.isActive()" in context
    assert "isBackpack(screen) && YzuiTheme.enabled()" in style
    assert "ACTIVE.remove()" in style
    assert "Class.forName" not in style
    keybind = (COMPAT / "SophisticatedBackpackKeybindMixin.java").read_text()
    assert keybind.index("slot == null") < keybind.index("slot.container"), "快捷键空槽位保护缺失"
    # 纹理白名单不捕获进度、液体、电量或图标的实际 UV。
    assert "u == 100" not in style and "u == 99" not in style and "u == 47" not in style
    assert "w == 68 && h == 54" in style and 'equals("textures/gui/gui_controls.png")' in style
    for source_file in files:
        text = source_file.read_text()
        for forbidden in ("slotClicked(", "mouseClicked(", "mouseDragged(", "setPosition(", "nextStratum("):
            assert forbidden not in text, f"视觉桥接不能接管输入、位置或层级：{source_file.name}"
    print(f"通过：{len(files)} 个 Mixin 注册与可选依赖隔离、{checks} 项实际签名/注入核验。")
    print("通过：两个背包屏幕覆盖、插件动态宽度与叠加、世界卸载/空槽位及上下文恢复检查。")
    print(f"参考版本：{core.name} / {backpacks.name}")
    print("本工具只核验签名；实际变换另运行 verify_yzui_mod_mixins.py，游戏内视觉仍需验收。")


if __name__ == "__main__":
    main()
