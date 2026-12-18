"""使用 IDE 已解析的依赖做全源码 Java 类型分析，不执行 Gradle 构建。"""
from pathlib import Path
import argparse
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import json
import re
from zipfile import ZipFile
from logging_audit import ROOT
from verify_logging import java_bin


def classpath_from_ide():
    storage = Path.home() / '.config/Code/User/workspaceStorage'
    candidates = []
    for path in storage.glob('*/redhat.java/jdt_ws/.metadata/.plugins/org.eclipse.core.resources/.projects/YouzaiWorldCore/.classpath'):
        entries = ET.parse(path).getroot().findall('classpathentry')
        libs = [e.attrib['path'] for e in entries if e.attrib.get('kind') == 'lib']
        if libs and all(Path(p).is_file() for p in libs):
            candidates.append((path.stat().st_mtime, libs))
    if not candidates:
        raise RuntimeError('未找到 IDE 已解析依赖，请使用 --classpath-file 指定每行一个依赖路径的文件。')
    return with_compile_annotations(max(candidates, key=lambda item: item[0])[1])


def with_compile_annotations(libs):
    """IDE 尚未刷新时，补齐项目已声明且已缓存的编译期注解依赖。"""
    result = list(libs)
    properties = dict(re.findall(r'^([^#\s=]+)=(.*)$', (ROOT / 'gradle.properties').read_text(), re.M))
    version = properties.get('error_prone_annotations_version')
    if version:
        cache = Path.home() / '.gradle/caches/modules-2/files-2.1/com.google.errorprone/error_prone_annotations' / version
        jars = sorted(cache.glob('*/error_prone_annotations-*.jar'))
        jars = [jar for jar in jars if not jar.name.endswith(('-sources.jar', '-javadoc.jar'))]
        if jars and str(jars[-1]) not in set(map(str, result)): result.append(str(jars[-1]))
    return result


def with_runtime_mods(libs, mods, temporary):
    """安装目录及其声明的内嵌 jar 优先于 IDE 缓存，复核更新后的实际依赖接口。"""
    runtime = sorted(Path(mods).glob('*.jar'))
    index = 0
    while index < len(runtime):
        library = runtime[index]
        with ZipFile(library) as archive:
            if 'fabric.mod.json' in archive.namelist():
                # 部分已被 Fabric 接受的内嵌元数据含字符串内原始换行，按加载器语义读取。
                metadata = json.loads(archive.read('fabric.mod.json'), strict=False)
                for nested in metadata.get('jars', []):
                    name = nested['file']
                    destination = Path(temporary) / 'runtime-mods' / str(index) / Path(name).name
                    destination.parent.mkdir(parents=True, exist_ok=True)
                    destination.write_bytes(archive.read(name))
                    runtime.append(destination)
        index += 1
    return [*runtime, *map(Path, libs)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    parser.add_argument('--runtime-mods', type=Path, help='优先分析已安装模组及其内嵌依赖，例如 run/mods')
    parser.add_argument('--warnings', action='store_true', help='启用完整 javac lint 并报告警告')
    parser.add_argument('--fail-on-warnings', action='store_true', help='有警告时也返回失败')
    parser.add_argument('--project-only', action='store_true', help='警告失败门槛仅检查源码，仍报告依赖警告')
    parser.add_argument('--report', type=Path, help='保存诊断 TSV，便于复核和对比')
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    libs = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    libs = with_compile_annotations(libs)
    with tempfile.TemporaryDirectory(prefix='yzwc-java-types-') as directory:
        output = Path(directory)
        if args.runtime_mods:
            libs = with_runtime_mods(libs, args.runtime_mods, output)
        classpath = output / 'classpath.txt'
        classpath.write_text('\n'.join(map(str, libs)))
        subprocess.run([str(binary/'javac'), '-J-XX:-UsePerfData', '--release', '25', '-proc:none',
                        '-d', str(output), str(ROOT/'src/verification/java/JavaSourceAnalysis.java')], check=True)
        flags = []
        if args.warnings or args.fail_on_warnings: flags.append('--warnings')
        if args.fail_on_warnings: flags.append('--fail-on-warnings')
        if args.project_only: flags.append('--project-only')
        if args.report: flags += ['--report', str(args.report.resolve())]
        subprocess.run([str(binary/'java'), '-XX:-UsePerfData', '-Xmx2G', '-cp', str(output),
                        'JavaSourceAnalysis', str(ROOT), str(classpath), *flags], check=True)


if __name__ == '__main__':
    main()
