"""JEI 离线检查：实际 JAR 注入签名、资源覆盖、依赖范围及主题裁切回归。

仅反汇编依赖并编译隔离检查程序，不构建模组、不启动游戏；不能替代 Mixin 变换和实机验收。
"""

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

sys.dont_write_bytecode = True
from verify_yzui_sophisticated import annotations
from verify_yzui_workstations import describe, java_types, validate_arguments

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / 'src/client/java/top/csituka/youzaiworldcore'
STYLE = CLIENT / 'client/render/YzuiJeiStyle.java'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--jei', type=Path)
    parser.add_argument('--config', type=Path)
    parser.add_argument('--config-gui', type=Path)
    args = parser.parse_args()
    binary = args.java_home / 'bin' if args.java_home else Path(shutil.which('javap') or '').parent
    assert (binary / 'javap').is_file(), '请通过 --java-home 指定 JDK 25'
    jars = [args.jei or next((ROOT / 'run/mods').glob('jei-*.jar'), None),
            args.config or next((ROOT / 'run/mods').glob('mezz_config-*.jar'), None),
            args.config_gui or next((ROOT / 'run/mods').glob('mezz_config_gui-*.jar'), None),
            ROOT / 'minecraft_jar/26.3/26.3.jar']
    if not jars[-1].is_file():
        jars[-1] = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle')) / 'caches/fabric-loom/26.3/minecraft-client.jar'
    assert all(p and p.is_file() for p in jars), '缺少 JEI、MezzConfig、MezzConfig GUI 或 Minecraft 26.3 参考 JAR'
    classpath = os.pathsep.join(map(str, jars))
    config = json.loads((ROOT / 'src/client/resources/youzaiworldcore.client.mixins.json').read_text())
    cache, checks = {}, 0

    def methods(target):
        if target not in cache:
            cache[target] = describe(binary / 'javap', classpath, target)
        return cache[target]

    def entry(target, selector):
        name, sep, suffix = selector.partition('(')
        choices = methods(target).get(name, [])
        if sep:
            choices = [c for c in choices if c[0] == '(' + suffix]
        assert len(choices) == 1, f'目标方法缺失或不唯一：{target}.{selector}'
        return choices[0]

    files = sorted((CLIENT / 'mixin/client/compat').glob('Jei*YzuiMixin.java'))
    files += sorted((CLIENT / 'mixin/client/compat').glob('Mezz*YzuiMixin.java'))
    for file in files:
        source = file.read_text()
        assert config['client'].count('compat.' + file.stem) == 1, f'Mixin 未唯一注册：{file.stem}'
        imports = dict((name.rsplit('.', 1)[-1], name) for name in re.findall(r'^import ([\w.]+);', source, re.M))
        section = source.split('@Mixin(', 1)[1].split('public ', 1)[0]
        targets = re.findall(r'"((?:mezz|net)\.[\w.]+)"', section)
        if not targets:
            targets = [imports[n] for n in re.findall(r'(\w+)\.class', section)]
        assert targets, file.name
        if 'net.mezzdev.' in section:
            assert '@Pseudo' in source and not re.search(r'^import net\.mezzdev\.', source, re.M), file.name
        for forbidden in ('mouseClicked(', 'mouseDragged(', 'slotClicked(', 'setPosition(', 'nextStratum('):
            assert forbidden not in source, f'视觉适配不能修改输入、布局或层级：{file.name}'
        for target in targets:
            for kind, annotation, returns, handler, arguments in annotations(source):
                selector = re.search(r'method = "([^"]+)"', annotation)[1]
                descriptor, code = entry(target, selector)
                if kind in ('Inject', 'WrapMethod'):
                    extra = 'Operation' if kind == 'WrapMethod' else (
                        'CallbackInfo' if descriptor.endswith('V') else 'CallbackInfoReturnable')
                    expected = [t.replace('$', '.') for t in java_types(descriptor.split(')')[0])] + [extra]
                    # @Coerce Object 只允许桥接实际枚举，避免可选 GUI 类型进入生产签名。
                    ancestry = {t: {'Object'} for t in expected if t.endswith('.GuiColor')}
                    validate_arguments(arguments, expected, ancestry, handler)
                    assert returns.split('<')[0] == ('void' if kind == 'Inject' else java_types(descriptor.split(')')[1])[0]), handler
                    assert ('static' in code.splitlines()[0]) == bool(re.search(r'private\s+static\s+\w+(?:<[^>]+>)?\s+' + re.escape(handler), source)), handler
                elif kind == 'ModifyVariable':
                    assert returns in java_types(descriptor.split(')')[0]), handler
                    if 'ordinal = 2' in annotation:
                        assert java_types(descriptor.split(')')[0]).count('int') == 3, handler
                checks += 1
            output = subprocess.run([str(binary / 'javap'), '-p', '-s', '-classpath', classpath, target],
                                    capture_output=True, text=True, check=True).stdout
            for field_type, field in re.findall(r'@Shadow(?:\([^)]*\))?\s+@Final\s+private\s+([\w<>]+)\s+(\w+);', source):
                raw_type = field_type.split('<')[0]
                fqcn = imports.get(raw_type, raw_type)
                assert re.search(r'private final ' + re.escape(fqcn) + r'(?:<[^;]+>)? ' + field + r';', output), field
                checks += 1
            # ModifyArg 的目标调用必须位于指定方法，且参数下标、类型和静态性正确。
            for block in re.finditer(r'@ModifyArg\((.*?)\)\s+private\s+(static\s+)?(\w+)\s+([\w$]+)\(([^)]*)\)', source, re.S):
                annotation, static, returns, handler, arguments = block.groups()
                selector = re.search(r'method = "([^"]+)"', annotation)[1]
                _, code = entry(target, selector)
                owner, name, descriptor = re.search(r'target = "L([^;]+);(\w+)(\([^\"]+)"', annotation).groups()
                assert '// Method ' + owner + '.' + name + ':' + descriptor in code, handler
                index = int(re.search(r'index = (\d+)', annotation)[1])
                assert java_types(descriptor.split(')')[0])[index] == returns, handler
                validate_arguments(arguments, [returns], {}, handler)
                assert ('static' in code.splitlines()[0]) == bool(static), handler
                checks += 1

    style = STYLE.read_text()
    with zipfile.ZipFile(jars[0]) as archive:
        # 每个官方可伸缩背景都有主题处理，不能只覆盖配方主窗口。
        _, code = entry('mezz.jei.common.gui.textures.Textures', '<init>')
        sprite_names = re.findall(r'// String ([\w/]+)\s*\n\s*\d+: invokevirtual[^\n]*createScalableGuiSprite', code)
        assert sprite_names and all('"' + name + '"' in style for name in sprite_names), sprite_names
        for name in sprite_names:
            assert 'assets/jei/textures/gui/sprites/' + name + '.png' in archive.namelist(), name
        metadata = json.loads(archive.read('fabric.mod.json'))
        assert metadata.get('environment', '*') == '*' and 'mezz_config' in metadata['depends']
    for file in files:
        source = file.read_text()
        if '@WrapMethod' in source:
            assert 'finally' in source and 'restore' in source, file.name
    for folder in ('src/main/java', 'src/main/resources'):
        if folder.endswith('java'):
            assert not any(re.search(r'^import (?:mezz\.jei|net\.mezzdev)\.', f.read_text(), re.M)
                           for f in (ROOT / folder).rglob('*.java')), 'JEI 客户端类型不能进入通用源集'
    assert 'maskTop != 0' in (CLIENT / 'mixin/client/compat/JeiSpriteYzuiMixin.java').read_text()
    props = dict(re.findall(r'^([^#\s=]+)=(.*)$', (ROOT / 'gradle.properties').read_text(), re.M))
    fabric = json.loads((ROOT / 'src/main/resources/fabric.mod.json').read_text())
    assert fabric['depends']['jei'] == '>=${jei_version} <32'
    assert fabric['depends']['mezz_config'] == '>=${mezz_config_version} <1'
    for path, key in ((jars[0], 'jei_version'), (jars[1], 'mezz_config_version'), (jars[2], 'mezz_config_gui_min_version')):
        with zipfile.ZipFile(path) as archive:
            assert json.loads(archive.read('fabric.mod.json'))['version'] == props[key], key
    geometry_checks(binary)
    print(f'通过：{len(files)} 个 Mixin 注册、{checks} 项真实签名/字段/调用核验、{len(sprite_names)} 个 JEI 背景覆盖。')
    print('通过：两端依赖、可选配置 GUI 类型隔离、动画 mask 保留与绘制上下文恢复。')
    print('本工具只核验签名/裁切；实际变换另运行 verify_yzui_mod_mixins.py，游戏内视觉仍需验收。')


def geometry_checks(binary):
    """执行生产主题工具类，按像素比较裁切结果与排除区域并集。"""
    package = 'top.csituka.youzaiworldcore.client.render'
    stubs = {
        'net.minecraft.client.Minecraft': '''public class Minecraft {
            public Object player, level; public static Minecraft instance = new Minecraft();
            public static Minecraft getInstance() { return instance; }
        }''',
        'net.minecraft.resources.Identifier': '''public record Identifier(String getNamespace, String getPath) {}''',
        'net.minecraft.client.gui.GuiGraphicsExtractor': '''public class GuiGraphicsExtractor {
            public int scissors; public boolean fail;
            public void enableScissor(int x,int y,int r,int b) { scissors++; }
            public void disableScissor() { scissors--; }
            public void fill(int x,int y,int r,int b,int c) { if (fail) throw new IllegalStateException(); }
        }''',
        package + '.MdiIcon': '''public enum MdiIcon {
            CHEVRON_RIGHT, CHEVRON_LEFT, CHEVRON_UP, CHEVRON_DOWN, ARROW_RIGHT, PLUS;
            static MdiIcon last;
            void renderCentered(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,int c) {
                last=this;
                if(w<=0 || h<=0) throw new AssertionError();
            }
        }''',
        package + '.YzuiSearchField': '''public class YzuiSearchField {
            public static void surface(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,
                    float hover,boolean focus,boolean enabled,float opacity){g.fill(x,y,x+w,y+h,1);}
        }''',
        package + '.YzuiScrollSprites': '''public class YzuiScrollSprites {
            public void track(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h){}
            public void handle(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h){}
        }''',
        package + '.YzuiScrollbar': '''public class YzuiScrollbar {
            public static int handleColor(boolean track,boolean hover,boolean active,float opacity){return 4;}
        }''',
        package + '.RoundedRect': '''public class RoundedRect {
            public static void fill(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,int r,int c) { g.fill(x,y,x+w,y+h,c); }
        }''',
        package + '.YzuiTheme': '''public class YzuiTheme {
            public static boolean on=true; public static boolean enabled(){return on;}
            public enum ButtonStyle {FILLED,TONAL} public enum SlotStyle {RESULT,NORMAL}
            public static int primary(){return 1;} public static int primaryContainer(){return 2;}
            public static int surfaceLow(){return 3;} public static int text(){return 4;}
            public static int textMuted(){return 5;} public static int outline(){return 6;}
            public static int outlineVariant(){return 7;} public static int slot(){return 8;}
            public static int success(){return 9;} public static int error(){return 10;}
            public static int warning(){return 11;} public static int scrim(){return 12;}
            public static int alpha(int c,float a){return c;} public static int mix(int a,int b,float f){return b;}
            public static void card(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h){g.fill(x,y,x+w,y+h,1);}
            public static void border(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,int r,int c){}
            public static void drawSlot(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,int r,boolean v,SlotStyle s){}
            public static void button(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,float a,boolean v,boolean e,float o,ButtonStyle s){}
        }''',
        package + '.JeiStyleChecks': '''import java.util.*;
            import net.minecraft.client.Minecraft;
            import net.minecraft.client.gui.GuiGraphicsExtractor;
            import net.minecraft.resources.Identifier;
            import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle.Bounds;
            public class JeiStyleChecks {
                static void check(boolean ok){if(!ok)throw new AssertionError();}
                static boolean contains(Bounds b,int x,int y){return x>=b.x()&&y>=b.y()&&x<b.x()+b.width()&&y<b.y()+b.height();}
                public static void main(String[] args){
                    Random r=new Random(1263);
                    for(int i=0;i<300;i++){
                        Bounds a=new Bounds(-12,-9,24,18); List<Bounds> excluded=new ArrayList<>();
                        for(int j=0;j<8;j++) excluded.add(new Bounds(r.nextInt(38)-19,r.nextInt(32)-16,r.nextInt(16)+1,r.nextInt(16)+1));
                        var parts=YzuiJeiStyle.visibleParts(a,excluded);
                        for(int y=-16;y<20;y++)for(int x=-20;x<24;x++){
                            boolean visible=contains(a,x,y);for(Bounds e:excluded)visible&=!contains(e,x,y);
                            int n=0;for(Bounds p:parts)if(contains(p,x,y))n++;
                            check(n==(visible?1:0));
                        }
                    }
                    check(YzuiJeiStyle.visibleParts(null,List.of()).isEmpty());
                    check(YzuiJeiStyle.visibleParts(new Bounds(0,0,-1,2),List.of()).isEmpty());
                    check(YzuiJeiStyle.visibleParts(new Bounds(0,0,2,2),null).size()==1);
                    Minecraft.instance=null;check(!YzuiJeiStyle.enabled());Minecraft.instance=new Minecraft();
                    check(!YzuiJeiStyle.enabled());Minecraft.instance.player=new Object();Minecraft.instance.level=new Object();
                    check(YzuiJeiStyle.enabled());
                    boolean p=YzuiJeiStyle.beginContent(),n=YzuiJeiStyle.beginContent();check(!p&&n);
                    YzuiJeiStyle.restoreContent(n);check(YzuiJeiStyle.content());YzuiJeiStyle.restoreContent(p);check(!YzuiJeiStyle.content());
                    var old=YzuiJeiStyle.beginExclusions(List.of(new Bounds(1,1,2,2)));
                    GuiGraphicsExtractor g=new GuiGraphicsExtractor();g.fail=true;
                    try {YzuiJeiStyle.scalable(g,new Identifier("jei","ingredient_list_background_v2"),0,0,8,8);throw new AssertionError();}
                    catch(IllegalStateException expected){check(g.scissors==0);}finally{YzuiJeiStyle.restoreExclusions(old);}
                    g.fail=false;
                    check(!YzuiJeiStyle.scalable(g,new Identifier("plugin","gui_background_v2"),0,0,8,8));
                    check(YzuiJeiStyle.sprite(g,new Identifier("jei","icons/arrow_next_v2"),0,0,8,8));
                    check(MdiIcon.last==MdiIcon.CHEVRON_RIGHT);
                    check(!YzuiJeiStyle.sprite(g,new Identifier("jei","recipe_arrow_filled"),0,0,8,8));
                    check(YzuiJeiStyle.configColor("COLOR_SWATCH_CHECKER_LIGHT")==null);
                    check(YzuiJeiStyle.configColor("KEY_MAPPING_CONFLICT_INFO_TEXT")==YzuiTheme.warning());
                    check(YzuiJeiStyle.color("EDIT_MODE_HIDDEN_INGREDIENT_OVERLAY")==null);
                    YzuiTheme.on=false;check(!YzuiJeiStyle.scalable(g,new Identifier("jei","gui_background_v2"),0,0,8,8));
                    check(YzuiJeiStyle.popupColor(-12566368)==-12566368);
                    System.out.println("通过：300 组随机排除区域的逐像素覆盖、上下文嵌套、异常恢复、缺失世界及主题开关回归。");
                }
            }'''
    }
    with tempfile.TemporaryDirectory(prefix='yzwc-jei-checks-') as temporary:
        directory, files = Path(temporary), []
        for name, body in stubs.items():
            pkg = name.rsplit('.', 1)[0]
            file = directory / (name.replace('.', '/') + '.java')
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text('package ' + pkg + ';\n' + body)
            files.append(file)
        subprocess.run([str(binary / 'javac'), '-J-XX:-UsePerfData', '--release', '25', '-proc:none', '-d', temporary,
                        *map(str, files), str(STYLE)], check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', temporary, package + '.JeiStyleChecks'], check=True)


if __name__ == '__main__':
    main()
