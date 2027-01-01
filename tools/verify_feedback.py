"""在临时目录验证反馈日志和打包逻辑，不启动游戏或访问网络。"""
import argparse
import subprocess
import tempfile
import os
from pathlib import Path
from verify_java_types import ROOT, classpath_from_ide, java_bin

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--java-home', type=Path)
parser.add_argument('--sample', type=Path, help='保存合成的压缩包供 API 隔离验证')
args = parser.parse_args()
binary = java_bin(args.java_home)
source = ROOT / 'src/client/java/top/csituka/youzaiworldcore/client/feedback'
with tempfile.TemporaryDirectory(prefix='yzw-feedback-') as tmp:
    cp = os.pathsep.join([tmp, *classpath_from_ide()])
    subprocess.run([binary / 'javac', '-proc:none', '-cp', cp, '-d', tmp,
                    source / 'ConnectionLogs.java', source / 'FeedbackUpload.java',
                    ROOT / 'src/verification/java/FeedbackChecks.java'], check=True)
    subprocess.run([binary / 'java', '-ea', '-cp', cp,
                    'top.csituka.youzaiworldcore.client.feedback.FeedbackChecks', tmp], check=True)
    if args.sample:
        args.sample.write_bytes((Path(tmp) / 'sample.gz').read_bytes())
print('连接边界、脱敏、诊断、附件和反馈打包验证通过。')
