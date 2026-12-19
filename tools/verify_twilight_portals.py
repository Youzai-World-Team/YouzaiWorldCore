"""使用实际暮色 JAR 验证可选 Mixin、维度绑定、激活与往返，不运行 Gradle 或修改开发存档。"""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
import verify_dimension_pools as runtime
from verify_java_types import classpath_from_ide, with_runtime_mods
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
AUDIT = 'top.csituka.youzaiworldcore.dimension.TwilightDimensionRuntimeAudit'


def run(launch, game, log, phase, timeout):
    with log.open('w') as output:
        process = subprocess.Popen([launch[0], '-Dyzwc.twilight.audit=' + phase, *launch[1:]], cwd=game,
                                   stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT, text=True)
        try:
            deadline = time.monotonic() + timeout
            while process.poll() is None and time.monotonic() < deadline:
                text = log.read_text(errors='replace')
                if 'TWILIGHT AUDIT PASSED' in text or 'TWILIGHT AUDIT FAILED' in text:
                    process.communicate('stop\n', timeout=45)
                    break
                time.sleep(0.5)
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
    text = log.read_text(errors='replace')
    if process.returncode or 'TWILIGHT AUDIT PASSED' not in text or 'Encountered an unexpected exception' in text:
        print('\n'.join(text.splitlines()[-120:]))
        raise SystemExit('暮色森林传送门验证失败：' + phase)
    print(next(line for line in text.splitlines() if 'TWILIGHT AUDIT PASSED' in line), flush=True)


def game_config(directory):
    directory.mkdir(parents=True, exist_ok=True)
    path = directory / 'yzwc/server/config/global_settings.json'
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({
        'api_module': {'enabled': False},
        'update_module': {'enabled': False, 'check_on_startup_server': False},
        'dimensional_inventories_module': {'pools': [
            {'id': 'survival_world_pool', 'displayName': 'Native', 'gameMode': 'survival', 'dimensions': ['minecraft:overworld']},
            {'id': 'parent_pool', 'displayName': 'Parent', 'gameMode': 'survival', 'dimensions': ['audit:tf_main']},
            {'id': 'forest_pool', 'displayName': 'Forest', 'gameMode': 'creative', 'dimensions': ['audit:tf_child']},
        ]},
    }), encoding='utf-8')
    (directory / 'eula.txt').write_text('eula=true\n')
    (directory / 'server.properties').write_text(
        'server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--twilight-jar', type=Path)
    parser.add_argument('--timeout', type=float, default=180)
    parser.add_argument('--keep-directory', type=Path)
    args = parser.parse_args()
    java = java_bin(args.java_home)
    candidates = sorted((ROOT / 'run/mods').glob('twilightforest*.jar'))
    jar = args.twilight_jar or (candidates[-1] if candidates else None)
    if jar is None or not jar.is_file(): parser.error('需要已安装的暮色森林 JAR，可使用 --twilight-jar 指定')
    libraries = classpath_from_ide()
    with tempfile.TemporaryDirectory(prefix='yzwc-twilight-') as generated:
        temporary = args.keep_directory.resolve() if args.keep_directory else Path(generated)
        temporary.mkdir(parents=True, exist_ok=True)
        mods = temporary / 'mods'
        mods.mkdir(exist_ok=True)
        shutil.copy2(jar, mods / jar.name)
        present = runtime.server_libraries(with_runtime_mods(libraries, mods, temporary))
        runtime.AUDIT = AUDIT
        classes = runtime.compile_sources(java, temporary, present)
        minecraft = next(path for path in present if path.name.startswith('minecraft-common-'))
        for mode, phases in [('absent', ['absent']), ('present', ['present', 'restart'])]:
            dependencies = present if mode == 'present' else runtime.server_libraries(libraries)
            game = temporary / mode
            game_config(game)
            launch = [str(java / 'java'), '-XX:-UsePerfData', '-Xmx2300m', '-Dfabric.development=true',
                      '-Dfabric.gameJarPath=' + str(minecraft), '-Dfabric.defaultModDistributionNamespace=official',
                      '-Dfabric.defaultMixinRemapType=static', '-cp', os.pathsep.join(map(str, [classes, *dependencies])),
                      'net.fabricmc.loader.impl.launch.knot.KnotServer', 'nogui']
            for phase in phases:
                run(launch, game, temporary / (phase + '.log'), phase, args.timeout)
    print('暮色缺失兼容、真实激活与传送、绑定限制及重启恢复验证完成', flush=True)


if __name__ == '__main__':
    main()
