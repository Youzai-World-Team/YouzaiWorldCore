"""真实依赖下隔离编译聊天变更，检查 HUD 历史、布局、命令用途和 Mixin；不构建或启动游戏。"""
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
CLIENT = ROOT / ('src/client/java/' + P)
MAIN = ROOT / ('src/main/java/' + P)

def verify_outbox(binary, out, cp):
    fixture = out / 'outbox-fixture'
    fixture.mkdir(parents=True, exist_ok=True)
    stubs = {
      P+'/api/ApiHttp.java': '''package top.csituka.youzaiworldcore.api;
import com.google.gson.*;import java.net.http.HttpResponse;
public final class ApiHttp {
 public static int ack=-1;
 @SuppressWarnings("unchecked") public static HttpResponse<String> request(String m,String p,String b){
  return (HttpResponse<String>)java.lang.reflect.Proxy.newProxyInstance(ApiHttp.class.getClassLoader(),new Class[]{HttpResponse.class},
   (proxy,method,args)->switch(method.getName()){case "statusCode"->ack<0?503:200;case "body"->"{\\"accepted\\":"+ack+"}";default->null;});}
 public static boolean successful(HttpResponse<?> r){return r.statusCode()==200;}
 public static JsonObject parse(String b){return JsonParser.parseString(b).getAsJsonObject();}
 public static int intValue(JsonObject o,String k,int f){return o.has(k)?o.get(k).getAsInt():f;}
 public static String failureMessage(){return "offline";}public static String responseMessage(JsonObject o){return "retry";}
}''',
      P+'/config/ChatArchiveSettings.java': 'package top.csituka.youzaiworldcore.config;public final class ChatArchiveSettings {public static boolean enabled(){return true;}}',
      P+'/util/DebugLogger.java': '''package top.csituka.youzaiworldcore.util;
public final class DebugLogger {public static final DebugLogger SERVER=new DebugLogger();
 public void warn(String m,String s,Object...a){}public void debug(String m,String s,Object...a){}
 public void exception(String m,String s,Throwable e){throw new AssertionError(s,e);}}
''',
    }
    files=[]
    for name,source in stubs.items():
        file=fixture/name;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(source);files.append(file)
    runtime=str(fixture)+os.pathsep+cp
    subprocess.run([str(binary/'javac'),'--release','25','-proc:none','-cp',runtime,'-d',str(fixture),*map(str,files),
      str(MAIN/'chat/ChatArchiveQueue.java'),str(ROOT/'src/verification/java/ChatArchiveQueueChecks.java')],check=True)
    subprocess.run([str(binary/'java'),'-XX:-UsePerfData','-cp',runtime,'ChatArchiveQueueChecks',str(fixture/'outbox.db')],cwd=fixture,check=True)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path, help='每行一个真实依赖路径；省略时读取 IDE 已解析依赖')
    parser.add_argument('--output', type=Path, help='保留隔离产物供问题复核')
    args = parser.parse_args()
    locales = list((ROOT/'src/main/resources/assets/youzaiworldcore/lang').glob('*.json'))
    reference = json.loads((ROOT/'src/main/resources/assets/youzaiworldcore/lang/en_us.json').read_text())
    keys = {key for key in reference if key.startswith(('chat.youzaiworldcore.hud.', 'command_help.youzaiworldcore.'))
            or key == 'screen.youzaiworldcore.yzhud.component.chat'}
    assert len(locales) == 10
    for locale in locales:
        entries = json.loads(locale.read_text())
        assert keys <= entries.keys(), locale
        assert all(entries[key].count('%s') == reference[key].count('%s') for key in keys), locale
    print(f'十种语言的 HUD 和用途说明键及占位符检查通过：{len(keys)} 个键。', flush=True)
    binary = java_bin(args.java_home)
    libs = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    mixin_names = ['ChatComponentMixin','YzuiChatComponentMixin','YzuiChatScreenMixin','YzuiChatEditBoxMixin',
        'YzuiCommandSuggestionsMixin','YzuiSuggestionListMixin','CommandSuggestionPlayerHeadsMixin','SuggestionListPlayerHeadsMixin',
        'ChatMentionSuggestionsMixin','ChatHudAlertMixin','ChatDamageCloseMixin']
    server_names = ['chat.ChatArchivePlayerMixin','chat.SystemChatPacketMixin','chat.OutgoingChatMessageMixin','chat.PlayerChatMessageMixin',
                    'chat.ServerGamePacketListenerImplMixin']
    files = list((CLIENT/'client/chat').glob('*.java')) + list((MAIN/'chat').glob('*.java'))
    files += [CLIENT/('mixin/client/'+name+'.java') for name in mixin_names]
    files += [MAIN/('mixin/'+name.replace('.','/')+'.java') for name in server_names]
    files += [CLIENT/('client/config/'+name+'.java') for name in ['ChatHudSettings','ChatStyleSettings','ClientGlobalSettings','ClientDefaultSettingsWriter','YzHudComponent','ClientExternalSettings','UiPreference']]
    files += [CLIENT/('client/'+name+'.java') for name in ['Client','hud/YzHudLayout','screen/YzHudSettingsScreen','screen/ChatHudSettingsScreen','accessor/YzuiChatHistoryView']]
    files += [CLIENT/'client/accessor/YzuiChatDraftAccess.java', MAIN/'network/ChatChannelPayload.java']
    files += list((MAIN/'chat/privacy').glob('*.java')) + list((MAIN/'mixin/chat/privacy').glob('*.java'))
    files += list((CLIENT/'mixin/client/chat/privacy').glob('*.java'))
    files += [MAIN/'network/ChatPrivacyPayload.java', MAIN/'config/ChatPrivacySettings.java']
    files += [CLIENT/('client/config/'+name+'.java') for name in ['ChatPrivacyClientSettings','TelemetryClientSettings','YzuiVisualStyle']]
    files += [MAIN/(name+'.java') for name in ['YouzaiworldCore','config/ChatArchiveSettings','config/GlobalSettings','config/DefaultSettingsWriter','command/ReloadCommand','network/ChatLocalRecordPayload','network/ModNetworking','network/ModPayloadTypes']]
    files += [CLIENT/('client/'+name+'.java') for name in [
        'animation/YzuiScroll','animation/YzuiMotion','animation/YzuiSpring','animation/GuiAnimationController','screen/YzuiSettingsPage',
        'accessor/YzuiSuggestionDescriptionBounds','accessor/CommandSuggestionPlayerLookup','render/YzuiListRow',
        'screen/widget/YzuiListButton','screen/widget/YzuiSearchBox','screen/widget/YzuiTabBar','screen/widget/YzuiStyleOverride',
        'render/MdiIcon','render/MdiFont','render/YzuiTypography','screen/widget/TransparentButton','map/MapGroupIcons','map/MapCanvas',
        'render/YzuiSlider','render/YzuiControls','render/YzuiRipple','map/MapRenderer','hud/ScoreboardSidebarRenderer',
        'netmusic/MusicHudRenderer','guidebook/GuideBookHud','screen/widget/TransparentButton']]
    # 编译实际主题，避免测试替身掩盖参数签名错误。
    files += [CLIENT/'client/render/YzuiScrollbar.java', CLIENT/'client/render/RoundedRect.java', CLIENT/'client/render/YzuiTheme.java', ROOT/'src/verification/java/ChatHudChecks.java',ROOT/'src/verification/java/yzui/audit/ChatMixinChecks.java',ROOT/'src/verification/java/yzui/audit/YzuiMixinService.java']
    with tempfile.TemporaryDirectory(prefix='yzwc-chat-check-') as temp:
        out = args.output or Path(temp)
        out.mkdir(parents=True,exist_ok=True)
        cp = os.pathsep.join(map(str,[out,ROOT/'src/client/resources',ROOT/'build/classes/java/main',ROOT/'build/classes/java/client',*libs]))
        subprocess.run([str(binary/'javac'),'--release','25','-proc:none','-encoding','UTF-8','-cp',cp,'-d',str(out),*map(str,files)],check=True)
        print(f'真实依赖隔离编译通过：{len(files)} 个源文件。',flush=True)
        subprocess.run([str(binary/'java'),'-XX:-UsePerfData','-cp',cp,'ChatHudChecks'],cwd=out,check=True)
        targets = ['net.minecraft.client.gui.components.ChatComponent','net.minecraft.client.gui.screens.ChatScreen',
          'net.minecraft.client.gui.components.EditBox','net.minecraft.client.gui.components.CommandSuggestions',
          'net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList','net.minecraft.client.gui.Hud',
          'net.minecraft.network.chat.OutgoingChatMessage','net.minecraft.network.chat.PlayerChatMessage',
          'net.minecraft.server.network.ServerGamePacketListenerImpl','net.minecraft.server.network.ServerCommonPacketListenerImpl',
          'net.minecraft.client.multiplayer.ClientPacketListener']
        configs = [('chat-client.mixins.json','top.csituka.youzaiworldcore.mixin.client',mixin_names),
                   ('chat-server.mixins.json','top.csituka.youzaiworldcore.mixin',server_names)]
        for name,package,names in configs:
            (out/name).write_text(json.dumps({'required':True,'minVersion':'0.8','compatibilityLevel':'JAVA_25','package':package,
              'mixins':names,'injectors':{'defaultRequire':1},'overwrites':{'requireAnnotations':True}}))
        (out/'targets.txt').write_text('\n'.join(targets))
        (out/'mixins.txt').write_text('\n'.join(config[1]+'.'+name for config in configs for name in config[2]))
        for service in ['IMixinService','IGlobalPropertyService']:
            file=out/('META-INF/services/org.spongepowered.asm.service.'+service)
            file.parent.mkdir(parents=True,exist_ok=True);file.write_text('yzui.audit.YzuiMixinService\n')
        subprocess.run([str(binary/'java'),'-XX:-UsePerfData','-cp',cp,'yzui.audit.ChatMixinChecks',str(out/'targets.txt'),str(out/'mixins.txt')],cwd=out,check=True)
        verify_outbox(binary, out, cp)

if __name__ == '__main__':
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f'聊天验证失败，退出码 {error.returncode}；原因见上方输出。') from None
