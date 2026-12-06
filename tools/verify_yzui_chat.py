"""验证聊天布局、真实 Brigadier 用途匹配与 Mixin 签名；不构建模组或启动游戏。"""
import argparse
import json
import os
import re
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
P = 'top/csituka/youzaiworldcore'
STUBS = {
 P+'/client/higherchat/SharedStorage.java': '''package top.csituka.youzaiworldcore.client.higherchat;
 public final class SharedStorage {public static int getOptimalChatMargin(){return 40;}}''',
 P+'/util/DebugLogger.java': '''package top.csituka.youzaiworldcore.util;
 public final class DebugLogger {public static final DebugLogger CLIENT=new DebugLogger();public void debug(String m,String s,Object...a){}}''',
 P+'/client/render/RoundedRect.java': '''package top.csituka.youzaiworldcore.client.render;
 public final class RoundedRect {public static void fill(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,int r,int c){}}''',
 P+'/client/render/YzuiTheme.java': '''package top.csituka.youzaiworldcore.client.render;
 import net.minecraft.client.gui.*;import net.minecraft.util.FormattedCharSequence;
 public final class YzuiTheme {
 public static YzuiPalette current=YzuiPalette.LIGHT;
 public static boolean enabled(){return true;}public static YzuiPalette palette(){return current;}
 public static int text(){return current.text();}public static int textMuted(){return current.textMuted();}
 public static int primary(){return current.primary();}public static int primaryContainer(){return current.primaryContainer();}
 public static int onPrimaryContainer(){return current.onPrimaryContainer();}public static int outline(){return current.outline();}
 public static int outlineVariant(){return current.outlineVariant();}public static int surface(){return current.surface();}
 public static int alpha(int c,float a){return (Math.round(a*255)<<24)|(c&0xffffff);}
 public static int multiplyAlpha(int c,float a){return alpha(c,(c>>>24)/255f*a);}
 public static void card(GuiGraphicsExtractor g,int x,int y,int w,int h){}
 public static void field(GuiGraphicsExtractor g,int x,int y,int w,int h,float hover,boolean focus,boolean active,float a){}
 public static FormattedCharSequence readableText(FormattedCharSequence seq,int fg,int bg){return sink->seq.accept((i,s,c)->sink.accept(i,s.getColor()==null?s:s.withColor(YzuiPalette.readable(s.getColor().getValue(),bg)&0xffffff),c));}
 }''',
}
CHECKS = r'''
import java.util.*;
import com.mojang.brigadier.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.*;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.*;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.*;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import org.joml.Matrix3x2f;
import top.csituka.youzaiworldcore.client.chat.*;
import top.csituka.youzaiworldcore.client.render.*;
public final class YzuiChatChecks {
 static int checks;
 static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
 static LiteralArgumentBuilder<Object> lit(String s){return LiteralArgumentBuilder.literal(s);}
 static RequiredArgumentBuilder<Object,String> arg(String s){return RequiredArgumentBuilder.argument(s,StringArgumentType.string());}
 static void layouts(){
  for(int[] size:List.of(new int[]{213,120},new int[]{320,180},new int[]{427,240},new int[]{480,270},new int[]{640,360},new int[]{960,540},new int[]{1600,450}))
   for(int width:List.of(40,180,320))for(int configuredHeight:List.of(20,100,180)){
    var l=YzuiChatLayout.of(size[0],size[1],width,configuredHeight);
    check(l.x()>=0&&l.y()>=0&&l.x()+l.width()<=size[0]&&l.y()+l.height()<=size[1],"面板不越界");
    check(l.textX()>=l.x()&&l.textX()+l.textWidth()<=l.x()+l.width(),"输入和消息等宽");
    check(l.messageBottom()<l.fieldY()&&l.fieldY()+35<=l.y()+l.height(),"消息、输入和快捷键分离");
    int listHeight=l.suggestionLimit()*12;var d=l.dock(listHeight);
    check(d.x()>=0&&d.x()+d.width()+4<=size[0],"补全横向不越界");
    check(d.y()>=l.y()+YzuiChatLayout.HEADER&&d.descriptionY()+d.descriptionHeight()<=l.fieldY(),"补全和说明不覆盖输入");
    check(d.listHeight()==listHeight&&l.suggestionLimit()>=1&&l.suggestionLimit()<=10,"行高与原版点击一致");
   }
 }
 static void help(){
  var strings=Map.of(CommandBranchHelp.PREFIX+"yzwc","根命令",CommandBranchHelp.PREFIX+"yzwc.function.dynamic_lights","本机动态光源",CommandBranchHelp.PREFIX+"yzwc.account.change_password","修改密码",CommandBranchHelp.PREFIX+"time.set","设置时间");
  Language.inject(new Language(){public String getOrDefault(String k,String f){return strings.getOrDefault(k,f);}public boolean has(String k){return strings.containsKey(k);}public boolean isDefaultRightToLeft(){return false;}public FormattedCharSequence getVisualOrder(FormattedText t){return FormattedCharSequence.forward(t.getString(),Style.EMPTY);}});
  var dispatcher=new CommandDispatcher<Object>();
  dispatcher.register(lit("yzwc").then(lit("function").then(lit("dynamic_lights").then(arg("enabled")))).then(lit("account").then(lit("change_password").then(arg("old").then(arg("new").then(arg("confirm")))))));
  dispatcher.register(lit("time").then(lit("set").then(arg("value"))));
  for(String input:List.of("/yzwc function d","/yzwc function dynamic_lights t","/yzwc account change_password \"hidden old password\" \"hidden new password\" conf")){
   var reader=new StringReader(input);reader.skip();var parsed=dispatcher.parse(reader,new Object());
   int start=input.lastIndexOf(' ')+1;
   String suggestion=input.contains("function d")&&!input.contains("lights")?"dynamic_lights":input.contains("function")?"true":"confirm";
   var s=new Suggestion(StringRange.between(start,input.length()),suggestion);
   String path=CommandBranchHelp.path(parsed,s);
   check(!path.contains("hidden")&&!path.contains("password\""),"路径不包含凭据或参数内容");
   check(path.equals(input.contains("function")?"yzwc.function.dynamic_lights":"yzwc.account.change_password"),"从实际节点解析完整分支："+path);
   check(CommandBranchHelp.enrich(parsed,List.of(s)).getFirst().getTooltip()!=null,"自动补充用途");
  }
  var s=new Suggestion(StringRange.at(0),"time",Component.literal("服务器提供的说明"));
  check(CommandBranchHelp.enrich(null,List.of(s)).getFirst()==s,"原生 tooltip 优先且保留对象");
  var integer=new IntegerSuggestion(StringRange.at(0),12);
  var enriched=CommandBranchHelp.enrich(null,List.of(integer)).getFirst();
  check(enriched instanceof IntegerSuggestion&&((IntegerSuggestion)enriched).getValue()==12,"整数补全不变成字典排序");
  check(CommandBranchHelp.description("yzwc.function.dynamic_lights.true").getString().equals("本机动态光源"),"参数回退到最近分支");
  check(CommandBranchHelp.description("minecraft:time.set").getString().equals("设置时间"),"原版命名空间别名同样显示说明");
  check(CommandBranchHelp.description("unknown").getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents,"未知命令有明确缺省说明");
 }
 static void adapter()throws Exception{
  class Access implements ChatComponent.ChatGraphicsAccess {
   Matrix3x2f pose=new Matrix3x2f();int fills,tags,icons;FormattedCharSequence text;
   public void updatePose(java.util.function.Consumer<Matrix3x2f> f){f.accept(pose);}
   public void fill(int a,int b,int c,int d,int color){fills++;}
   public boolean handleMessage(int top,float opacity,FormattedCharSequence message){text=message;return true;}
   public void handleTag(int a,int b,int c,int d,float opacity,GuiMessageTag tag){tags++;}
   public void handleTagIcon(int l,int b,boolean visible,GuiMessageTag t,GuiMessageTag.Icon i){icons++;}
  }
  Class<?> type=Class.forName("top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer$ThemedAccess");
  var ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var l=YzuiChatLayout.of(640,360,320);
  for(float scale:List.of(.25f,.5f,1f)){
   var original=new Access();var themed=(ChatComponent.ChatGraphicsAccess)ctor.newInstance(original,l,scale);
   themed.updatePose(pose->{pose.scale(scale,scale);pose.translate(4,0);});
   check(Math.abs(original.pose.m20()-l.textX())<.001,"显示和点击采集共享物理坐标");
   themed.fill(-4,0,100,9,0xff000000);themed.fill(100,0,102,9,0xff777777);
   check(original.fills==1,"统一底板不叠画，保留滚动条");
   Style style=Style.EMPTY.withColor(0xff5555).withInsertion("insert text").withClickEvent(new ClickEvent.SuggestCommand("/help"));
   check(themed.handleMessage(20,.5f,FormattedCharSequence.forward("A",style)),"保留原版悬停结果");
   original.text.accept((index,s,cp)->{check(s.getClickEvent().equals(style.getClickEvent())&&s.getInsertion().equals(style.getInsertion())&&s.getShadowColor()!=null,"颜色转换保留交互并提供透景字形阴影");return true;});
   themed.handleTag(0,0,1,9,1,null);themed.handleTagIcon(0,0,true,null,null);
   check(original.tags==1&&original.icons==1,"标记与图标仍由原版处理");
  }
  check(YzuiChatRenderer.fade(0)==1&&YzuiChatRenderer.fade(180)==1&&YzuiChatRenderer.fade(190)>0&&YzuiChatRenderer.fade(200)==0,"与原版一致的消息寿命");
 }
 public static void main(String[] args)throws Exception{layouts();help();adapter();System.out.println("YZUI 聊天回归通过："+checks+" 项断言。");}
}
'''


def theme_signatures(source):
    """提取主题边界的公开静态签名，参数名称不影响兼容性。"""
    result = set()
    pattern = r'public\s+static\s+([\w.<>\[\]]+)\s+(\w+)\s*\(([^)]*)\)'
    for returns, name, parameters in re.findall(pattern, source):
        types = tuple(' '.join(parameter.strip().split()[:-1])
                      for parameter in parameters.split(',') if parameter.strip())
        result.add((returns, name, types))
    return result


def verify_theme_contract():
    """替身只能使用实际 YzuiTheme 已声明的签名，避免隔离编译掩盖调用错误。"""
    production = ROOT / ('src/client/java/' + P + '/client/render/YzuiTheme.java')
    actual = theme_signatures(production.read_text())
    fixture = theme_signatures(STUBS[P + '/client/render/YzuiTheme.java'])
    missing = fixture - actual
    assert not missing, f'YZUI 主题替身签名与实际源码不匹配：{sorted(missing)}'
    print(f'实际 YzuiTheme API 合约检查通过：{len(fixture)} 项签名。')


def verify_hud_margin(binary, temp):
    """实际 HUD 避让源码不得回调聊天高度；同时覆盖队列与边界。"""
    folder = temp / 'hud-margin'
    sources = {
        'net/minecraft/client/Minecraft.java': '''package net.minecraft.client;
public final class Minecraft {
 private static final Minecraft INSTANCE=new Minecraft();public static Minecraft getInstance(){return INSTANCE;}
 public final Gui gui=new Gui();public final Options options=new Options();public final Window window=new Window();public Window getWindow(){return window;}
 public static class Window {public int height=120;public int getGuiScaledHeight(){return height;}}
 public static class Gui {public final Hud hud=new Hud();public final Listener listener=new Listener();public Listener chatListener(){return listener;}}
 public static class Hud {public final net.minecraft.client.gui.components.ChatComponent chat=new net.minecraft.client.gui.components.ChatComponent();public net.minecraft.client.gui.components.ChatComponent getChat(){return chat;}}
 public static class Listener {public long queued;public long queueSize(){return queued;}}
 public static class Option {public double value=.3125;public Double get(){return value;}}
 public static class Options {public final Option focused=new Option(),unfocused=new Option();public Option chatHeightFocused(){return focused;}public Option chatHeightUnfocused(){return unfocused;}}
}''',
        'net/minecraft/client/gui/components/ChatComponent.java': '''package net.minecraft.client.gui.components;
public class ChatComponent {public boolean focused;public boolean isChatFocused(){return focused;}public int getWidth(){return 100;}
 public int getHeight(){throw new AssertionError("不能从 HUD 避让回调 YZUI 动态高度");}
 public static int getHeight(double fraction){return (int)(20+160*fraction);}}''',
        'HudMarginChecks.java': '''import net.minecraft.client.Minecraft;import top.csituka.youzaiworldcore.client.higherchat.SharedStorage;
public class HudMarginChecks {static int checks;static void check(boolean ok){checks++;if(!ok)throw new AssertionError("HUD 避让");}
 public static void main(String[] args){var mc=Minecraft.getInstance();SharedStorage.resetData();check(SharedStorage.getOptimalChatMargin()==1);
 SharedStorage.declareIconAt(10,80);check(SharedStorage.getOptimalChatMargin()==41);
 mc.gui.listener.queued=1;check(SharedStorage.getOptimalChatMargin()==50);
 mc.options.unfocused.value=1;check(SharedStorage.getOptimalChatMargin()==0);
 mc.gui.hud.chat.focused=true;mc.options.focused.value=1;check(SharedStorage.getOptimalChatMargin()==0);
 System.out.println("实际 HUD 避让回归通过："+checks+" 项断言。");}}'''
    }
    files = []
    for name, text in sources.items():
        file = folder / name
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text)
        files.append(str(file))
    production = ROOT / ('src/client/java/' + P + '/client/higherchat/SharedStorage.java')
    subprocess.run([str(binary/'javac'), '-J-XX:-UsePerfData', '--release', '25', '-encoding', 'UTF-8',
                    '-d', str(folder), *files, str(production)], check=True, capture_output=True, text=True)
    result = subprocess.run([str(binary/'java'), '-XX:-UsePerfData', '-cp', str(folder), 'HudMarginChecks'],
                            cwd=folder, capture_output=True, text=True)
    if result.returncode: raise SystemExit(result.stdout + result.stderr)
    print(result.stdout, end='')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--java-home', required=True)
    args = parser.parse_args()
    verify_theme_contract()
    binary = Path(args.java_home) / 'bin'
    cache = Path.home() / '.gradle/caches/modules-2/files-2.1'
    libraries = sorted(p for p in cache.glob('*/*/*/*/*.jar') if not p.name.endswith(('-sources.jar', '-javadoc.jar')))
    production = [ROOT / ('src/client/java/'+P+'/'+name) for name in (
        'client/chat/YzuiChatLayout.java', 'client/chat/YzuiChatRenderer.java', 'client/chat/CommandBranchHelp.java',
        'client/render/YzuiPalette.java', 'client/accessor/YzuiChatHistoryView.java',
        'client/accessor/CommandSuggestionPlayerLookup.java', 'client/accessor/YzuiSuggestionDescriptionBounds.java',
        'mixin/client/YzuiChatComponentMixin.java', 'mixin/client/YzuiChatScreenMixin.java', 'mixin/client/YzuiChatEditBoxMixin.java',
        'mixin/client/YzuiCommandSuggestionsMixin.java', 'mixin/client/YzuiSuggestionListMixin.java',
        'mixin/client/SuggestionListPlayerHeadsMixin.java')]
    with tempfile.TemporaryDirectory(prefix='yzwc-chat-ui-') as folder:
        temp = Path(folder)
        unsigned = temp / 'minecraft-fixture.jar'
        with ZipFile(ROOT/'minecraft_jar/26.3/26.3.jar') as original, ZipFile(unsigned, 'w') as target:
            for entry in original.infolist():
                name = entry.filename.upper()
                if name == 'META-INF/MANIFEST.MF' or name.startswith('META-INF/') and name.endswith(('.SF','.RSA','.DSA','.EC')): continue
                target.writestr(entry, original.read(entry.filename))
        cp = os.pathsep.join([str(unsigned), *map(str, libraries)])
        files = []
        for name, source in {**STUBS, 'YzuiChatChecks.java': CHECKS}.items():
            file = temp/name
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(source)
            files.append(str(file))
        result = subprocess.run([str(binary/'javac'), '-J-XX:-UsePerfData', '--release','25','-proc:none','-encoding','UTF-8','-cp',cp,'-d',str(temp),*files,*map(str,production)], capture_output=True,text=True)
        if result.returncode: raise SystemExit(result.stderr)
        result = subprocess.run([str(binary/'java'),'-XX:-UsePerfData','-cp',str(temp)+os.pathsep+cp,'YzuiChatChecks'],cwd=temp,capture_output=True,text=True)
        if result.returncode: raise SystemExit(result.stdout+result.stderr)
        print(result.stdout,end='')
        verify_hud_margin(binary, temp)
        # 签名取自实际 26.3 jar，避免凭源文件或旧版本 API 猜测。
        targets = {'net.minecraft.client.gui.components.ChatComponent':['getWidth()', 'getHeight()', 'extractRenderState(net.minecraft.client.gui.components.ChatComponent$ChatGraphicsAccess'],
                   'net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList':['extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor', 'private final net.minecraft.client.renderer.Rect2i rect;'],
                   'net.minecraft.client.gui.screens.ChatScreen':['protected void init();', 'extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor']}
        for target, signatures in targets.items():
            result = subprocess.run([str(binary/'javap'),'-classpath',str(unsigned),'-p',target],capture_output=True,text=True,check=True)
            for signature in signatures: assert signature in result.stdout, (target,signature)
    langs = [json.loads(p.read_text()) for p in (ROOT/'src/main/resources/assets/youzaiworldcore/lang').glob('*.json')]
    assert len(langs)==10 and all(set(langs[0])==set(lang) for lang in langs)
    registered = json.loads((ROOT/'src/client/resources/youzaiworldcore.client.mixins.json').read_text())['client']
    for name in ['YzuiChatComponentMixin','YzuiChatScreenMixin','YzuiChatEditBoxMixin','YzuiCommandSuggestionsMixin','YzuiSuggestionListMixin']:
        assert registered.count(name)==1,name
    print('Minecraft 26.3 签名、5 项 Mixin 注册及 10 种语言键集检查通过。')

if __name__ == '__main__':
    main()
