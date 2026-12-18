"""隔离验证指引依赖图、玩家状态及撤销，不执行 Gradle 构建或启动游戏。"""
import argparse
from pathlib import Path
import subprocess
import tempfile

from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path)
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    production = ROOT / "src/main/java/top/csituka/youzaiworldcore/guidebook"
    names = ["GuideRequirements", "GuideGraph", "GuideRewardProgress", "GuideNodeProgress", "GuidePlayerProgress", "GuideUndoHistory", "GuideSnapshotAssembler"]
    sources = [*[production / (name + ".java") for name in names], ROOT / "src/verification/java/GuideGraphChecks.java",
               ROOT / "src/verification/java/GuideProgressChecks.java", ROOT / "src/verification/java/GuideSnapshotChecks.java"]
    with tempfile.TemporaryDirectory(prefix="yzwc-guide-book-") as directory:
        subprocess.run([str(binary / "javac"), "-J-XX:-UsePerfData", "--release", "25",
                        "-encoding", "UTF-8", "-proc:none", "-d", directory,
                        *map(str, sources)], check=True)
        subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", directory,
                        "GuideGraphChecks"], check=True)
        subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", directory,
                        "GuideProgressChecks"], check=True)
        subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", directory,
                        "GuideSnapshotChecks"], check=True)


if __name__ == "__main__":
    main()
