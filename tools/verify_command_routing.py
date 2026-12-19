"""对实际 Fabric 客户端执行器复现 /yzwc 第5字符错误并验证真实 Mixin 修复，不运行 Gradle。"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
from verify_java_types import classpath_from_ide
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
P = 'top/csituka/youzaiworldcore'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    libraries = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    mixins = json.loads((ROOT / 'src/client/resources/youzaiworldcore.client.mixins.json').read_text())
    assert mixins['client'].count('ClientCommandSuggestionsMixin') == 1, '命令分流 Mixin 必须在发行配置中注册一次'
    with tempfile.TemporaryDirectory(prefix='yzwc-command-routing-') as temporary:
        output = Path(temporary)
        classpath = os.pathsep.join(map(str, [output, ROOT / 'build/classes/java/main',
                                             ROOT / 'build/classes/java/client', *libraries]))
        sources = [ROOT / 'src/verification/java/yzui/audit' / name for name in
                   ['YzuiMixinService.java', 'YzwcCommandRoutingChecks.java']]
        sources += [ROOT / 'src/client/java' / P / name for name in
                    ['command/YzwcClientCommandRouting.java', 'command/ChatStyleClientCommand.java',
                     'command/DynamicLightsClientCommand.java', 'client/netmusic/NetMusicClientCommand.java',
                     'highlightitem/HighLightCommands.java', 'highlightitem/Colors.java',
                     'mixin/client/ClientCommandSuggestionsMixin.java']]
        subprocess.run([str(binary / 'javac'), '-J-XX:-UsePerfData', '--release', '25', '-proc:none',
                        '-encoding', 'UTF-8', '-cp', classpath, '-d', str(output), *map(str, sources)], check=True)
        (output / 'command-routing-audit.mixins.json').write_text(json.dumps({
            'required': True, 'minVersion': '0.8', 'compatibilityLevel': 'JAVA_25',
            'package': 'top.csituka.youzaiworldcore.mixin.client', 'client': ['ClientCommandSuggestionsMixin'],
            'injectors': {'defaultRequire': 1},
        }))
        for service in ['IMixinService', 'IGlobalPropertyService']:
            file = output / ('META-INF/services/org.spongepowered.asm.service.' + service)
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text('yzui.audit.YzuiMixinService\n')
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', classpath,
                        'yzui.audit.YzwcCommandRoutingChecks'], cwd=output, check=True)


if __name__ == '__main__':
    main()
