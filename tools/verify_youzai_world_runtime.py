"""在隔离的 Fabric 26.3 服务端验收地形、树冠、模板支撑、战利品与创造栏分组。"""

import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile

import verify_dimension_pools as runtime
from verify_java_types import classpath_from_ide, with_runtime_mods
from verify_logging import java_bin


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path)
    parser.add_argument("--classpath-file", type=Path)
    parser.add_argument("--timeout", type=float, default=200)
    args = parser.parse_args()
    java = java_bin(args.java_home)
    libraries = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    with tempfile.TemporaryDirectory(prefix="yzwc-terrain-") as directory:
        temp = Path(directory)
        runtime.AUDIT = "top.csituka.youzaiworldcore.worldgen.YouzaiWorldgenAudit"
        classes = runtime.compile_sources(java, temp, with_runtime_mods(libraries, runtime.ROOT / "run/mods", temp))
        jars = runtime.server_libraries(libraries)
        minecraft = next(path for path in jars if path.name.startswith("minecraft-common-"))
        game = temp / "game"
        config = game / "yzwc/server/config/global_settings.json"
        config.parent.mkdir(parents=True)
        config.write_text(json.dumps({
            "api_module": {"enabled": False},
            "update_module": {"enabled": False, "check_on_startup_server": False},
        }), encoding="utf-8")
        (game / "eula.txt").write_text("eula=true\n")
        (game / "server.properties").write_text(
            "server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n"
            "level-seed=622606\nmax-tick-time=-1\n")
        result = subprocess.run([
            java / "java", "-XX:-UsePerfData", "-Xmx2300m", "-Dfabric.development=true",
            "-Dfabric.gameJarPath=" + str(minecraft), "-Dfabric.defaultModDistributionNamespace=official",
            "-Dfabric.defaultMixinRemapType=static", "-cp", os.pathsep.join(map(str, [classes, *jars])),
            "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui",
        ], cwd=game, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=args.timeout)
        if result.returncode or "悠哉世界地形验收通过" not in result.stdout:
            print("\n".join(result.stdout.splitlines()[-120:]))
            raise SystemExit("悠哉世界地形验收失败")
        for line in result.stdout.splitlines():
            if "[YouzaiWorldgenAudit]" in line:
                print(line)


if __name__ == "__main__":
    main()
