"""聊天保护真实数据包、Mixin 和现有聊天回归；隔离检查，不执行 Gradle 或运行游戏。"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
from verify_java_types import classpath_from_ide
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
SERVER_PACKAGE = 'top.csituka.youzaiworldcore.mixin'
CLIENT_PACKAGE = SERVER_PACKAGE + '.client'
SERVER = [
    'chat.privacy.ChatPrivacyInboundChatMixin', 'chat.privacy.ChatPrivacyInboundCommandMixin',
    'chat.privacy.ChatPrivacySessionMixin', 'chat.privacy.ChatPrivacyOutboundMixin',
    'chat.privacy.ChatPrivacyDedicatedServerMixin', 'chat.privacy.ChatPrivacyServerLogMixin',
    'chat.PlayerChatMessageMixin',
]
CLIENT = ['chat.privacy.' + name for name in [
    'ChatPrivacySendMixin', 'ChatPrivacyMinecraftMixin', 'ChatPrivacyTrustMixin', 'ChatPrivacyTagMixin',
    'ChatPrivacyToastMixin', 'ChatPrivacyReportMixin', 'ChatPrivacyOptionsMixin', 'ChatPrivacyChatOptionsMixin',
    'TelemetrySessionMixin', 'TelemetryButtonMixin',
]]
TARGETS = [
    'net.minecraft.network.protocol.game.ServerboundChatPacket',
    'net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket',
    'net.minecraft.server.network.ServerGamePacketListenerImpl',
    'net.minecraft.server.dedicated.DedicatedServer', 'net.minecraft.server.players.PlayerList',
    'net.minecraft.network.chat.PlayerChatMessage',
    'net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl', 'net.minecraft.client.Minecraft',
    'net.minecraft.client.multiplayer.chat.ChatListener', 'net.minecraft.client.multiplayer.chat.GuiMessageTag',
    'net.minecraft.client.gui.components.toasts.ToastManager', 'net.minecraft.client.gui.screens.social.PlayerEntry',
    'net.minecraft.client.Options', 'net.minecraft.client.gui.screens.options.ChatOptionsScreen',
    'com.mojang.authlib.services.MinecraftServicesUserApiService', 'net.minecraft.client.gui.layouts.GridLayout$RowHelper',
]


def verify_handshakes(binary, out, cp):
    """仅替换游戏与 Fabric 事件边界，执行真实两端握手处理器的拒绝、超时和连接隔离。"""
    fixture = out/'handshake-fixture'
    sources = {
        'verify/events/Event.java': 'package verify.events; public final class Event<T> { public T listener; public void register(T value){listener=value;} }',
        'net/minecraft/network/Connection.java': '''package net.minecraft.network;
public final class Connection {public boolean closed; public void disconnect(net.minecraft.network.chat.Component reason){closed=true;}}''',
        'net/minecraft/server/level/ServerPlayer.java': '''package net.minecraft.server.level;
public final class ServerPlayer {public final net.minecraft.server.network.ServerGamePacketListenerImpl connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(this);
 public boolean hasDisconnected(){return connection.closed;} public String getScoreboardName(){return "玩家";}}''',
        'net/minecraft/server/network/ServerGamePacketListenerImpl.java': '''package net.minecraft.server.network;
public final class ServerGamePacketListenerImpl {private final net.minecraft.server.level.ServerPlayer player; public boolean closed;
 public ServerGamePacketListenerImpl(net.minecraft.server.level.ServerPlayer p){player=p;} public net.minecraft.server.level.ServerPlayer getPlayer(){return player;}
 public void disconnect(net.minecraft.network.chat.Component reason){closed=true;}}''',
        'net/minecraft/server/MinecraftServer.java': '''package net.minecraft.server;
public final class MinecraftServer {public final Players players=new Players(); public Players getPlayerList(){return players;}
 public static final class Players {public final java.util.List<net.minecraft.server.level.ServerPlayer> list=new java.util.ArrayList<>();
 public java.util.List<net.minecraft.server.level.ServerPlayer> getPlayers(){return list;}}}''',
        'net/minecraft/client/multiplayer/ClientPacketListener.java': '''package net.minecraft.client.multiplayer;
public final class ClientPacketListener {public final net.minecraft.network.Connection connection=new net.minecraft.network.Connection();
 public net.minecraft.network.Connection getConnection(){return connection;}}''',
        'net/minecraft/client/Minecraft.java': '''package net.minecraft.client;
public final class Minecraft {public net.minecraft.client.multiplayer.ClientPacketListener current;
 public net.minecraft.client.multiplayer.ClientPacketListener getConnection(){return current;}}''',
        'net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents.java': '''package net.fabricmc.fabric.api.networking.v1;
public final class ServerPlayConnectionEvents {
 public interface Join {void on(net.minecraft.server.network.ServerGamePacketListenerImpl handler,Object sender,net.minecraft.server.MinecraftServer server);}
 public interface Disconnect {void on(net.minecraft.server.network.ServerGamePacketListenerImpl handler,net.minecraft.server.MinecraftServer server);}
 public static final verify.events.Event<Join> JOIN=new verify.events.Event<>();
 public static final verify.events.Event<Disconnect> DISCONNECT=new verify.events.Event<>();}''',
        'net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking.java': '''package net.fabricmc.fabric.api.networking.v1;
public final class ServerPlayNetworking {public static boolean supported=true;
 public static final java.util.Map<net.minecraft.server.level.ServerPlayer,top.csituka.youzaiworldcore.network.ChatPrivacyPayload> sent=new java.util.IdentityHashMap<>();
 public static boolean canSend(net.minecraft.server.level.ServerPlayer player,net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> id){return supported;}
 public static void send(net.minecraft.server.level.ServerPlayer player,net.minecraft.network.protocol.common.custom.CustomPacketPayload payload){sent.put(player,(top.csituka.youzaiworldcore.network.ChatPrivacyPayload)payload);}}''',
        'net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents.java': '''package net.fabricmc.fabric.api.event.lifecycle.v1;
public final class ServerLifecycleEvents {public static final verify.events.Event<java.util.function.Consumer<net.minecraft.server.MinecraftServer>> SERVER_STOPPED=new verify.events.Event<>();}''',
        'net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents.java': '''package net.fabricmc.fabric.api.event.lifecycle.v1;
public final class ServerTickEvents {public static final verify.events.Event<java.util.function.Consumer<net.minecraft.server.MinecraftServer>> END_SERVER_TICK=new verify.events.Event<>();}''',
        'net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents.java': '''package net.fabricmc.fabric.api.client.networking.v1;
public final class ClientPlayConnectionEvents {
 public interface Join {void on(net.minecraft.client.multiplayer.ClientPacketListener handler,Object sender,net.minecraft.client.Minecraft client);}
 public interface Disconnect {void on(net.minecraft.client.multiplayer.ClientPacketListener handler,net.minecraft.client.Minecraft client);}
 public static final verify.events.Event<Join> JOIN=new verify.events.Event<>();
 public static final verify.events.Event<Disconnect> DISCONNECT=new verify.events.Event<>();}''',
        'net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking.java': '''package net.fabricmc.fabric.api.client.networking.v1;
public final class ClientPlayNetworking {public static boolean supported=true;
 public static final java.util.List<top.csituka.youzaiworldcore.network.ChatPrivacyPayload> sent=new java.util.ArrayList<>();
 public static boolean canSend(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> id){return supported;}
 public static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload){sent.add((top.csituka.youzaiworldcore.network.ChatPrivacyPayload)payload);}}''',
        'net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents.java': '''package net.fabricmc.fabric.api.client.event.lifecycle.v1;
public final class ClientTickEvents {public static final verify.events.Event<java.util.function.Consumer<net.minecraft.client.Minecraft>> END_CLIENT_TICK=new verify.events.Event<>();}''',
        'top/csituka/youzaiworldcore/config/ChatPrivacySettings.java': '''package top.csituka.youzaiworldcore.config;
public final class ChatPrivacySettings {public static boolean enabled=true,required=true; public static boolean enabled(){return enabled;}
 public static boolean requireClient(){return enabled&&required;} public static int handshakeTimeoutTicks(){return 2;} public static void load(){}}''',
        'top/csituka/youzaiworldcore/client/config/ChatPrivacyClientSettings.java': '''package top.csituka.youzaiworldcore.client.config;
public final class ChatPrivacyClientSettings {public static boolean enabled=true,required=true; public static boolean enabled(){return enabled;}
 public static boolean requireServer(){return enabled&&required;} public static void load(){}}''',
        'top/csituka/youzaiworldcore/client/config/TelemetryClientSettings.java': 'package top.csituka.youzaiworldcore.client.config; public final class TelemetryClientSettings {public static void load(){}}',
        'top/csituka/youzaiworldcore/util/DebugLogger.java': '''package top.csituka.youzaiworldcore.util;
public final class DebugLogger {public static final DebugLogger SERVER=new DebugLogger(); public void debug(String m,String s,Object...a){} public void notice(String m,String s,Object...a){}}''',
        'HandshakeChecks.java': r'''
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyServer;
import top.csituka.youzaiworldcore.client.chat.ChatPrivacyClient;
import top.csituka.youzaiworldcore.network.ChatPrivacyPayload;
public final class HandshakeChecks {
 static int checks; static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
 static MinecraftServer server=new MinecraftServer(); static Minecraft client=new Minecraft();
 static ServerPlayer joinServer(){var p=new ServerPlayer();net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.listener.on(p.connection,null,server);return p;}
 static void serverTicks(){for(int i=0;i<3;i++)net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.listener.accept(server);}
 static ClientPacketListener joinClient(){var p=new ClientPacketListener();client.current=p;net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.listener.on(p,null,client);return p;}
 static void clientTicks(){for(int i=0;i<201;i++)net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.listener.accept(client);}
 public static void main(String[] args){
  net.minecraft.SharedConstants.tryDetectVersion(); ChatPrivacyServer.initialize();ChatPrivacyClient.initialize();
  net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.supported=false;
  check(joinServer().hasDisconnected(),"服务端未拒绝无能力客户端");
  net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.supported=true;
  var good=joinServer();var challenge=net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.sent.get(good);
  check(challenge.protectedChat(),"服务器保护能力未声明");
  ChatPrivacyServer.receive(good,new ChatPrivacyPayload(1,challenge.token(),true));serverTicks();check(!good.hasDisconnected(),"有效客户端被超时踢出");
  var disabled=joinServer();challenge=net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.sent.get(disabled);
  ChatPrivacyServer.receive(disabled,new ChatPrivacyPayload(1,challenge.token(),false));check(disabled.hasDisconnected(),"关闭保护的客户端通过握手");
  var old=joinServer();challenge=net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.sent.get(old);
  ChatPrivacyServer.receive(old,new ChatPrivacyPayload(2,challenge.token(),true));check(old.hasDisconnected(),"不兼容协议通过握手");
  var forged=joinServer();challenge=net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.sent.get(forged);
  ChatPrivacyServer.receive(forged,new ChatPrivacyPayload(1,challenge.token()+1,true));serverTicks();check(forged.hasDisconnected(),"错误连接令牌通过握手");
  var silent=joinServer();serverTicks();check(silent.hasDisconnected(),"无回复客户端未超时踢出");
  top.csituka.youzaiworldcore.config.ChatPrivacySettings.required=false;
  net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.supported=false;
  check(!joinServer().hasDisconnected(),"未强制对端时拒绝原版客户端");
  net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.supported=true;
  var optional=joinServer();serverTicks();check(!optional.hasDisconnected(),"可选握手超时仍踢出客户端");
  net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.listener.accept(server);
  net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.supported=false;
  check(joinClient().connection.closed,"客户端未拒绝无能力服务器");
  net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.supported=true;
  var valid=joinClient();ChatPrivacyClient.receive(client,valid,new ChatPrivacyPayload(1,713L,true));clientTicks();
  check(!valid.connection.closed,"有效服务器被超时踢出");
  var reply=net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.sent.getLast();
  check(reply.token()==713L&&reply.protectedChat(),"客户端未回送连接令牌与保护能力");
  var unprotected=joinClient();ChatPrivacyClient.receive(client,unprotected,new ChatPrivacyPayload(1,714L,false));check(unprotected.connection.closed,"客户端接受关闭保护的服务器");
  var incompatible=joinClient();ChatPrivacyClient.receive(client,incompatible,new ChatPrivacyPayload(2,715L,true));check(incompatible.connection.closed,"客户端接受不兼容协议");
  var noReply=joinClient();clientTicks();check(noReply.connection.closed,"无回复服务器未超时断开");
  var previous=joinClient();var current=joinClient();int count=net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.sent.size();
  ChatPrivacyClient.receive(client,previous,new ChatPrivacyPayload(1,716L,true));
  check(net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.sent.size()==count,"旧连接触发回复");clientTicks();check(current.connection.closed,"旧连接状态泄漏到新连接");
  top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings.enabled=false;
  var off=joinClient();ChatPrivacyClient.receive(client,off,new ChatPrivacyPayload(1,717L,false));
  check(!off.connection.closed,"客户端模块关闭后仍强制服务端保护");
  check(!net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.sent.getLast().protectedChat(),"模块关闭后谎报保护能力");
  System.out.println("两端握手拒绝、超时和连接隔离检查通过："+checks+" 项断言。");
 }
}
''',
    }
    files = []
    for name, source in sources.items():
        file = fixture/name
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(source)
        files.append(file)
    files += [ROOT/'src/main/java/top/csituka/youzaiworldcore/chat/privacy/ChatPrivacyServer.java',
              ROOT/'src/client/java/top/csituka/youzaiworldcore/client/chat/ChatPrivacyClient.java']
    runtime = str(fixture) + os.pathsep + cp
    subprocess.run([str(binary/'javac'), '--release', '25', '-proc:none', '-encoding', 'UTF-8', '-cp', runtime,
                    '-d', str(fixture), *map(str, files)], check=True)
    subprocess.run([str(binary/'java'), '-XX:-UsePerfData', '-cp', runtime, 'HandshakeChecks'], cwd=fixture, check=True)


def check_resources():
    server = json.loads((ROOT/'src/main/resources/youzaiworldcore.server.mixins.json').read_text())
    client = json.loads((ROOT/'src/client/resources/youzaiworldcore.client.mixins.json').read_text())
    assert set(SERVER) <= set(server['mixins'] + server.get('server', []))
    assert set(CLIENT) <= set(client['client'])
    required = {'disconnect.youzaiworldcore.chat_privacy.' + key for key in
                ['client_required', 'server_required', 'handshake_timeout', 'settings_changed']}
    required |= {'chat.youzaiworldcore.privacy.secure_chat_disabled', 'chat.youzaiworldcore.privacy.telemetry_disabled'}
    locales = list((ROOT/'src/main/resources/assets/youzaiworldcore/lang').glob('*.json'))
    assert len(locales) == 10
    for locale in locales:
        data = json.loads(locale.read_text())
        assert required <= data.keys(), locale
        assert all(isinstance(data[key], str) and data[key] for key in required), locale
    print('聊天保护 Mixin 注册及十种语言资源检查通过。', flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--classpath-file', type=Path)
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    check_resources()
    binary = java_bin(args.java_home)
    libraries = args.classpath_file.read_text().splitlines() if args.classpath_file else classpath_from_ide()
    with tempfile.TemporaryDirectory(prefix='yzwc-chat-privacy-') as temporary:
        out = args.output or Path(temporary)
        out.mkdir(parents=True, exist_ok=True)
        baseline = ['python3', '-B', str(ROOT/'tools/verify_yzui_chat.py'), '--output', str(out)]
        if args.java_home: baseline += ['--java-home', str(args.java_home)]
        classpath = out/'privacy-classpath.txt'
        classpath.write_text('\n'.join(libraries) + '\n')
        baseline += ['--classpath-file', str(classpath)]
        subprocess.run(baseline, check=True)
        cp = os.pathsep.join(map(str, [out, ROOT/'build/classes/java/main', ROOT/'build/classes/java/client', *libraries]))
        files = [ROOT/'src/verification/java/ChatPrivacyChecks.java', ROOT/'src/verification/java/yzui/audit/ChatPrivacyMixinChecks.java']
        subprocess.run([str(binary/'javac'), '--release', '25', '-proc:none', '-encoding', 'UTF-8', '-cp', cp,
                        '-d', str(out), *map(str, files)], check=True)
        subprocess.run([str(binary/'java'), '-XX:-UsePerfData', '-cp', cp, 'ChatPrivacyChecks'], cwd=out, check=True)
        for file, package, names in [('chat-client.mixins.json', CLIENT_PACKAGE, CLIENT),
                                     ('chat-server.mixins.json', SERVER_PACKAGE, SERVER)]:
            (out/file).write_text(json.dumps({'required': True, 'minVersion': '0.8', 'compatibilityLevel': 'JAVA_25',
                'package': package, 'mixins': names, 'injectors': {'defaultRequire': 1},
                'overwrites': {'requireAnnotations': True}}))
        (out/'privacy-targets.txt').write_text('\n'.join(TARGETS))
        (out/'privacy-mixins.txt').write_text('\n'.join([*(SERVER_PACKAGE+'.'+name for name in SERVER),
                                                     *(CLIENT_PACKAGE+'.'+name for name in CLIENT)]))
        # 元数据复制只依赖 EMPTY_TEXT，不启动无关的 Placeholder API 或 Fabric 游戏入口。
        helper = out/'metadata-stubs/top/csituka/youzaiworldcore/chat/ChatFormatHelper.java'
        helper.parent.mkdir(parents=True, exist_ok=True)
        helper.write_text('package top.csituka.youzaiworldcore.chat; public final class ChatFormatHelper {'
                          'public static final net.minecraft.network.chat.Component EMPTY_TEXT = net.minecraft.network.chat.Component.empty();}')
        subprocess.run([str(binary/'javac'), '--release', '25', '-proc:none', '-cp', cp,
                        '-d', str(out/'metadata-stubs'), str(helper)], check=True)
        subprocess.run([str(binary/'java'), '-XX:-UsePerfData', '-cp', cp, 'yzui.audit.ChatPrivacyMixinChecks',
                        str(out/'privacy-targets.txt'), str(out/'privacy-mixins.txt'), str(helper.with_suffix('.class'))], cwd=out, check=True)
        verify_handshakes(binary, out, cp)


if __name__ == '__main__':
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f'聊天保护验证失败，退出码 {error.returncode}；原因见上方输出。') from None
