"""在独立 Fabric 26.3 服务端验证手册指令、奖励、世界持久化和重启，不运行 Gradle。"""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import shutil
import tempfile
from zipfile import ZipFile
from verify_logging import java_bin
from verify_guide_book_runtime import libraries, ROOT, P


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path)
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    with tempfile.TemporaryDirectory(prefix="yzwc-guide-server-") as directory:
        temp = Path(directory)
        libs = libraries(temp)
        classes = temp / "classes"
        classes.mkdir()
        # 登录认证属于既有模块，本测试只替换登录边界，手册和奖励均运行真实生产代码。
        auth = temp / "AuthPlayerHelper.java"
        auth.write_text("package top.csituka.youzaiworldcore.account.util; public final class AuthPlayerHelper { public static boolean shouldBlockActions(net.minecraft.server.level.ServerPlayer player) { return false; } }")
        main = ROOT / "src/main/java" / P
        files = [*sorted((main / "guidebook").glob("*.java")), main / "network/GuideBookPackets.java", main / "config/GlobalSettings.java",
                 main / "luckperms/LuckPermsHelper.java", ROOT / "src/verification/java/top/csituka/youzaiworldcore/guidebook/GuideServerAudit.java", auth]
        files += sorted((main / "mixin/guidebook").glob("*.java"))
        cp = os.pathsep.join(map(str, [classes, ROOT / "build/classes/java/main", *libs]))
        subprocess.run([str(binary / "javac"), "--release", "25", "-proc:none", "-encoding", "UTF-8", "-cp", cp,
                        "-d", str(classes), *map(str, files)], check=True)
        (classes / "fabric.mod.json").write_text(json.dumps({"schemaVersion": 1, "id": "guide_book_audit", "version": "1.0.0", "environment": "server",
                                                            "entrypoints": {"main": ["top.csituka.youzaiworldcore.guidebook.GuideServerAudit"]}, "mixins": ["guide-audit.mixins.json"],
                                                            "depends": {"fabricloader": ">=0.20.1", "minecraft": "26.3", "fabric-api": "*"}}))
        (classes / "guide-audit.mixins.json").write_text(json.dumps({"required": True, "minVersion": "0.8", "compatibilityLevel": "JAVA_25",
                                                                  "package": "top.csituka.youzaiworldcore.mixin.guidebook", "mixins": ["GuideAdvancementMixin", "GuideCraftingMixin", "GuideInventoryMixin", "GuidePickupMixin"],
                                                                  "injectors": {"defaultRequire": 1}}))
        properties = dict(re.findall(r"^([^#\s=]+)=(.*)$", (ROOT / "gradle.properties").read_text(), re.M))
        cache = Path.home() / ".gradle/caches/modules-2/files-2.1"
        fabric = next(p for p in (cache / "net.fabricmc.fabric-api/fabric-api" / properties["fabric_version"]).rglob("*.jar") if not p.name.endswith(("-sources.jar", "-javadoc.jar")))
        # 使用未经 Loom 接口注入的原版参考 JAR；缓存的开发 JAR 还依赖其他模组注入的接口。
        minecraft = ROOT / "minecraft_jar/26.3/26.3.jar"
        runtime = [fabric, minecraft]
        for library in libs:
            library = Path(library)
            if "minecraft-clientOnly" in library.name or "minecraft-common" in library.name or temp in library.parents: continue
            with ZipFile(library) as archive:
                if "fabric.mod.json" in archive.namelist() and "fabric-loader" not in library.name: continue
            runtime.append(library)
        launch = [str(binary / "java"), "-XX:-UsePerfData", "-Xmx1800m", "-Dfabric.development=true", "-Dfabric.gameJarPath=" + str(minecraft),
                  "-Dfabric.defaultModDistributionNamespace=official", "-Dfabric.defaultMixinRemapType=static", "-cp",
                  os.pathsep.join(map(str, [classes, ROOT / "build/classes/java/main", *runtime])), "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"]
        game = temp / "game"
        pack = game / "world/datapacks/guide_audit"
        pack.mkdir(parents=True)
        (game / "eula.txt").write_text("eula=true\n")
        (game / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\nlevel-type=minecraft:flat\ngenerator-settings={\"layers\":[{\"height\":1,\"block\":\"minecraft:bedrock\"},{\"height\":2,\"block\":\"minecraft:dirt\"},{\"height\":1,\"block\":\"minecraft:grass_block\"}],\"biome\":\"minecraft:plains\"}\n")
        (pack / "pack.mcmeta").write_text(json.dumps({"pack": {"description": "Guide framework test", "min_format": 121, "max_format": 121}}))
        production = ROOT / "src/main/resources/data/youzaiworldcore/guide_book"
        if production.is_dir(): shutil.copytree(production, pack / "data/youzaiworldcore/guide_book")
        route = pack / "data/audit/guide_book/route/test.json"
        route.parent.mkdir(parents=True)
        route.write_text(json.dumps({"title": "测试路线"}))
        function = pack / "data/audit/function/complete.mcfunction"
        function.parent.mkdir(parents=True)
        function.write_text("yzwc guide_book criterion @a audit:root ready\n")
        for name, parents in [("root", []), ("left", [["audit:root"]]), ("right", [["audit:root"]]), ("merge", [["audit:left"], ["audit:right"]])]:
            target = pack / f"data/audit/guide_book/node/{name}.json"
            target.parent.mkdir(parents=True, exist_ok=True)
            rewards = [{"type": "item", "id": "minecraft:bread", "count": 2}]
            if name == "root": rewards += [{"type": "levels", "amount": 1}, {"type": "effect", "id": "minecraft:speed", "duration": 600}]
            criterion = {"type": "minecraft:inventory", "item": "minecraft:bread"} if name == "left" else (
                {"type": "minecraft:event", "event": "minecraft:craft_item", "subject": "minecraft:bread"} if name == "right" else {"type": "minecraft:manual"})
            target.write_text(json.dumps({"route": "audit:test", "title": name, "description": "测试框架，不属于正式路线", "icon": {"id": "minecraft:book"},
                                          "criteria": {"ready": criterion}, "parents": parents, "experience": 5, "rewards": rewards}))
        for phase in ("write", "restart", "bad_data"):
            if phase == "bad_data":
                player_data = game / "world/data/yzwc/data/guide_book_module/f9e4f920-3a26-4c01-9000-000000000001.json"
                broken = json.loads(player_data.read_text())
                broken["guide_book_module"]["progress"]["nodes"]["audit:root"]["rewards"]["manualEnabled"] = "broken"
                player_data.write_text(json.dumps(broken))
            log = temp / (phase + ".log")
            command = [launch[0], "-Dyzwc.guide.audit=" + phase, *launch[1:]]
            with log.open("w") as output:
                process = subprocess.Popen(command, cwd=game, stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT, text=True)
                try: process.wait(timeout=100)
                except subprocess.TimeoutExpired:
                    process.kill(); process.wait()
            content = log.read_text(errors="replace")
            if phase == "bad_data":
                assert "GUIDE SERVER AUDIT FAILED" in content and "ConfigFormatException" in content, content[-3000:]
                assert player_data.with_name(player_data.name + ".error").is_file()
                assert json.loads(player_data.read_text())["guide_book_module"]["progress"]["nodes"] == {}
                print("bad_data：坏数据隔离、重建默认文件及抛出错误验证通过。", flush=True)
                continue
            if process.returncode != 0 or "GUIDE SERVER AUDIT PASSED" not in content or "GUIDE SERVER AUDIT FAILED" in content:
                (Path("/tmp") / "yzwc-guide-server-last.log").write_text(content)
                print("\n".join(content.splitlines()[-70:]))
                raise SystemExit("手册服务端验证失败：" + phase)
            marker = next(line for line in content.splitlines() if "GUIDE SERVER AUDIT PASSED" in line)
            print(phase + "：" + marker, flush=True)


if __name__ == "__main__":
    try: main()
    except subprocess.CalledProcessError as error: raise SystemExit(f"手册服务端验证失败：退出码 {error.returncode}") from None
