"""使用真实 26.3 依赖验证隐身包过滤和 Mixin 变换，不打包模组或启动游戏。"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import shutil
import tempfile
from verify_java_types import classpath_from_ide, with_compile_annotations
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
P = 'top/csituka/youzaiworldcore'
MAIN = ROOT / 'src/main/java' / P


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    libs = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    libs = with_compile_annotations(libs)
    metadata = json.loads((ROOT / 'src/main/resources/fabric.mod.json').read_text())
    assert 'youzaiworldcore.server.mixins.json' in metadata['mixins']
    registered = json.loads((ROOT / 'src/main/resources/youzaiworldcore.server.mixins.json').read_text())['mixins']
    names = sorted('invisibility.' + p.stem for p in (MAIN / 'mixin/invisibility').glob('*.java'))
    assert set(names) <= set(registered), '隐身 Mixin 登记缺失'
    related = ['chat.PlayerListMixin', 'chat.ServerGamePacketListenerImplMixin',
               'chat.ServerPlayerChatMixin', 'chat.CommandSourceStackChatMixin', 'chat.PlayerAdvancementsChatMixin']
    targets = [
        'net.minecraft.server.level.ChunkMap', 'net.minecraft.server.level.ChunkMap$TrackedEntity',
        'net.minecraft.server.level.ServerPlayer', 'net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket',
        'net.minecraft.server.network.ServerCommonPacketListenerImpl', 'net.minecraft.server.players.PlayerList',
        'net.minecraft.server.network.ServerGamePacketListenerImpl', 'net.minecraft.server.MinecraftServer',
        'net.minecraft.commands.CommandSourceStack', 'net.minecraft.server.commands.ListPlayersCommand',
        'net.minecraft.commands.arguments.selector.EntitySelector', 'net.minecraft.world.level.block.entity.ChestBlockEntity',
        'net.minecraft.world.level.block.entity.BarrelBlockEntity', 'net.minecraft.world.level.block.entity.EnderChestBlockEntity',
        'net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity', 'net.minecraft.world.level.block.entity.ContainerOpenersCounter',
        'net.minecraft.world.level.block.DecoratedPotBlock', 'net.minecraft.world.entity.Entity',
        'net.minecraft.world.entity.LivingEntity', 'net.minecraft.world.entity.player.Player',
        'net.minecraft.world.entity.Mob', 'net.minecraft.server.level.ServerLevel',
        'net.minecraft.server.PlayerAdvancements', 'net.minecraft.server.players.SleepStatus',
    ]
    files = list((MAIN / 'invisibility').glob('*.java')) + list((MAIN / 'mixin/invisibility').glob('*.java'))
    files += [MAIN / 'mixin' / (name.replace('.', '/') + '.java') for name in related]
    files += [ROOT / 'src/verification/java/InvisibilityChecks.java', ROOT / 'src/verification/java/yzui/audit/InvisibilityMixinChecks.java',
              ROOT / 'src/verification/java/yzui/audit/YzuiMixinService.java']
    with tempfile.TemporaryDirectory(prefix='yzwc-invisibility-') as temporary:
        out = args.output or Path(temporary)
        out.mkdir(parents=True, exist_ok=True)
        runtime = out / 'runtime'
        if runtime.exists(): shutil.rmtree(runtime)
        # 只替代 Fabric 启动环境标志；占位符解析与处理器仍使用真实依赖。
        environment = out / 'fixture/eu/pb4/placeholders/impl/LoaderUtil.java'
        environment.parent.mkdir(parents=True, exist_ok=True)
        environment.write_text('package eu.pb4.placeholders.impl; public final class LoaderUtil {'
                               'public static final boolean IS_DEV=false, IS_CLIENT=false;}')
        cp = os.pathsep.join(map(str, [runtime, out, ROOT / 'build/classes/java/main', *libs]))
        subprocess.run([str(binary / 'javac'), '--release', '25', '-proc:none', '-encoding', 'UTF-8',
                        '-cp', cp, '-d', str(out), str(environment), *map(str, files)], check=True)
        print(f'真实依赖隔离编译通过：{len(files)} 个源文件。', flush=True)
        (out / 'invisibility-check.mixins.json').write_text(json.dumps({
            'required': True, 'minVersion': '0.8', 'compatibilityLevel': 'JAVA_25',
            'package': 'top.csituka.youzaiworldcore.mixin', 'mixins': names + related,
            'injectors': {'defaultRequire': 1}, 'overwrites': {'requireAnnotations': True},
        }))
        (out / 'targets.txt').write_text('\n'.join(targets))
        (out / 'mixins.txt').write_text('\n'.join('top.csituka.youzaiworldcore.mixin.' + n for n in names + related))
        for service in ['IMixinService', 'IGlobalPropertyService']:
            file = out / ('META-INF/services/org.spongepowered.asm.service.' + service)
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text('yzui.audit.YzuiMixinService\n')
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', cp, 'yzui.audit.InvisibilityMixinChecks',
                        str(out / 'targets.txt'), str(out / 'mixins.txt'), str(runtime)], cwd=out, check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', cp, 'InvisibilityChecks'], cwd=out, check=True)


if __name__ == '__main__':
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f'隐身验证失败，退出码 {error.returncode}；原因见上方输出。') from None
