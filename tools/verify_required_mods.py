"""隔离编译并运行真实独立更新器的文件、哈希、补偿与外部进程检查，不执行 Gradle 构建。"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
from verify_logging import client_core_sources, java_bin
from verify_java_types import classpath_from_ide
ROOT = Path(__file__).resolve().parents[1]
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    parser.add_argument('--real-index-fixture', type=Path, help='API 真实 index 离线验证生成的客户端数据')
    parser.add_argument('--older-jar', type=Path, help='真实旧版 sophisticatedcore jar，用于版本修复验证')
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    with tempfile.TemporaryDirectory(prefix='yzwc-required-mods-') as directory:
        out = Path(directory)
        subprocess.run([str(binary / 'javac'), '--release', '25', '-proc:none', '-d', str(out),
            str(ROOT / 'src/main/java/top/csituka/youzaiworldcore/update/required/DeferredModUpdater.java'),
            str(ROOT / 'src/verification/java/RequiredModUpdaterChecks.java')], check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', str(out), 'RequiredModUpdaterChecks', str(out / 'instance')], check=True)
        # 只替换 Fabric 游戏目录定位；配置、日志、HTTP 边界、状态与业务代码均为生产实现。
        package = 'top/csituka/youzaiworldcore'
        paths = out / package / 'config/ModPaths.java'
        paths.parent.mkdir(parents=True)
        paths.write_text("""package top.csituka.youzaiworldcore.config;
import java.nio.file.Path;
public final class ModPaths {
 private static Path root(){return Path.of(System.getProperty("required.test.root",System.getProperty("user.dir")));}
 public static boolean isClientEnvironment(){return true;}
 public static Path clientRoot(){return root().resolve("client");}
 public static Path clientSettingsFile(){return clientRoot().resolve("global_settings.json");}
 public static Path clientLogFile(){return root().resolve("client.log");}
 public static Path serverLogFile(){return root().resolve("server.log");}
 public static Path globalSettingsFile(){return root().resolve("global_settings.json");}
 public static Path serverData(String module){return root().resolve("server/data").resolve(module);}
}
""")
        libs = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
        cp = os.pathsep.join([str(out), *libs])
        base = ROOT / ('src/main/java/' + package)
        files = list((base / 'update/required').glob('*.java'))
        files += [base / 'config' / (name + '.java') for name in ['ConfigSection', 'JsonFileStore', 'ConfigCrash']]
        files += [base / 'util' / (name + '.java') for name in ['DebugLogger', 'LogOutput']]
        files += [base / 'startup' / (name + '.java') for name in ['StartupLoadingStatus', 'StartupEntrypointBridge']]
        files += client_core_sources(out)
        files += [ROOT / ('src/client/java/' + package + '/client/startup/' + name + '.java') for name in ['StartupSplashWindow', 'StartupLoadingIndicator', 'StartupProgressBar']]
        files += [ROOT / ('src/client/java/' + package + '/client/render/' + name + '.java') for name in ['MdiFont', 'LoadingIndicator', 'LoadingProgress']]
        subprocess.run([str(binary / 'javac'), '--release', '25', '-proc:none', '-cp', cp, '-d', str(out), str(paths), *map(str, files),
            str(ROOT / 'src/verification/java/top/csituka/youzaiworldcore/update/required/RequiredModsStartupChecks.java'), str(ROOT / 'src/verification/java/StartupDownloadWindowChecks.java')], check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-Djava.awt.headless=true', '-cp', cp, 'top.csituka.youzaiworldcore.update.required.RequiredModsStartupChecks', str(out / 'startup')], cwd=out, check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-Djava.awt.headless=true', '-cp', cp + os.pathsep + str(ROOT / 'src/client/resources'), 'StartupDownloadWindowChecks'], cwd=out, check=True)
        if args.real_index_fixture:
            if not args.older_jar:
                parser.error('--real-index-fixture 需要 --older-jar')
            source = ROOT / 'src/verification/java/top/csituka/youzaiworldcore/update/required/RequiredModsRealIndexChecks.java'
            subprocess.run([str(binary / 'javac'), '--release', '25', '-proc:none', '-cp', cp, '-d', str(out), str(source)], check=True)
            subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-Djava.awt.headless=true', '-cp', cp,
                'top.csituka.youzaiworldcore.update.required.RequiredModsRealIndexChecks', str(args.real_index_fixture.resolve()), str(out / 'real-index'), str(args.older_jar.resolve())], cwd=out, check=True)
if __name__ == '__main__':
    main()
