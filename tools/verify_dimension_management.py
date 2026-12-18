"""在隔离的 Fabric 26.3 服务端验证动态维度；使用已解析的依赖，不运行 Gradle 或修改开发存档。"""

import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import time
import verify_dimension_pools as runtime
from verify_java_types import classpath_from_ide, with_runtime_mods
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
AUDIT = 'top.csituka.youzaiworldcore.dimension.DimensionRuntimeAudit'


def check_client(java, temporary, libraries):
    directory = temporary / 'client-checks'
    directory.mkdir(parents=True, exist_ok=True)
    dependencies = runtime.server_libraries(libraries) + [Path(path) for path in libraries if 'minecraft-clientOnly' in Path(path).name]
    classpath = os.pathsep.join(map(str, dependencies))
    (directory / 'dimension-client-audit.mixins.json').write_text(json.dumps({
        'required': True, 'minVersion': '0.8', 'compatibilityLevel': 'JAVA_25',
        'package': 'top.csituka.youzaiworldcore.mixin.client',
        'client': ['dimension.ClientDimensionsAccessor'], 'injectors': {'defaultRequire': 1},
    }))
    for service in ('IMixinService', 'IGlobalPropertyService'):
        path = directory / ('META-INF/services/org.spongepowered.asm.service.' + service)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('yzui.audit.YzuiMixinService\n')
    files = [ROOT / 'src/verification/java/yzui/audit/YzuiMixinService.java', ROOT / 'src/verification/java/yzui/audit/DimensionClientMixinChecks.java',
             ROOT / 'src/main/java/top/csituka/youzaiworldcore/network/DimensionsPayload.java',
             ROOT / 'src/client/java/top/csituka/youzaiworldcore/client/dimension/DimensionNames.java',
             ROOT / 'src/client/java/top/csituka/youzaiworldcore/mixin/client/dimension/ClientDimensionsAccessor.java']
    subprocess.run([str(java / 'javac'), '-J-XX:-UsePerfData', '--release', '25', '-proc:none', '-encoding', 'UTF-8',
                    '-cp', classpath, '-d', str(directory), *map(str, files)], check=True)
    subprocess.run([str(java / 'java'), '-XX:-UsePerfData', '-cp', str(directory) + os.pathsep + classpath,
                    'yzui.audit.DimensionClientMixinChecks'], cwd=directory, check=True)


def run(launch, game, log, phase, timeout):
    with log.open('w') as output:
        process = subprocess.Popen([launch[0], '-Dyzwc.dimension.audit=' + phase, *launch[1:]],
                                   cwd=game, stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT, text=True)
        try:
            deadline = time.monotonic() + timeout
            while process.poll() is None and time.monotonic() < deadline:
                content = log.read_text(errors='replace')
                if 'DIMENSION AUDIT PASSED' in content or 'DIMENSION AUDIT FAILED' in content:
                    process.communicate('stop\n', timeout=45)
                    break
                time.sleep(0.5)
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
    content = log.read_text(errors='replace')
    if process.returncode != 0 or 'DIMENSION AUDIT PASSED' not in content or 'Encountered an unexpected exception' in content:
        print('\n'.join(content.splitlines()[-150:]))
        raise SystemExit('动态维度服务端验证失败：' + phase)
    print('动态维度服务端验证通过：' + phase, flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    parser.add_argument('--timeout', type=float, default=180)
    parser.add_argument('--keep-directory', type=Path, help='将隔离目录保留在指定位置以便检查日志')
    args = parser.parse_args()
    java = java_bin(args.java_home)
    libraries = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    temporary_context = tempfile.TemporaryDirectory(prefix='yzwc-dimension-runtime-')
    temporary = args.keep_directory.resolve() if args.keep_directory else Path(temporary_context.name)
    temporary.mkdir(parents=True, exist_ok=True)
    check_client(java, temporary, libraries)
    runtime.AUDIT = AUDIT
    classes = runtime.compile_sources(java, temporary, with_runtime_mods(libraries, ROOT / 'run/mods', temporary))
    dependencies = runtime.server_libraries(libraries)
    minecraft = next(path for path in dependencies if path.name.startswith('minecraft-common-'))
    launch = [str(java / 'java'), '-XX:-UsePerfData', '-Xmx2300m', '-Dfabric.development=true',
              '-Dfabric.gameJarPath=' + str(minecraft), '-Dfabric.defaultModDistributionNamespace=official',
              '-Dfabric.defaultMixinRemapType=static', '-cp', os.pathsep.join(map(str, [classes, *dependencies])),
              'net.fabricmc.loader.impl.launch.knot.KnotServer', 'nogui']
    game = temporary / 'game'
    config = game / 'yzwc/server/config/global_settings.json'
    config.parent.mkdir(parents=True, exist_ok=True)
    config.write_text(json.dumps({
        'api_module': {'enabled': False},
        'update_module': {'enabled': False, 'check_on_startup_server': False},
        'dimensional_inventories_module': {'pools': [
            {'id': 'survival_world_pool', 'displayName': 'Native', 'gameMode': 'survival', 'dimensions': ['minecraft:overworld']},
            {'id': 'parent_pool', 'displayName': 'Parent', 'gameMode': 'survival', 'dimensions': ['audit:main']},
            {'id': 'child_pool', 'displayName': 'Child', 'gameMode': 'creative', 'dimensions': ['audit:child', 'audit:end']},
        ]},
    }), encoding='utf-8')
    (game / 'eula.txt').write_text('eula=true\n')
    (game / 'server.properties').write_text(
        'server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n')
    for phase in ('create', 'import', 'player', 'restart'):
        run(launch, game, temporary / (phase + '.log'), phase, args.timeout)
        if phase == 'create':
            # 模拟新增模块前的已完成备份：八个旧模块及完成标记保留，不提供维度模块归档。
            legacy = game / 'world/data/yzwc/backup/dimension_management_module/backups'
            archives = list(legacy.glob('*.zip'))
            assert archives, '没有生成维度配置全局备份'
            for archive in archives:
                archive.unlink()
    print('动态维度生命周期、原版传送、实体筛选和存档升级验收完成', flush=True)
    temporary_context.cleanup()


if __name__ == '__main__':
    main()
