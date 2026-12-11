"""使用已构建模组和实际依赖检查 Mixin；按端串行运行，不启动游戏。"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from verify_java_types import classpath_from_ide
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--side', required=True, choices=('server', 'client'))
    parser.add_argument('--target', help='仅检查指定类，例如 net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen')
    parser.add_argument('--heap-limit', default='256m')
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    java = java_bin(args.java_home)
    classes = [ROOT / 'build/classes/java/client', ROOT / 'build/classes/java/main']
    assert all(path.is_dir() for path in classes), '请先构建模组并执行 exportVerificationClasspath'
    classpath = os.pathsep.join(map(str, [*classes, ROOT / 'src/client/resources', ROOT / 'src/main/resources',
                                         *classpath_from_ide()]))
    with tempfile.TemporaryDirectory(prefix='yzwc-mixin-audit-') as temporary:
        directory = Path(temporary)
        subprocess.run([str(java / 'javac'), '-J-Xmx128m', '-proc:none', '--release', '25', '-cp', classpath,
                        '-d', str(directory), str(ROOT / 'tools/YzuiMixinService.java'),
                        str(ROOT / 'tools/MinecraftMixinAudit.java')], check=True)
        for service in ('IMixinService', 'IGlobalPropertyService'):
            path = directory / ('META-INF/services/org.spongepowered.asm.service.' + service)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text('yzui.audit.YzuiMixinService\n')
        command = [str(java / 'java'), '-Xmx' + args.heap_limit, '-XX:MaxMetaspaceSize=128m',
                   '-XX:ReservedCodeCacheSize=32m', '-XX:+UseSerialGC', '-cp', str(directory) + os.pathsep + classpath,
                   'yzui.audit.MinecraftMixinAudit', args.side, str(args.output or directory / 'transformed')]
        if args.target:
            command.append(args.target)
        subprocess.run(command, check=True)


if __name__ == '__main__':
    main()
