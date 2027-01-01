"""用真实 Mixin/MixinExtras 变换实际 JEI、背包和原版类；不启动或构建游戏。

编译隔离的检查入口和生产兼容 Mixin，验证加载器不会静默跳过适配。
"""

import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

sys.dont_write_bytecode = True
from verify_java_types import classpath_from_ide, with_runtime_mods
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / 'src/client/java/top/csituka/youzaiworldcore'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path, help='每行一条已解析的类路径，供未生成 IDE 配置的工作区使用')
    parser.add_argument('--output', type=Path, help='保留变换后的字节码与检查配置')
    parser.add_argument('--baseline', action='store_true', help='检查 HEAD 中的原适配，确认复现两个 Shadow 加载拒绝')
    parser.add_argument('--baseline-ref', default='HEAD', help='原适配所在 Git 提交；默认 HEAD')
    parser.add_argument('--without-config-gui', action='store_true', help='移除可选 MezzConfig GUI 后再执行真实变换')
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    with tempfile.TemporaryDirectory(prefix='yzwc-mod-mixins-') as temporary:
        directory = args.output or Path(temporary)
        directory.mkdir(parents=True, exist_ok=True)
        ide = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
        framework = [p for p in ide if '/mixinextras-' in p]
        libs = [*framework, *with_runtime_mods(ide, ROOT / 'run/mods', directory)]
        libs = [ROOT / 'minecraft_jar/26.3/26.3.jar', *libs,
                ROOT / 'src/client/resources', ROOT / 'build/classes/java/client', ROOT / 'build/classes/java/main']
        if args.without_config_gui:
            libs = [p for p in libs if 'mezz_config_gui' not in str(p)]
        classpath = os.pathsep.join(map(str, libs))
        files = sorted((CLIENT / 'mixin/client/compat').glob('*YzuiMixin.java'))
        files += [CLIENT / 'mixin/client/compat/SophisticatedPositionAccessor.java',
                  CLIENT / 'mixin/client/compat/SophisticatedWidgetAccessor.java',
                  CLIENT / 'mixin/client/EditBoxMixin.java']
        files += [CLIENT / ('mixin/client/' + name + 'Mixin.java') for name in (
            'ScrollAreaYzui', 'ScrollFrame', 'MerchantScreenYzui', 'CycleButtonYzui', 'RecipeButton', 'RecipeBookBackground', 'RecipeBookLayout', 'RecipeBookScreen', 'RecipeBookTabButton', 'AbstractButton', 'AbstractSliderButton', 'YzuiShape', 'GuiRendererPage', 'YzuiText',
            'YzuiFont', 'YzuiFontFrame', 'YzuiGlyph', 'YzuiGlyphSampler', 'YzuiGlyphStitcher', 'YzuiTrueTypeBitmap',
            'YzuiToast', 'YzuiToastMotion', 'YzuiToastLines', 'YzuiToastLabel', 'YzuiNowPlayingToast', 'YzuiTutorialToast', 'ScreenRipple', 'MultiLineEditBoxYzui', 'MultiLineEditBoxYzuiCursor', 'ImageButtonYzui', 'LoadingOverlay',
            'GuiAnimationGuiGraphicsExtractor', 'GuiAnimationScreen', 'OptionsScreen', 'LevelLoadingScreen', 'ConnectScreen', 'DisconnectedScreen', 'ProgressScreen')]
        files.append(CLIENT / 'mixin/client/ScreenMixinForLoadingStatus.java')
        if args.baseline:
            for index, file in enumerate(files):
                if file.stem not in ('JeiSpriteYzuiMixin', 'SophisticatedScreenYzuiMixin'):
                    continue
                original = subprocess.run(['git', 'show', args.baseline_ref + ':' + file.relative_to(ROOT).as_posix()],
                                          cwd=ROOT, capture_output=True, text=True, check=True).stdout
                destination = directory / 'baseline-src' / file.relative_to(CLIENT)
                destination.parent.mkdir(parents=True, exist_ok=True)
                destination.write_text(original)
                files[index] = destination
        support = [CLIENT / ('client/render/' + name + '.java') for name in (
            'YzuiJeiRecipeRoutes', 'YzuiJeiRouteRail', 'YzuiJeiStyle', 'YzuiSophisticatedStyle',
            'YzuiTheme', 'YzuiPalette', 'YzuiViewport', 'YzuiSearchField', 'YzuiRecipeBook', 'YzuiListRow', 'YzuiRipple', 'YzuiMenuPanel', 'RoundedRect', 'YzuiScrollbar', 'YzuiScrollSprites', 'YzuiControls', 'YzuiSlider', 'YzuiShape', 'YzuiPageLayer', 'YzuiPageWindow', 'YzuiTypography', 'YzuiGlyphOutline', 'YzuiToast',
            'MdiIcon', 'MdiFont', 'YzuiWave', 'LoadingIndicator', 'YzuiLoadingIndicator', 'LoadingProgress', 'YzuiBrandLogo', 'YzuiProgressBar', 'YzuiLoadingRenderer')]
        support += [CLIENT / ('client/animation/' + name + '.java') for name in ('YzuiScroll', 'YzuiMotion', 'YzuiToastMotion', 'RecipeBookReveal')]
        support += [CLIENT / 'client/config/UiPreference.java', CLIENT / 'client/config/ClientExternalSettings.java']
        support.append(CLIENT / 'client/screen/options/OptionsSettingsButtonPlacer.java')
        support.append(CLIENT / 'client/screen/YzuiSettingsPage.java')
        support.append(CLIENT / 'client/accessor/ConnectScreenCancelAccess.java')
        support.append(ROOT / 'src/main/java/top/csituka/youzaiworldcore/startup/StartupLoadingStatus.java')
        support += [CLIENT / ('client/screen/widget/' + name + '.java') for name in (
            'YzuiStyleOverride', 'YzuiSearchBox', 'SecretEditBox', 'PauseButtonStyle')]
        support.extend(sorted((CLIENT / 'client/feedback').glob('*.java')))
        support.append(CLIENT / 'client/account/OnlineUuidLoginClient.java')
        support.append(ROOT / 'src/main/java/top/csituka/youzaiworldcore/config/ModPaths.java')
        mixins, targets, expected = [], set(), []
        for file in files:
            source = file.read_text()
            imports = dict((name.rsplit('.', 1)[-1], name) for name in re.findall(r'^import ([\w.]+);', source, re.M))
            section = source.split('@Mixin(', 1)[1].split('public ', 1)[0]
            selected = re.findall(r'"((?:mezz|net|com\.mojang)\.[\w.$]+)"', section)
            selected += [imports[name] for name in re.findall(r'(\w+)\.class', section)]
            targets.update(selected)
            relative = ('compat.' if file.parent.name == 'compat' else '') + file.stem
            mixins.append(relative)
            expected.append('top.csituka.youzaiworldcore.mixin.client.' + relative)
        if args.without_config_gui:
            targets = {name for name in targets if not name.startswith('net.mezzdev.config.gui.')}
            expected = [name for name in expected if not name.rsplit('.', 1)[-1].startswith('Mezz')]
        (directory / 'yzui-audit.mixins.json').write_text(json.dumps({
            'required': True, 'minVersion': '0.8', 'compatibilityLevel': 'JAVA_25',
            'package': 'top.csituka.youzaiworldcore.mixin.client', 'client': mixins,
            'injectors': {'defaultRequire': 1}, 'overwrites': {'requireAnnotations': True}}))
        (directory / 'targets.txt').write_text('\n'.join(sorted(targets)))
        (directory / 'mixins.txt').write_text('\n'.join(expected))
        for service in ('IMixinService', 'IGlobalPropertyService'):
            path = directory / ('META-INF/services/org.spongepowered.asm.service.' + service)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text('yzui.audit.YzuiMixinService\n')
        subprocess.run([str(binary / 'javac'), '-J-XX:-UsePerfData', '--release', '25', '-proc:none', '-encoding', 'UTF-8',
                        '-cp', classpath, '-d', str(directory), str(ROOT / 'src/verification/java/yzui/audit/YzuiMixinService.java'),
                        str(ROOT / 'src/verification/java/yzui/audit/YzuiMixinAudit.java'), str(ROOT / 'src/verification/java/yzui/audit/YzuiJeiRouteChecks.java'),
                        str(ROOT / 'src/verification/java/yzui/audit/YzuiGlyphChecks.java'),
                        *map(str, files), *map(str, support)], check=True)
        command = [str(binary / 'java'), '-XX:-UsePerfData', '-cp', str(directory) + os.pathsep + classpath,
                   'yzui.audit.YzuiMixinAudit', str(directory / 'targets.txt'), str(directory / 'mixins.txt'),
                   str(directory / 'transformed')]
        if args.baseline:
            result = subprocess.run(command, capture_output=True, text=True)
            report = result.stdout + result.stderr
            (directory / 'baseline.log').write_text(report)
            assert result.returncode != 0 and 'Mixin 被跳过或未合并' in report, report
            assert 'compat.JeiSpriteYzuiMixin' in report and 'compat.SophisticatedScreenYzuiMixin' in report, report
            print('已复现：HEAD 的 JEI 槽位与背包主题入口均被真实 Mixin 拒绝加载。')
        else:
            subprocess.run(command, check=True)
            # 字形运行检查使用同一版本的 Loom 依赖，避免变换后的类与原版签名包在同一个 Java 包内混用。
            transformed = os.pathsep.join([str(directory / 'transformed'), str(directory), *map(str, libs[1:])])
            subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', transformed,
                            'yzui.audit.YzuiGlyphChecks'], check=True)
            subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', str(directory) + os.pathsep + classpath,
                            'yzui.audit.YzuiJeiRouteChecks'], check=True)


if __name__ == '__main__':
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f'真实 Mixin 变换检查失败，退出码 {error.returncode}；原因见上方输出。') from None
