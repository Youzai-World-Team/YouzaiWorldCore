"""执行实际音乐菜单与滑轨的离线回归；记录绘制/网络替身，不启动游戏或访问音乐 API。

检查各页在多种 GUI 尺寸下的控件边界、列表滚动、权限、输入保留与滑轨提交。
不代替 Minecraft 的 GPU 渲染或网易云账号联调。
"""
from pathlib import Path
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


for name in ('org.jspecify.annotations.NonNull', 'org.joml.Vector2f',
             'net.minecraft.resources.Identifier', 'com.mojang.blaze3d.platform.InputConstants',
             'net.minecraft.client.input.CharacterEvent', 'net.minecraft.client.input.MouseButtonEvent',
             'net.minecraft.client.gui.components.Tooltip', 'net.minecraft.client.gui.components.AbstractWidget',
             'net.minecraft.client.gui.narration.NarrationElementOutput', 'net.minecraft.client.renderer.RenderPipelines',
             'net.minecraft.client.gui.GuiGraphicsExtractor', 'net.minecraft.client.player.LocalPlayer',
             'net.minecraft.client.Minecraft', 'net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking',
             P + '.util.DebugLogger', C + '.render.YzuiTheme'):
    STUBS[key(name)] = base.STUBS[key(name)]

STUBS[key('net.minecraft.client.gui.components.AbstractWidget')] = STUBS[key('net.minecraft.client.gui.components.AbstractWidget')].replace(
    'public void onClick(MouseButtonEvent e,boolean actual){}',
    'public void onClick(MouseButtonEvent e,boolean actual){} public void onRelease(MouseButtonEvent e){} protected void onDrag(MouseButtonEvent e,double x,double y){}')
STUBS[key('net.minecraft.client.Minecraft')] = STUBS[key('net.minecraft.client.Minecraft')].replace(
    'public void setScreen(Screen s){screen=s;}', 'public Screen screen(){return screen;} public void setScreen(Screen s){screen=s;}')
# 颜色由实际菜单调色板提供。
STUBS[key(C + '.render.YzuiTheme')] = STUBS[key(C + '.render.YzuiTheme')].replace('public static int text(){return -1;}', 'public static int text(){return colors.text();}').replace('public static int textMuted(){return -1;}', 'public static int textMuted(){return colors.textMuted();}').replace('public static int primary(){return -1;}', 'public static int primary(){return colors.primary();}').replace('public static int primaryContainer(){return -1;}', 'public static int primaryContainer(){return colors.primaryContainer();}').replace('public static int error(){return -1;}', 'public static int warning(){return colors.warning();} public static int error(){return colors.error();}')
STUBS[key('net.minecraft.client.gui.GuiGraphicsExtractor')] = STUBS[key('net.minecraft.client.gui.GuiGraphicsExtractor')].replace(
    'public void nextStratum(){}', '''public void nextStratum(){}
    public void setTooltipForNextFrame(Font f,Component c,int x,int y){}
    public void text(Font f,net.minecraft.util.FormattedCharSequence s,int x,int y,int c,boolean shadow){text(f,s.value(),x,y,c,shadow);}
    public void blit(Object p,Identifier id,int x,int y,float u,float v,int w,int h,int sw,int sh,int tw,int th,int tint){blit(p,id,x,y,u,v,w,h,tw,th,tint);}
''')
stub('net.minecraft.ChatFormatting', 'public enum ChatFormatting {BOLD}')
stub('net.minecraft.util.FormattedCharSequence', 'public record FormattedCharSequence(String value) {}')
stub('net.minecraft.network.chat.Component', '''
public record Component(String value) {
 public static Component empty(){return literal("");} public static Component literal(String s){return new Component(s);}
 public static Component translatable(String s,Object... args){return literal(s);} public String getString(){return value;}
 public Component copy(){return this;} public Component append(String s){return literal(value+s);}
 public Component withStyle(net.minecraft.ChatFormatting style){return this;}
}
''')
stub('net.minecraft.client.input.KeyEvent', '''
public record KeyEvent(int key) {public boolean isEscape(){return key==41;}}
''')
stub('net.minecraft.client.gui.Font', '''
public class Font {
 public final int lineHeight=9;
 public int width(String s){return s.codePoints().map(c -> c>127?9:6).sum();}
 public int width(net.minecraft.network.chat.Component s){return width(s.getString());}
 public java.util.List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.Component s,int width){
  return s.getString().lines().map(net.minecraft.util.FormattedCharSequence::new).toList();
 }
}
''')
stub('net.minecraft.client.gui.screens.Screen', '''
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
public class Screen {
 public int width=640,height=360; public final Component title;
 protected final Font font=net.minecraft.client.Minecraft.getInstance().font;
 protected final net.minecraft.client.Minecraft minecraft=net.minecraft.client.Minecraft.getInstance();
 public final java.util.List<AbstractWidget> registered=new java.util.ArrayList<>(); private AbstractWidget focused;
 public Screen(Component title){this.title=title;} protected void init(){}
 protected void clearWidgets(){registered.clear();focused=null;}
 protected <T extends AbstractWidget> T addRenderableWidget(T w){registered.add(w);return w;}
 public void setFocused(AbstractWidget w){if(focused!=null)focused.setFocused(false);focused=w;if(w!=null)w.setFocused(true);}
 public Object getFocused(){return focused;} public void setInitialFocus(AbstractWidget w){setFocused(w);}
 public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float tick){for(var w:registered)w.extractRenderState(g,x,y,tick);}
 public void onClose(){} public void tick(){} public boolean isPauseScreen(){return false;}
 public boolean shouldCloseOnEsc(){return true;} public boolean keyPressed(KeyEvent e){return false;}
 public boolean mouseScrolled(double x,double y,double a,double b){return false;}
}
''')
stub('net.minecraft.client.gui.screens.ConfirmScreen', '''
public class ConfirmScreen extends Screen {
 public ConfirmScreen(java.util.function.Consumer<Boolean> callback,net.minecraft.network.chat.Component a,net.minecraft.network.chat.Component b,net.minecraft.network.chat.Component c,net.minecraft.network.chat.Component d){super(a);}
}
''')
stub('net.minecraft.client.gui.components.EditBox', '''
public class EditBox extends AbstractWidget {
 private String value=""; private int cursor; private java.util.function.Consumer<String> change=x -> {};
 public EditBox(net.minecraft.client.gui.Font font,int x,int y,int w,int h,net.minecraft.network.chat.Component c){super(x,y,w,h,c);}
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
 public static boolean isEnabled(){return false;} public static boolean prefersStaticVisuals(){return true;}
 public static void setScreenImmediately(net.minecraft.client.Minecraft.Gui gui,net.minecraft.client.gui.screens.Screen s){gui.setScreen(s);}
}
''')
# 协议未改动，替身只提供快照和提交的记录类型，所有页面/交互逻辑执行生产代码。
stub(P + '.netmusic.NetMusicMenuPackets', '''
import java.util.*;
public class NetMusicMenuPackets {
 public enum Action {VIEW,ON,OFF,SERVER,ROOM,PERSON,PLAY,PAUSE,NEXT,SEEK_BEGIN,SEEK_END,REMOVE_NUMBER,REMOVE_SONG,REMOVE_RANGE,REMOVE_ALL,SHARE_SONG,SHARE_PLAYLIST,CREATE,JOIN,SELECT,INVITE,RENAME,KICK,TRANSFER,DELETE_OWNED,ROOM_PERMISSION,ADMIN_ENABLE,ADMIN_ROOMS,ADMIN_PERMISSION,ADMIN_ROOM,ADMIN_PLAYER,ADMIN_DELETE}
 public record Request(int requestId,Action action,String context,String first,String second){public static final Object ID=new Object();}
 public record PlayerPickerRequest(){public static final Object ID=new Object();}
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
 public static void setKey(String v){key=v;} public static void setVolume(int v){volume=v;writes++;}
}
''')
stub(C + '.netmusic.NetMusicClient', '''
import java.util.*;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
public class NetMusicClient {
 public record State(boolean playing,String target,long occurrence,long seekRevision,MusicTrack track){}
 public static State current; public static long position=60000; public static java.util.function.BiConsumer callback;
 public static State state(){return current;} public static long displayPosition(){return position;}
 public interface Work<T>{T run() throws Exception;}
 public static <T> void run(net.minecraft.client.Minecraft client,Work<T> work,java.util.function.BiConsumer<T,String> done){callback=done;}
 public static void add(net.minecraft.client.Minecraft client,Work<List<MusicTrack>> work){}
 public static void login(net.minecraft.client.Minecraft c){} public static void logout(net.minecraft.client.Minecraft c){}
}
''')
stub(C + '.netmusic.NeteaseMusicApi', '''
import java.util.*;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
public class NeteaseMusicApi {
 public record Favorites(List<MusicTrack> tracks,boolean more,int firstIndex){} public record Account(String name,long id){}
 public static List<MusicTrack> search(String q,String c){return List.of();} public static MusicTrack song(long id,String c){return new MusicTrack(id,"歌曲","歌手",180000);}
 public static List<MusicTrack> playlist(long id,int first,int last,String c){return List.of();}
 public static Favorites favorites(int page,String c){return new Favorites(List.of(),false,1);} public static Account account(String c){return null;}
}
''')
stub(C + '.netmusic.ChkszMusicApi', 'public class ChkszMusicApi {public static String status(){return "额度";} public static boolean validKey(String key){return key.startsWith("chksz_");}}')
stub(C + '.netmusic.MusicMenuForm', '''
public class MusicMenuForm extends net.minecraft.client.gui.screens.Screen {
 public record Submit(String label,java.util.function.Consumer<java.util.List<String>> action){}
 public MusicMenuForm(MusicMenuScreen p,String title,boolean secret,java.util.List<String> fields,java.util.List<Submit> choices){super(net.minecraft.network.chat.Component.literal(title));}
}
''')
stub(C + '.netmusic.MusicPlayerPickerScreen', '''
public class MusicPlayerPickerScreen extends net.minecraft.client.gui.screens.Screen {
 public MusicPlayerPickerScreen(MusicMenuScreen p,String title,top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Action action,String room,java.util.function.Consumer<top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerRow> select){super(net.minecraft.network.chat.Component.literal(title));}
}
''')
stub(C + '.netmusic.MusicHudPresentation', '''
public class MusicHudPresentation {
 public record Cover(net.minecraft.resources.Identifier texture,int width,int height){}
 public static MusicHudPresentation forTrack(long id){return new MusicHudPresentation();}
 public Cover cover(){return null;} public boolean lyricsReady(){return true;}
 public LyricTimeline lyrics(){return LyricTimeline.parse("[00:00]前奏\\n[00:30]第一行歌词\\n[01:00]现在演唱的歌词\\n[01:30]下一行歌词\\n[02:00]结尾");}
}
''')
stub(C + '.netmusic.MusicHudRenderer', '''
public class MusicHudRenderer {
 static void drawCue(net.minecraft.client.gui.GuiGraphicsExtractor g,net.minecraft.client.gui.Font f,LyricTimeline t,int index,long position,long duration,int x,int y,int w,float opacity,boolean animated){top.csituka.youzaiworldcore.client.render.YzuiTheme.label(g,f,net.minecraft.network.chat.Component.literal(t.line(index)),x,y,w,-1,false);}
}
''')

HARNESS = r'''
package top.csituka.youzaiworldcore.client.netmusic;
import java.util.*;
import java.lang.reflect.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.input.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import top.csituka.youzaiworldcore.netmusic.*;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.*;
import top.csituka.youzaiworldcore.client.render.*;
@SuppressWarnings({"unchecked", "rawtypes"})
public class MusicMenuChecks {
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static Object get(Object o,String field)throws Exception {var f=o.getClass().getDeclaredField(field);f.setAccessible(true);return f.get(o);}
 static void set(Object o,String field,Object value)throws Exception {var f=o.getClass().getDeclaredField(field);f.setAccessible(true);f.set(o,value);}
 static void call(Object o,String method)throws Exception {var m=o.getClass().getDeclaredMethod(method);m.setAccessible(true);m.invoke(o);}
 static void page(MusicMenuScreen s,String name)throws Exception {var type=(Class<Enum>)get(s,"page").getClass();set(s,"page",Enum.valueOf(type,name));set(s,"listOffset",0);call(s,"rebuild");}
 static final List<MusicTrack> tracks=new ArrayList<>();
 static View view(int mask,boolean removable){return new View(true,true,true,true,"room:12","12",mask,127,127,2,List.of("Alice","Bob"),List.of(new RoomRow("12","一起听音乐的房间",true)),tracks.stream().map(t -> new QueueRow(t,removable)).toList(),tracks);}
 static MusicMenuScreen screen(int w,int h)throws Exception {
  var s=new MusicMenuScreen(null);s.width=w;s.height=h;set(s,"view",view(127,true));set(s,"searchResults",tracks);set(s,"favoriteResults",tracks);s.init();Minecraft.getInstance().gui.setScreen(s);return s;
 }
 static void geometry()throws Exception {
  int checks=0;
  for(int[] size:List.of(new int[]{320,240},new int[]{480,270},new int[]{640,360},new int[]{800,300},new int[]{854,480},new int[]{1280,720})){
   var s=screen(size[0],size[1]);
   for(String page:List.of("PLAY","SEARCH","QUEUE","HISTORY","FAVORITES","ROOMS","ROOM_MANAGE","ROOM_RULES","ACCOUNT","ADMIN","SERVER_RULES","LYRICS","SCOPE")){
    page(s,page);var layout=(MusicMenuLayout)get(s,"layout");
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
    var g=new GuiGraphicsExtractor();s.extractRenderState(g,-1,-1,0);
    check(g.scissors==0&&g.pose().stack.isEmpty(),"绘制状态泄漏 "+page);
    long sliders=s.registered.stream().filter(w -> w instanceof MusicMenuControls.Slider).count();check(sliders==2,"播放控件未常驻 "+page);
    if(page.equals("SEARCH")||page.equals("QUEUE")||page.equals("HISTORY")||page.equals("FAVORITES"))check((int)get(s,"visibleRows")>=1,"小窗口没有可见歌曲行 "+Arrays.toString(size)+" "+page);
    checks++;
   }
  }
  System.out.println("页面布局："+checks+" 个尺寸/页面组合通过。");
 }
 static void interactions()throws Exception {
  var s=screen(640,360);page(s,"QUEUE");var layout=(MusicMenuLayout)get(s,"layout");
  check(s.mouseScrolled(layout.contentX()+40,layout.bodyY()+50,0,-1),"列表未响应滚轮");check((int)get(s,"listOffset")==1,"列表未逐行滚动");
  set(s,"view",view(1<<MusicOperation.ADD.ordinal(),false));page(s,"QUEUE");
  check(!((MusicMenuControls.Slider)get(s,"progressSlider")).active,"无跳转权限仍可拖动");
  check(s.registered.stream().filter(w -> w.getMessage().getString().equals("移除")).noneMatch(w -> w.active),"无移除权限仍可移除歌曲");
  set(s,"view",view(127,true));page(s,"SEARCH");
  var box=(EditBox)get(s,"searchBox");box.setValue("搜索输入保持不变");box.setCursorPosition(3);s.setFocused(box);call(s,"rebuild");
  var next=(EditBox)get(s,"searchBox");check(next.getValue().equals("搜索输入保持不变")&&next.getCursorPosition()==3&&s.getFocused()==next,"重绘丢失搜索输入或光标");
  call(s,"search");var callback=NetMusicClient.callback;page(s,"ACCOUNT");callback.accept(tracks,null);check(!(boolean)get(s,"searchBusy"),"离开搜索页后请求永久忙碌");
  var volume=(MusicMenuControls.Slider)get(s,"volumeSlider");int writes=NetMusicClientConfig.writes;
  var mouse=new MouseButtonEvent(volume.getRight()-5,volume.getY()+7,1);volume.onClick(mouse,true);volume.sync(0.1);
  check(volume.position()>0.9,"同步覆盖正在拖动的音量");check(NetMusicClientConfig.writes==writes,"拖动过程写入配置");volume.onRelease(mouse);check(NetMusicClientConfig.writes==writes+1,"松开时未仅提交一次音量");
  volume.setFocused(true);volume.keyPressed(new KeyEvent(80));check(NetMusicClientConfig.writes==writes+2,"键盘无法调整音量");
  page(s,"QUEUE");var progress=(MusicMenuControls.Slider)get(s,"progressSlider");
  mouse=new MouseButtonEvent(progress.getX()+progress.getWidth()/2,progress.getY()+7,1);progress.onClick(mouse,true);ClientPlayNetworking.last=null;progress.onRelease(mouse);
  var request=(Request)ClientPlayNetworking.last;check(request.action()==Action.SEEK_BEGIN&&request.context().equals("room:12"),"跳转未绑定作用域");
  progress.onClick(mouse,true);NetMusicClient.current=new NetMusicClient.State(true,"person",2,0,tracks.getFirst());ClientPlayNetworking.last=null;progress.onRelease(mouse);check(ClientPlayNetworking.last==null,"切换作用域后仍提交旧跳转");
  System.out.println("交互回归：列表、权限、搜索草稿、异步返回、滑轨提交与作用域保护通过。");
 }
 public static void main(String[] args)throws Exception {
  for(int i=1;i<=20;i++)tracks.add(new MusicTrack(i,"很长的歌曲名称用于检查列表文字截断与悬停完整信息 "+i,"歌手甲 / 歌手乙",180000));
  NetMusicClient.current=new NetMusicClient.State(true,"room:12",1,0,tracks.getFirst());
  for(var palette:List.of(YzuiPalette.LIGHT,YzuiPalette.DARK)){YzuiTheme.colors=palette;geometry();}
  interactions();
 }
}
'''


def main():
    binary = java_bin(None)
    production = ['netmusic/MusicMenuScreen.java', 'netmusic/MusicMenuLayout.java', 'netmusic/MusicMenuControls.java',
                  'netmusic/LyricTimeline.java', 'netmusic/LyricMotion.java', 'screen/YzuiMenuScreen.java',
                  'screen/widget/TransparentButton.java', 'screen/widget/MenuCloseButton.java', 'animation/YzuiHover.java',
                  'render/MenuIcon.java', 'render/RoundedRect.java', 'render/YzuiMenuPanel.java', 'render/YzuiPalette.java',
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
        subprocess.run([str(binary/'java'), '-cp', str(temp), C+'.netmusic.MusicMenuChecks'], check=True)


if __name__ == '__main__':
    main()
