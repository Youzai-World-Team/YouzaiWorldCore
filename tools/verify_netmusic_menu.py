"""执行实际音乐菜单与滑轨的离线回归；记录绘制/网络替身，不启动游戏或访问音乐 API。

检查各页在多种 GUI 尺寸下的控件边界、列表滚动、权限、输入保留与滑轨提交。
不代替 Minecraft 的 GPU 渲染或网易云账号联调。
"""
from pathlib import Path
import os
import subprocess
import tempfile
import verify_yzui_menu as base
from verify_logging import java_bin

ROOT, CLIENT, P, C = base.ROOT, base.CLIENT, base.P, base.C
STUBS = {}


def key(name):
    return name.replace('.', '/') + '.java'


def stub(name, body):
    package = name.rpartition('.')[0]
    STUBS[key(name)] = 'package ' + package + ';\n' + body


stub('org.jspecify.annotations.Nullable', '@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE) public @interface Nullable {}')


for name in ('net.minecraft.client.resources.language.I18n', 'org.jspecify.annotations.NonNull', 'org.joml.Vector2f',
             'net.minecraft.resources.Identifier', 'com.mojang.blaze3d.platform.InputConstants',
             'net.minecraft.client.input.CharacterEvent', 'net.minecraft.client.input.MouseButtonEvent',
             'net.minecraft.client.gui.components.Tooltip', 'net.minecraft.client.gui.components.AbstractWidget',
             'net.minecraft.client.gui.narration.NarrationElementOutput', 'net.minecraft.client.renderer.RenderPipelines',
             "net.minecraft.util.FormattedCharSequence", "net.minecraft.network.chat.Style", C + ".render.YzuiTypography",
             'net.minecraft.client.gui.GuiGraphicsExtractor', 'net.minecraft.client.player.LocalPlayer',
             'net.minecraft.client.Minecraft', 'net.minecraft.client.Options', 'net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking',
             'net.fabricmc.loader.api.FabricLoader', 'net.minecraft.client.gui.screens.ChatScreen',
             C + '.MailClientState', C + '.screen.widget.DropdownButton', C + '.screen.MailComposeScreen',
             C + '.screen.MailSentScreen', C + '.screen.PermissionEditorScreen', C + '.screen.map.YzWorldMapScreen',
             C + '.skill.ClientAttributeData', P + '.network.AdminMenuRequestPayload', P + '.network.AdminMenuStatePayload',
             P + '.network.AdminEventStatePayload', P + '.event.ManagedEvent', P + '.network.MailSentListPayload',
             P + '.network.WorldPoolMenuStatePayload', P + '.network.WorldPoolTeleportResultPayload',
             P + '.network.PlayerSettingsStatePayload', P + '.util.DebugLogger', C + '.render.YzuiTheme'):
    STUBS[key(name)] = base.STUBS[key(name)]

# 宿主菜单、首页和音乐子页使用实际代码，仅替换无关入口与原版运行环境。
stub(P + '.network.PetMenuStatePayload', 'public record PetMenuStatePayload() {}')
stub(C + '.screen.MailToast', 'public class MailToast { public static void render(Object... args){} }')
stub(C + '.title.TitleClientState', '''public class TitleClientState {
 public static net.minecraft.network.chat.Component equippedComponent(java.util.UUID id){return net.minecraft.network.chat.Component.empty();}
}''')
stub(C + '.screen.widget.MenuNavigationButton', '''public class MenuNavigationButton extends TransparentButton {
 public MenuNavigationButton(int x,int y,int w,int h,String name,Object icon,Object cell,Runnable run){
  super(x,y,w,h,net.minecraft.network.chat.Component.literal(name),run);}
 public void setDetail(net.minecraft.network.chat.Component text){}
}''')
for page in ('Mail','Admin','AdminEvent','More','Pet','Settings','SwitchWorld','AboutMe','AdventureLevel','Title'):
    stub(C + '.screen.element.' + page + 'MenuElements', f'''public class {page}MenuElements implements MenuElementGroup {{
 public {page}MenuElements(Object... args){{}}
 public boolean isRoot(){{return false;}} public String getTitleText(){{return "";}} public String getSubtitleText(){{return null;}}
 public void applyState(Object... args){{}} public void applyResult(Object... args){{}}
 public java.util.List<net.minecraft.client.gui.components.AbstractWidget> createButtons(
    top.csituka.youzaiworldcore.client.screen.MenuScreen screen,int w,int h,float scale,float alpha){{return java.util.List.of();}}
}}''')
for name in ('MailBaseScreen', 'YzHudSettingsScreen'):
    stub(C + '.screen.' + name, f'''public class {name} extends net.minecraft.client.gui.screens.Screen {{
 public {name}(){{super(net.minecraft.network.chat.Component.empty());}}
}}''')
stub('net.minecraft.client.gui.screens.inventory.AbstractContainerScreen', '''public class AbstractContainerScreen<T>
 extends net.minecraft.client.gui.screens.Screen { public AbstractContainerScreen(){super(net.minecraft.network.chat.Component.empty());} }''')

STUBS[key('net.minecraft.client.gui.components.AbstractWidget')] = STUBS[key('net.minecraft.client.gui.components.AbstractWidget')].replace(
    'public void onClick(MouseButtonEvent e,boolean actual){}',
    'public void onClick(MouseButtonEvent e,boolean actual){} public void onRelease(MouseButtonEvent e){} protected void onDrag(MouseButtonEvent e,double x,double y){}')
STUBS[key('net.minecraft.client.Minecraft')] = STUBS[key('net.minecraft.client.Minecraft')].replace(
    'public void setScreen(Screen s){screen=s;}', 'public Screen screen(){return screen;} public void setScreen(Screen s){screen=s;}').replace(
    'public class Minecraft {', 'public class Minecraft { public final Minecraft mouseHandler=this; public boolean isLeftPressed(){return false;}').replace(
    'public static class Textures {', '''public static class Textures {
    public static final java.util.Map<Identifier,net.minecraft.client.renderer.texture.DynamicTexture> registered=new java.util.HashMap<>();
    public void register(Identifier id,net.minecraft.client.renderer.texture.DynamicTexture texture){
        if(registered.put(id,texture)!=null)throw new AssertionError("封面纹理重复注册");
    }
    public void release(Identifier id){registered.remove(id).close();}
    ''')
stub(P + '.YouzaiworldCore', 'public class YouzaiworldCore {public static final String MOD_ID="youzaiworldcore";}')
stub(C + '.config.ClientExternalSettings', '''public class ClientExternalSettings {
 public static boolean enabled=true; public static boolean isYzuiEnabled(){return enabled;}
}''')
stub('com.mojang.blaze3d.platform.NativeImage', '''public class NativeImage {
 public final java.nio.ByteBuffer bytes;
 public NativeImage(int w,int h,boolean clear){bytes=java.nio.ByteBuffer.allocate(w*h*4);}
 public java.nio.ByteBuffer getPixelBytes(){return bytes;} public void close(){}
}''')
stub('com.mojang.renderpearl.api.textures.FilterMode', 'public enum FilterMode {LINEAR}')
stub('com.mojang.renderpearl.api.textures.GpuSampler', 'public class GpuSampler {}')
stub('com.mojang.blaze3d.systems.RenderSystem', '''public class RenderSystem {
 public static RenderSystem getSamplerCache(){return new RenderSystem();}
 public com.mojang.renderpearl.api.textures.GpuSampler getClampToEdge(Object mode){return null;}
}''')
stub('net.minecraft.client.renderer.texture.DynamicTexture', '''
import com.mojang.blaze3d.platform.NativeImage;
public class DynamicTexture {
 public final NativeImage image;
 public DynamicTexture(java.util.function.Supplier<String> name,NativeImage pixels){image=pixels;}
 public com.mojang.renderpearl.api.textures.GpuSampler getSampler(){return null;}
 public void close(){image.close();}
}''')
# 颜色由实际菜单调色板提供。
STUBS[key(C + '.render.YzuiTheme')] = STUBS[key(C + '.render.YzuiTheme')].replace('public static int text(){return -1;}', 'public static int text(){return colors.text();}').replace('public static int textMuted(){return -1;}', 'public static int textMuted(){return colors.textMuted();}').replace('public static int primary(){return -1;}', 'public static int primary(){return colors.primary();}').replace('public static int primaryContainer(){return -1;}', 'public static int primaryContainer(){return colors.primaryContainer();}').replace('public static int error(){return -1;}', 'public static int warning(){return colors.warning();} public static int error(){return colors.error();}')
STUBS[key('net.minecraft.client.gui.GuiGraphicsExtractor')] = STUBS[key('net.minecraft.client.gui.GuiGraphicsExtractor')].replace(
    'public void nextStratum(){}', '''public void nextStratum(){}
    public int guiWidth(){return 640;} public int guiHeight(){return 360;}
    public void setTooltipForNextFrame(Font f,Component c,int x,int y){}
''').replace('double sx=1,sy=1,tx,ty,angle;', 'public double sx=1,sy=1,tx,ty,angle;').replace(
    'text(f,s.getString(),x,y,c,shadow);', 'box("text",x,y,f.width(s),f.lineHeight,s.getString());')
STUBS[key(C + '.render.YzuiTheme')] = STUBS[key(C + '.render.YzuiTheme')].replace('public class YzuiTheme {',
    'public class YzuiTheme { public static boolean isCustomScreen(net.minecraft.client.gui.screens.Screen s){return s instanceof top.csituka.youzaiworldcore.client.screen.MenuScreen;} public static int secondaryContainer(){return colors.secondaryContainer();} public static int scrim(){return 0x66000000;}')
stub(C + '.render.YzuiControls', '''public class YzuiControls {
 public static final float DISABLED_OPACITY=0.38f;
 public static boolean keyboardFocus(boolean focused){return focused;}
}''')
stub(C + '.render.YzuiWave', '''public class YzuiWave {
 public interface Canvas {void youzaiworldcore$wave(float x,float cy,LoadingProgress.Frame frame,int color);}
}''')
stub(C + '.render.YzuiLoadingIndicator', '''public class YzuiLoadingIndicator {
 public static final int RADIUS=10,TEXT_OFFSET=32;
 public static void draw(net.minecraft.client.gui.GuiGraphicsExtractor g,int cx,int cy,int color){
  g.box("indicator",cx-RADIUS,cy-RADIUS,RADIUS*2,RADIUS*2,"");
 }
}''')
stub('net.minecraft.ChatFormatting', 'public enum ChatFormatting {BOLD}')
STUBS[key('net.minecraft.network.chat.Style')] = STUBS[key('net.minecraft.network.chat.Style')].replace(
    'record Style(Object font) {', 'record Style(Object font,boolean bold) { public Style(Object font){this(font,false);}').replace(
    'withBold(boolean value) { return this;', 'withBold(boolean value) { return new Style(font,value);')
stub('net.minecraft.network.chat.FormattedText', '''public interface FormattedText {
 static Component of(String s,Style style){return new Component(s,style);}
}''')
stub('net.minecraft.network.chat.contents.TranslatableContents', '''public record TranslatableContents(String getKey,Object[] getArgs) {}''')
stub('net.minecraft.network.chat.Component', '''
public record Component(String value,Style getStyle) implements FormattedText {
 public Component(String value){this(value,Style.EMPTY);}
 public net.minecraft.util.FormattedCharSequence getVisualOrderText(){return new net.minecraft.util.FormattedCharSequence(value);}
 public Object getContents(){return value;} public java.util.List<Component> getSiblings(){return java.util.List.of();}
 public static Component empty(){return literal("");} public static Component literal(String s){return new Component(s);}
 public static Component translatable(String s,Object... args){return literal(s);} public String getString(){return value;}
 public Component copy(){return this;} public Component append(String s){return literal(value+s);}
 public Component withStyle(net.minecraft.ChatFormatting style){return new Component(value,getStyle.withBold(true));}
}
''')
stub('net.minecraft.client.input.KeyEvent', '''
public record KeyEvent(int key) {public boolean hasShiftDown(){return false;} public boolean isEscape(){return key==41;}}
''')
stub('net.minecraft.client.input.MouseButtonInfo', 'public record MouseButtonInfo(int button,int modifiers) {}')
stub('net.minecraft.client.input.MouseButtonEvent', '''
public record MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo) {
 public MouseButtonEvent(double x, double y, int button){this(x,y,new MouseButtonInfo(button,0));}
 public int button(){return buttonInfo.button();}
}''')
stub('net.minecraft.client.gui.Font', '''
public class Font {
 public final int lineHeight=9;
 public int width(String s){return s.codePoints().map(c -> c>127?9:6).sum();}
 public int width(net.minecraft.network.chat.Component s){return width(s.getString())+(s.getStyle().bold()?s.getString().length():0);}
 public net.minecraft.network.chat.Component substrByWidth(net.minecraft.network.chat.Component s,int width){return s;}
 public java.util.List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.Component s,int width){
  return s.getString().lines().map(net.minecraft.util.FormattedCharSequence::new).toList();
 }
}
''')
stub('net.minecraft.client.gui.screens.Screen', '''
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.AbstractWidget;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
public class Screen {
 public int width=640,height=360; public final Component title;
 protected final Font font=net.minecraft.client.Minecraft.getInstance().font;
 protected final net.minecraft.client.Minecraft minecraft=net.minecraft.client.Minecraft.getInstance();
 public final java.util.List<AbstractWidget> registered=new java.util.ArrayList<>(); private AbstractWidget focused;
 private final java.util.List<AbstractWidget> rendered=new java.util.ArrayList<>();
 private final YzuiRipple.Rebuild ripples=new YzuiRipple.Rebuild();
 public Screen(Component title){this.title=title;} protected void init(){}
 public java.util.List<AbstractWidget> children(){return registered;}
 public void clearFocus(){setFocused(null);} public void setDragging(boolean value){} public void removed(){}
 protected void clearWidgets(){ripples.capture(registered);registered.clear();rendered.clear();}
 protected void removeWidget(AbstractWidget w){registered.remove(w);rendered.remove(w);if(focused==w)setFocused(null);}
 protected <T extends AbstractWidget> T addWidget(T w){registered.add(w);ripples.restore(w);return w;}
 protected <T extends AbstractWidget> T addRenderableWidget(T w){rendered.add(w);return addWidget(w);}
 public void setFocused(AbstractWidget w){if(focused!=null)focused.setFocused(false);focused=w;if(w!=null)w.setFocused(true);}
 public Object getFocused(){return focused;} public void setInitialFocus(AbstractWidget w){setFocused(w);}
 public void extractBackground(GuiGraphicsExtractor g,int x,int y,float tick){}
 public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float tick){ripples.finish();for(var w:rendered)w.extractRenderState(g,x,y,tick);}
 public void onClose(){} public void tick(){} public boolean isPauseScreen(){return false;}
 public boolean charTyped(CharacterEvent event){return focused instanceof net.minecraft.client.gui.components.EditBox e && e.charTyped(event);}
 public boolean shouldCloseOnEsc(){return true;} public boolean keyPressed(KeyEvent e){return focused!=null && focused.keyPressed(e);}
 public boolean mouseClicked(MouseButtonEvent e,boolean twice){
  for(var w:registered)if(w.mouseClicked(e,twice)){setFocused(w);return true;}
  return false;
 }
 public boolean mouseScrolled(double x,double y,double a,double b){return false;}
}
''')
stub(C + '.render.YzuiBackdrop', '''
public class YzuiBackdrop {
 public static void render(net.minecraft.client.gui.GuiGraphicsExtractor g,net.minecraft.client.gui.screens.Screen screen,float tick){
  g.trace.add(screen.getClass().getSimpleName());
 }
}
''')
stub('net.minecraft.client.gui.components.EditBox', '''
public class EditBox extends AbstractWidget {
 private String value=""; private int cursor; private java.util.function.Consumer<String> change=x -> {};
 public EditBox(net.minecraft.client.gui.Font font,int x,int y,int w,int h,net.minecraft.network.chat.Component c){super(x,y,w,h,c);}
 public boolean charTyped(net.minecraft.client.input.CharacterEvent e){setValue(value+(char)e.codepoint());return true;}
 public void setMaxLength(int v){} public void setHint(net.minecraft.network.chat.Component c){}
 public void setValue(String v){value=v;cursor=v.length();change.accept(v);} public String getValue(){return value;}
 public void setResponder(java.util.function.Consumer<String> c){change=c;}
 public int getCursorPosition(){return cursor;} public void setCursorPosition(int v){cursor=v;}
}
''')
stub('net.minecraft.client.gui.components.AbstractSliderButton', '''
public abstract class AbstractSliderButton extends AbstractWidget {
 protected double value;
 public AbstractSliderButton(int x,int y,int w,int h,net.minecraft.network.chat.Component c,double initial){super(x,y,w,h,c);value=initial;}
 protected abstract void updateMessage(); protected abstract void applyValue();
 public void onClick(net.minecraft.client.input.MouseButtonEvent e,boolean actual){value=Math.clamp((e.x()-getX()-4)/(getWidth()-8),0,1);applyValue();updateMessage();}
 public void onRelease(net.minecraft.client.input.MouseButtonEvent e){}
 public boolean keyPressed(net.minecraft.client.input.KeyEvent e){if(!active||!isFocused())return false;if(e.key()!=79&&e.key()!=80)return false;value=Math.clamp(value+(e.key()==79?1:-1)*0.01,0,1);applyValue();updateMessage();return true;}
}
''')
stub('net.minecraft.network.FriendlyByteBuf', '''
public class FriendlyByteBuf {public void writeVarLong(long v){} public void writeUtf(String s,int n){} public void writeVarInt(int v){} public long readVarLong(){return 1;} public String readUtf(int n){return "";} public int readVarInt(){return 1;}}
''')
stub(C + '.animation.GuiAnimationController', '''
public class GuiAnimationController {
 public record ContentState(float opacity) {}
 public static float opacity=1;
 public static ContentState pushContent(YzuiMotion.Frame frame){var old=new ContentState(opacity);opacity*=frame.opacity();return old;}
 public static void restoreContent(ContentState previous){opacity=previous.opacity();}
 public static boolean isBackgroundRendering(){return false;}
 public static boolean animated;
 public static boolean isDisabled(){return !animated;}
 public static boolean isExiting(Object s){return false;}
 public static boolean isEnabled(){return animated && top.csituka.youzaiworldcore.client.config.ClientExternalSettings.isYzuiEnabled();}
 public static boolean prefersStaticVisuals(){return !animated;}
 public static boolean immediate;
 public static void setScreenImmediately(net.minecraft.client.Minecraft.Gui gui,net.minecraft.client.gui.screens.Screen s){immediate=true;gui.setScreen(s);}
}
''')
# 协议未改动，替身只提供快照和提交的记录类型，所有页面/交互逻辑执行生产代码。
stub(P + '.netmusic.NetMusicMenuPackets', '''
import java.util.*;
public class NetMusicMenuPackets {
 public enum Action {VIEW,ON,OFF,SERVER,ROOM,PERSON,PLAY,PAUSE,NEXT,SEEK_BEGIN,SEEK_END,REMOVE_NUMBER,REMOVE_SONG,REMOVE_RANGE,REMOVE_ALL,SHARE_SONG,SHARE_PLAYLIST,CREATE,JOIN,SELECT,INVITE,RENAME,KICK,TRANSFER,DELETE_OWNED,ROOM_PERMISSION,ADMIN_ENABLE,ADMIN_ROOMS,ADMIN_PERMISSION,ADMIN_ROOM,ADMIN_PLAYER,ADMIN_DELETE}
 public record Request(int requestId,Action action,String context,String first,String second){public static final Object ID=new Object();}
 public static final int MAX_PLAYER_PAGE=16;
 public record PlayerPickerRequest(int requestId,Action action,String room,String query,int page,int pageSize){public static final Object ID=new Object();}
 public record PlayerPickerReply(int requestId,String error,List<PlayerRow> players,boolean more){}
 public record PlayerRow(UUID id,String name,boolean online){}
 public record QueueRow(MusicTrack track,boolean removable){}
 public record RoomRow(String id,String name,boolean owned){}
 public record View(boolean enabled,boolean listening,boolean roomsEnabled,boolean administrator,String target,String selected,int operations,int serverRules,int roomRules,int memberCount,List<String> members,List<RoomRow> rooms,List<QueueRow> queue,List<MusicTrack> history){
  public boolean permits(MusicOperation op){return allows(operations,op);} public static boolean allows(int mask,MusicOperation op){return (mask&(1<<op.ordinal()))!=0;}
 }
 public record Reply(int requestId,boolean failed,String message,View view){}
}
''')
stub(C + '.netmusic.NetMusicClientConfig', '''
public class NetMusicClientConfig {
 public static String cookie="saved",key="chksz_test"; public static int volume=50,writes;
 public static String cookie(){return cookie;} public static String key(){return key;} public static int volume(){return volume;}
 public static void setCookie(String v){cookie=v;}
 public static void setKey(String v){key=v;} public static void setVolume(int v){volume=v;writes++;}
}
''')
stub(C + '.netmusic.NetMusicClient', '''
import java.util.*;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
public class NetMusicClient {
 public record State(boolean playing,String target,long occurrence,long seekRevision,MusicTrack track){
  public boolean listening(){return true;}
 }
 public static void message(net.minecraft.client.Minecraft c,String text){}
 public static final Tasks IO=new Tasks();
 public static class Tasks {
  final Queue<java.util.concurrent.FutureTask<?>> queue=new ArrayDeque<>();
  public <T> java.util.concurrent.Future<T> submit(java.util.concurrent.Callable<T> work){
   var task=new java.util.concurrent.FutureTask<T>(work);queue.add(task);return task;
  }
  public java.util.concurrent.Future<?> submit(Runnable work){return submit(()->{work.run();return null;});}
  void finish(){while(!queue.isEmpty())queue.remove().run();}
 }
 public static State current; public static long position=60000; public static java.util.function.BiConsumer callback;
 public static State state(){return current;} public static long displayPosition(){return position;}
 public static boolean adding; public static boolean adding(){return adding;}
 public interface Work<T>{T run() throws Exception;}
 public static <T> void run(net.minecraft.client.Minecraft client,Work<T> work,java.util.function.BiConsumer<T,String> done){callback=done;}
 public static Work<List<MusicTrack>> added; public static void add(net.minecraft.client.Minecraft client,Work<List<MusicTrack>> work){added=work;}
 public static void login(net.minecraft.client.Minecraft c){} public static void logout(net.minecraft.client.Minecraft c){}
}
''')
stub(C + '.netmusic.NeteaseMusicApi', '''
import java.util.*;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
public class NeteaseMusicApi {
 record QrSession(String url,String cookie){}
 static int loginCode=801;
 static QrSession loginKey() throws InterruptedException{return new QrSession("local","local-cookie");}
 static int checkLogin(QrSession session) throws InterruptedException,MusicHttp.Failure{return loginCode;}
 static List<MusicArtist> searchArtists(String keyword,String cookie){return List.of();}
 static MusicArtist.Profile artistProfile(MusicArtist artist,long song,String cookie){return null;}
 static final List<List<Long>> batches=new ArrayList<>();
 static Map<Long,String> albumCovers(List<Long> ids,String cookie){
  batches.add(ids);var result=new HashMap<Long,String>();
  for(long id:ids)result.put(id,"https://p1.music.126.net/"+id+".jpg?unwanted=1");
  return result;
 }
 static java.net.URI mediaUri(String address){return address.isEmpty()?null:java.net.URI.create(address);}
 public record Favorites(List<MusicTrack> tracks,boolean more,int firstIndex){} public record Account(String name,long id){}
 public static List<MusicTrack> search(String q,String c){return List.of();} public static MusicTrack song(long id,String c){return new MusicTrack(id,"歌曲","歌手",180000);}
 public static List<MusicTrack> playlist(long id,int first,int last,String c){return List.of();}
 public static Favorites favorites(int page,String c){return new Favorites(List.of(),false,1);} public static Account account(String c){return null;}
}
''')
stub(C + '.netmusic.MusicHttp', '''
import java.net.http.HttpRequest;
public class MusicHttp {
 static class Failure extends java.io.IOException {}
 static final java.util.List<String> requests=new java.util.ArrayList<>();
 static byte[] image,large;
 static HttpRequest.Builder request(java.net.URI uri,int seconds){return HttpRequest.newBuilder(uri);}
 record Response(int statusCode,byte[] body){}
 static Response send(HttpRequest request,int limit,String service){
  if(request.headers().firstValue("Cookie").isPresent())throw new AssertionError("封面带有凭据");
  String uri=request.uri().toString();requests.add(uri);
  return new Response(200,uri.endsWith("1024y1024")?large:image);
 }
}''')
stub(C + '.netmusic.ChkszMusicApi', 'public class ChkszMusicApi {public static String status(){return "额度";} public static boolean validKey(String key){return key.startsWith("chksz_");}}')
stub('com.google.zxing.BarcodeFormat', 'public enum BarcodeFormat { QR_CODE }')
stub('com.google.zxing.EncodeHintType', 'public enum EncodeHintType { MARGIN }')
stub('com.google.zxing.common.BitMatrix', '''public class BitMatrix {
 public int getWidth(){return 37;} public int getHeight(){return 37;} public boolean get(int col,int row){return col==row;}
}''')
stub('com.google.zxing.qrcode.QRCodeWriter', '''public class QRCodeWriter {
 public com.google.zxing.common.BitMatrix encode(String text,Object type,int w,int h,Object hints){
  return new com.google.zxing.common.BitMatrix();
 }
}''')
STUBS[key('net.minecraft.client.Minecraft')] = STUBS[key('net.minecraft.client.Minecraft')].replace(
    'public class Minecraft {', 'public class Minecraft { public void execute(Runnable task){task.run();}')
stub(C + '.netmusic.MusicHudPresentation', '''
public class MusicHudPresentation {
 final LyricMotion motion=new LyricMotion();
 public static MusicHudPresentation forTrack(long id){return new MusicHudPresentation();}
 public static boolean ready=true,empty=false;
 public static boolean enabled(){return true;} public boolean lyricsReady(){return ready;}
 static LyricTimeline timeline=LyricTimeline.parse("[00:00]前奏\\n[00:30]第一行歌词\\n[01:00]现在演唱的歌词\\n[01:30]下一行歌词\\n[02:00]结尾");
 public LyricTimeline lyrics(){return empty?LyricTimeline.EMPTY:timeline;}
}
''')
stub(C + '.config.YzHudComponent', 'public enum YzHudComponent {MUSIC}')
stub(C + '.config.YzHudSettings', 'public class YzHudSettings {public static float getOpacity(Object c){return 1;}}')
stub(C + '.hud.YzHudLayout', '''public class YzHudLayout {
 public static final int PADDING=4;
 public static int componentWidth(Object c){return 220;} public static int componentHeight(Object c){return 60;}
 public static int defaultLeft(Object c,int w,int width){return 0;} public static int defaultTop(Object c,int h,int height){return 0;}
}''')
stub('net.minecraft.locale.Language', '''public class Language {
 public static Language getInstance(){return new Language();}
 public net.minecraft.util.FormattedCharSequence getVisualOrder(net.minecraft.network.chat.Component s){
  return new net.minecraft.util.FormattedCharSequence(s.getString());}
}''')
STUBS[key(C + '.render.YzuiTheme')] = STUBS[key(C + '.render.YzuiTheme')].replace('public class YzuiTheme {', '''public class YzuiTheme {
 public static void hudText(Object... args){} public static void hudCell(Object... args){}
 public static void hudTextCard(Object... args){} public static void hudProgress(Object... args){}
''')

HARNESS = r'''
package top.csituka.youzaiworldcore.client.netmusic;
import java.util.*;
import java.lang.reflect.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.input.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import top.csituka.youzaiworldcore.netmusic.*;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.*;
import top.csituka.youzaiworldcore.client.render.*;
import top.csituka.youzaiworldcore.client.animation.*;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.element.*;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiListButton;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
@SuppressWarnings({"unchecked", "rawtypes"})
public class MusicMenuChecks {
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static class Host extends MenuScreen {
  final MusicMenuElements music;
  Host(){this(new MusicMenuElements());}
  Host(MenuElementGroup page){super(page);music=page instanceof MusicMenuElements m?m:null;}
  void setup(int w,int h){width=w;height=h;YzuiViewport.configure(this,w,h);init();}
  @Override public void init(){super.init();}
  void age(long ms)throws Exception{
   var f=MenuScreen.class.getDeclaredField("transitionStartTime");f.setAccessible(true);f.setLong(this,System.currentTimeMillis()-ms);
  }
 }
 static Object get(Object o,String field)throws Exception {if(o instanceof Host s)o=s.music;var f=o.getClass().getDeclaredField(field);f.setAccessible(true);return f.get(o);}
 static void set(Object o,String field,Object value)throws Exception {if(o instanceof Host s)o=s.music;var f=o.getClass().getDeclaredField(field);f.setAccessible(true);f.set(o,value);}
 static void call(Object o,String method)throws Exception {if(o instanceof Host s)o=s.music;var m=o.getClass().getDeclaredMethod(method);m.setAccessible(true);m.invoke(o);}
 static void page(Host s,String name)throws Exception {var type=(Class<Enum>)get(s,"page").getClass();set(s,"page",Enum.valueOf(type,name));set(s,"listOffset",0);call(s,"rebuild");}
 static final List<MusicTrack> tracks=new ArrayList<>();
 static View view(int mask,boolean removable){return view(mask,removable,true);}
 static View view(int mask,boolean removable,boolean admin){return new View(true,true,true,admin,"room:12","12",mask,127,127,2,List.of("Alice","Bob"),List.of(new RoomRow("12","一起听音乐的房间",true)),tracks.stream().map(t -> new QueueRow(t,removable)).toList(),tracks);}
 static Host screen(int w,int h)throws Exception {
  var s=new Host();set(s,"view",view(127,true));set(s,"searchResults",tracks);set(s,"favoriteResults",tracks);s.setup(w,h);Minecraft.getInstance().gui.setScreen(s);return s;
 }
 static class Canvas extends GuiGraphicsExtractor implements RoundedRect.Canvas, YzuiPageWindow.Canvas, YzuiWave.Canvas {
  final List<YzuiListRow> shapes=new ArrayList<>();
  final List<Box> waves=new ArrayList<>();
  final List<Box> covers=new ArrayList<>();
  final List<Integer> alphas=new ArrayList<>();
  final List<RoundedRect.Texture> textures=new ArrayList<>();
  LoadingProgress.Frame progress;int progressCount;
  int surface;float surfaceAlpha; double surfaceY,depth=1;
  @Override public void fill(int x,int y,int r,int b,int color){
   if(x==0&&y==0&&r>=320&&b>=240){surface=color;surfaceY=pose().ty;surfaceAlpha=GuiAnimationController.opacity;}
   super.fill(x,y,r,b,color);
  }
  public void youzaiworldcore$wave(float x,float cy,LoadingProgress.Frame frame,int color){
   progressCount++;progress=frame;
  }
  int fill,begin,end,sides,edge,bottomEdge,clipTop,clipBottom,clipLeft,clipRight;
  boolean fixed;
  @Override public void enableScissor(int x,int y,int r,int b){if(scissors==0&&begin==0){clipTop=y;clipBottom=b;clipLeft=x;clipRight=r;}super.enableScissor(x,y,r,b);}
  public void youzaiworldcore$pageBoundary(boolean start,int sides,int top,int bottom){
   check(scissors>0&&begin-end==(start?0:1),"渐隐未裁剪或发生嵌套");
   if(start){begin++;edge=top;bottomEdge=bottom;this.sides=sides;fixed=scissors==1&&pose().ty==0&&pose().tx==0;}
   else{end++;check(edge==top&&bottomEdge==bottom&&this.sides==sides,"渐隐边界不配对");}
  }
  public void youzaiworldcore$shape(float cx,float cy,float w,float h,float tl,float tr,float bl,float br,
      float stroke,float angle,int color,RoundedRect.Texture texture){
   if(texture!=null&&texture.id().getPath().startsWith("netmusic/cover/")){
    covers.add(new Box("cover",cx-w/2,cy-h/2,w,h,texture.id().getPath()));alphas.add(color>>>24);return;
   }
   if(texture!=null){textures.add(texture);waves.add(new Box("wave",cx+pose().tx,cy+pose().ty,w,h,""));return;}
   if(w>=320&&h>=240&&pose().sx<1)depth=pose().sx;
   shapes.add(new YzuiListRow((int)tl,(int)tr,(int)bl,(int)br));
   if(stroke==0)fill=color;
  }
 }
 static void navigation(Host s,boolean admin,int selected)throws Exception {
  var layout=(MusicMenuLayout)get(s,"layout");
  var buttons=s.registered.stream().filter(YzuiListButton.class::isInstance).toList();
  check(buttons.size()==(admin?8:7) && buttons.stream().noneMatch(b->b.getMessage().getString().equals("歌词")),"导航入口数量与管理员权限不符");
  var close=s.registered.stream().filter(MenuCloseButton.class::isInstance).findFirst().orElseThrow();
  if(layout.horizontal()){
   var first=buttons.getFirst();
   int above=first.getY()-close.getBottom(),below=layout.pageTop()-first.getBottom();
   check(above==below && above>=4 && above<=8 && first.getHeight()>=(s.height<240?18:20),"顶部导航上下留白或点击高度不正确");
   if(s.height>=253)check(above==8 && first.getHeight()==26,"空间足够时未恢复完整分页栏和留白");
  }else check(buttons.getFirst().getY()==MenuLayout.CONTENT_TOP && layout.bodyY()==MenuLayout.CONTENT_TOP,"侧栏和正文顶部错位");
  for(int i=0;i<buttons.size();i++){
   var button=buttons.get(i);
   boolean first=i==0,last=i==buttons.size()-1;
   boolean horizontal=layout.horizontal();
   check(button.getTooltip()!=null,"导航缺少提示");
   if(!first){
    var prev=buttons.get(i-1);
    check(horizontal ? button.getX()==prev.getRight()+YzuiListRow.GAP && button.getY()==prev.getY()
                     : button.getY()==prev.getBottom()+YzuiListRow.GAP && button.getX()==prev.getX(),"导航分组间距不正确");
   }
   check(horizontal ? button.getBottom()<=layout.bodyY()
         : button.getRight()<layout.contentX() && button.getBottom()<layout.playerY(),"导航侵入正文或播放栏");
   boolean focused=button.isFocused();button.setFocused(false);
   var g=new Canvas();button.extractRenderState(g,-1,-1,0);
   var shape=horizontal?YzuiListRow.horizontal(first,last):YzuiListRow.vertical(first,last);
   check(g.shapes.equals(List.of(shape)),"导航行轮廓不符");
   check(g.fill==(i==selected?YzuiTheme.primaryContainer():YzuiTheme.surfaceLow()),"当前页面高亮错误");
   button.setFocused(true);g.shapes.clear();button.extractRenderState(g,-1,-1,0);button.setFocused(focused);
   check(g.shapes.equals(List.of(shape,shape)),"焦点描边未沿用行轮廓");
  }
 }
 static void compactTabs()throws Exception {
  var s=screen(320,240);
  for(int h=237;h<=342;h++){
   s.setup(320,h);
   page(s,"SEARCH");
   var layout=(MusicMenuLayout)get(s,"layout");
   check(layout.horizontal()==(h<342),"切换顶部导航的高度阈值改变");
   navigation(s,true,1);
   check(((EditBox)get(s,"searchBox")).getY()==layout.bodyY() && (int)get(s,"visibleRows")>=1,
       "顶部留白挤压搜索框或首行歌曲 "+h);
   check(layout.playerY()+layout.playerHeight()==s.height-MenuLayout.FOOTER_MARGIN,"播放栏未给版本信息留出空间 "+h);
  }
  System.out.println("顶部分页栏留白、搜索首行和侧栏切换临界点通过，覆盖 237 至 342 的所有窗口高度。");
 }
 static void geometry()throws Exception {
  int checks=0;
  for(int[] size:List.of(new int[]{320,240},new int[]{480,270},new int[]{480,342},new int[]{572,342},new int[]{640,360},new int[]{800,300},new int[]{854,480},new int[]{1280,720})){
   var s=screen(size[0],size[1]);
   navigation(s,true,0);
   page(s,"ROOM_RULES");navigation(s,true,5);
   page(s,"DETAILS");navigation(s,true,7);
   set(s,"view",view(127,true,false));page(s,"ACCOUNT");navigation(s,false,6);
   set(s,"view",view(127,true));
   for(String page:List.of("PLAY","SEARCH","QUEUE","HISTORY","FAVORITES","ROOMS","ROOM_MANAGE","ROOM_RULES","ACCOUNT","ADMIN","SERVER_RULES","DETAILS","SCOPE")){
    page(s,page);var layout=(MusicMenuLayout)get(s,"layout");
    if(!page.equals("DETAILS"))check(s.registered.stream().noneMatch(w->Set.of("上一页","下一页").contains(w.getMessage().getString())),"滚动列表重复显示翻页按钮 "+page);
    if(page.equals("FAVORITES")){
     var prev=button(s,"上一组");var next=button(s,"下一组");var refresh=button(s,"刷新");
     check(prev.getX()==layout.contentX()&&next.getRight()==layout.contentX()+layout.contentWidth(),"切组按钮未靠两侧");
     for(var b:List.of(prev,next,refresh))check(b.getY()==layout.footerY()&&b.getTooltip()!=null&&get(b,"icon")!=null,"收藏操作未使用底部图标");
     var group=text(draw(s),"第 1 组");
     check(group.x()+group.w()<refresh.getX()&&(int)get(get(s,"pane"),"rowsBottom")<=prev.getY(),"收藏组号、刷新或列表互相遮挡");
    }
    for(var w:s.registered){
     check(w.getWidth()>0&&w.getHeight()>0,"零尺寸控件 "+page);
     check(w.getX()>=0&&w.getRight()<=s.width&&w.getY()>=0&&w.getBottom()<=s.height,"控件超出窗口 "+Arrays.toString(size)+" "+page+" "+w.getMessage());
     if(w.getY()>=layout.bodyY()&&w.getY()<layout.footerY())check(w.getBottom()<=layout.playerY(),"内容侵入播放栏 "+page);
    }
    for(int i=0;i<s.registered.size();i++)for(int j=i+1;j<s.registered.size();j++){
     var a=s.registered.get(i);var b=s.registered.get(j);
     boolean overlap=a.getX()<b.getRight()&&b.getX()<a.getRight()&&a.getY()<b.getBottom()&&b.getY()<a.getBottom();
     check(!overlap,"控件点击区重叠 "+Arrays.toString(size)+" "+page+" "+a.getMessage()+" / "+b.getMessage());
    }
    var g=new GuiGraphicsExtractor();s.extractBackground(g,-1,-1,0);s.extractRenderState(g,-1,-1,0);
    check(g.trace.isEmpty() && g.boxes.stream().filter(b->b.text().equals("youzaiworldcore.message.gui.version_text")).count()==1
          && s.registered.stream().filter(MenuCloseButton.class::isInstance).count()==1,
          "音乐页重复绘制遮罩、版本信息或关闭按钮 "+page);
    check(g.boxes.stream().filter(b->b.text().equals("screen.youzaiworldcore.navigation.music")).count()==1,"菜单未统一绘制音乐标题");
    check(g.boxes.stream().noneMatch(b -> b.kind().equals("text") && b.x()==layout.contentX() && b.y()<layout.pageTop()
          && !b.text().equals("screen.youzaiworldcore.navigation.music")),"正文上方重复显示分页标题 "+page);
    check(g.boxes.stream().noneMatch(b -> b.w()>=layout.width()&&b.h()>=layout.height()),"音乐页重复绘制独立底板");
    check(g.boxes.stream().noneMatch(b -> b.kind().equals("fill") && b.y()==layout.playerY() && b.h()==1
            && b.w()>=layout.width()-24),"播放栏上方出现分割线 "+page);
    check(g.scissors==0&&g.pose().stack.isEmpty(),"绘制状态泄漏 "+page);
    long sliders=s.registered.stream().filter(w -> w instanceof MusicMenuControls.Slider).count();check(sliders==2,"播放控件未常驻 "+page);
    if(page.equals("SEARCH")||page.equals("QUEUE")||page.equals("HISTORY")||page.equals("FAVORITES"))check((int)get(s,"visibleRows")>=1,"小窗口没有可见歌曲行 "+Arrays.toString(size)+" "+page);
    checks++;
   }
  }
  System.out.println("页面布局："+checks+" 个尺寸/页面组合通过。");
 }
 static AbstractWidget nav(Host s,int i){return s.registered.stream().filter(YzuiListButton.class::isInstance).toList().get(i);}
 static AbstractWidget button(Host s,String label){return s.registered.stream().filter(w->w instanceof TransparentButton
   && !(w instanceof YzuiListButton) && w.getMessage().getString().equals(label)).findFirst().orElseThrow();}
 static void click(Host s,AbstractWidget button){
  check(s.mouseClicked(new MouseButtonEvent(button.getX()+4,button.getY()+4,InputConstants.MOUSE_BUTTON_LEFT),false),"点击未命中 "+button.getMessage());
 }
 static void scrollRows(Host s,int rows)throws Exception {
  var layout=(MusicMenuLayout)get(s,"layout");int top=(int)get(get(s,"pane"),"rowsTop");
  for(int i=0;i<rows;i++)check(s.mouseScrolled(layout.contentX()+12,top+1,0,-1),"滚轮未命中列表");
  if(GuiAnimationController.animated){set(get(s,"rowScroll"),"started",System.nanoTime()-200_000_000L);draw(s);}
 }
 static GuiGraphicsExtractor.Box text(Canvas g,String label){return g.boxes.stream().filter(b->b.text().equals(label)).findFirst().orElseThrow();}
 static Canvas draw(Host s){
  var g=new Canvas();s.extractRenderState(g,-1,-1,0);
  check(g.pose().stack.isEmpty()&&g.scissors==0&&g.begin==g.end&&GuiAnimationController.opacity==1,"翻页泄漏变换、裁剪或透明度");return g;
 }
 static byte[] fixture(int size)throws Exception {
  var im=new java.awt.image.BufferedImage(size,size,java.awt.image.BufferedImage.TYPE_INT_ARGB);
  im.setRGB(0,0,0xff1357ad);
  var bytes=new java.io.ByteArrayOutputStream();
  javax.imageio.ImageIO.write(im,"png",bytes);return bytes.toByteArray();
 }
 static void pump(Host s){
  draw(s);MusicCovers.tick(Minecraft.getInstance());NetMusicClient.IO.finish();
 }
 static Canvas loaded(Host s){
  for(int i=0;i<6;i++)pump(s);
  return draw(s);
 }
 static void covers()throws Exception {
  var mc=Minecraft.getInstance();var original=NetMusicClient.current;
  GuiAnimationController.animated=false;
  MusicHttp.image=fixture(128);MusicHttp.large=fixture(1024);
  var batches=NeteaseMusicApi.batches;var requests=MusicHttp.requests;
  for(int[] size:List.of(new int[]{320,240},new int[]{800,300},new int[]{480,342},new int[]{854,480})){
   var s=screen(size[0],size[1]);var layout=(MusicMenuLayout)get(s,"layout");
   for(String name:List.of("PLAY","SEARCH","QUEUE","HISTORY","FAVORITES")){
    page(s,name);MusicCovers.clear(mc);requests.clear();batches.clear();
    check(NetMusicClient.IO.queue.isEmpty(),"创建列表就开始请求封面");
    var pane=get(s,"pane");int count=((List<?>)get(pane,"rows")).size();
    pump(s);check(batches.size()==1 && batches.getFirst().size()==Math.max(1,count),"可见歌曲未合并查询 "+name);
    check(requests.isEmpty(),"查询地址时提前下载封面");
    pump(s);check(requests.size()<=4,"缩略图并发超限");
    Canvas g=loaded(s);
    check(requests.size()==Math.max(1,count),"多次绘制重复下载或漏图 "+name);
    for(int i=0;i<requests.size();i++)check(requests.contains("https://p1.music.126.net/"+(i+1)+".jpg?param=128y128"),"请求了不可见歌曲或保留了原查询串");
    check(g.covers.size()==count+(name.equals("PLAY")?2:1),"行与播放栏封面数量错误 "+name);
    check(g.alphas.stream().allMatch(a->a==255),"静态模式下未直接显示完整封面");
    int top=(int)get(pane,"rowsTop");
    for(int i=0;i<count;i++){
     int row=top+i*layout.rowStep();int index=i;
     var art=g.covers.stream().filter(b->b.y()>=row&&b.y()<row+layout.rowStep()).findFirst().orElseThrow();
     var title=g.boxes.stream().filter(b->b.y()>=row&&b.y()<row+layout.rowStep()&&b.text().equals(tracks.get(index).name())).findFirst().orElseThrow();
     check(art.x()+art.w()+6==title.x() && art.y()+art.h()<row+layout.rowStep()
       && art.text().equals("netmusic/cover/128/"+(i+1)),"封面与歌曲错位或越界 "+name);
     check(title.x()+title.w()<layout.contentX()+layout.contentWidth()-98,"标题遮住时长或操作");
    }
   }
  }
  var s=screen(854,480);page(s,"QUEUE");MusicCovers.clear(mc);requests.clear();batches.clear();
  ClientExternalSettings.enabled=false;
  check(loaded(s).covers.size()==1&&requests.size()==1,"关闭 YZUI 后仍绘制列表封面");
  ClientExternalSettings.enabled=true;
  MusicCovers.clear(mc);requests.clear();batches.clear();pump(s);
  scrollRows(s,(int)get(s,"visibleRows"));var next=loaded(s);
  check(!requests.contains("https://p1.music.126.net/2.jpg?param=128y128"),"快速滚动后仍下载已移出视口的排队图片");
  check(next.covers.getFirst().text().endsWith("/"+((int)get(s,"listOffset")+1)),"滚动后封面串行");
  var small=screen(320,240);click(small,button(small,"查看全屏歌词"));
  var narrow=loaded(small);check(narrow.covers.size()==1&&requests.stream().noneMatch(r->r.endsWith("1024y1024")),"窄屏请求了隐藏大图");
  mc.gui.setScreen(s);click(s,button(s,"查看全屏歌词"));
  var pending=draw(s);check(indicators(pending).size()==1 && pending.covers.size()==1,"高清图等待时放大了缩略图或缺少加载图形");
  int before=batches.size();pump(s);GuiAnimationController.animated=true;pump(s);
  var large=MusicCovers.large(1);set(large,"uploadedAt",System.nanoTime()-110_000_000L);
  var fading=draw(s);
  check(batches.size()==before&&requests.getLast().endsWith("/1.jpg?param=1024y1024"),"高清图重复查询地址或未单独请求");
  check(fading.covers.size()==2&&fading.covers.getFirst().text().equals("netmusic/cover/1024/1")
    &&fading.covers.getLast().text().equals("netmusic/cover/128/1"),"大封面覆盖播放栏纹理");
  check(fading.alphas.getFirst()>100&&fading.alphas.getFirst()<230&&indicators(fading).isEmpty(),"淡入时序或完成状态错误");
  var hd=Minecraft.Textures.registered.get(net.minecraft.resources.Identifier.fromNamespaceAndPath("youzaiworldcore","netmusic/cover/1024/1"));
  check(hd.image.bytes.capacity()==1024*1024*4&&hd.image.bytes.getInt(0)==0x1357adff,"高清纹理尺寸或颜色通道错误");
  set(large,"uploadedAt",System.nanoTime()-300_000_000L);
  check(draw(s).alphas.getFirst()==255,"完成淡入后未稳定显示");
  GuiAnimationController.animated=false;
  var good=MusicHttp.large;MusicHttp.large=new byte[]{1,2};
  NetMusicClient.current=new NetMusicClient.State(true,"room:12",2,0,tracks.get(1));s.tick();
  var fallback=loaded(s);int done=requests.size();
  check(fallback.covers.size()==2&&fallback.covers.stream().allMatch(b->b.text().equals("netmusic/cover/128/2"))
    &&indicators(fallback).isEmpty(),"高清封面坏图未回退当前缩略图");
  loaded(s);check(requests.size()==done,"加载失败逐帧重试");
  MusicHttp.large=good;
  NetMusicClient.current=original;s.tick();loaded(s);
  mc.gui.setScreen(null);MusicCovers.tick(mc);
  check(Minecraft.Textures.registered.size()==1,"关闭音乐界面未释放列表和高清纹理");
  MusicCovers.clear(mc);check(Minecraft.Textures.registered.isEmpty(),"断开时未释放纹理");
  mc.gui.setScreen(s);
  for(long first=10;first<70;first+=4){
   for(int round=0;round<3;round++){
    for(long id=first;id<first+4;id++)MusicCovers.thumbnail(id);
    MusicCovers.tick(mc);NetMusicClient.IO.finish();
   }
  }
  check(Minecraft.Textures.registered.size()==48&&Minecraft.Textures.registered.keySet().stream()
    .noneMatch(id->id.getPath().endsWith("/10")),"连续翻页没有释放最早访问的封面");
  MusicCovers.clear(mc);
  MusicCovers.thumbnail(123);MusicCovers.tick(mc);NetMusicClient.IO.finish();
  MusicCovers.thumbnail(123);MusicCovers.tick(mc);check(!NetMusicClient.IO.queue.isEmpty(),"未开始缩略图传输");
  NetMusicClient.IO.finish();MusicCovers.clear(mc);MusicCovers.tick(mc);
  check(Minecraft.Textures.registered.isEmpty(),"退出后仍上传迟到的封面");
  mc.gui.setScreen(null);
  MusicCovers.thumbnail(1);MusicCovers.tick(mc);
  NetMusicClient.current=new NetMusicClient.State(true,"room:12",3,0,tracks.get(1));
  MusicCovers.thumbnail(2);MusicCovers.tick(mc);
  check(NetMusicClient.IO.queue.element().isCancelled(),"HUD 切歌未取消先前的地址查询");
  NetMusicClient.IO.finish();MusicCovers.clear(mc);NetMusicClient.current=original;
  // 后续页面与歌词检查使用已完成的封面，单独验证其余指示器。
  mc.gui.setScreen(s);loaded(s);
  System.out.println("歌曲列表按需合并、快速滚动、高清图、加载动画、淡入、坏图回退与释放通过。");
 }
 static void songFades()throws Exception {
  GuiAnimationController.animated=false;
  var s=screen(640,360);
  for(String name:List.of("PLAY","QUEUE","HISTORY","SEARCH","FAVORITES")){
   page(s,name);var pane=get(s,"pane");var first=draw(s);
   check(first.begin==1&&first.sides==0&&first.edge==0&&first.bottomEdge>0,"首行只应在下方渐隐 "+name);
   check(first.clipTop==(int)get(pane,"rowsTop")&&first.clipBottom==(int)get(pane,"rowsBottom"),"渐隐超出歌曲行 "+name);
   scrollRows(s,1);var middle=draw(s);
   check(middle.begin==1&&middle.edge>0&&middle.bottomEdge>0,"列表中段缺少上下渐隐 "+name);
   scrollRows(s,tracks.size());var last=draw(s);
   check(last.begin==1&&last.edge>0&&last.bottomEdge==0,"末行只应在上方渐隐 "+name);
  }
  set(s,"searchResults",List.of(tracks.getFirst()));page(s,"SEARCH");
  check(draw(s).begin==0,"不足一屏的歌曲列表不应渐隐");
 }
 static void turn()throws Exception {
  GuiAnimationController.animated=true;
  for(int[] size:List.of(new int[]{320,240},new int[]{800,300},new int[]{480,342},new int[]{854,480})){
   var s=screen(size[0],size[1]);var layout=(MusicMenuLayout)get(s,"layout");
   var motion=(YzuiPageMotion<?>)get(s,"motion");var idle=draw(s);
   var hero=text(idle,tracks.getFirst().name());
   var search=nav(s,1);var old=s.registered.stream().filter(w->w.getMessage().getString().equals("添加歌曲")).findFirst().orElseThrow();
   click(s,search);
   check(motion.active() && s.getFocused()==nav(s,1) && search==nav(s,1) && !s.registered.contains(old),"切换后旧按钮仍能接收输入或焦点丢失");
   long start=(long)get(motion,"start");call(s,"rebuild");click(s,search);
   check((long)get(motion,"start")==start,"同页刷新重启翻页");
   set(motion,"start",System.nanoTime()-60_000_000L);
   var volume=(AbstractWidget)get(get(s,"pane"),"volumeSlider");int renders=search.nativeRenders;
   var moving=draw(s);
   var window=layout.pageWindow();
   check(moving.begin==1&&moving.end==1&&moving.fixed&&moving.edge==moving.bottomEdge
       &&moving.clipTop==layout.pageTop()&&moving.clipBottom==layout.pageBottom()
       &&moving.clipLeft==window.left()&&moving.clipRight==window.right(),"翻页遮罩范围错误");
   var prev=text(moving,tracks.getFirst().name());var next=text(moving,"单曲 ID");
   var first=button(s,"单曲 ID");
   double oldDelta,newDelta;
   if(layout.horizontal()){
    check(moving.sides>0&&moving.edge==0&&prev.y()==hero.y()&&next.y()==first.getY()+5,"顶栏切页时发生纵向位移或上下渐隐");
    oldDelta=prev.x()-hero.x();newDelta=next.x()-first.getX()-Math.floor((first.getWidth()-next.w())/2);
   }else{
    check(moving.edge>0&&moving.sides==0&&prev.x()==hero.x(),"侧栏切页时发生横向位移或左右渐隐");
    oldDelta=prev.y()-hero.y();newDelta=next.y()-first.getY()-5;
   }
   check(oldDelta<0&&newDelta>0&&Math.abs(oldDelta-motion.offset(true,0))<0.001
       &&Math.abs(newDelta-motion.offset(false,0))<0.001,"新旧正文未沿导航轴平移");
   check(Math.abs(newDelta-oldDelta-window.travel())<0.001,"翻页距离不匹配");
   check(moving.waves.size()==1 && moving.waves.getFirst().y()==search.getY()+search.getHeight()/2f,"重建后导航涟漪丢失或随内容移动");
   check(search.nativeRenders==renders+1 && volume.nativeRenders==1 && text(moving,"1:00").equals(text(idle,"1:00")),"固定控件重复绘制或发生位移");
   var box=(EditBox)get(s,"searchBox");box.setValue("草稿");
   s.setFocused(nav(s,0));check(s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN))&&motion.active(),"键盘未折返");
   check(motion.offset(true,0)>0 && motion.offset(false,0)<0 && !s.registered.contains(box),"向上折返或输入树错误");
   click(s,nav(s,5));click(s,nav(s,6));
   check(motion.offset(false,0)>0,"房间到账户应按导航顺序翻页");
   set(motion,"start",System.nanoTime()-500_000_000L);check(draw(s).begin==0&&!motion.active(),"动画结束未释放旧页");
   click(s,nav(s,1));box=(EditBox)get(s,"searchBox");click(s,box);
   check(!motion.active()&&s.getFocused()==box&&box.getValue().equals("草稿"),"切页中访问输入框时未就位或丢失草稿");
   click(s,nav(s,2));s.init();check(!motion.active(),"重新布局仍持有旧页");
   click(s,nav(s,3));GuiAnimationController.animated=false;var off=draw(s);
   check(off.sides==0&&off.edge==0&&off.waves.isEmpty()&&!motion.active(),"关闭动效时仍有翻页或涟漪");
   click(s,nav(s,0));check(!motion.active()&&draw(s).waves.isEmpty(),"静态模式未立即切换");
   GuiAnimationController.animated=true;click(s,nav(s,1));s.removed();check(!motion.active(),"离开音乐页后仍引用上一页");
  }
  GuiAnimationController.animated=false;
  System.out.println("音乐翻页与涟漪回归通过。");
 }
 static Canvas settle(Host s)throws Exception {
  set(get(s,"viewer"),"start",System.nanoTime()-600_000_000L);
  var g=draw(s);check(get(s,"otherLayer")==null&&g.progressCount<=1,"动画结束后重复保留旧控件或进度条");return g;
 }
 static void lyrics()throws Exception {
  GuiAnimationController.animated=true;
  var original=NetMusicClient.current;
  for(int[] size:List.of(new int[]{320,240},new int[]{480,342},new int[]{854,480},new int[]{1280,720})){
   var s=screen(size[0],size[1]);page(s,"SEARCH");
   var box=(EditBox)get(s,"searchBox");box.setValue("保留关键词");box.setCursorPosition(2);
   scrollRows(s,1);int offset=(int)get(s,"listOffset");check(offset==1,"搜索结果未逐行滚动");
   var cover=button(s,"查看全屏歌词");var oldLayout=(MusicMenuLayout)get(s,"layout");
   check(cover.getX()==oldLayout.x()+12&&cover.getY()==oldLayout.playerY()+5&&cover.getTooltip()!=null,"封面点击区与底栏错位");
   click(s,cover);var layout=(MusicMenuLayout)get(get(s,"pane"),"layout");var g=settle(s);
   check(g.surface==YzuiTheme.palette().background()&&(g.surface>>>24)==255&&g.surfaceY==0&&g.surfaceAlpha==1,"歌词查看器未使用实心主题背景");
   s.extractBackground(g,-1,-1,0);check(g.trace.isEmpty(),"全屏歌词落稳后仍使用菜单遮罩");
   check((boolean)get(s,"fullscreenLyrics")&&layout.width()==s.width&&layout.playerY()+layout.playerHeight()==s.height,"歌词未使用整个窗口");
   check(s.registered.stream().noneMatch(w->w instanceof YzuiListButton||w instanceof EditBox)&&!s.mouseScrolled(5,150,0,-1),"全屏仍能操作下面的分页");
   var current=text(g,"现在演唱的歌词");check(current.y()>34&&current.y()+current.h()<layout.playerY(),"当前歌词超出视口");
   check(button(s,"精确跳转").active&&g.progress!=null&&g.progress.amplitude()>0,"歌词页无精确跳转或播放波形");
   var seek=(MusicMenuControls.Slider)get(get(s,"pane"),"progressSlider");
   check(Math.abs(g.progress.end()-(seek.getWidth()-8)/3f)<0.001,"波形未对齐实际播放时间");
   var vol=(MusicMenuControls.Slider)get(get(s,"pane"),"volumeSlider");var slider=new Canvas();vol.extractRenderState(slider,-1,-1,0);
   check(slider.progress==null&&slider.shapes.size()>=2,"音量未绘制分段轨道和手柄");
   MusicHudPresentation.ready=false;loading(draw(s),"正在加载歌词…",34,layout.playerY());MusicHudPresentation.ready=true;
   MusicHudPresentation.empty=true;g=draw(s);text(g,"这首歌曲暂无歌词");check(indicators(g).isEmpty(),"无歌词时仍显示加载图形");MusicHudPresentation.empty=false;
   check(s.keyPressed(new KeyEvent(41)),"Esc 无响应");settle(s);box=(EditBox)get(s,"searchBox");
   check(!(boolean)get(s,"fullscreenLyrics")&&get(s,"page").toString().equals("SEARCH")&&(int)get(s,"listOffset")==offset
      &&box.getValue().equals("保留关键词")&&box.getCursorPosition()==2,"退出歌词后原分页、位置或输入丢失");
   s.setFocused(button(s,"查看全屏歌词"));check(s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN)),"键盘无法打开歌词");
   settle(s);click(s,button(s,"返回音乐菜单"));settle(s);check(!(boolean)get(s,"fullscreenLyrics"),"收起按钮未返回音乐");
   click(s,button(s,"查看全屏歌词"));NetMusicClient.current=null;s.tick();text(settle(s),"播放一首歌曲，歌词会显示在这里");
   s.onClose();check(!button(s,"查看全屏歌词").active,"空闲时封面仍可打开歌词");NetMusicClient.current=original;
  }
  GuiAnimationController.animated=false;check(draw(screen(640,360)).progress==null,"静态模式仍提交动态波形");
  System.out.println("全屏歌词、封面键鼠入口、返回原分页、播放波形与音量滑块回归通过。");
 }
 static void viewerMotion()throws Exception {
  GuiAnimationController.animated=true;
  var m=new LyricViewerMotion();long now=10_000_000_000L;
  check(m.start(true,now)&&m.frame().offset(360)==360&&m.frame().opacity()==0,"查看器未从窗口底部开始");
  check(m.update(now+100_000_000)&&m.frame().position()>0&&m.frame().position()<1
      &&m.frame().opacity()>m.frame().position()&&m.frame().opacity()<1,"位移与淡入时序错误");
  var first=m.frame();m.start(false,now+100_000_000);check(m.frame().equals(first),"滑入中途退出发生跳变");
  m.update(now+150_000_000);var returning=m.frame();
  check(returning.position()<first.position()&&returning.opacity()<first.opacity(),"退出没有下滑淡出");
  m.start(true,now+150_000_000);check(m.frame().equals(returning),"反向重新进入发生跳变");
  now+=150_000_000;
  check(m.update(now+300_000_000)&&m.frame().opacity()==1&&m.frame().corner()<1,"淡入和圆角没有独立计时");
  check(m.update(now+370_000_000)&&m.frame().position()>1&&m.frame().position()<1.1,"未保留小幅回弹");
  check(!m.update(now+569_000_000)&&m.frame().offset(360)==0&&m.frame().corner()==1,"查看器未在 569 毫秒落稳");
  m.start(false,now+600_000_000);
  check(m.update(now+811_000_000)&&!m.update(now+812_000_000)&&m.frame().opacity()==0,"收起未按 212 毫秒完成");
  var s=screen(640,360);page(s,"SEARCH");var old=nav(s,1);click(s,button(s,"查看全屏歌词"));
  m=(LyricViewerMotion)get(s,"viewer");set(m,"start",System.nanoTime()-100_000_000L);var g=draw(s);
  check(g.depth>0.92&&g.depth<1&&g.surfaceAlpha>0&&g.surfaceAlpha<1&&g.surfaceY==m.frame().offset(s.height)
      &&g.progressCount==2&&!s.registered.contains(old),"滑入时父页缩放、整层淡入或控件隔离错误");
  var close=button(s,"返回音乐菜单");var before=m.frame();
  s.mouseClicked(new MouseButtonEvent(close.getX()+4,close.getY()+4+before.offset(s.height),InputConstants.MOUSE_BUTTON_LEFT),false);
  check(!(boolean)get(s,"fullscreenLyrics")&&m.frame().equals(before),"滑入中点击可见的收起按钮未原位折返");
  click(s,nav(s,2));s.onClose();check(get(s,"page").toString().equals("SEARCH"),"退出时输入穿透到原页");settle(s);
  click(s,button(s,"查看全屏歌词"));GuiAnimationController.animated=false;
  g=draw(s);check(get(s,"otherLayer")==null&&g.surfaceAlpha==1&&g.surfaceY==0,"中途关动画没有立即落稳");
  click(s,button(s,"返回音乐菜单"));check(get(s,"otherLayer")==null,"关闭动效后仍下滑");
  System.out.println("全屏查看器上滑、回弹、淡入、背景缩放、折返与命中回归通过。");
 }
 static void bilingual()throws Exception {
  var original=MusicHudPresentation.timeline;
  var paired=original.withTranslation("[00:30]第一行歌词\n[01:00.200]测试译文\n[01:30]下一行译文","");
  check(paired.cues().get(2).bilingual()&&!paired.cues().get(1).bilingual(),"普通时间戳译文或重复行处理错误");
  var timed=LyricTimeline.preferTimed("[60000,1500](60000,1500,0)测试行","","[60000,1500](60000,1500,0)测试译文","");
  check(timed.cues().getFirst().bilingual()&&!timed.cues().getFirst().segments().isEmpty(),"译文丢失逐字时间");
  var timedView=new Canvas(){
   int highlight;
   @Override public void enableScissor(int x,int y,int r,int b){if(scissors==1)highlight=r-x;super.enableScissor(x,y,r,b);}
  };
  new LyricViewerLines().draw(timedView,Minecraft.getInstance().font,
      new LyricViewerLayout(0,0,0,0,0,180,150,false,1,1,170,0),timed,60750,61500,1,true,1,-1,-1,true);
  check(timedView.highlight==15&&text(timedView,"测试行").w()==30,"逐字高亮未按加粗字宽裁剪");
  MusicHudPresentation.timeline=paired;
  var hud=new Canvas();MusicHudRenderer.render(hud);
  check(text(hud,"现在演唱的歌词").w()==Minecraft.getInstance().font.width("现在演唱的歌词"),"全屏字重影响普通 HUD");
  for(int[] size:List.of(new int[]{320,240},new int[]{640,360},new int[]{1280,720})){
   var s=screen(size[0],size[1]);click(s,button(s,"查看全屏歌词"));var g=draw(s);
   var line=text(g,"现在演唱的歌词");var second=text(g,"测试译文");var next=text(g,"下一行歌词");var after=text(g,"下一行译文");
   for(var b:List.of(text(g,"第一行歌词"),line,second,next,after))
    check(Math.abs(b.w()/b.h()*9-10*b.text().length())<0.01,"全屏歌词未使用粗体 "+b.text());
   check(line.y()+line.h()<second.y()&&second.y()+second.h()<next.y()&&next.y()+next.h()<after.y(),"双语行重叠");
   check(second.h()<=line.h()&&g.boxes.stream().filter(b->b.text().equals("第一行歌词")).count()==1,"译文过大或原文被重复显示");
   if(size[0]==320)check(Math.abs(second.x()+second.w()/2-s.width/2)<1,"窄屏译文未居中");
   else check(Math.abs(second.x()-line.x())<1,"宽屏译文与原文左侧不对齐");
  }
  String longLine="测试文字".repeat(28);MusicHudPresentation.timeline=original.withTranslation("","[01:00]"+longLine);
  var s=screen(320,240);click(s,button(s,"查看全屏歌词"));var start=text(draw(s),longLine);NetMusicClient.position=89999;
  var end=text(draw(s),longLine);check(end.x()<start.x()&&end.x()+end.w()<=s.width,"长译文不能滚动到结尾");
  NetMusicClient.position=60000;MusicHudPresentation.timeline=original;
  System.out.println("全屏粗体、HUD 常规字重、逐字裁剪、双语排版、窄屏居中与长句滚动回归通过。");
 }
 static Canvas lyricFrame(Host screen,long now)throws Exception {
  var pane=get(screen,"pane");var g=new Canvas();
  var render=MusicMenuElements.class.getDeclaredMethod("renderLayer",GuiGraphicsExtractor.class,pane.getClass(),
         boolean.class,int.class,int.class,float.class,long.class);
  render.setAccessible(true);
  render.invoke(screen.music,g,pane,true,-1,-1,0f,now);
  check(g.pose().stack.isEmpty()&&g.scissors==0&&GuiAnimationController.opacity==1,"歌词过渡泄漏绘制状态");
  return g;
 }
 static void lyricAnimations()throws Exception {
  long now=10_000_000_000L;
  var axis=new LyricViewerMotion.Glide(0,510);
  axis.to(1,now,true);
  float half=axis.value(now+110_000_000L,true);
  check(half>0&&half<1,"切换不是渐变");
  axis.to(0,now+110_000_000L,true);
  check(axis.value(now+110_000_000L,true)==half&&axis.value(now+111_000_000L,true)>half,"快速折返丢失位置或速度");
  check(axis.value(now+620_000_000L,true)==0,"折返后没有落稳");
  axis.to(1,now,true);
  for(int fps:List.of(30,60,120,165)){
   var sampled=new LyricViewerMotion.Glide(0,510);sampled.to(1,now,true);
   for(int i=0;i*1000<fps*250;i++)sampled.value(now+i*1_000_000_000L/fps,true);
   check(sampled.value(now+250_000_000L,true)==axis.value(now+250_000_000L,true),"动效进度依赖帧率");
   sampled.to(0,now+273_000_000L,true);
   check(sampled.value(now+273_000_000L,true)==axis.value(now+273_000_000L,true),"两帧之间折返未按点击时刻接续");
  }
  var far=new LyricViewerMotion.Glide(500,430);far.to(0,now,true);
  check(far.value(now+429_000_000L,true)<0.001f,"长距离回到播放位置时末帧跳变");
  for(int[] size:List.of(new int[]{480,360},new int[]{520,800},new int[]{854,480},new int[]{1280,720},new int[]{2400,800})){
   var layout=MusicMenuLayout.lyrics(size[0],size[1]);
   var normal=LyricViewerLayout.fit(layout,1,0);
   for(int i=0;i<=100;i++){
    var a=LyricViewerLayout.fit(layout,1,i/100f);
    float right=a.coverX()-a.coverTravel()*a.coverProgress()+a.coverSize()*(1-a.coverShrink());
    check(a.coverProgress()==1||right+7.9f<a.textLeft(),"纯歌词切换期间封面与长句重叠");
    check(a.column()==normal.column()&&a.column()+10<=a.textWidth()/a.scale()+0.001f,"纯歌词切换改变分行或超出裁剪区域");
   }
  }
  var original=MusicHudPresentation.timeline;
  MusicHudPresentation.timeline=original.withTranslation("","[01:00]测试译文\n[01:30]下一句译文");
  GuiAnimationController.animated=false;
  var s=screen(854,480);click(s,button(s,"查看全屏歌词"));var base=loaded(s);
  var pane=get(s,"pane");var oldArea=(LyricViewerLayout)get(pane,"lyrics");
  var slider=get(pane,"progressSlider");
  var lines=get(s,"lines");var cache=get(lines,"measured");
  var originalLine=text(base,"现在演唱的歌词");
  GuiAnimationController.animated=true;
  var translation=button(s,"隐藏译文");click(s,translation);
  var translationMotion=get(s,"translationMotion");set(translationMotion,"start",now);
  var mid=lyricFrame(s,now+78_000_000L);
  var collapsed=lyricFrame(s,now+410_000_000L);
  var mainMid=text(mid,"现在演唱的歌词");
  check(originalLine.y()<mainMid.y()&&mainMid.y()<text(collapsed,"现在演唱的歌词").y()
    &&text(mid,"测试译文").h()<text(base,"测试译文").h()
    &&text(mid,"测试译文").y()+text(mid,"测试译文").h()<text(mid,"下一行歌词").y()
    &&collapsed.boxes.stream().noneMatch(b->b.text().equals("测试译文")),"译文没有平滑收拢、发生重叠或未完全消失");
  click(s,button(s,"显示译文"));set(translationMotion,"start",now+410_000_000L);
  click(s,button(s,"纯歌词模式"));var pure=get(s,"pureMotion");set(pure,"start",now+410_000_000L);
  var both=lyricFrame(s,now+490_000_000L);
  var midArea=(LyricViewerLayout)get(pane,"lyrics");
  check(midArea.alignment()>0&&midArea.alignment()<1&&midArea.left()<oldArea.left()&&text(both,"测试译文").h()>0,
        "同时切换时未保留两种动效");
  check(text(both,tracks.getFirst().name()).h()<text(base,tracks.getFirst().name()).h(),"封面标题未随专辑缩小");
  check(get(s,"pane")==pane&&get(pane,"progressSlider")==slider&&get(lines,"measured")==cache,
        "切换时重建整页、丢弃滑块或逐帧重排歌词");
  var done=lyricFrame(s,now+950_000_000L);
  var center=text(done,"现在演唱的歌词");
  check(Math.abs(center.x()+center.w()/2-s.width/2)<1&&text(both,"现在演唱的歌词").x()>center.x()
       &&text(both,"现在演唱的歌词").x()<originalLine.x(),"歌词没有滑向中心");
  click(s,button(s,"显示封面"));set(pure,"start",now+950_000_000L);
  lyricFrame(s,now+1_030_000_000L);
  GuiAnimationController.animated=false;
  var stopped=lyricFrame(s,now+1_040_000_000L);
  check(text(stopped,"现在演唱的歌词").equals(originalLine)&&translation==button(s,"隐藏译文"),"关动画未归位或按钮被替换");
  GuiAnimationController.animated=true;
  NetMusicClient.position=90_000;
  var start=text(lyricFrame(s,now+1_100_000_000L),"下一行歌词");
  var moving=text(lyricFrame(s,now+1_200_000_000L),"下一行歌词");
  var end=text(lyricFrame(s,now+1_650_000_000L),"下一行歌词");
  check(start.y()>moving.y()&&moving.y()>end.y()&&start.h()<moving.h()&&moving.h()<end.h(),"换句没有连续滚动和缩放");
  ClientExternalSettings.enabled=false;
  click(s,button(s,"隐藏译文"));click(s,button(s,"纯歌词模式"));
  var noUi=draw(s);
  check(((LyricViewerLayout)get(pane,"lyrics")).centered()&&noUi.boxes.stream().noneMatch(b->b.text().equals("下一句译文"))
      &&noUi.blits.equals(draw(s).blits),"关闭 YZUI 后仍播放局部动效");
  ClientExternalSettings.enabled=true;
  NetMusicClient.position=60_000;MusicHudPresentation.timeline=original;GuiAnimationController.animated=false;
  System.out.println("歌词弹簧、帧率一致性、反向续播、译文折叠、纯歌词居中和同时切换回归通过。");
 }
 static void lyricInteractions()throws Exception {
  GuiAnimationController.animated=false;
  var original=MusicHudPresentation.timeline;
  var state=NetMusicClient.current;
  MusicHudPresentation.timeline=original.withTranslation("","[01:00]测试译文");
  var s=screen(854,480);page(s,"SEARCH");click(s,button(s,"查看全屏歌词"));
  var initial=draw(s);
  var area=(LyricViewerLayout)get(get(s,"pane"),"lyrics");
  var line=text(initial,"现在演唱的歌词");
  check(!area.centered()&&area.coverX()+area.coverSize()<area.left()&&area.artistY()+12<area.bottom(),"专辑栏和歌词区域重叠");
  check(initial.blits.size()==3&&initial.blits.stream().allMatch(t->t.x()>=0&&t.y()>=0&&t.x()+t.w()<=s.width
      &&t.y()+t.h()<=s.height&&(t.tint()>>>24)>0),"封面取色背景越界");
  check(draw(s).blits.equals(initial.blits),"关闭动效后背景仍在漂移");
  check(text(initial,"第一行歌词").h()<line.h(),"当前行没有放大");
  check(button(s,"隐藏译文").active,"有译文时不能切换");
  click(s,button(s,"隐藏译文"));check(draw(s).boxes.stream().noneMatch(b->b.text().equals("测试译文")),"译文未隐藏");
  click(s,button(s,"显示译文"));text(draw(s),"测试译文");
  click(s,button(s,"纯歌词模式"));var focused=draw(s);
  var centered=text(focused,"现在演唱的歌词");
  check(Math.abs(centered.x()+centered.w()/2-s.width/2)<2&&focused.covers.size()<=1,"纯歌词视图未居中或仍绘制专辑大图");
  click(s,button(s,"显示封面"));draw(s);
  var lines=(LyricViewerLines)get(s,"lines");
  ClientPlayNetworking.last=null;
  check(s.mouseScrolled(line.x()+1,line.y()+1,0,-1),"滚轮不能浏览歌词");
  var view=draw(s);
  var next=text(view,"下一行歌词");
  check(next.y()<text(initial,"下一行歌词").y()&&button(s,"回到当前行").visible&&ClientPlayNetworking.last==null,
       "浏览歌词没有移动、缺少返回控件或错误地跳转");
  click(s,button(s,"回到当前行"));check(Math.abs(text(draw(s),"现在演唱的歌词").y()-line.y())<1,"没有回到当前行");
  check(s.keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN))&&lines.browsing(),"翻页键未进入浏览");
  set(lines,"resumeAt",System.nanoTime()-1);
  check(Math.abs(text(draw(s),"现在演唱的歌词").y()-line.y())<1&&!button(s,"回到当前行").visible,"浏览超时未自动跟随");
  var hit=text(draw(s),"下一行歌词");
  var tap=new MouseButtonEvent(hit.x()+1,hit.y()+1,InputConstants.MOUSE_BUTTON_LEFT);
  s.mouseClicked(tap,false);
  check(ClientPlayNetworking.last instanceof Request r&&r.action()==Action.SEEK_BEGIN&&r.first().equals("90")
      &&r.context().equals("room:12"),"点句跳转未绑定时间与范围");
  click(s,button(s,"从头播放"));
  check(ClientPlayNetworking.last instanceof Request r&&r.action()==Action.SEEK_BEGIN&&r.first().equals("0"),"重新播放未跳到开头");
  ClientPlayNetworking.last=null;
  NetMusicClient.current=new NetMusicClient.State(true,"room:12",1,1,tracks.getFirst());
  s.mouseClicked(tap,false);check(ClientPlayNetworking.last==null,"旧行点击覆盖了更新的进度");
  NetMusicClient.current=state;
  set(s,"view",view(0,false));call(s,"rebuild");draw(s);
  s.mouseClicked(tap,false);check(ClientPlayNetworking.last==null&&!button(s,"从头播放").active,"绕过了进度权限");
  check(s.mouseScrolled(hit.x()+1,hit.y()+1,0,-1)&&lines.browsing(),"无跳转权限时不能浏览");
  NetMusicClient.current=new NetMusicClient.State(true,"room:12",2,0,tracks.getFirst());
  s.tick();draw(s);check(!lines.browsing(),"同曲重播未重置浏览位置");
  NetMusicClient.current=state;
  MusicHudPresentation.timeline=original;
  var compact=screen(320,240);click(compact,button(compact,"查看全屏歌词"));draw(compact);
  check(!button(compact,"隐藏译文").active&&compact.registered.stream().noneMatch(w->w.getMessage().getString().equals("纯歌词模式")),
       "单语窄窗口显示多余的模式操作");
  System.out.println("封面与纯歌词布局、译文开关、浏览与跟随、点句定位、同曲重播和进度权限通过。");
 }
 static void lyricDetails()throws Exception {
  var colors=LyricBackdrop.Colors.sample(new byte[]{(byte)255,0,0,-1, 0,0,-1,-1, 0,-1,0,-1, 0,0,0,0},2,2);
  check(colors.upper()==0xffff0000&&colors.lower()==0xff00ff00&&colors.right()==0xff0000ff,"取色顺序错误");
  check(LyricBackdrop.Colors.sample(new byte[4],1,1).upper()!=0,"透明像素没有回退到默认颜色");
  var back=new LyricBackdrop();
  long now=10_000_000_000L;var a=new Canvas();var b=new Canvas();var c=new Canvas();
  back.draw(a,854,480,colors,false,true,now);
  back.draw(b,854,480,colors,false,true,now+900_000_000L);
  back.draw(c,854,480,colors,true,true,now+1_000_000_000L);
  check(a.blits.equals(b.blits)&&!b.blits.equals(c.blits),"暂停未冻结背景或播放后未恢复");
  var after=new Canvas();var changed=new Canvas();
  back.draw(after,854,480,null,false,true,now+1_100_000_000L);
  back.draw(changed,854,480,null,false,true,now+1_900_000_000L);
  check(after.blits.equals(c.blits)&&!changed.blits.equals(c.blits),"封面换色未从上一帧渐变");
  String first="一二三四五六七八九十",second="甲乙丙丁戊己";
  var t=LyricTimeline.preferTimed("[0,2000](0,1000,0)"+first+"(1000,1000,0)"+second,"","","");
  var output=new Canvas(){
   final List<Integer> highlights=new ArrayList<>();
   @Override public void enableScissor(int x,int y,int r,int b){if(scissors==1)highlights.add(r-x);super.enableScissor(x,y,r,b);}
  };
  var lines=new LyricViewerLines();
  var area=new LyricViewerLayout(0,0,0,0,0,110,160,false,1,1,100,0);
  lines.draw(output,Minecraft.getInstance().font,area,t,1500,2000,1,true,now,-1,-1,true);
  check(text(output,first).y()<text(output,second).y()&&output.highlights.equals(List.of(100,30)),"折行前后逐字裁剪错位");
  check(lines.timeAt(text(output,second).y()+3)==0,"折行命中丢失原句时间");
  var single=LyricTimeline.preferTimed("[0,2000](0,2000,0)"+first+second,"","","");
  output.highlights.clear();
  lines.draw(output,Minecraft.getInstance().font,area,single,1000,2000,1,true,now,-1,-1,true);
  check(output.highlights.equals(List.of(80)),"跨行的单个计时段在两行同时高亮");
  var intro=new Canvas();
  var opening=LyricTimeline.parse("[00:10]首句");
  lines.draw(intro,Minecraft.getInstance().font,area,opening,0,20000,1,false,now,-1,-1,true);
  check(intro.shapes.size()==3&&text(intro,"首句").y()>area.centerY(),"前奏进度或首句预览错误");
  double last=text(intro,"首句").y();
  for(int i=0;i<30;i++){
   var g=new Canvas();
   lines.draw(g,Minecraft.getInstance().font,area,opening,10000+i*16,20000,1,true,now+i*16_000_000L,-1,-1,true);
   double y=text(g,"首句").y();
   check(y<=last+0.001&&last-y<3,"前奏结束后首句没有平滑移入");last=y;
  }
  check(Math.abs(last+4.5-area.centerY())<0.01,"首句未停在中心");
  var wrapped=LyricTimeline.parse("[00:00]原文\n[00:10]后一句").withTranslation("","[00:00]"+first+second);
  for(int i=1;i<=100;i++){
   var g=new Canvas();
   lines.draw(g,Minecraft.getInstance().font,area,wrapped,0,20000,i/100f,true,now,-1,-1,true);
   var lower=g.boxes.stream().filter(box->box.text().endsWith(second.substring(3))).findFirst().orElseThrow();
   check(lower.y()+lower.h()<text(g,"后一句").y(),"双行译文收起时覆盖下一句");
  }
  System.out.println("缩略图取色、背景暂停与过渡、前奏圆点、折行时间和逐字高亮通过。");
 }
 static void favoriteGroups()throws Exception {
  GuiAnimationController.animated=false;
  var s=screen(640,360);set(s,"favoriteMore",true);page(s,"FAVORITES");
  check(!button(s,"上一组").active&&button(s,"下一组").active,"首组切换方向错误");
  check(s.keyPressed(new KeyEvent(InputConstants.KEY_PAGEDOWN))&&(int)get(s,"listOffset")>0,"键盘无法浏览组内后续歌曲");
  check(s.keyPressed(new KeyEvent(InputConstants.KEY_PAGEUP))&&(int)get(s,"listOffset")==0,"键盘无法回到组内开头");
  scrollRows(s,1);check((int)get(s,"listOffset")==1&&(int)get(s,"favoritePage")==1,"滚轮误切收藏组");
  click(s,button(s,"下一组"));
  check(!button(s,"下一组").active&&!button(s,"刷新").active,"等待收藏时可重复点击");
  var last=new NeteaseMusicApi.Favorites(tracks,false,21);
  NetMusicClient.callback.accept(last,null);text(draw(s),"第 2 组");
  check(button(s,"上一组").active&&!button(s,"下一组").active&&(int)get(s,"listOffset")==0,"末组状态或滚动位置错误");
  click(s,button(s,"刷新"));NetMusicClient.callback.accept(last,null);text(draw(s),"第 2 组");
  click(s,button(s,"上一组"));NetMusicClient.callback.accept(new NeteaseMusicApi.Favorites(tracks,true,1),null);
  text(draw(s),"第 1 组");
  System.out.println("收藏组内滚动、首末组、刷新与等待期间防重复切换通过。");
 }
 static void favoritesLogin()throws Exception {
  GuiAnimationController.animated=false;NetMusicClientConfig.cookie="";NetMusicClient.callback=null;
  var s=screen(640,360);page(s,"SEARCH");var box=(EditBox)get(s,"searchBox");box.setValue("保留草稿");
  click(s,nav(s,4));var dialog=s.visibleDialog();var g=draw(s);
  text(g,"登录网易云");text(g,"确定");text(g,"取消");
  check(dialog.isVisible()&&get(s,"page").toString().equals("SEARCH")&&NetMusicClient.callback==null,"未登录时提前切页或发出收藏请求");
  click(s,nav(s,2));check(get(s,"page").toString().equals("SEARCH"),"登录提示期间点击穿透到下层");
  click(s,(AbstractWidget)get(dialog,"cancelButton"));check(!dialog.isVisible()&&box.getValue().equals("保留草稿")&&box==get(s,"searchBox"),"取消登录未保留原页");
  click(s,nav(s,4));s.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE));
  check(!s.hasDialog()&&box==get(s,"searchBox"),"Esc 没有保留搜索页");
  s.setFocused(nav(s,4));s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));s.setup(320,240);draw(s);
  dialog=s.visibleDialog();click(s,(AbstractWidget)get(dialog,"confirmButton"));
  check(!dialog.isVisible()&&get(s,"page").toString().equals("ACCOUNT")&&button(s,"扫码登录").active,"确定后未进入账户页");
  NetMusicClientConfig.cookie="saved";s=screen(640,360);click(s,nav(s,4));
  check(s.visibleDialog()==null&&get(s,"page").toString().equals("FAVORITES"),"已登录仍被拦截");
  NetMusicClientConfig.cookie="other";s.tick();check(((List<?>)get(s,"favoriteResults")).isEmpty(),"切换账户仍显示旧收藏");
  click(s,nav(s,4));NetMusicClient.callback.accept(null,"网络错误");check(s.visibleDialog()==null,"普通网络错误触发登录提示");
  check(Minecraft.getInstance().gui.notices.values().stream().anyMatch(t->t.endsWith("网络错误"))
    && !get(s,"feedback").equals("网络错误"),"网络错误未使用原版通知或重复显示");
  click(s,nav(s,4));NetMusicClient.callback.accept(null,null);dialog=s.visibleDialog();
  check(dialog.isVisible(),"登录失效未提示");s.keyPressed(new KeyEvent(InputConstants.KEY_TAB));s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));
  check(get(s,"page").toString().equals("ACCOUNT"),"键盘确认未进入账户页");
  NetMusicClientConfig.cookie="saved";
  System.out.println("收藏登录提示、取消与确认、键盘、过期会话和切换账户回归通过。");
 }
 static List<GuiGraphicsExtractor.Box> indicators(Canvas g){return g.boxes.stream().filter(b->b.kind().equals("indicator")).toList();}
 static void loading(Canvas g,String message,int top,int bottom){
  var icons=indicators(g);check(icons.size()==1,"加载图形缺失或重复 "+message);var icon=icons.getFirst();
  check(icon.y()>=top && icon.y()+icon.h()<=bottom,"加载图形越界 "+message);
  check(g.boxes.stream().noneMatch(b->b.text().startsWith("正在")||b.text().equals("搜索中")),"等待时仍绘制状态文案 "+message);
 }
 static void waiting()throws Exception {
  GuiAnimationController.animated=false;
  for(int[] size:List.of(new int[]{320,240},new int[]{640,360},new int[]{1280,720})){
   var s=new Host();s.setup(size[0],size[1]);Minecraft.getInstance().gui.setScreen(s);
   var layout=(MusicMenuLayout)get(s,"layout");loading(draw(s),"正在读取音乐状态…",layout.bodyY(),layout.footerY());
   s.music.reply(new Reply((int)get(s,"pending"),false,"",view(127,true)));
   for(int i=0;i<60;i++)s.tick();check(indicators(draw(s)).isEmpty(),"后台刷新打断播放页");
   MusicCovers.clear(Minecraft.getInstance());check(indicators(draw(s)).size()==1,"封面加载提示缺失或重复");loaded(s);
   page(s,"SEARCH");((EditBox)get(s,"searchBox")).setValue("测试");click(s,button(s,"搜索"));
   var search=draw(s);loading(search,"正在搜索歌曲…",layout.bodyY()+46,layout.footerY());
   var spinner=indicators(search).getFirst();
   check(spinner.x()+spinner.w()/2==layout.contentX()+layout.contentWidth()/2,"搜索动画没有在结果区居中");
   NetMusicClient.callback.accept(tracks,null);
   check(indicators(draw(s)).isEmpty(),"搜索完成后仍显示加载图形");
   click(s,nav(s,4));loading(draw(s),"正在读取我喜欢的音乐…",layout.bodyY(),layout.footerY());
   NetMusicClient.callback.accept(null,"网络错误");check(indicators(draw(s)).isEmpty(),"收藏失败后仍显示加载图形");
   page(s,"ACCOUNT");click(s,button(s,"查询账号"));loading(draw(s),"正在查询账号…",layout.y(),layout.pageTop());
   NetMusicClient.callback.accept(null,"网络错误");check(indicators(draw(s)).isEmpty(),"账户失败后仍显示加载图形");
   NetMusicClient.adding=true;loading(draw(s),"正在添加歌曲…",layout.y(),layout.pageTop());NetMusicClient.adding=false;
   var picker=new MusicPlayerPicker(Minecraft.getInstance().font,Action.INVITE,"12",p->{});
   s.music.showPrompt(new ConfirmationDialog("邀请",picker,"搜索","取消"));
   var g=draw(s);loading(g,"正在获取玩家名单…",54,s.height-30);
   for(int i=0;i<100;i++)s.tick();g=draw(s);
   check(indicators(g).isEmpty(),"玩家名单超时后仍显示加载图形");check(Minecraft.getInstance().gui.notices.values().stream()
     .anyMatch(t->t.endsWith("获取玩家名单超时，请重试")),"玩家名单超时没有系统通知");
  }
  System.out.println("音乐加载提示回归通过。初次读取、后台刷新、封面、搜索、收藏、账户、加歌与玩家选择。");
 }
 static void ripples()throws Exception {
  GuiAnimationController.animated=true;
  for(var kind:MusicMenuControls.Slider.Kind.values()) {
   var slider=new MusicMenuControls.Slider(kind,4,6,120,0.5,String::valueOf,value->{});
   var canvas=new Canvas();
   YzuiRipple.press(slider,20,7,120,14);
   slider.extractRenderState(canvas,-1,-1,0);
   YzuiRipple.center(slider);
   slider.extractRenderState(canvas,-1,-1,0);
   check(canvas.waves.isEmpty(),"滑轨不应绘制鼠标或键盘涟漪："+kind);
  }
  var listening=screen(640,360);click(listening,button(listening,"停止收听"));
  check(draw(listening).waves.isEmpty(),"收听开关不应绘制点击涟漪");
  var s=screen(640,360);set(s,"favoriteMore",true);page(s,"FAVORITES");var next=button(s,"下一组");click(s,next);var g=draw(s);
  check(next!=button(s,"下一组")&&g.textures.size()==1&&g.textures.getFirst().centerU()>0.5f,"重建后切组涟漪未保留鼠标落点");
  var other=screen(640,360);page(other,"FAVORITES");check(draw(other).waves.isEmpty(),"涟漪泄漏到另一个页面");
  s=screen(640,360);var pause=button(s,"暂停");s.setFocused(pause);s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));
  var original=NetMusicClient.current;NetMusicClient.current=new NetMusicClient.State(false,"room:12",1,0,tracks.getFirst());s.tick();g=draw(s);
  check(pause!=button(s,"播放")&&g.textures.size()==1&&g.textures.getFirst().centerU()==0.5f,"播放按钮变更后键盘涟漪丢失");
  NetMusicClient.current=original;s=screen(640,360);page(s,"SEARCH");((EditBox)get(s,"searchBox")).setValue("示例");click(s,button(s,"搜索"));
  var busy=button(s,"搜索");check(!busy.active&&draw(s).waves.size()==1,"搜索转忙时涟漪丢失");
  check(!busy.mouseClicked(new MouseButtonEvent(busy.getX()+4,busy.getY()+4,InputConstants.MOUSE_BUTTON_LEFT),false),"禁用按钮仍响应点击");
  NetMusicClient.callback.accept(tracks,null);check(draw(s).waves.size()==1,"搜索响应后涟漪丢失");
  var replacement=new TransparentButton(next.getX(),next.getY(),next.getWidth(),next.getHeight(),net.minecraft.network.chat.Component.literal("其他操作"),()->{});
  var rebuild=new YzuiRipple.Rebuild();YzuiRipple.center(next);rebuild.capture(List.of(next));rebuild.restore(replacement);
  var test=new Canvas();replacement.extractRenderState(test,-1,-1,0);check(test.waves.isEmpty(),"同位置不同文案的按钮串用涟漪");
  rebuild.finish();replacement.setMessage(next.getMessage());rebuild.restore(replacement);replacement.extractRenderState(test,-1,-1,0);
  check(test.waves.isEmpty(),"重建窗口结束后插入控件仍继承点击");
  GuiAnimationController.animated=false;
  System.out.println("涟漪跨重建、状态文案变化、禁用和页面隔离回归通过。");
 }
 static void interactions()throws Exception {
  var s=screen(640,360);var layout=(MusicMenuLayout)get(s,"layout");
  var search=s.registered.stream().filter(YzuiListButton.class::isInstance).toList().get(1);
  check(search.mouseClicked(new MouseButtonEvent(search.getX()+4,search.getY()+4,InputConstants.MOUSE_BUTTON_LEFT),true)
        && get(s,"page").toString().equals("SEARCH"),"点击导航未进入搜索页");
  navigation(s,true,1);
  var queue=s.registered.stream().filter(YzuiListButton.class::isInstance).toList().get(2);
  s.setFocused(queue);
  check(queue.keyPressed(new KeyEvent(InputConstants.KEY_RETURN)) && get(s,"page").toString().equals("QUEUE"),"键盘未进入待播队列");
  navigation(s,true,2);
  check(s.mouseScrolled(layout.contentX()+40,layout.bodyY()+50,0,-1),"列表未响应滚轮");check((int)get(s,"listOffset")==1,"列表未逐行滚动");
  set(s,"view",view(1<<MusicOperation.ADD.ordinal(),false));page(s,"QUEUE");
  check(!((MusicMenuControls.Slider)get(get(s,"pane"),"progressSlider")).active,"无跳转权限仍可拖动");
  check(s.registered.stream().filter(w -> w.getMessage().getString().equals("移除")).noneMatch(w -> w.active),"无移除权限仍可移除歌曲");
  set(s,"view",view(127,true));page(s,"SEARCH");
  var box=(EditBox)get(s,"searchBox");box.setValue("搜索输入保持不变");box.setCursorPosition(3);s.setFocused(box);call(s,"rebuild");
  var next=(EditBox)get(s,"searchBox");check(next.getValue().equals("搜索输入保持不变")&&next.getCursorPosition()==3&&s.getFocused()==next,"重绘丢失搜索输入或光标");
  call(s,"search");var callback=NetMusicClient.callback;page(s,"ACCOUNT");callback.accept(tracks,null);check(!(boolean)get(s,"searchBusy"),"离开搜索页后请求永久忙碌");
  var volume=(MusicMenuControls.Slider)get(get(s,"pane"),"volumeSlider");int writes=NetMusicClientConfig.writes;
  var mouse=new MouseButtonEvent(volume.getRight()-5,volume.getY()+7,1);volume.onClick(mouse,true);volume.sync(0.1);
  check(volume.position()>0.9,"同步覆盖正在拖动的音量");check(NetMusicClientConfig.writes==writes,"拖动过程写入配置");volume.onRelease(mouse);check(NetMusicClientConfig.writes==writes+1,"松开时未仅提交一次音量");
  volume.setFocused(true);volume.keyPressed(new KeyEvent(80));check(NetMusicClientConfig.writes==writes+2,"键盘无法调整音量");
  page(s,"QUEUE");var progress=(MusicMenuControls.Slider)get(get(s,"pane"),"progressSlider");
  mouse=new MouseButtonEvent(progress.getX()+progress.getWidth()/2,progress.getY()+7,1);progress.onClick(mouse,true);ClientPlayNetworking.last=null;progress.onRelease(mouse);
  var request=(Request)ClientPlayNetworking.last;check(request.action()==Action.SEEK_BEGIN&&request.context().equals("room:12"),"跳转未绑定作用域");
  for(var updated:List.of(new NetMusicClient.State(true,"room:12",1,1,tracks.getFirst()),new NetMusicClient.State(true,"room:12",2,1,tracks.getFirst()))){
   progress.onClick(mouse,true);NetMusicClient.current=updated;s.tick();ClientPlayNetworking.last=null;progress.onRelease(mouse);
   check(ClientPlayNetworking.last==null,"过期拖动覆盖了新的播放进度");
   progress=(MusicMenuControls.Slider)get(get(s,"pane"),"progressSlider");progress.onClick(mouse,true);progress.onRelease(mouse);
   check(ClientPlayNetworking.last instanceof Request again&&again.action()==Action.SEEK_BEGIN,"同曲跳转或重播后无法继续拖动");
  }
  progress.onClick(mouse,true);NetMusicClient.current=new NetMusicClient.State(true,"person",2,0,tracks.getFirst());ClientPlayNetworking.last=null;progress.onRelease(mouse);check(ClientPlayNetworking.last==null,"切换作用域后仍提交旧跳转");
  System.out.println("交互回归：导航点击与键盘切换、列表、权限、搜索草稿、异步返回、滑轨提交与作用域保护通过。");
 }
 static void artists()throws Exception {
  GuiAnimationController.animated=false;
  var first=new MusicArtist(81,"歌手甲","https://p1.music.126.net/artist.jpg",32,4);
  var second=new MusicArtist(82,"歌手乙","",14,3);
  var duet=new MusicTrack(42,"合唱测试","歌手甲/歌手乙",60000);
  MusicArtist.remember(42,List.of(first,second));
  var details=new MusicArtist.Profile(first,"歌手简介",List.of(duet));
  for(int[] size:List.of(new int[]{320,240},new int[]{480,342},new int[]{854,480})){
   var s=screen(size[0],size[1]);page(s,"SEARCH");
   var layout=(MusicMenuLayout)get(s,"layout");
   ((EditBox)get(s,"searchBox")).setValue("测试歌手");
   call(s,"search");var stale=NetMusicClient.callback;
   click(s,button(s,"歌手"));
   check((boolean)get(s,"searchArtists")&&(boolean)get(s,"searchBusy"),"切换歌手没有按相同关键词检索");
   loading(draw(s),"正在搜索歌手…",layout.bodyY()+46,layout.footerY());
   stale.accept(tracks,null);check((boolean)get(s,"searchBusy"),"旧分类回包覆盖当前检索");
   MusicCovers.clear(Minecraft.getInstance());MusicHttp.requests.clear();NeteaseMusicApi.batches.clear();
   NetMusicClient.callback.accept(List.of(first,second),null);var g=draw(s);
   check(MusicHttp.requests.isEmpty(),"搜索回包或绘制时同步请求头像");
   check(loaded(s).covers.stream().anyMatch(c->c.text().equals("netmusic/cover/128/-81"))
       &&MusicHttp.requests.contains("https://p1.music.126.net/artist.jpg?param=128y128")
       &&NeteaseMusicApi.batches.stream().flatMap(List::stream).noneMatch(id->id<1),"歌手头像与歌曲封面没有隔离");
   text(g,"歌手甲");text(g,"32 首歌曲 · 4 张专辑");
   click(s,button(s,"歌手甲"));check(get(s,"page").toString().equals("ARTIST"),"歌手搜索项未打开详情");
   loading(draw(s),"正在加载歌手资料…",layout.bodyY()+23,layout.footerY());
   NetMusicClient.callback.accept(details,null);g=draw(s);
   text(g,"热门歌曲 / 歌手");text(g,"合唱测试");
   check((int)get(s,"visibleRows")>0&&button(s,"加入队列").active,"小窗口或权限导致没有热门歌曲");
   if(s.height>=342)text(g,"歌手简介");
   var link=button(s,"歌手乙");check(link instanceof MusicArtistLink,"合唱署名未拆分");
   click(s,link);check(get(get(s,"artistTarget"),"artist").equals(second),"第二位歌手跳错了详情");
   var late=NetMusicClient.callback;s.onClose();late.accept(null,"迟到的回包");
   check(get(s,"profile")==details&&get(s,"page").toString().equals("ARTIST"),"返回时丢失上一级歌手");
   click(s,button(s,"返回"));check(get(s,"page").toString().equals("SEARCH")&&((EditBox)get(s,"searchBox")).getValue().equals("测试歌手"),"返回丢失关键词");
   click(s,button(s,"歌曲"));NetMusicClient.callback.accept(tracks,null);
   s.mouseScrolled(layout.contentX()+40,layout.bodyY()+55,0,-1);
   int offset=(int)get(s,"listOffset");
   var row=s.registered.stream().filter(w->w instanceof MusicArtistLink && w.getY()<layout.footerY()).findFirst().orElseThrow();
   click(s,row);NetMusicClient.callback.accept(null,"读取失败");text(draw(s),"读取失败");
   click(s,button(s,"重试"));NetMusicClient.callback.accept(details,null);s.onClose();
   check((int)get(s,"listOffset")==offset,"返回时列表位置改变");
   var bottom=s.registered.stream().filter(w->w instanceof MusicArtistLink && w.getY()>layout.playerY()).findFirst().orElseThrow();
   click(s,bottom);check(get(s,"page").toString().equals("ARTIST"),"底栏歌手不可点击");s.onClose();
   click(s,button(s,"查看全屏歌词"));var full=s.registered.stream().filter(w->w instanceof MusicArtistLink).findFirst().orElseThrow();
   click(s,full);check(!(boolean)get(s,"fullscreenLyrics")&&get(s,"page").toString().equals("ARTIST"),"歌词署名未切换到详情");
   s.onClose();check((boolean)get(s,"fullscreenLyrics"),"没有返回全屏歌词");
   s.onClose();page(s,"PLAY");click(s,button(s,"歌手甲"));check(get(s,"page").toString().equals("ARTIST"),"播放页歌手不可点击");
  }
  var s=screen(320,240);var many=new ArrayList<MusicArtist>();
  for(int i=0;i<20;i++)many.add(new MusicArtist(300+i,"合唱歌手"+i,"",1,1));
  MusicArtist.remember(99,many);var chorus=new MusicTrack(99,"群星",MusicArtist.names(many),1000);
  set(s,"searchResults",List.of(chorus));page(s,"SEARCH");click(s,button(s,"…"));
  check(get(s,"page").toString().equals("CREDITS")&&((List<?>)get(s,"listRows")).size()==many.size(),"长署名入口不能展开完整名单");
  click(s,button(s,"合唱歌手0"));check(get(s,"page").toString().equals("ARTIST"),"名单不能进入歌手详情");
  s.onClose();s.onClose();check(get(s,"page").toString().equals("SEARCH"),"长署名未逐层返回");
  var band=new MusicArtist(83,"A/B","",1,1);MusicArtist.remember(43,List.of(band));
  check(MusicArtist.credits(new MusicTrack(43,"歌曲","A/B",1000)).equals(List.of(band)),"组合名含斜杠被拆成两位歌手");
  System.out.println("歌手搜索、分类切换、合唱署名、详情返回、迟到回包、重试、歌词及底栏入口通过。");
 }
 static ConfirmationDialog modal(Host s)throws Exception{
  check(Minecraft.getInstance().gui.screen()==s&&s.hasDialog(),"弹窗离开了音乐页或没有显示");
  var dialog=s.visibleDialog();var layout=(YzuiDialog)get(dialog,"layout");
  check(layout.x()>=0&&layout.y()>=0&&layout.y()+layout.height()<=s.height,"弹窗越过屏幕");
  if(dialog.body()!=null)for(var w:dialog.body().widgets()){
   check(w.getX()>=layout.left()&&w.getRight()<=layout.left()+layout.innerWidth()
       &&w.getY()>=layout.bodyY()&&w.getBottom()<=layout.actionY(),"表单越界或覆盖操作按钮");
  }
  draw(s);return dialog;
 }
 static void overlays()throws Exception {
  GuiAnimationController.animated=false;
  for(int[] size:List.of(new int[]{320,240},new int[]{640,360},new int[]{854,480})){
   var s=screen(size[0],size[1]);page(s,"SEARCH");
   var draft=(EditBox)get(s,"searchBox");draft.setValue("搜索草稿");
   click(s,button(s,"添加歌单"));var d=modal(s);var fields=d.body().widgets();
   check(fields.size()==3,"歌单缺少区间字段");s.charTyped(new CharacterEvent('7',0));s.keyPressed(new KeyEvent(InputConstants.KEY_TAB));
   s.charTyped(new CharacterEvent('9',0));s.keyPressed(new KeyEvent(InputConstants.KEY_TAB));s.charTyped(new CharacterEvent('3',0));
   s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));text(draw(s),"终止序号不能小于起始序号");
   check(((EditBox)fields.getFirst()).getValue().equals("7"),"校验失败丢失歌单草稿");
   d.init(320,180);modal(s);check(fields.getLast().getBottom()<=((YzuiDialog)get(d,"layout")).bodyY()+68,"极矮窗口字段遮挡错误提示");
   d.init(s.width,s.height);modal(s);check(((EditBox)fields.get(1)).getValue().equals("9")&&fields.getLast().isFocused(),"重排丢失表单焦点或草稿");
   click(s,nav(s,2));check(get(s,"page").toString().equals("SEARCH"),"表单允许点击穿透");
   s.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE));check(!s.hasDialog()&&get(s,"searchBox")==draft&&draft.getValue().equals("搜索草稿"),"取消未保留原页和草稿");
   click(s,button(s,"单曲 ID"));d=modal(s);s.charTyped(new CharacterEvent('5',0));s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));
   check(!s.hasDialog()&&NetMusicClient.added!=null,"添加单曲未提交");
   click(s,button(s,"分享歌单"));d=modal(s);s.charTyped(new CharacterEvent('4',0));s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));
   var picker=modal(s);check(picker!=d&&picker.body() instanceof MusicPlayerPicker,"连续弹窗未进入玩家选择器");
   var req=(PlayerPickerRequest)ClientPlayNetworking.last;
   var row=new PlayerRow(java.util.UUID.randomUUID(),"示例玩家",true);
   s.music.reply(new PlayerPickerReply(req.requestId()+1,"",List.of(row),false));
   check(picker.body().widgets().size()==3,"过期玩家名单覆盖当前结果");
   s.music.reply(new PlayerPickerReply(req.requestId(),"",List.of(row),false));modal(s);
   click(s,picker.body().widgets().get(1));check(!s.hasDialog()&&ClientPlayNetworking.last instanceof Request sent
         &&sent.action()==Action.SHARE_PLAYLIST&&sent.first().equals("4")&&sent.second().equals(row.id().toString()),"分享目标或歌单错误");
   page(s,"QUEUE");click(s,button(s,"更多移除"));d=modal(s);click(s,(AbstractWidget)get(d,"secondaryButton"));
   check(modal(s)!=d,"清空队列缺少二次确认");s.onClose();
   click(s,button(s,"查看全屏歌词"));click(s,button(s,"精确跳转"));d=modal(s);
   s.charTyped(new CharacterEvent('2',0));click(s,(AbstractWidget)get(d,"secondaryButton"));
   check(!s.hasDialog()&&(boolean)get(s,"fullscreenLyrics")&&ClientPlayNetworking.last instanceof Request seek
         &&seek.action()==Action.SEEK_END&&seek.first().equals("2"),"跳转弹窗未保留全屏歌词或双操作失效");s.onClose();
   page(s,"ACCOUNT");NetMusicClientConfig.key="chksz_old";click(s,button(s,"设置密钥"));d=modal(s);
   var field=(EditBox)d.body().widgets().getFirst();check(field.getValue().isEmpty(),"绑定时预填了旧密钥");
   field.setValue("invalid");s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));check(s.hasDialog()&&NetMusicClientConfig.key.equals("chksz_old"),"无效密钥覆盖旧值");
   field.setValue("chksz_demo");s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN));
   check(field.getValue().isEmpty()&&!s.hasDialog()&&NetMusicClientConfig.key.equals("chksz_demo"),"保存或清空密钥失败");
   click(s,button(s,"清除密钥"));d=modal(s);s.onClose();check(!NetMusicClientConfig.key.isEmpty(),"取消解绑仍删除了密钥");
   click(s,button(s,"清除密钥"));d=modal(s);click(s,(AbstractWidget)get(d,"confirmButton"));
   check(NetMusicClientConfig.key.isEmpty(),"确认解绑没有删除密钥");
   NetMusicClientConfig.cookie="";s.music.showLogin();d=modal(s);s.tick();
   loading(draw(s),"正在获取登录二维码…",0,s.height);NetMusicClient.IO.finish();
   check(get(d.body(),"qr")!=null,"二维码未生成");NeteaseMusicApi.loginCode=803;s.tick();s.onClose();NetMusicClient.IO.finish();
   check(NetMusicClientConfig.cookie.isEmpty()&&get(d.body(),"qr")==null,"取消扫码仍写入 Cookie 或保留二维码");
   s.music.showLogin();s.tick();NetMusicClient.IO.finish();s.tick();NetMusicClient.IO.finish();
   check(!s.hasDialog()&&NetMusicClientConfig.cookie.equals("local-cookie"),"扫码确认后未完成登录");
  }
  NetMusicClientConfig.cookie="saved";NetMusicClientConfig.key="chksz_test";NeteaseMusicApi.loginCode=801;
  System.out.println("公共覆盖弹窗、表单校验、键盘、连续分享、玩家选择、密钥与扫码取消及确认通过。");
 }
 static void menuReturn()throws Exception {
  var gui=Minecraft.getInstance().gui;
  GuiAnimationController.animated=true;
  var home=new MainMenuElements();var host=new Host(home);gui.setScreen(host);host.setup(320,240);
  var entrance=host.registered.get(10);
  ClientPlayNetworking.last=null;
  click(host,entrance);host.age(120);draw(host);
  check(gui.screen()==host&&MusicMenuElements.active(host)==null&&ClientPlayNetworking.last==null,"音乐页过渡预览发包或提前接收消息");
  host.onClose();check(host.activePage()==home&&entrance.isFocused(),"取消进入音乐没有停留在首页");
  click(host,entrance);host.age(1000);draw(host);
  var music=MusicMenuElements.active(gui.screen());
  check(gui.screen()==host&&music!=null&&ClientPlayNetworking.last instanceof Request req&&req.action()==Action.VIEW,"进入音乐未复用原菜单或未请求快照");
  var request=(Request)ClientPlayNetworking.last;
  music.reply(new Reply(request.requestId(),false,"",view(127,true)));
  click(host,nav(host,1));var box=(EditBox)get(music,"searchBox");click(host,box);
  host.charTyped(new CharacterEvent('A',0));box.setCursorPosition(0);
  check(box.getValue().equals("A"),"搜索框未收到字符");
  host.setup(854,480);
  check(!((MusicMenuLayout)get(music,"layout")).horizontal()&&ClientPlayNetworking.last==request
       &&((EditBox)get(music,"searchBox")).getValue().equals("A")&&((EditBox)get(music,"searchBox")).getCursorPosition()==0,
       "重排丢失输入、方向未更新或重复请求");
  click(host,nav(host,2));host.setup(320,240);
  check(((MusicMenuLayout)get(music,"layout")).horizontal()&&!((YzuiPageMotion<?>)get(music,"motion")).active(),"切换导航方向后旧动画仍在播放");
  host.onClose();check(host.activePage()==music&&get(music,"page").toString().equals("PLAY"),"音乐内部返回跳过播放页");
  click(host,nav(host,1));click(host,button(host,"搜索"));var late=NetMusicClient.callback;
  click(host,button(host,"gui.back"));
  check(MusicMenuElements.active(gui.screen())==null,"返回动画中仍接收音乐回包");
  host.age(1000);draw(host);
  entrance=host.registered.get(10);
  check(entrance.getMessage().getString().equals("screen.youzaiworldcore.navigation.music")&&entrance.isFocused(),"窗口重排后未恢复首页音乐入口焦点");
  late.accept(tracks,null);
  check(gui.screen()==host&&host.activePage()==home&&entrance.isFocused()&&host.registered.size()==12,"返回后晚到结果覆盖首页控件或焦点");
  GuiAnimationController.animated=false;click(host,entrance);
  check(MusicMenuElements.active(host)!=music,"重新进入复用了过期的请求与页面");
  GuiAnimationController.immediate=false;
  click(host,host.registered.stream().filter(MenuCloseButton.class::isInstance).findFirst().orElseThrow());
  check(gui.screen()==null&&GuiAnimationController.immediate,"关闭按钮应直接回到游戏");
  System.out.println("音乐子页进入、预览取消、缩放、输入、逐层返回、迟到回调与关闭通过。");
 }
 public static void main(String[] args)throws Exception {
  for(int i=1;i<=20;i++)tracks.add(new MusicTrack(i,"很长的歌曲名称用于检查列表文字截断与悬停完整信息 "+i,"歌手甲 / 歌手乙",180000));
  NetMusicClient.current=new NetMusicClient.State(true,"room:12",1,0,tracks.getFirst());
  covers();
  for(var palette:List.of(YzuiPalette.LIGHT,YzuiPalette.DARK)){YzuiTheme.colors=palette;geometry();}
  compactTabs();songFades();turn();
  for(var palette:List.of(YzuiPalette.LIGHT,YzuiPalette.DARK)){YzuiTheme.colors=palette;lyrics();viewerMotion();bilingual();lyricInteractions();lyricDetails();lyricAnimations();}
  favoritesLogin();favoriteGroups();waiting();ripples();interactions();artists();overlays();menuReturn();
 }
}
'''


def main():
    binary = java_bin(None)
    base.add_notices(STUBS)
    base.secret_input_stubs(STUBS)
    stub('net.minecraft.network.chat.MutableComponent', '''public record MutableComponent(String value) {
     public Component withStyle(net.minecraft.ChatFormatting style){return Component.literal(value).withStyle(style);}
    }''')
    production = ['screen/MenuScreen.java', 'screen/AdminMenuSession.java', 'screen/element/MenuLayout.java',
                  'screen/element/MenuElementGroup.java', 'screen/element/MenuWorkspace.java', 'screen/element/MainMenuElements.java',
                  'render/YzuiLayout.java', 'render/YzuiViewport.java', 'netmusic/MusicMenuElements.java', 'netmusic/MusicMenuLayout.java', 'netmusic/MusicMenuControls.java',
                  'netmusic/MusicArtist.java', 'netmusic/MusicArtistLink.java', 'screen/widget/SecretEditBox.java',
                  'netmusic/MusicDialogScreen.java', 'netmusic/MusicLoginDialog.java', 'netmusic/MusicKeyDialog.java', 'netmusic/MusicMenuForm.java',
                  'netmusic/MusicPlayerPicker.java', 'netmusic/MusicCovers.java', 'netmusic/MusicHudRenderer.java',
                  'netmusic/LyricTimeline.java', 'netmusic/LyricMotion.java', 'netmusic/LyricViewerMotion.java', 'netmusic/LyricViewerLines.java',
                  'netmusic/LyricBackdrop.java', 'netmusic/LyricViewerLayout.java',
                  'animation/YzuiSpring.java', 'animation/YzuiMotion.java', 'animation/YzuiPopupAnimation.java',
                  'screen/widget/ConfirmationDialog.java', 'screen/widget/WidgetFocus.java', 'render/YzuiDialog.java', 'render/YzuiScrollbar.java', 'screen/YzuiMenuScreen.java',
                  'screen/widget/YzuiScrollButton.java', 'animation/YzuiScroll.java', 'animation/YzuiPageMotion.java',
                  'render/YzuiRipple.java', 'render/YzuiPageWindow.java', 'render/YzuiSlider.java',
                  'render/LoadingProgress.java', 'render/YzuiProgressBar.java',
                  'screen/widget/YzuiSearchBox.java', 'screen/widget/TransparentButton.java', 'screen/widget/MenuCloseButton.java', 'animation/YzuiHover.java',
                  'render/MdiIcon.java', 'render/MdiFont.java', 'render/RoundedRect.java', 'render/YzuiListRow.java', 'render/YzuiPalette.java',
                  'screen/widget/YzuiListButton.java',
                  'config/YzuiVisualStyle.java']
    with tempfile.TemporaryDirectory(prefix='yzwc-music-menu-') as directory:
        temp = Path(directory)
        sources = []
        for name, source in STUBS.items():
            path = temp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source)
            sources.append(path)
        driver = temp / 'MusicMenuChecks.java'
        driver.write_text(HARNESS)
        subprocess.run([str(binary/'javac'), '--release', '25', '-encoding', 'UTF-8', '-d', str(temp),
                        *map(str, sources), *[str(CLIENT/p) for p in production], str(driver),
                        str(ROOT/'src/main/java/top/csituka/youzaiworldcore/netmusic/MusicTrack.java'),
                        str(ROOT/'src/main/java/top/csituka/youzaiworldcore/netmusic/MusicOperation.java')], check=True)
        subprocess.run([str(binary/'java'), '-cp', os.pathsep.join([str(temp), str(ROOT / 'src/client/resources')]), C+'.netmusic.MusicMenuChecks'], check=True)


if __name__ == '__main__':
    main()
