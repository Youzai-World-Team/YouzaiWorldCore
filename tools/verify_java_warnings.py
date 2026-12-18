"""使用 Eclipse 编译器检查源码空值与常规警告，不生成项目类文件或执行 Gradle。"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from verify_java_types import classpath_from_ide, with_compile_annotations
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]


def diagnostics(path):
    result = []
    for source in ET.parse(path).getroot().findall('.//source'):
        for problem in source.findall('.//problem'):
            if problem.get('severity') not in ('ERROR', 'WARNING'):
                continue
            result.append({'file': source.get('path'), 'line': int(problem.get('line')),
                           'kind': problem.get('severity'), 'code': problem.get('id'),
                           'message': problem.find('message').get('value')})
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    parser.add_argument('--ecj-jar', type=Path, help='省略时使用 VS Code Java 扩展的 Eclipse 编译器')
    parser.add_argument('--report', type=Path, help='保存 JSON 诊断报告')
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    ecj = args.ecj_jar
    if ecj is None:
        candidates = sorted((Path.home() / '.vscode/extensions').glob(
            'redhat.java-*/server/plugins/org.eclipse.jdt.core.compiler.batch_*.jar'))
        if not candidates:
            parser.error('未找到 Eclipse 编译器，请通过 --ecj-jar 指定')
        ecj = candidates[-1]
    libs = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    cp = os.pathsep.join(map(str, with_compile_annotations(libs)))
    command = [str(binary / 'java'), '-XX:-UsePerfData', '-Xmx2G', '-jar', str(ecj), '-25', '-proc:none',
               '-d', 'none', '-properties', str(ROOT / 'tools/java-warning-settings.properties'), '-classpath', cp]
    with tempfile.TemporaryDirectory(prefix='yzwc-java-warnings-') as directory:
        temporary = Path(directory)
        # 防止配置变化让分析悄悄变成不报告警告；此代码必须产生三类诊断。
        canary = temporary / 'WarningCanary.java'
        canary.write_text('import java.util.ArrayList; import org.jspecify.annotations.Nullable;'
                          'class WarningCanary {private int unread;'
                          'int value(@Nullable String text){return text.length();}}')
        expected = temporary / 'canary.xml'
        subprocess.run([*command, '-log', str(expected), str(canary)], capture_output=True, text=True, check=True)
        codes = {item['code'] for item in diagnostics(expected)}
        if not {'UnusedImport', 'UnusedPrivateField'} <= codes or not any('Null' in code for code in codes):
            raise SystemExit('警告检查未生效：空值、未使用导入或私有字段的探针未被检测到')
        sources = sorted((ROOT / 'src').rglob('*.java'))
        report = temporary / 'project.xml'
        process = subprocess.run([*command, '-log', str(report), *map(str, sources)], capture_output=True, text=True)
        items = diagnostics(report)
        errors = sum(item['kind'] == 'ERROR' for item in items)
        warnings = sum(item['kind'] == 'WARNING' for item in items)
        if args.report:
            args.report.write_text(json.dumps({'source_files': len(sources), 'errors': errors,
                                              'warnings': warnings, 'diagnostics': items}, ensure_ascii=False, indent=2))
        for item in items[:100]:
            print(f"{item['file']}:{item['line']}: {item['kind']}: {item['message']}")
        print(f'Eclipse 源码警告检查：{len(sources)} 个文件，{errors} 个错误，{warnings} 个警告；探针通过。')
        if process.returncode or items:
            if process.returncode and not items:
                print(process.stdout + process.stderr)
            raise SystemExit(1)
        # 检查序列化类型调整，以及无线红石必须保留的原版布尔默认值假设。
        behavior = temporary / 'behavior'
        behavior.mkdir()
        runtime = os.pathsep.join([str(behavior), str(ROOT / 'build/classes/java/main'), cp])
        implementation = ROOT / 'src/main/java/top/csituka/youzaiworldcore/enchlevellangpatch/impl'
        files = [implementation / (name + '.java') for name in
                 ['NumResultCacheMap', 'IndependentLangPatchRegistry', 'NamespacedKey']]
        files.append(ROOT / 'src/verification/java/top/csituka/youzaiworldcore/enchlevellangpatch/impl/EnchantmentWarningChecks.java')
        subprocess.run([str(binary / 'javac'), '--release', '25', '-proc:none', '-Xlint:all',
                        '-cp', runtime, '-d', str(behavior), *map(str, files)], check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', runtime,
                        'top.csituka.youzaiworldcore.enchlevellangpatch.impl.EnchantmentWarningChecks'],
                       cwd=behavior, check=True)


if __name__ == '__main__':
    main()
