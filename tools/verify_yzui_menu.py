"""Shift+F 回归：执行实际 Java 菜单、卡片绘制、关闭权限和表单排版代码，不启动游戏。

Minecraft 绘制/网络依赖使用记录型替身；检查几何、状态和资源清单，不代替 GPU 视觉验收。
运行：python -B tools/verify_yzui_menu.py --java-home "C:/Program Files/Java/25"
"""

from pathlib import Path
import argparse
import os
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/client/java/top/csituka/youzaiworldcore/client"
P = "top.csituka.youzaiworldcore"
C = P + ".client"
STUBS = {}


def stub(name, body):
    package, _, short = name.rpartition(".")
    STUBS[name.replace(".", "/") + ".java"] = "package " + package + ";\n" + body


stub("org.jspecify.annotations.NonNull", """
@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE)
public @interface NonNull {}
""")


stub("org.jspecify.annotations.Nullable", """
@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE)
public @interface Nullable {}
""")

stub("org.joml.Vector2f", "public class Vector2f { public float x,y; }")

stub("net.minecraft.resources.Identifier", """
public record Identifier(String namespace, String path) {
    public static Identifier fromNamespaceAndPath(String n, String p) { return new Identifier(n,p); }
    public String getPath() { return path; }
}
""")
stub("net.minecraft.network.chat.Component", """
public record Component(String value) {
    public static Component empty() { return new Component(""); }
    public Component copy() { return this; }
    public Component withStyle(java.util.function.UnaryOperator<Style> style) { style.apply(Style.EMPTY); return this; }
    public Component append(Component other) { return append(other.getString()); }
    public static Component literal(String s) { return new Component(s); }
    public static Component translatable(String s, Object... args) { return new Component(s); }
    public String getString() { return value; }
    public Component append(String text) { return new Component(value+text); }
}
""")
stub("net.minecraft.client.resources.language.I18n", """
public class I18n { public static String get(String s, Object... args) { return s; } }
""")
stub("net.minecraft.client.input.KeyEvent", """
public record KeyEvent(int key, boolean hasShiftDown) {}
""")
stub("net.minecraft.client.input.CharacterEvent", """
public record CharacterEvent(int codepoint, int modifiers) {}
""")
stub("net.minecraft.client.input.MouseButtonEvent", """
public record MouseButtonEvent(double x, double y, int button) {}
""")
stub("com.mojang.blaze3d.platform.InputConstants", """
// 26.3 改用 SDL：键值为 SDL 扫描码，鼠标左/中/右键为 1/2/3；数值与原版 InputConstants 一致。
public class InputConstants {
    public static final int KEY_ESCAPE=41, KEY_RETURN=40, KEY_NUMPADENTER=88, KEY_SPACE=44, KEY_TAB=43, KEY_UP=82, KEY_DOWN=81,
        KEY_LEFT=80, KEY_RIGHT=79, KEY_BACKSPACE=42, KEY_DELETE=76, KEY_HOME=74, KEY_END=77, KEY_PAGEUP=75,
        KEY_PAGEDOWN=78, MOUSE_BUTTON_LEFT=1, MOUSE_BUTTON_MIDDLE=2, MOUSE_BUTTON_RIGHT=3,
        PRESS=1, RELEASE=0, REPEAT=-1;
}
""")
stub("net.minecraft.client.gui.Font", """
public class Font {
    public final int lineHeight = 9;
    public int width(String s) { return s.codePoints().map(c -> c > 127 ? 9 : 6).sum(); }
    public int width(net.minecraft.network.chat.Component s) { return width(s.getString()); }
}
""")
stub("net.minecraft.client.renderer.RenderPipelines", """
public class RenderPipelines { public static final Object GUI_TEXTURED = new Object(); }
""")
stub("net.minecraft.client.gui.narration.NarrationElementOutput", """
public interface NarrationElementOutput {}
""")
stub("net.minecraft.client.gui.components.Tooltip", """
public record Tooltip(net.minecraft.network.chat.Component message) {
    public static Tooltip create(net.minecraft.network.chat.Component c) { return new Tooltip(c); }
}
""")
stub("net.minecraft.client.gui.components.AbstractWidget", """
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.narration.NarrationElementOutput;
public class AbstractWidget {
    protected int x,y,width,height;
    protected boolean isHovered;
    public boolean active = true, visible = true, placed;
    private float alpha = 1;
    private boolean focused;
    private Component message;
    private Tooltip tooltip;
    public int nativeRenders, tooltipRenders;
    public AbstractWidget(int x,int y,int w,int h,Component c) { this.x=x;this.y=y;width=w;height=h;message=c; }
    // 26.2 AbstractWidget 字节码已核对：setSize(前两个参数)，再 setPosition(后两个参数)。
    public void setRectangle(int w,int h,int x,int y) { setSize(w,h);setPosition(x,y);placed=true; }
    public void setSize(int w,int h) { width=w;height=h; }
    public void setPosition(int x,int y) { this.x=x;this.y=y; }
    public void setX(int x) { this.x=x; }
    public void setY(int y) { this.y=y; }
    public int getX(){return x;} public int getY(){return y;}
    public int getWidth(){return width;} public int getHeight(){return height;}
    public int getRight(){return x+width;} public int getBottom(){return y+height;}
    public void setAlpha(float a){alpha=a;} public float getAlpha(){return alpha;}
    public void setFocused(boolean f){focused=f;} public boolean isFocused(){return focused;}
    public boolean isMouseOver(double a,double b){return a>=x&&a<x+width&&b>=y&&b<y+height;}
    public Component getMessage(){return message;}
    public void setMessage(Component value){message=value;}
    public void setTooltip(Tooltip t){tooltip=t;} public Tooltip getTooltip(){return tooltip;}
    public final void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick){
        if(!visible)return;
        nativeRenders++;isHovered=isMouseOver(mx,my);
        extractWidgetRenderState(g,mx,my,tick);
        if(tooltip!=null&&(isHovered||focused))tooltipRenders++;
    }
    protected void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float tick){}
    public void onClick(MouseButtonEvent e,boolean actual){}
    public boolean mouseClicked(MouseButtonEvent e,boolean actual){
        if(!active||!visible||!isMouseOver(e.x(),e.y()))return false;
        onClick(e,actual);return true;
    }
    public boolean keyPressed(KeyEvent e){return false;}
    public boolean mouseScrolled(double x,double y,double a,double b){return false;}
    public void playDownSound(Object o){}
    protected void updateWidgetNarration(NarrationElementOutput o){}
    protected void defaultButtonNarrationText(NarrationElementOutput o){}
}
""")
stub("net.minecraft.client.gui.screens.Screen", """
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
public class Screen {
    public int width=480,height=360;
    protected final Font font = new Font();
    protected final net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
    public final java.util.List<AbstractWidget> registered = new java.util.ArrayList<>();
    public Screen(Component c){}
    protected void init(){}
    protected void clearWidgets(){registered.clear();}
    private AbstractWidget focused;
    public void clearFocus(){setFocused(null);}
    public AbstractWidget getFocused(){return focused;}
    public void setFocused(AbstractWidget w){if(focused!=null)focused.setFocused(false);focused=w;if(w!=null)w.setFocused(true);}
    public void setDragging(boolean value){}
    protected <T extends AbstractWidget> T addWidget(T w){registered.add(w);return w;}
    public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float tick){}
    public void extractBackground(GuiGraphicsExtractor g,int x,int y,float tick){}
    public void onClose(){}
    public void tick(){}
    public void removed(){}
    public boolean shouldCloseOnEsc(){return true;}
    public boolean isPauseScreen(){return false;}
    public boolean keyPressed(KeyEvent e){return false;}
    public boolean charTyped(CharacterEvent e){return false;}
    public boolean mouseClicked(MouseButtonEvent e,boolean b){return false;}
    public boolean mouseScrolled(double x,double y,double a,double b){return false;}
}
""")
stub("net.minecraft.client.gui.screens.ChatScreen", """
public class ChatScreen extends Screen {
    public final String initial;
    public ChatScreen(String initial,boolean draft){super(net.minecraft.network.chat.Component.empty());this.initial=initial;}
}
""")
stub("net.minecraft.client.gui.components.EditBox", """
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.Component;
public class EditBox extends AbstractWidget {
    private String value="";
    private int limit=32;
    private boolean editable=true;
    private Consumer<String> responder=ignored -> {};
    public EditBox(){this(new Font(),0,0,1,1,Component.empty());}
    public EditBox(Font font,int x,int y,int w,int h,Component c){super(x,y,w,h,c);}
    public void setResponder(Consumer<String> responder){this.responder=responder;}
    public void setMaxLength(int length){limit=length;}
    public void setEditable(boolean value){editable=value;}
    public String getValue(){return value;}
    public void setValue(String input){value=input.substring(0,Math.min(input.length(),limit));responder.accept(value);}
    public boolean charTyped(CharacterEvent event){
        if(!editable || !isFocused() || value.length()>=limit)return false;
        setValue(value+Character.toString(event.codepoint()));
        return true;
    }
}
""")
stub("net.minecraft.client.gui.GuiGraphicsExtractor", """
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
public class GuiGraphicsExtractor {
    public record Box(String kind,double x,double y,double w,double h,String text) {}
    public record Blit(int x,int y,int w,int h,float u,float v,int tw,int th,int tint) {}
    public final List<Box> boxes=new ArrayList<>();
    public final List<Blit> blits=new ArrayList<>();
    public final List<String> trace=new ArrayList<>();
    public int scissors;
    private final Pose pose=new Pose();
    public Pose pose(){return pose;}
    public void enableScissor(int x,int y,int r,int b){scissors++;}
    public void disableScissor(){if(--scissors<0)throw new AssertionError("裁剪栈不平衡");}
    public void nextStratum(){}
    public void box(String kind,double x,double y,double w,double h,String text){
        boxes.add(new Box(kind,pose.tx+x*pose.sx,pose.ty+y*pose.sy,w*pose.sx,h*pose.sy,text));
    }
    public void fill(int x,int y,int r,int b,int color){box("fill",x,y,r-x,b-y,"");}
    public void text(Font f,String s,int x,int y,int c,boolean shadow){box("text",x,y,f.width(s),f.lineHeight,s);}
    public void text(Font f,Component s,int x,int y,int c,boolean shadow){text(f,s.getString(),x,y,c,shadow);}
    public void blit(Object p,Identifier id,int x,int y,float u,float v,int w,int h,int sw,int sh,int tw,int th,int tint){
        blit(p,id,x,y,u,v,w,h,tw,th,tint);
    }
    public void blit(Object p,Identifier id,int x,int y,float u,float v,int w,int h,int tw,int th,int tint){
        blits.add(new Blit(x,y,w,h,u,v,tw,th,tint));box("image",x,y,w,h,"");
    }
    public void blit(Object p,Identifier id,int x,int y,float u,float v,int w,int h,int tw,int th){
        blit(p,id,x,y,u,v,w,h,tw,th,-1);
    }
    public void text(Font f,net.minecraft.util.FormattedCharSequence icon,int x,int y,int c,boolean shadow){
        if (icon.style()==null) { text(f,icon.value(),x,y,c,shadow); return; }
        if (!"mdi".equals(icon.style().font()) || shadow) throw new AssertionError("图标字体或阴影错误");
        box("mdi",x,y,8,8,icon.value());
    }
    public static class Pose {
        double sx=1,sy=1,tx,ty,angle;
        public void rotate(float radians){angle+=radians;}
        public final Deque<double[]> stack=new ArrayDeque<>();
        public float m00(){return (float)sx;} public float m11(){return (float)sy;}
        public void identity(){sx=sy=1;tx=ty=0;}
        public org.joml.Vector2f transformPosition(float x,float y,org.joml.Vector2f out){out.x=(float)(x*sx+tx);out.y=(float)(y*sy+ty);return out;}
        public void pushMatrix(){stack.push(new double[]{sx,sy,tx,ty,angle});}
        public void popMatrix(){var a=stack.pop();sx=a[0];sy=a[1];tx=a[2];ty=a[3];angle=a[4];}
        public void translate(float x,float y){tx+=x*sx;ty+=y*sy;}
        public void scale(float x,float y){sx*=x;sy*=y;}
    }
}
""")
stub("net.minecraft.network.chat.Style", """
public record Style(Object font) {
    public static final Style EMPTY = new Style(null);
    public Style withFont(Object value) { return new Style(value); }
    public Style withColor(int rgb) { return this; }
    public Style withBold(boolean value) { return this; }
    public Style withItalic(boolean value) { return this; }
}
""")
stub("net.minecraft.util.FormattedCharSequence", """
public record FormattedCharSequence(String value, net.minecraft.network.chat.Style style) {
    public FormattedCharSequence(String text) { this(text, null); }
    public static FormattedCharSequence codepoint(int value, net.minecraft.network.chat.Style style) {
        return new FormattedCharSequence(Character.toString(value), style);
    }
}
""")
stub(C + ".render.YzuiTypography", 'public class YzuiTypography { public static final String MDI="mdi"; }')
stub("net.minecraft.stats.Stats", """
public class Stats {
    public static final Object PLAY_TIME=new Object();
    public static final Stats CUSTOM=new Stats();
    public Object get(Object x){return x;}
}
""")
stub("net.minecraft.client.player.LocalPlayer", """
import net.minecraft.network.chat.Component;
public class LocalPlayer {
    public final Connection connection=new Connection();
    public java.util.UUID getUUID(){return new java.util.UUID(1,2);}
    public Component getName(){return Component.literal("LongPlayerNameForLayoutCheck");}
    public void sendSystemMessage(Component c){}
    public Statistics getStats(){return new Statistics();}
    public static class Statistics {public int getValue(Object o){return 1000000;}}
    public static class Connection {public String command;public void sendCommand(String s){command=s;}}
}
""")
stub("net.minecraft.client.Options", "public class Options {}")
stub("net.minecraft.client.gui.screens.options.controls.KeyBindsScreen", """
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
public class KeyBindsScreen extends Screen {
    public final Screen parent;
    public final Options options;
    public KeyBindsScreen(Screen parent, Options options) {
        super(Component.translatable("controls.keybinds.title"));
        this.parent = parent;
        this.options = options;
    }
}
""")
stub("net.minecraft.client.Minecraft", """
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
public class Minecraft {
    private static final Minecraft INSTANCE=new Minecraft();
    public Object connection=new Object();
    public Object getConnection(){return connection;}
    public final Font font=new Font();
    public final Options options=new Options();
    public LocalPlayer player=new LocalPlayer();
    public Level level=new Level();
    public final Gui gui=new Gui();
    public static int imageWidth=512,imageHeight=256;
    public static Minecraft getInstance(){return INSTANCE;}
    public void setScreenAndShow(Screen s){gui.setScreen(s);}
    public Object getSoundManager(){return this;}
    public Textures getTextureManager(){return new Textures();}
    public static class Gui {public Screen screen;public final Hud hud=new Hud();public void setScreen(Screen s){screen=s;}}
    public static class Hud {public final Chat chat=new Chat();public Chat getChat(){return chat;}}
    public static class Chat {public int rescales;public void rescaleChat(){rescales++;}}
    public static class Level {public Level dimension(){return this;} public Identifier identifier(){return new Identifier("minecraft","overworld");}}
    public static class Textures {public Texture getTexture(Identifier id){return new Texture();}}
    public static class Texture {public Texture getTexture(){return this;} public int getWidth(int i){return imageWidth;} public int getHeight(int i){return imageHeight;}}
}
""")
stub("net.minecraft.client.gui.screens.ConfirmLinkScreen", """
public class ConfirmLinkScreen {public static void confirmLinkNow(Screen s,java.net.URI uri){}}
""")
stub("net.minecraft.client.gui.screens.inventory.InventoryScreen", """
public class InventoryScreen {
    public static void extractEntityInInventoryFollowsMouse(net.minecraft.client.gui.GuiGraphicsExtractor g,
            int x,int y,int r,int b,int size,float p,int mx,int my,net.minecraft.client.player.LocalPlayer player){
        g.box("model",x,y,r-x,b-y,"");
    }
}
""")
stub("net.fabricmc.loader.api.FabricLoader", """
public class FabricLoader {
    public static FabricLoader getInstance(){return new FabricLoader();}
    public java.util.Optional<Container> getModContainer(String id){return java.util.Optional.of(new Container());}
    public static class Container {public Metadata getMetadata(){return new Metadata();}}
    public static class Metadata {public Version getVersion(){return new Version();}}
    public static class Version {public String getFriendlyString(){return "test";}}
}
""")
stub("net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking", """
public class ClientPlayNetworking {public static Object last;public static boolean supported=true;public static boolean canSend(Object id){return supported;}public static void send(Object p){last=p;}}
""")
stub(P + ".YouzaiworldCore", """public class YouzaiworldCore {public static final String MOD_ID="youzaiworldcore";}""")
stub(P + ".util.DebugLogger", """public final class DebugLogger { public static final int LEVEL_OFF=0,LEVEL_BASIC=1,LEVEL_DETAILED=2,LEVEL_DEBUG=3; public static final DebugLogger SERVER=new DebugLogger(),CLIENT=new DebugLogger(); private boolean developer; private int level; public void configure(boolean d,int l){developer=d;level=l;} public boolean isDevModeEnabled(){return developer;} public int getLogLevel(){return level;} public static boolean isEnabled(int l){return false;} public static boolean isEnabled(){return false;} public static DebugLogger bootstrap(){return CLIENT;} public static DebugLogger forFile(java.nio.file.Path p){return SERVER;} public ModuleLogger module(String m){return new ModuleLogger();} public static void notice(String m,String s,Object...a){} public static void warn(String m,String s,Object...a){} public static void error(String m,String s,Object...a){} public static void exception(String m,String s,Object...a){} public static void exceptionSummary(String m,String s,Object...a){} public static void info(String m,String s,Object...a){} public static void stateChange(String m,String s,Object...a){} public static void debug(String m,String s,Object...a){} public static void branch(String m,String s,Object...a){} public static void debugStateChange(String m,String s,Object...a){} public static void trace(String m,String s,Object...a){} public static void entering(String m,String s,Object...a){} public static void exiting(String m,String s,Object...a){} public static void traceBranch(String m,String s,Object...a){} public static void traceStateChange(String m,String s,Object...a){} public static final class ModuleLogger { public void notice(String s,Object...a){} public void info(String s,Object...a){} public void debug(String s,Object...a){} public void trace(String s,Object...a){} public void warn(String s,Object...a){} public void error(String s,Object...a){} public boolean isInfoEnabled(){return false;} public boolean isDebugEnabled(){return false;} public boolean isTraceEnabled(){return false;} } }""")
stub(P + ".network.AttributeUpgradePayload", """public record AttributeUpgradePayload(String key, boolean downgrade, long requestId) { public AttributeUpgradePayload(String key, long requestId){this(key,false,requestId);} }""")
stub(P + ".network.AttributeUpgradeResultPayload", "public record AttributeUpgradeResultPayload(long requestId,boolean success) {}")
stub(C + ".screen.PermissionEditorScreen", """
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
public class PermissionEditorScreen extends Screen {
    public PermissionEditorScreen(Screen parent){super(Component.empty());}
}
""")
stub(P + ".dimensionalinventories.WorldPoolTeleportPayload", """public record WorldPoolTeleportPayload(String poolId) {}""")
stub(P + ".network.WorldPoolMenuRequestPayload", """
public record WorldPoolMenuRequestPayload(java.util.UUID requestId, String poolId) { public static final Object ID = new Object(); }
""")
stub(P + ".network.PlayerSettingsRequestPayload", """
public record PlayerSettingsRequestPayload(java.util.UUID requestId, Option option, boolean enabled) {
    public static final Object ID = new Object();
    public enum Option { QUERY, DOUBLE_DOORS, DAMAGE_NUMBERS }
}
""")
stub(P + ".network.PlayerSettingsStatePayload", """
public record PlayerSettingsStatePayload(java.util.UUID requestId, boolean doubleDoors, boolean damageNumbers) {}
""")
stub(P + ".network.AdminMenuRequestPayload", """
public record AdminMenuRequestPayload(java.util.UUID requestId, Action action) {
    public static final Object ID = new Object();
    public enum Action {
        STATUS, OPEN, MAIL_COMPOSE, MAIL_SENT, WORLD_POOLS, TELEPORT_ANCHORS, AFK_PLAYERS, LOGIN_COOLDOWN, EVENTS, BACKUPS, RELOAD, PERMISSIONS;
        public int bit(){return 1 << ordinal();}
    }
}
""")
stub(P + ".network.AdminMenuStatePayload", """
public record AdminMenuStatePayload(java.util.UUID requestId,int actions,int onlinePlayers,Result result,
        java.util.Optional<MailSentListPayload> sentMail) {
    public enum Result {SUCCESS,DENIED,FAILED}
}
""")
stub(P + ".event.ManagedEvent", """
public enum ManagedEvent {
    NATURALLY_CHARGED_CREEPERS, TRIAL_VAULT, LAOWU, DEATH_SOUND, JUKEBOX_LOOP,
    BABY_ZOMBIE_WEAK, WITHER_SKULL_DROP, TRIDENT_VOID_PROTECT, CROP_XP_DROP;
    public String id(){return name().toLowerCase(java.util.Locale.ROOT);}
    public int bit(){return 1 << ordinal();}
}
""")
stub(P + ".config.LaowuMemeConfig", "public class LaowuMemeConfig {public static final int MIN_COOLDOWN_SECONDS=60;}")
stub(P + ".network.AdminEventRequestPayload", """
import top.csituka.youzaiworldcore.event.ManagedEvent;
public record AdminEventRequestPayload(java.util.UUID requestId, Change change) {
    public static final Object ID=new Object();
    public sealed interface Change permits Query, Toggle, SetChance, SetCooldown {}
    public record Query() implements Change {}
    public record Toggle(ManagedEvent event, boolean enabled) implements Change {}
    public record SetChance(double chance) implements Change {}
    public record SetCooldown(int seconds) implements Change {}
}
""")
stub(P + ".network.AdminEventStatePayload", """
import top.csituka.youzaiworldcore.event.ManagedEvent;
public record AdminEventStatePayload(java.util.UUID requestId, Result result, int enabledEvents,
        double chance, int cooldownSeconds) {
    public enum Result {SUCCESS,DENIED,INVALID,FAILED}
    public boolean enabled(ManagedEvent event){return (enabledEvents & event.bit())!=0;}
}
""")
stub(P + ".network.MailSentListPayload", "public record MailSentListPayload(java.util.List<String> summaries){}")
stub(C + ".config.ChatStyleSettings", """
import top.csituka.youzaiworldcore.client.chat.ChatStyleMode;
public class ChatStyleSettings {
    private static ChatStyleMode mode=ChatStyleMode.GRADIENT;
    public static ChatStyleMode getMode(){return mode;}
    public static void setMode(ChatStyleMode value){mode=value;}
}
""")
stub(P + ".highlightitem.Configurator", """
public class Configurator {
    public static boolean TOGGLE=true;
    public enum NotificationContext { NONE }
    public void updateToggle(net.minecraft.client.player.LocalPlayer player, NotificationContext context){TOGGLE=!TOGGLE;}
}
""")
stub(P + ".highlightitem.HighlightItem", """
public class HighlightItem { public static final Configurator configurator=new Configurator(); }
""")
stub(P + ".network.WorldPoolMenuStatePayload", """
public record WorldPoolMenuStatePayload(java.util.UUID requestId, String currentPoolId, String currentName, java.util.List<Entry> entries) {
    public record Entry(String poolId, String name, String gameMode, boolean available) {}
}
""")
stub(P + ".network.WorldPoolTeleportResultPayload", """
public record WorldPoolTeleportResultPayload(java.util.UUID requestId, boolean success, net.minecraft.network.chat.Component message) {}
""")
stub("net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents", """
public class ClientPlayConnectionEvents {
    public static final ClientPlayConnectionEvents DISCONNECT=new ClientPlayConnectionEvents();
    public void register(java.util.function.BiConsumer<Object,Object> listener) {}
}
""")
# 完整音乐页与实际菜单的联合检查由 verify_netmusic_menu.py 执行。
stub(C + ".netmusic.MusicMenuElements", """
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import net.minecraft.client.gui.components.AbstractWidget;
public class MusicMenuElements implements top.csituka.youzaiworldcore.client.screen.element.MenuElementGroup {
    public String getTitleText(){return "音乐";}
    public String getSubtitleText(){return null;}
    public boolean isRoot(){return false;}
    public java.util.List<AbstractWidget> createButtons(MenuScreen s,int w,int h,float scale,float alpha){return java.util.List.of();}
}
""")
stub(C + ".screen.map.YzWorldMapScreen", """
public class YzWorldMapScreen extends net.minecraft.client.gui.screens.Screen {
    public final net.minecraft.client.gui.screens.Screen parent;
    public static YzWorldMapScreen withWaypoints(net.minecraft.client.gui.screens.Screen parent){return new YzWorldMapScreen(parent);}
    public YzWorldMapScreen(net.minecraft.client.gui.screens.Screen parent) { super(net.minecraft.network.chat.Component.empty()); this.parent=parent; }
}
""")
stub(C + ".MailClientState", """public class MailClientState {
    public static boolean canSend=true;
    public static int unreadCount=100;public static java.util.List<String> currentSentList;
}""")
stub(C + ".hud.AdventureLevelHudRenderer", """
public class AdventureLevelHudRenderer {
    public static long getLevel(){return Long.MAX_VALUE;}
    public static long getCurrentExp(){return Long.MAX_VALUE-1;}
    public static long getNeededExp(){return Long.MAX_VALUE;}
}
""")
stub(C + ".skill.ClientAttributeData", """
public class ClientAttributeData {
    public static long level=19,points=1;
    public static int maxHealth,healingAmplification,miningSpeed,movementSpeed,luck,jumpAmplitude,oxygenConsumption,satietyConsumption;
    public static long getPlayerLevel(){return level;}
    public static long getSkillPointsAvailable(){return points;}
    public static int get(String k){return switch(k){
        case "maxHealth"->maxHealth;case "healingAmplification"->healingAmplification;
        case "miningSpeed"->miningSpeed;case "movementSpeed"->movementSpeed;
        case "luck"->luck;case "jumpAmplitude"->jumpAmplitude;
        case "oxygenConsumption"->oxygenConsumption;case "satietyConsumption"->satietyConsumption;
        default->0;};}
}
""")
stub(C + ".animation.GuiAnimationController", """
public class GuiAnimationController {
    public static boolean enabled=true, exiting, background;
    private static float opacity=1;
    public record ContentState(float opacity) {}
    public static boolean isEnabled(){return enabled;}
    public static boolean isDisabled(){return !enabled;}
    public static boolean isExiting(Object o){return exiting;}
    public static boolean isBackgroundRendering(){return background;}
    public static ContentState pushContent(YzuiMotion.Frame f){var old=new ContentState(opacity);opacity*=f.opacity();return old;}
    public static void restoreContent(ContentState s){opacity=s.opacity();}
    public static float contentOpacity(){return opacity;}
    public static void setScreenImmediately(net.minecraft.client.Minecraft.Gui gui, net.minecraft.client.gui.screens.Screen screen){exiting=false;gui.setScreen(screen);}
}
""")
# 这里只记录按钮布局，涟漪的几何与裁剪由设置控件回归验证。
stub(C + ".render.YzuiRipple", """
public final class YzuiRipple {
    public interface Target { Object rippleKey(); }
    public static void draw(Object... args) {} public static void press(Object... args) {}
    public static void center(Object key) {}
    public static void button(net.minecraft.client.gui.GuiGraphicsExtractor g, Object key, int x, int y,
            int w, int h, float hover, boolean focus, boolean enabled, float alpha, YzuiTheme.ButtonStyle style) {
        YzuiTheme.button(g, x, y, w, h, hover, focus, enabled, alpha, style);
    }
}""")
stub(C + ".render.YzuiTheme", """
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.YzuiVisualStyle;
public class YzuiTheme {
    public enum ButtonStyle {TONAL,FILLED,TEXT,DANGER}
    public static YzuiVisualStyle style=YzuiVisualStyle.STANDARD;
    public static YzuiVisualStyle visualStyle(){return style;}
    public static boolean frosted(){return style==YzuiVisualStyle.FROSTED;}
    public static boolean light(){return colors==YzuiPalette.LIGHT;}
    public static int alpha(int c,float a){return (Math.round(Math.clamp(a,0f,1f)*255)<<24)|(c&0xffffff);}
    public static int multiplyAlpha(int c,float a){return alpha(c,(c>>>24)/255f*a);}
    public static int text(){return -1;} public static int textMuted(){return -1;}
    public static int primary(){return -1;} public static int success(){return -1;}
    public static int surfaceLow(){return palette().surfaceLow();}
    public static int pageAccent(){return primary();}
    public static int surfaceHigh(){return -1;} public static int outlineVariant(){return -1;}
    public static int error(){return -1;} public static int errorContainer(){return -1;}
    public static int legacyText(int c){return c;}
    public static int outline(){return -1;}
    public static int primaryContainer(){return -1;}
    public static YzuiPalette colors=YzuiPalette.LIGHT;
    public static YzuiPalette palette(){return colors;}
    public static net.minecraft.util.FormattedCharSequence readableText(net.minecraft.util.FormattedCharSequence line,int fg,int bg){return line;}
    public static void hudProgress(GuiGraphicsExtractor g,int x,int y,int w,int h,float value,int track,int fill){
        g.box("progress",x,y,value,h,Integer.toString(fill));
    }
    public static int mix(int from,int to,float t) {
        int result=0;
        for(int shift=0;shift<=24;shift+=8) {
            int a=(from>>>shift)&255,b=(to>>>shift)&255;
            result|=Math.round(a+(b-a)*t)<<shift;
        }
        return result;
    }
    public static void wrapped(GuiGraphicsExtractor g,Font f,Component c,int x,int y,int w,int rows,int color){label(g,f,c,x,y,w,color,false);}

    public static int buttonText(ButtonStyle s,boolean active){return -1;}
    public static void label(GuiGraphicsExtractor g,Font f,Component c,int x,int y,int w,int color,boolean centered){
        int used=Math.min(w,f.width(c));
        g.box("text",centered?x+(w-used)/2:x,y,used,f.lineHeight,c.getString());
    }
    public static void card(GuiGraphicsExtractor g,int x,int y,int w,int h,float a){g.box("card",x,y,w,h,"");}
    public static void button(GuiGraphicsExtractor g,int x,int y,int w,int h,float hover,boolean focus,boolean active,float a,ButtonStyle s){g.box("button",x,y,w,h,"");}
    public static void border(GuiGraphicsExtractor g,int x,int y,int w,int h,int r,int c){g.box("border",x,y,w,h,"");}
}
""")
stub(C + ".screen.widget.ConfirmationDialog", """
public class ConfirmationDialog {
    public final Runnable confirm;private boolean visible;
    public ConfirmationDialog(String t,String[] lines,String label,Runnable c){confirm=c;}
    public ConfirmationDialog(String t,String[] lines,Runnable c,Runnable cancel){confirm=c;}
    public ConfirmationDialog(String t,String[] lines,String yes,String no,Runnable c,Runnable cancel){confirm=c;}
    public void init(int w,int h){} public void show(){visible=true;} public void hide(){visible=false;}
    public boolean isVisible(){return visible;}
    public boolean isFullyVisible(){return visible;}
    public void tick(){}
    public void cancel(){hide();}
    public boolean charTyped(net.minecraft.client.input.CharacterEvent event){return visible;}
    public void render(net.minecraft.client.gui.GuiGraphicsExtractor g,int w,int h){}
    public void renderButtons(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float t){}
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e){return true;}
    public boolean mouseClicked(double x,double y){return true;}
    public boolean mouseScrolled(double x,double y,double a,double b){return true;}
}
""")
stub(C + ".screen.widget.CheckboxButton", """
public class CheckboxButton extends TransparentButton {
    private boolean checked;
    public CheckboxButton(int x,int y,int w,int h,net.minecraft.network.chat.Component c,boolean b,Runnable r){super(x,y,w,h,c,r);checked=b;}
    public CheckboxButton setWrapMessage(boolean wrap){return this;}
    public CheckboxButton setControlled(boolean controlled){return this;}
    public void setChecked(boolean value){checked=value;}
    public boolean isChecked(){return checked;}
}
""")
stub(C + ".screen.widget.DropdownButton", """
import net.minecraft.network.chat.Component;
public class DropdownButton extends TransparentButton {
    private boolean open;
    public DropdownButton(int x,int y,int w,int pw,int h,Component c,java.util.List<String> options,int selected,
            boolean open,java.util.function.IntConsumer choose,Runnable toggle){super(x,y,w,h,c,toggle);this.open=open;}
    public boolean isOpen(){return open;}
    public void closePopup(){open=false;}
    public void setCanvasSize(int w,int h){}
    public void renderPopup(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float t,int top,int bottom,double scroll){}
}
""")
stub(C + ".screen.YouzaiWorldCoreSettingsScreen", """
import net.minecraft.client.gui.screens.Screen;
public class YouzaiWorldCoreSettingsScreen extends Screen {
    public YouzaiWorldCoreSettingsScreen(Screen parent) {super(net.minecraft.network.chat.Component.literal(""));}
    public static Screen appearance(Screen parent) {return new YouzaiWorldCoreSettingsScreen(parent);}
}
""")
stub(C + ".screen.MailComposeScreen", """
public class MailComposeScreen extends net.minecraft.client.gui.screens.Screen {
    public final net.minecraft.client.gui.screens.Screen parent;
    public MailComposeScreen(boolean edit, java.util.UUID id, net.minecraft.client.gui.screens.Screen parent){
        super(net.minecraft.network.chat.Component.empty());this.parent=parent;
    }
}
""")
stub(C + ".screen.MailSentScreen", """
public class MailSentScreen extends net.minecraft.client.gui.screens.Screen {
    public final net.minecraft.client.gui.screens.Screen parent;
    public MailSentScreen(net.minecraft.client.gui.screens.Screen parent){super(net.minecraft.network.chat.Component.empty());this.parent=parent;}
}
""")


def receiver_body(payload):
    """原样运行实际接收器的主线程回调，避免在检查中重写导航条件。"""
    network = (CLIENT.parent / "network/ClientNetworking.java").read_text(encoding="utf-8")
    start = network.index("ClientPlayNetworking.registerGlobalReceiver(" + payload + ".ID")
    start = network.index("context.client().execute(() -> {", start)
    start = network.index("{", start)
    depth, end = 1, start + 1
    while depth:
        depth += (network[end] == "{") - (network[end] == "}")
        end += 1
    return network[start + 1:end - 1]


def method(source, name):
    """原样提取实际生产方法，避免在测试中重新实现排版公式。"""
    found = re.search(r"    (?:private|public) (?:static )?[\w<>]+ " + re.escape(name) + r"\([^)]*\)\s*\{", source)
    assert found, name
    start = source.index("{", found.start())
    depth = 1
    end = start + 1
    while depth:
        depth += (source[end] == "{") - (source[end] == "}")
        end += 1
    return source[found.start():end]


def secret_input_stubs(sources):
    """为账户和音乐回归提供原版密码格式化器及旁白签名。"""
    package = "net/minecraft/network/chat/"
    sources[package + "MutableComponent.java"] = """
package net.minecraft.network.chat;
public record MutableComponent(String value) {}
"""
    key = package + "Component.java"
    sources[key] = sources[key].replace("public Component copy()", "public MutableComponent copy()").replace(
        "public MutableComponent copy() { return this; }", "public MutableComponent copy() { return new MutableComponent(value); }").replace(
        "public MutableComponent copy(){return this;}", "public MutableComponent copy(){return new MutableComponent(value);}").replace(
        "public record Component(String value) {", """public record Component(String value) {
    public net.minecraft.util.FormattedCharSequence getVisualOrderText(){
        return new net.minecraft.util.FormattedCharSequence(value);
    }
""")
    key = "net/minecraft/client/gui/components/EditBox.java"
    sources[key] = sources[key].replace("public class EditBox extends AbstractWidget {", """public class EditBox extends AbstractWidget {
    public void addFormatter(java.util.function.BiFunction<String,Integer,net.minecraft.util.FormattedCharSequence> f){}
    protected net.minecraft.network.chat.MutableComponent createNarrationMessage(){return null;}
""")


def pet_stubs():
    # 使用真实的宠物模式规则与主线程回调，保留 26.3 的 Gui.screen() 访问限制。
    mc = "net/minecraft/client/Minecraft.java"
    STUBS[mc] = STUBS[mc].replace("public Screen screen;", "private Screen screen;public Screen screen(){return screen;}")
    edit = "net/minecraft/client/gui/components/EditBox.java"
    STUBS[edit] = STUBS[edit].replace("public void setResponder", "public void setHint(Component hint){} public void setResponder")
    stub(P + ".network.PetMenuRequestPayload", """public record PetMenuRequestPayload(long requestId,String action,String petId,String value) {
        public static final Object ID=new Object();
    }""")
    stub(P + ".pet.PetEntry", "public class PetEntry {public static final int MAX_DISPLAY_NAME_LENGTH=32;}")
    payload = (ROOT / "src/main/java/top/csituka/youzaiworldcore/network/PetMenuStatePayload.java").read_text()
    entry = payload[payload.index("public record Entry("):payload.index("public static final Type<")]
    stub(P + ".network.PetMenuStatePayload", """import java.util.List;
public record PetMenuStatePayload(long requestId,boolean success,net.minecraft.network.chat.Component message,List<Entry> pets) {
""" + entry + "}")
    stub(C + ".screen.PetMenuReceiverChecks", """public class PetMenuReceiverChecks {
    private record Context(net.minecraft.client.Minecraft client) {}
    public static void receive(top.csituka.youzaiworldcore.network.PetMenuStatePayload payload,Object connection) {
        var context=new Context(net.minecraft.client.Minecraft.getInstance());
""" + receiver_body("PetMenuStatePayload") + """
    }
}""")


def dialog_stubs(sources):
    font = "net/minecraft/client/gui/Font.java"
    sources[font] = sources[font].replace("public class Font {", """public class Font {
    public java.util.List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.Component text,int w) {
        return java.util.List.of(new net.minecraft.util.FormattedCharSequence(text.getString()));
    }""")


def form_sources():
    result = []
    for name in ("LoginScreen", "RegisterScreen", "RegistrationEmailScreen", "PasswordResetScreen", "AccountManagementScreen"):
        source = (CLIENT / "screen" / (name + ".java")).read_text(encoding="utf-8")
        arrange = method(source, "arrangeForm")
        fields = sorted(set(re.findall(r"(\w+)\.setRectangle\(", arrange) + re.findall(r"placeAction\((\w+),", arrange)))
        layout = re.search(r"dialog = YzuiDialog.fit\(width, height, .*?\);", source, re.S).group()
        body = """
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.AbstractWidget;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import net.minecraft.client.Minecraft;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
public class NAME extends AccountDialogScreen {
    public NAME(net.minecraft.client.gui.screens.Screen... parent){super(Component.literal(""));}
    public enum Mode {HOME,CHANGE_PASSWORD,CHANGE_EMAIL,DEACTIVATE}
    public Mode mode=Mode.HOME;
    public boolean processing, completed;
    private final net.minecraft.client.gui.screens.Screen previewParent = null;
    private final net.minecraft.client.gui.screens.Screen parent = null;
    private void switchMode(Mode next) { mode=next; }
CLOSING
FIELDS
METHOD
    public java.util.List<AbstractWidget> arrange(int w,int h,Mode next) {
        width=w;height=h;mode=next;LAYOUT
        var all=java.util.List.<AbstractWidget>of(FIELD_NAMES);
        for(var widget:all)widget.placed=false;
        arrangeForm();
        return all.stream().filter(widget->widget.placed).toList();
    }
}
"""
        body = body.replace("class NAME", "class " + name).replace("public NAME(", "public " + name + "(")
        body = body.replace("CLOSING", method(source, "shouldCloseOnEsc") + "\n" + method(source, "onClose") + ("\n" + method(source, "closeMenu") if name in ("LoginScreen", "RegisterScreen") else ""))
        body = body.replace("FIELD_NAMES", ",".join(fields))
        body = body.replace("FIELDS", "\n".join("    private final TransparentButton " + f +
                    '=new TransparentButton(0,0,1,1,Component.literal(""),null);' for f in fields))
        body = body.replace("METHOD", arrange).replace("LAYOUT", layout)
        stub(C + ".screen." + name, body)
        result.append(name)
    return result


HARNESS = r"""
import java.util.*;
import java.lang.reflect.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.client.animation.*;
import top.csituka.youzaiworldcore.client.MailClientState;
import top.csituka.youzaiworldcore.client.render.*;
import top.csituka.youzaiworldcore.client.screen.*;
import top.csituka.youzaiworldcore.client.screen.element.*;
import top.csituka.youzaiworldcore.client.screen.widget.*;
import top.csituka.youzaiworldcore.client.skill.ClientAttributeData;
import top.csituka.youzaiworldcore.client.title.TitleClientState;
import top.csituka.youzaiworldcore.title.TitleDefinition;
import top.csituka.youzaiworldcore.network.PetMenuRequestPayload;
import top.csituka.youzaiworldcore.network.PetMenuStatePayload;
import top.csituka.youzaiworldcore.network.PetMenuStatePayload.Entry;
import top.csituka.youzaiworldcore.network.TitleEquipPayload;
import top.csituka.youzaiworldcore.network.TitleStatePayload;
import top.csituka.youzaiworldcore.network.TitleStateRequestPayload;
import top.csituka.youzaiworldcore.event.ManagedEvent;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload;
import top.csituka.youzaiworldcore.network.AdminEventStatePayload;
import top.csituka.youzaiworldcore.network.PlayerSettingsRequestPayload;
import top.csituka.youzaiworldcore.network.PlayerSettingsStatePayload;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;
import top.csituka.youzaiworldcore.network.AdminMenuStatePayload;
import top.csituka.youzaiworldcore.network.AdminMenuStatePayload.Result;
import top.csituka.youzaiworldcore.network.MailSentListPayload;
import top.csituka.youzaiworldcore.highlightitem.Configurator;

public class MenuChecks {
    static int checks,viewports;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static boolean intersects(double x,double y,double w,double h,double a,double b,double c,double d){
        return Math.min(x+w,a+c)>Math.max(x,a)+0.01 && Math.min(y+h,b+d)>Math.max(y,b)+0.01;
    }
    static void widgets(List<AbstractWidget> buttons,int w,int top,int bottom){
        for(int i=0;i<buttons.size();i++){
            var b=buttons.get(i);
            check(b.getWidth()>0&&b.getHeight()>0,"控件尺寸必须为正");
            check(b.getX()>=12&&b.getRight()<=w-12&&b.getY()>=top&&b.getBottom()<=bottom,"控件越界 "+b.getClass()+" "+b.getX()+","+b.getY()+","+b.getWidth()+","+b.getHeight());
            for(int j=0;j<i;j++){
                var a=buttons.get(j);
                check(!intersects(b.getX(),b.getY(),b.getWidth(),b.getHeight(),a.getX(),a.getY(),a.getWidth(),a.getHeight()),"控件重叠");
            }
        }
    }
    static class Menu extends MenuScreen {
        Menu(MenuElementGroup group){super(group);}
        void setup(int w,int h){width=w;height=h;init();}
    }
    // 记录实际提交的轮廓，确认边角归属与键盘焦点，而非仅检查按钮的矩形范围。
    static class DashboardCanvas extends GuiGraphicsExtractor implements RoundedRect.Canvas {
        final List<YzuiListRow> shapes=new ArrayList<>();
        public void youzaiworldcore$shape(float cx,float cy,float w,float h,float tl,float tr,float bl,float br,
                float stroke,float angle,int color,RoundedRect.Texture texture){
            shapes.add(new YzuiListRow((int)tl,(int)tr,(int)bl,(int)br));
        }
    }
    static void toastCards(){
        class ToastCanvas extends DashboardCanvas {
            int textColor;
            @Override public void youzaiworldcore$shape(float cx,float cy,float w,float h,float tl,float tr,float bl,float br,
                    float stroke,float angle,int color,RoundedRect.Texture texture){
                check(tl==10&&tr==tl&&bl==tl&&br==tl&&stroke==0&&texture==null,"通知应为无描边的圆角填充");
                check(color==YzuiTheme.palette().surface()&&(color>>>24)==255,"通知底色应为不透明的主题表面");
                box("surface",cx-w/2,cy-h/2,w,h,"");
            }
            @Override public void text(net.minecraft.client.gui.Font font,net.minecraft.util.FormattedCharSequence line,
                    int x,int y,int color,boolean shadow){
                check(!shadow,"通知文字出现阴影");
                textColor=color;
            }
        }
        var font=new net.minecraft.client.gui.Font();
        var line=new net.minecraft.util.FormattedCharSequence("通知");
        for(var palette:new YzuiPalette[]{YzuiPalette.LIGHT,YzuiPalette.DARK}){
            YzuiTheme.colors=palette;
            for(int height:new int[]{30,32,48,64}){
                var g=new ToastCanvas();
                YzuiToast.card(g,152,7,160,height);
                check(g.boxes.equals(List.of(new GuiGraphicsExtractor.Box("surface",152,8,160,height-2,"")))&&g.blits.isEmpty(),
                        "通知存在多余色条、边框或错误间距");
                YzuiToast.text(g,font,line,12,7,0x80FFBB00);
                check(g.textColor==(0x80000000|(palette.primary()&0xFFFFFF)),"标题颜色或淡出透明度丢失");
                YzuiToast.text(g,font,line,12,17,0xFFFFFFFF);
                check(g.textColor==palette.text(),"正文未使用主题色");
                for(boolean decreasing:new boolean[]{true,false}){
                    YzuiToast.progress(g,160,height,.25f,decreasing);
                    check(g.boxes.getLast().equals(new GuiGraphicsExtractor.Box("progress",10,height-5,35,2,
                            Integer.toString(decreasing?palette.error():palette.primary()))),"教程进度条位置、颜色或进度不一致");
                }
            }
        }
    }
    static void dashboard(List<AbstractWidget> buttons){
        check(buttons.size()==11,"主菜单导航数量不匹配");
        var first=buttons.getFirst();var last=buttons.get(5);
        check(first.getX()==buttons.get(6).getX() && last.getRight()==buttons.getLast().getRight(),
                "三列网格与五列快捷栏没有对齐");
        for(int i=0;i<buttons.size();i++){
            var b=buttons.get(i);
            if(i!=0&&i!=3&&i!=6){
                var prev=buttons.get(i-1);
                check(b.getY()==prev.getY()&&b.getX()==prev.getRight()+YzuiListRow.GAP,"横向按钮接缝异常");
            }
            if(i>=3&&i<6){
                var above=buttons.get(i-3);
                check(b.getX()==above.getX()&&b.getY()==above.getBottom()+YzuiListRow.GAP,"六宫格纵向接缝异常");
            }
            var g=new DashboardCanvas();b.setFocused(true);b.extractRenderState(g,-1,-1,0);b.setFocused(false);
            check(g.shapes.size()==2&&g.shapes.get(0).equals(g.shapes.get(1)),"焦点和底色轮廓不一致");
            var shape=g.shapes.getFirst();
            int large=YzuiListRow.radius(true),small=YzuiListRow.radius(false);
            check(shape.topLeft()==(i==0||i==6?large:small)&&shape.topRight()==(i==2||i==10?large:small)
                    &&shape.bottomLeft()==(i==3||i==6?large:small)&&shape.bottomRight()==(i==5||i==10?large:small),
                    "只有按钮组的四个外角使用大圆角："+i);
        }
    }
    static void geometry(){
        titles(16,"t0","");
        int[][] physical={{320,180},{427,240},{480,360},{619,360},{620,360},{640,361},{854,480},{960,540},{1280,720},{1920,1080},{3840,2160},{900,1600}};
        for(int[] size:physical){
            var viewport=YzuiLayout.fit(size[0],size[1],480,360);
            int w=viewport.width(),h=viewport.height();
            MenuLayout layout=new MenuLayout(w,h);
            check(layout.titleX()>=layout.backX()+24+8,"返回与标题没有间距");
            check(layout.titleX()+layout.titleWidth()<=layout.closeX()-8,"标题侵入关闭按钮");
            for(MenuElementGroup group:List.of(new MainMenuElements(),new SwitchWorldMenuElements(),
                    new AboutMeMenuElements(),new AdventureLevelMenuElements(),new SettingsMenuElements(),new TitleMenuElements(),new PetMenuElements())){
                Menu menu=new Menu(group);menu.setup(w,h);
                List<AbstractWidget> buttons=group.createButtons(menu,w,h,1,1).stream().filter(b->b.visible).toList();
                widgets(buttons,w,MenuLayout.CONTENT_TOP,layout.contentBottom());
                if(group instanceof MainMenuElements){
                    dashboard(buttons);
                }
                if(group instanceof SwitchWorldMenuElements){
                    check(buttons.size()==8,"切换世界应有八个维度池入口");
                    for(var button:buttons)check(button.getWidth()==button.getHeight()*2,"世界按钮比例变形");
                }
                if(group instanceof AboutMeMenuElements){
                    check(buttons.size()==2,"我的账户应提供账户管理和装扮设置");
                    var account=buttons.get(0);
                    var cosmetics=buttons.get(1);
                    check(account.getY()==cosmetics.getY()&&account.getRight()<cosmetics.getX()
                            &&Math.abs(account.getWidth()-cosmetics.getWidth())<=1,"两个账户入口应等宽并排");
                }
                GuiGraphicsExtractor g=new GuiGraphicsExtractor();
                group.renderCustomContent(g,w,h,1,0,w/2,h/2);
                check(g.scissors==0&&g.pose().stack.isEmpty(),"页面裁剪/矩阵未恢复");
                for(var box:g.boxes){
                    check(!box.kind().equals("card") && !(box.kind().equals("fill") && box.h()>10),"子页重复绘制背景 "+box);
                    check(box.x()>=12&&box.x()+box.w()<=w-12&&box.y()>=MenuLayout.CONTENT_TOP&&box.y()+box.h()<=layout.contentBottom(),"内容越过保留区域 "+box);
                    if(!(group instanceof MainMenuElements)&&(box.kind().equals("text")||box.kind().equals("model"))){
                        for(var button:buttons)check(!intersects(box.x(),box.y(),box.w(),box.h(),button.getX(),button.getY(),button.getWidth(),button.getHeight()),"正文/模型遮挡控件 "+box);
                    }
                }
                var models=g.boxes.stream().filter(b->b.kind().equals("model")).toList();
                for(var model:models)for(var text:g.boxes)if(text.kind().equals("text"))
                    check(!intersects(model.x(),model.y(),model.w(),model.h(),text.x(),text.y(),text.w(),text.h()),"玩家模型与信息重叠");
                viewports++;
            }
        }
        ClientAttributeData.level=19;ClientAttributeData.points=1;
        ClientAttributeData.maxHealth=ClientAttributeData.healingAmplification=ClientAttributeData.miningSpeed=0;
        ClientAttributeData.movementSpeed=ClientAttributeData.luck=ClientAttributeData.jumpAmplitude=0;
        ClientAttributeData.oxygenConsumption=ClientAttributeData.satietyConsumption=0;
        var page=new AdventureLevelMenuElements();
        var buttons=page.createButtons(new Menu(page),480,360,1,1);
        check(buttons.size()==16&&buttons.stream().filter(b->b.active).count()==8
                &&!buttons.get(0).active&&buttons.get(1).active,"属性加点按钮初始状态错误");
        ClientAttributeData.maxHealth=20;page.updateButtons(buttons);
        check(!buttons.get(1).active&&buttons.get(0).active&&buttons.stream().filter(b->b.active).count()==8,"属性上限未禁用加点或未启用降点");
        ClientAttributeData.points=0;page.updateButtons(buttons);
        check(buttons.get(0).active&&buttons.stream().filter(b->b.active).count()==1,"无点数时应仅允许降点返还");
        ClientAttributeData.maxHealth=0;page.updateButtons(buttons);
        check(buttons.stream().noneMatch(b->b.active),"零属性无点数时仍有按钮可用");
    }
    static void forms() throws Exception {
        String[] names={"LoginScreen","RegisterScreen","RegistrationEmailScreen","PasswordResetScreen","AccountManagementScreen"};
        for(String name:names){
            Class<?> type=Class.forName("top.csituka.youzaiworldcore.client.screen."+name);
            var instance=type.getConstructor(net.minecraft.client.gui.screens.Screen[].class).newInstance((Object)new net.minecraft.client.gui.screens.Screen[0]);
            var screen=(net.minecraft.client.gui.screens.Screen)instance;
            var client=Minecraft.getInstance();client.gui.setScreen(screen);
            if(!name.equals("AccountManagementScreen")) {
                check(!screen.shouldCloseOnEsc(),"认证页面禁止 Esc 关闭");
                screen.onClose();
                check(client.gui.screen()==screen,"认证页面 onClose 不得绕过关闭限制");
            } else {
                for(String flag:new String[]{"processing","completed"}) {
                    Field field=type.getField(flag);field.setBoolean(instance,true);
                    check(!screen.shouldCloseOnEsc(),"账户操作期间禁止关闭");
                    screen.onClose();check(client.gui.screen()==screen,"账户操作期间 onClose 不得关闭");
                    field.setBoolean(instance,false);
                }
                screen.onClose();check(client.gui.screen()==null,"账户页面空闲时立即关闭");
            }
            Class<?> mode=Class.forName(type.getName()+"$Mode");
            Method arrange=type.getMethod("arrange",int.class,int.class,mode);
            for(int[] size:new int[][]{{480,360},{620,360},{854,480},{1920,1080}}){
                for(Object value:mode.getEnumConstants()){
                    if(!name.equals("AccountManagementScreen")&&!value.toString().equals("HOME"))continue;
                    @SuppressWarnings("unchecked") var buttons=(List<AbstractWidget>)arrange.invoke(instance,size[0],size[1],value);
                    check(!buttons.isEmpty(),"表单未定位控件");
                    var field=type.getSuperclass().getDeclaredField("dialog");field.setAccessible(true);
                    var dialog=(YzuiDialog)field.get(instance);
                    widgets(buttons,size[0],dialog.bodyY(),dialog.actionY()+YzuiDialog.ACTION_HEIGHT);
                    check(screen instanceof YzuiPopupScreen popup && popup.isPopup(),"表单未接入公共弹窗");
                    for(var b:buttons)check(b.getX()>=dialog.left()&&b.getRight()<=dialog.left()+dialog.innerWidth(),"表单越过弹窗");
                    check(buttons.stream().anyMatch(b->b.getX()==dialog.actionX(0)&&b.getY()==dialog.actionY()
                        &&b.getWidth()==dialog.actionWidth()&&b.getHeight()==YzuiDialog.ACTION_HEIGHT),"缺少弹窗右下角操作");
                    for(var b:buttons)check(b.getHeight()>=20&&b.getHeight()<=32&&b.getWidth()>=48,"setRectangle 宽高和坐标再次交换");
                }
            }
        }
    }
    static Set<String> pixels(GuiGraphicsExtractor g,boolean texture){
        Set<String> result=new HashSet<>();
        if(texture){
            for(var b:g.blits)for(int y=b.y();y<b.y()+b.h();y++)for(int x=b.x();x<b.x()+b.w();x++)
                check(result.add(x+","+y),"图片圆角重复混合");
        }else{
            for(var b:g.boxes)if(b.kind().equals("fill"))for(int y=(int)b.y();y<b.y()+b.h();y++)for(int x=(int)b.x();x<b.x()+b.w();x++)
                check(result.add(x+","+y),"基准圆角重复混合");
        }
        return result;
    }
    static void images(){
        var id=Identifier.fromNamespaceAndPath("youzaiworldcore","textures/gui/mail.png");
        for(int h:new int[]{28,48,56,76})for(int[] image:new int[][]{{512,256},{512,512},{512,1024},{1024,512}}){
            int w=h*2,r=Math.min(12,h/4);
            var base=new GuiGraphicsExtractor();var tex=new GuiGraphicsExtractor();
            RoundedRect.fill(base,7,9,w,h,r,-1);
            RoundedRect.texture(tex,id,7,9,w,h,r,image[0],image[1],0x80ffffff);
            check(pixels(base,false).equals(pixels(tex,true)),"圆角图片边界与状态层不一致");
            for(var b:tex.blits){
                check(b.u()>=0&&b.v()>=0&&b.u()+b.w()<=b.tw()&&b.v()+b.h()<=b.th(),"图片 UV 越界");
                check(b.tint()==0x80ffffff,"条带丢失透明度");
                check(Math.abs(b.tw()/(double)b.th()-image[0]/(double)image[1])<0.02,"旧图被非等比拉伸");
            }
            if(image[0]==2*image[1])for(var b:tex.blits)check(b.tw()==w&&b.th()==h,"2:1 图片不应额外裁切");
        }
        int[] presses={0};var tile=new TextureTileButton(12,12,112,56,id,()->presses[0]++);
        tile.setExternalAlpha(0.4f);
        var g=new GuiGraphicsExtractor();
        tile.extractRenderState(g,16,16,0);
        check(g.boxes.stream().noneMatch(b->b.kind().equals("text")),"图片按钮仍绘制文字");
        check(tile.getTooltip()!=null&&tile.tooltipRenders==1,"名称提示没有走原版入口");
        check(g.blits.stream().allMatch(b->(b.tint()>>>24)==102),"图片未继承外部透明度");
        tile.setFocused(true);tile.keyPressed(new KeyEvent(40,false));
        tile.mouseClicked(new MouseButtonEvent(16,16,1),true);
        check(presses[0]==2,"图片按钮的鼠标/键盘激活丢失");
        tile.active=false;tile.keyPressed(new KeyEvent(40,false));
        tile.mouseClicked(new MouseButtonEvent(16,16,1),true);
        check(presses[0]==2,"禁用图片按钮仍能触发");
    }
    static class TrackingPage implements MenuElementGroup {
        final String name; final boolean root; int builds,presses; float opacity; boolean fail;
        TrackingPage(String name,boolean root){this.name=name;this.root=root;}
        public String getTitleText(){return name;} public String getSubtitleText(){return null;}
        public boolean isRoot(){return root;}
        public List<AbstractWidget> createButtons(MenuScreen s,int w,int h,float scale,float a){
            builds++;return List.of(new TextureTileButton(80,100,112,56,
                    Identifier.fromNamespaceAndPath("youzaiworldcore","textures/gui/mail.png"),()->presses++));
        }
        public void renderCustomContent(GuiGraphicsExtractor g,int w,int h,float a,float x,int mx,int my){
            opacity=GuiAnimationController.contentOpacity();g.trace.add(name);if(fail)throw new IllegalStateException("expected");
        }
    }
    static void time(Menu s,long elapsed) throws Exception {
        Field f=MenuScreen.class.getDeclaredField("transitionStartTime");f.setAccessible(true);f.setLong(s,System.currentTimeMillis()-elapsed);
    }
    static void lifecycle() throws Exception {
        var root=new TrackingPage("root",true);var child=new TrackingPage("child",false);
        var menu=new Menu(root);menu.setup(480,360);
        var original=menu.registered.get(0);
        for(int i=0;i<5;i++)menu.extractRenderState(new GuiGraphicsExtractor(),90,110,0);
        check(root.builds==1&&menu.registered.get(0)==original,"每帧重建按钮");
        check(original.nativeRenders==5&&original.tooltipRenders==5,"原版提示/渲染入口被绕过");
        menu.switchTo(child);
        menu.mouseClicked(new MouseButtonEvent(90,110,1),true);
        check(root.presses==0,"过渡期间可以点击旧页面");
        time(menu,100);var mid=new GuiGraphicsExtractor();menu.extractRenderState(mid,90,110,0);
        check(mid.trace.equals(List.of("child")),"过渡期间两页内容重叠");
        check(child.opacity>0&&child.opacity<1,"模型/自定义内容未继承页面淡入");
        check(GuiAnimationController.contentOpacity()==1&&mid.scissors==0&&mid.pose().stack.isEmpty(),"页面状态未恢复");
        time(menu,1000);menu.extractRenderState(new GuiGraphicsExtractor(),90,110,0);
        menu.goBack();time(menu,1000);menu.extractRenderState(new GuiGraphicsExtractor(),90,110,0);
        check(root.builds==1&&menu.registered.get(0)==original,"返回页面丢失控件状态");
        Field cache=MenuScreen.class.getDeclaredField("pageButtons");cache.setAccessible(true);
        check(((Map<?,?>)cache.get(menu)).size()==1,"返回后保留了无用子页面");
        menu.setup(854,480);
        check(root.builds==2&&menu.registered.get(0)!=original,"调整窗口后未重新排版");
        root.fail=true;var failed=new GuiGraphicsExtractor();
        try{menu.extractRenderState(failed,0,0,0);throw new AssertionError("测试异常未抛出");}catch(IllegalStateException expected){}
        check(failed.scissors==0&&failed.pose().stack.isEmpty()&&GuiAnimationController.contentOpacity()==1,"渲染异常未恢复状态");
        root.fail=false;GuiAnimationController.enabled=false;
        menu.switchTo(child);var instant=new GuiGraphicsExtractor();menu.extractRenderState(instant,90,110,0);
        check(instant.trace.equals(List.of("child")),"关闭动效后切换未立即完成");
        GuiAnimationController.enabled=true;
    }
    static void mailActions() throws Exception {
        var client=Minecraft.getInstance();var menu=new Menu(new MainMenuElements());
        menu.setup(480,360);client.gui.setScreen(menu);
        var entry=menu.registered.get(1);
        var click=new MouseButtonEvent(entry.getX()+2,entry.getY()+2,1);
        menu.mouseClicked(click,true);
        time(menu,120);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(client.gui.screen()==menu && MailInbox.requests==0,"邮件预览切屏或提前请求");
        menu.onClose();check(menu.registered.get(1)==entry && entry.isFocused(),"取消前进丢失邮件入口");
        menu.mouseClicked(click,true);time(menu,1000);
        var canvas=new GuiGraphicsExtractor();menu.extractRenderState(canvas,0,0,0);
        check(client.gui.screen()==menu && MailInbox.requests==1 && MailToast.renders==1,"未在原菜单打开收件箱");
        check(canvas.boxes.stream().noneMatch(b->b.kind().equals("fill") || b.kind().equals("card")),"收件箱仍有背景底板");
        check(menu.registered.size()==4,"收件箱应复用菜单返回与关闭控件");
        menu.mouseClicked(new MouseButtonEvent(60,150,3),true);
        check(MailInbox.button==3 && menu.mouseScrolled(60,150,0,-1),"收件箱未收到右键或滚轮");
        menu.mouseClicked(new MouseButtonEvent(60,150,1),true);
        menu.keyPressed(new KeyEvent(41,false));
        check(MailInbox.returns==1 && menu.registered.size()==4,"首次 Esc 没有停留在收件列表");
        menu.setup(854,480);check(MailInbox.requests==1,"重排重复请求收件箱");
        MailClientState.canSend=false;menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(!menu.registered.get(0).visible && !menu.registered.get(1).active,"未授权仍可发布或查看已发送");
        MailClientState.canSend=true;var sent=menu.registered.get(1);
        menu.mouseClicked(new MouseButtonEvent(sent.getX()+2,sent.getY()+2,1),true);
        check(MailNavigationRequests.origin==menu,"已发送列表未保留菜单作为父页面");
        menu.onClose();check(MailNavigationRequests.origin==null,"离开收件箱时未及时取消等待");
        time(menu,1000);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(client.gui.screen()==menu && menu.registered.get(1).isFocused(),"返回首页未恢复邮件焦点");
        GuiAnimationController.enabled=false;menu.keyPressed(new KeyEvent(40,false));
        check(MailInbox.requests==2,"键盘再次打开未刷新收件箱");
        var close=menu.registered.getLast();menu.mouseClicked(new MouseButtonEvent(close.getX()+2,close.getY()+2,1),true);
        check(client.gui.screen()==null,"邮件页关闭按钮没有直接返回游戏");
        GuiAnimationController.enabled=true;
    }
    static AbstractWidget petButton(Menu menu, String key) {
        return menu.registered.stream().filter(b->b.visible&&b.getMessage().getString()
                .equals("screen.youzaiworldcore.pets."+key)).findFirst().orElseThrow();
    }
    static void pressPet(Menu menu, AbstractWidget button) {
        menu.mouseClicked(new MouseButtonEvent(button.getX()+4,button.getY()+4,1),true);
    }
    static EditBox petName(Menu menu) {
        return (EditBox)menu.registered.stream().filter(EditBox.class::isInstance).findFirst().orElseThrow();
    }
    static void petReply(PetMenuRequestPayload request,List<Entry> entries) {
        PetMenuReceiverChecks.receive(new PetMenuStatePayload(request.requestId(),true,Component.empty(),entries),
                Minecraft.getInstance().getConnection());
    }
    static void petActions() throws Exception {
        var client=Minecraft.getInstance();var menu=new Menu(new MainMenuElements());
        client.gui.setScreen(menu);menu.setup(480,360);
        var entry=menu.registered.get(6);
        ClientPlayNetworking.last=null;
        pressPet(menu,entry);time(menu,120);renderMenu(menu);
        check(client.gui.screen()==menu && ClientPlayNetworking.last==null,"宠物预览提前发包或离开菜单");
        menu.onClose();check(menu.registered.get(6)==entry && entry.isFocused(),"取消宠物页前进丢失焦点");
        pressPet(menu,entry);time(menu,1000);renderMenu(menu);
        var request=(PetMenuRequestPayload)ClientPlayNetworking.last;
        check(request.action().equals("list")&&client.gui.screen()==menu&&!petButton(menu,"refresh").active,
                "宠物入口没有留在原菜单等待列表");
        menu.setup(320,240);renderMenu(menu);
        check(ClientPlayNetworking.last==request,"重排重复请求宠物列表");
        var wolf=new Entry("DOG1","Wolf","guard");
        var cat=new Entry("PET1","Cat","entity.minecraft.cat");
        var horse=new Entry("PET2","Horse","entity.minecraft.horse|stationary");
        var pets=List.of(wolf,cat,horse);
        var reply=new PetMenuStatePayload(request.requestId(),true,Component.empty(),pets);
        client.gui.setScreen(null);PetMenuReceiverChecks.receive(reply,client.getConnection());
        check(!petName(menu).visible && client.gui.screen()==null,"离开宠物页后回包仍更新页面或强制切页");
        client.gui.setScreen(menu);
        PetMenuReceiverChecks.receive(reply,new Object());
        PetMenuReceiverChecks.receive(new PetMenuStatePayload(request.requestId()+1,true,Component.empty(),pets),client.getConnection());
        check(!petName(menu).visible && !petButton(menu,"refresh").active,"旧连接或不同请求更新宠物页面");
        petReply(request,pets);renderMenu(menu);
        var row=menu.registered.getFirst();
        check(row.visible && petButton(menu,"refresh").active && !petName(menu).active,"列表回包未恢复刷新或默认启用改名");
        int x=row.getX()+8,y=row.getY()+4;
        menu.mouseClicked(new MouseButtonEvent(x,row.getBottom(),1),true);
        menu.mouseClicked(new MouseButtonEvent(x,row.getY()+65,1),true);
        menu.mouseClicked(new MouseButtonEvent(x,y,3),true);
        check(!petName(menu).active,"点击行间空隙、底部留白或右键选中了宠物");
        row.setFocused(true);menu.keyPressed(new KeyEvent(40,false));
        check(petName(menu).getValue().equals("Wolf")&&!petButton(menu,"guard").active
                &&petButton(menu,"attack").active&&petButton(menu,"hunting").active
                &&petButton(menu,"companionship").active,"键盘选中或战斗模式异常");
        widgets(menu.registered.stream().filter(b->b.visible&&b.getY()>=MenuLayout.CONTENT_TOP).toList(),320,
                MenuLayout.CONTENT_TOP,new MenuLayout(320,240).contentBottom());
        pressPet(menu,petButton(menu,"attack"));
        var attack=(PetMenuRequestPayload)ClientPlayNetworking.last;
        check(attack.action().equals("mode")&&attack.petId().equals("DOG1")&&attack.value().equals("attack"),"切换模式参数异常");
        pressPet(menu,petButton(menu,"refresh"));check(ClientPlayNetworking.last==attack,"等待时允许重复提交");
        petReply(attack,pets);
        GuiAnimationController.enabled=false;
        check(!menu.mouseScrolled(0,0,0,-1)&&menu.mouseScrolled(x,y,0,-1),"滚轮命中范围异常");
        renderMenu(menu);pressPet(menu,row);
        check(petName(menu).getValue().equals("Cat")&&menu.registered.stream().noneMatch(b->b.visible
                &&b.getMessage().getString().endsWith(".companionship")),"滚动后的猫有多余模式或选错行");
        pressPet(menu,petButton(menu,"refresh"));
        petReply((PetMenuRequestPayload)ClientPlayNetworking.last,List.of(wolf,new Entry("PET1","Updated cat",cat.mode()),horse));
        check(petName(menu).getValue().equals("Updated cat"),"刷新未同步新名称");
        pressPet(menu,petName(menu));petName(menu).setValue("草稿");
        menu.setup(854,480);renderMenu(menu);menu.charTyped(new CharacterEvent('名',0));
        check(petName(menu).isFocused()&&petName(menu).getValue().equals("草稿名"),"重排丢失改名焦点或输入");
        pressPet(menu,petButton(menu,"refresh"));petReply((PetMenuRequestPayload)ClientPlayNetworking.last,pets);
        check(petName(menu).getValue().equals("草稿名"),"刷新覆盖了手动输入的名字");
        pressPet(menu,petButton(menu,"rename"));
        var rename=(PetMenuRequestPayload)ClientPlayNetworking.last;
        check(rename.petId().equals("PET1")&&rename.action().equals("rename")&&rename.value().equals("草稿名"),"改名请求异常");
        petReply(rename,List.of(wolf,new Entry("PET1","新名称",cat.mode()),horse));
        check(petName(menu).getValue().equals("新名称"),"改名完成后未以服务器名称为准");
        pressPet(menu,menu.registered.get(2));
        check(petName(menu).getValue().equals("Horse")&&!petButton(menu,"stationary").active
                &&petButton(menu,"companionship").active,"坐骑模式错误");
        pressPet(menu,petButton(menu,"highlight"));
        var highlight=(PetMenuRequestPayload)ClientPlayNetworking.last;
        check(highlight.petId().equals("PET2")&&highlight.action().equals("highlight"),"高亮目标错误");
        var current=MenuScreen.class.getDeclaredField("currentGroup");current.setAccessible(true);
        var page=(PetMenuElements)current.get(menu);
        var sentAt=PetMenuElements.class.getDeclaredField("sentAt");sentAt.setAccessible(true);
        sentAt.setLong(page,System.nanoTime()-16_000_000_000L);petReply(highlight,List.of());menu.tick();
        check(page.getSubtitleText().endsWith(".timeout")&&petButton(menu,"refresh").active,"超时响应更新列表或未解除等待");
        pressPet(menu,petButton(menu,"refresh"));var late=(PetMenuRequestPayload)ClientPlayNetworking.last;
        GuiAnimationController.enabled=true;menu.keyPressed(new KeyEvent(41,false));petReply(late,List.of());
        check(petName(menu).visible,"返回途中仍在接收宠物响应");
        time(menu,1000);renderMenu(menu);
        check(client.gui.screen()==menu && menu.registered.get(6).isFocused(),"Esc 未返回首页宠物入口");
        GuiAnimationController.enabled=false;menu.keyPressed(new KeyEvent(40,false));
        var fresh=(PetMenuRequestPayload)ClientPlayNetworking.last;petReply(late,pets);
        check(fresh!=late&&!petName(menu).visible,"重新进入后旧回包覆盖了新页面");
        petReply(fresh,List.of());
        check(!petName(menu).visible&&petButton(menu,"refresh").active,"空列表不能再次刷新");
        pressPet(menu,petButton(menu,"refresh"));var waiting=(PetMenuRequestPayload)ClientPlayNetworking.last;
        Object old=client.connection;client.connection=new Object();
        PetMenuReceiverChecks.receive(new PetMenuStatePayload(waiting.requestId(),true,Component.empty(),pets),old);
        menu.tick();check(!petName(menu).visible&&petButton(menu,"refresh").active,"换服后收到旧列表或仍在等待");
        client.connection=old;
        pressPet(menu,menu.registered.get(menu.registered.size()-2));
        check(menu.registered.get(6).isFocused(),"返回按钮未还原宠物入口");
        menu.keyPressed(new KeyEvent(40,false));pressPet(menu,menu.registered.getLast());
        check(client.gui.screen()==null,"宠物子页关闭按钮未直接回到游戏");
        GuiAnimationController.enabled=true;
    }
    static void titles(int count,String selected,String message){
        var definitions=new ArrayList<TitleDefinition>();
        for(int i=count-1;i>=0;i--)
            definitions.add(new TitleDefinition("t"+i,"","",0xffaa00,false,false,i));
        var equipped=new TitleStatePayload.EquippedPlayer(Minecraft.getInstance().player.getUUID(),selected);
        TitleClientState.apply(new TitleStatePayload(definitions,definitions.stream().map(TitleDefinition::id).toList(),
                selected,List.of(equipped),message));
    }
    static void titleActions() throws Exception {
        var client=Minecraft.getInstance();var menu=new Menu(new MainMenuElements());
        menu.setup(480,360);client.gui.setScreen(menu);
        client.gui.notices.clear();int submitted=client.gui.submissions;
        titles(16,"t0","");int revision=TitleClientState.revision();
        check(client.gui.submissions==submitted,"称号静默同步弹出了通知");
        var entry=menu.registered.get(5);
        var click=new MouseButtonEvent(entry.getX()+2,entry.getY()+2,1);
        menu.mouseClicked(click,true);time(menu,120);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(client.gui.screen()==menu && TitleClientState.revision()==revision,"称号预览切屏或提前请求");
        menu.onClose();check(entry.isFocused(),"取消前进丢失称号入口焦点");
        menu.mouseClicked(click,true);time(menu,1000);
        var g=new GuiGraphicsExtractor();menu.extractRenderState(g,0,0,0);
        check(client.gui.screen()==menu && ClientPlayNetworking.last instanceof TitleStateRequestPayload
                && TitleClientState.revision()==revision+1,"称号子页应在原菜单中请求一次");
        check(g.boxes.stream().noneMatch(b->b.kind().equals("card")||b.kind().equals("fill"))
                && g.boxes.stream().filter(b->b.text().endsWith("title_management.title")).count()==1,"称号页额外绘制背景或标题");
        var row=menu.registered.get(1);var refresh=menu.registered.getFirst();
        check(!refresh.active&&!row.active,"加载时称号控件仍可操作");
        titles(16,"t0","");menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        var next=menu.registered.stream().filter(b->b.getMessage().getString().endsWith("next_page")).findFirst().orElseThrow();
        var none=menu.registered.stream().filter(b->b.getMessage().getString().endsWith("title_management.none")).findFirst().orElseThrow();
        int slots=menu.registered.indexOf(none)-1;
        check(row.active&&row.getMessage().getString().equals("{t0}")&&next.active,"称号快照未排序或未开启翻页");
        next.onClick(null,true);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(row==menu.registered.get(1)&&row.getTooltip().message().getString().equals("{t"+slots+"}"),"翻页未复用控件或提示过期");
        var choose=new MouseButtonEvent(row.getX()+2,row.getY()+2,1);
        menu.mouseClicked(choose,true);revision=TitleClientState.revision();menu.mouseClicked(choose,true);
        check(new TitleEquipPayload("t"+slots).equals(ClientPlayNetworking.last)&&TitleClientState.revision()==revision,
                "翻页后佩戴错误称号或重复提交");
        titles(16,"t"+slots,"佩戴成功");g=new GuiGraphicsExtractor();menu.extractRenderState(g,0,0,0);
        check(g.boxes.stream().noneMatch(b->b.text().equals("佩戴成功"))&&none.active
                && client.gui.notices.containsValue("screen.youzaiworldcore.title_management.title/佩戴成功"),"佩戴结果未交给原版通知");
        titles(16,"t"+slots,"Api 服务端不可用");g=new GuiGraphicsExtractor();menu.extractRenderState(g,0,0,0);
        check(client.gui.notices.size()==1&&client.gui.notices.values().iterator().next().endsWith("Api 服务端不可用")
                &&client.gui.submissions==submitted+2&&g.boxes.stream().noneMatch(b->b.text().contains("Api 服务端不可用")),
                "称号失败未更新已有通知或在页面重复绘制");
        var mark=Character.toString(MdiFont.codepoint("check"));
        check(g.boxes.stream().anyMatch(b->b.text().equals(mark)&&b.y()>=row.getY()&&b.y()<row.getBottom()),
                "新佩戴的称号缺少勾选标记");
        none.onClick(null,true);check(new TitleEquipPayload("").equals(ClientPlayNetworking.last),"卸下称号请求错误");
        titles(0,"","");g=new GuiGraphicsExtractor();menu.extractRenderState(g,0,0,0);
        check(!next.visible&&!row.visible&&!row.isFocused()&&none.getWidth()==row.getWidth()
                &&g.boxes.stream().anyMatch(b->b.text().endsWith("title_management.empty")),"列表清空后仍有旧控件");
        titles(slots+1,"","");menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        var forward=new MouseButtonEvent(next.getX()+2,next.getY()+2,1);
        menu.mouseClicked(forward,true);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(!next.active&&!next.isFocused()&&row.visible&&!menu.registered.get(2).visible,"末页键盘焦点或行数错误");
        var previous=menu.registered.stream().filter(b->b.getMessage().getString().endsWith("previous_page")).findFirst().orElseThrow();
        menu.mouseClicked(new MouseButtonEvent(previous.getX()+2,previous.getY()+2,1),true);
        menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(!previous.active&&next.active&&row.getMessage().getString().equals("{t0}"),"未返回称号列表首页");
        menu.mouseClicked(forward,true);titles(1,"","");menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(!next.isFocused()&&!next.visible&&!previous.visible&&row.getMessage().getString().equals("{t0}"),
                "称号数量减少后未修正页码或隐藏的翻页按钮仍有焦点");
        refresh.onClick(null,true);revision=TitleClientState.revision();
        menu.setup(854,480);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(ClientPlayNetworking.last instanceof TitleStateRequestPayload&&TitleClientState.revision()==revision,"重排重复刷新称号");
        menu.keyPressed(new KeyEvent(41,false));time(menu,1000);menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
        check(client.gui.screen()==menu&&menu.registered.get(5).isFocused(),"称号返回未恢复首页焦点");
        GuiAnimationController.enabled=false;menu.keyPressed(new KeyEvent(40,false));
        check(TitleClientState.revision()==revision+1,"关闭动效后称号没有立即打开");
        var close=menu.registered.getLast();menu.mouseClicked(new MouseButtonEvent(close.getX()+2,close.getY()+2,1),true);
        check(client.gui.screen()==null,"称号子页关闭按钮未直接回到游戏");
        GuiAnimationController.enabled=true;
    }
    static void worldActions() throws Exception {
        var client=Minecraft.getInstance();
        var page=new SwitchWorldMenuElements();var menu=new Menu(page);menu.setup(480,360);client.gui.setScreen(menu);
        var request=(top.csituka.youzaiworldcore.network.WorldPoolMenuRequestPayload)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last;
        check(request.poolId().isEmpty(),"打开世界页只能请求目录");
        String[] pools={"survival_world_pool","youzai_world_pool","main_city_pool","gameplay_pool","creation_pool","building_pool","tutorial_world_pool","commands_pool"};
        var entries=new ArrayList<top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload.Entry>();
        for(String pool:pools)entries.add(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload.Entry(pool,"Test world","survival",true));
        page.applyState(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload(request.requestId(),"","",entries));
        var buttons=page.createButtons(menu,480,360,1,1);
        Field dialogField=MenuScreen.class.getDeclaredField("currentDialog");dialogField.setAccessible(true);
        for(int i=0;i<pools.length;i++){
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last=null;
            page.updateButtons(buttons);
            var b=buttons.get(i);b.mouseClicked(new MouseButtonEvent(b.getX()+1,b.getY()+1,1),true);
            check(net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last==null,"确认之前发起传送");
            var dialog=(ConfirmationDialog)dialogField.get(menu);check(dialog.isVisible(),"传送确认未打开");dialog.confirm.run();
            var sent=(top.csituka.youzaiworldcore.network.WorldPoolMenuRequestPayload)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last;
            check(sent.poolId().equals(pools[i]),"世界入口的维度池映射改变");
            page.applyResult(menu,new top.csituka.youzaiworldcore.network.WorldPoolTeleportResultPayload(UUID.randomUUID(),true,Component.literal("late")));
            check(client.gui.screen()==menu,"迟到结果关闭当前页面");
            page.updateButtons(buttons);check(!b.active,"等待期间允许重复传送");
            page.applyResult(menu,new top.csituka.youzaiworldcore.network.WorldPoolTeleportResultPayload(sent.requestId(),false,Component.literal("failed")));
            check(client.gui.screen()==menu,"失败必须保留世界页");
            page.updateButtons(buttons);check(b.active,"失败后不能重新选择世界");
        }
        page.applyState(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload(request.requestId(),pools[0],"Test world",entries));
        page.updateButtons(buttons);check(!buttons.get(0).active,"当前世界仍可重复选择");
        page.applyState(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload(request.requestId(),"","",List.of()));
        page.updateButtons(buttons);check(!buttons.get(1).active,"未配置世界仍可选择");
        page.applyState(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload(request.requestId(),"","",entries));
        page.updateButtons(buttons);var destination=buttons.get(0);
        destination.mouseClicked(new MouseButtonEvent(destination.getX()+1,destination.getY()+1,1),true);
        ((ConfirmationDialog)dialogField.get(menu)).confirm.run();
        var oldRequest=(top.csituka.youzaiworldcore.network.WorldPoolMenuRequestPayload)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last;
        menu.setup(854,480);
        check(net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last==oldRequest,"调整窗口重新发起请求");
        page.updateButtons(buttons);check(!buttons.get(0).active,"调整窗口丢失等待状态");
        page.onShown();
        var reopened=(top.csituka.youzaiworldcore.network.WorldPoolMenuRequestPayload)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last;
        page.applyResult(menu,new top.csituka.youzaiworldcore.network.WorldPoolTeleportResultPayload(oldRequest.requestId(),true,Component.literal("old success")));
        check(client.gui.screen()==menu,"重新进入后旧请求关闭新页面");
        page.applyState(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload(oldRequest.requestId(),"","",entries));
        page.updateButtons(buttons);check(!buttons.get(0).active,"旧目录污染重新打开的页面");
        Field metadataTime=SwitchWorldMenuElements.class.getDeclaredField("metadataRequestedAt");metadataTime.setAccessible(true);
        metadataTime.setLong(page,System.currentTimeMillis()-16000);page.updateButtons(buttons);
        Field statusField=SwitchWorldMenuElements.class.getDeclaredField("status");statusField.setAccessible(true);
        check(((Component)statusField.get(page)).getString().endsWith("load_timeout"),"世界信息加载超时无反馈");
        page.applyState(new top.csituka.youzaiworldcore.network.WorldPoolMenuStatePayload(reopened.requestId(),"","",entries));
        page.updateButtons(buttons);check(buttons.get(0).active,"超时后收到有效目录未恢复");
        destination.mouseClicked(new MouseButtonEvent(destination.getX()+1,destination.getY()+1,1),true);
        ((ConfirmationDialog)dialogField.get(menu)).confirm.run();
        var newRequest=(top.csituka.youzaiworldcore.network.WorldPoolMenuRequestPayload)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last;
        page.applyResult(menu,new top.csituka.youzaiworldcore.network.WorldPoolTeleportResultPayload(newRequest.requestId(),true,Component.literal("success")));
        check(client.gui.screen()==null,"服务端确认成功后未关闭菜单");
        var tooltip=new MenuNavigationButton(0,0,100,50,"survival_world",MdiIcon.WORLD,()->{});
        tooltip.setMessage(Component.literal("Old name"));tooltip.setDetail(Component.literal("survival"));
        tooltip.setMessage(Component.literal("New name"));tooltip.setDetail(Component.literal("survival"));
        check(tooltip.getTooltip().message().getString().contains("New name"),"世界改名后提示仍显示旧名称");
        var home=new MainMenuElements();var root=new Menu(home);root.setup(480,360);
        var homeButtons=home.createButtons(root,480,360,1,1);
        var map=homeButtons.get(2);map.mouseClicked(new MouseButtonEvent(map.getX()+1,map.getY()+1,1),true);
        check(client.gui.screen() instanceof top.csituka.youzaiworldcore.client.screen.map.YzWorldMapScreen value && value.parent==root,"地图入口未保留返回目标");
        var musicRoot=new Menu(new MainMenuElements());musicRoot.setup(480,360);
        client.gui.setScreen(musicRoot);
        var music=musicRoot.registered.get(10);
        musicRoot.mouseClicked(new MouseButtonEvent(music.getX()+1,music.getY()+1,1),true);
        time(musicRoot,1000);musicRoot.extractRenderState(new GuiGraphicsExtractor(),-1,-1,0);
        check(client.gui.screen()==musicRoot && musicRoot.activePage() instanceof top.csituka.youzaiworldcore.client.netmusic.MusicMenuElements,
                "音乐入口没有在原菜单内打开子页");
        musicRoot.keyPressed(new KeyEvent(41,false));
        time(musicRoot,1000);musicRoot.extractRenderState(new GuiGraphicsExtractor(),-1,-1,0);
        check(client.gui.screen()==musicRoot && musicRoot.activePage() instanceof MainMenuElements
                && musicRoot.registered.contains(music) && music.isFocused(),"返回首页未恢复音乐入口焦点");
    }
    static void closure() throws Exception {
        var client=Minecraft.getInstance();
        var menu=new Menu(new MainMenuElements());menu.setup(480,360);client.gui.setScreen(menu);
        menu.showDialog(new ConfirmationDialog("",new String[]{""},"",null));
        menu.keyPressed(new KeyEvent(41,false));
        check(client.gui.screen()==menu && !menu.hasDialog(),"Esc 应先取消弹窗并保留菜单");
        menu.closeDialog();
        client.gui.setScreen(menu);menu.switchTo(new SwitchWorldMenuElements());
        menu.keyPressed(new KeyEvent(41,false));
        check(client.gui.screen()==menu,"前进动画期间 Esc 应返回原页面");
        menu.keyPressed(new KeyEvent(41,false));check(client.gui.screen()==null,"首页 Esc 应回到游戏");
        class Locked extends net.minecraft.client.gui.screens.Screen implements YzuiMenuScreen {
            boolean locked=true;
            Locked(){super(Component.literal(""));}
            public boolean shouldCloseOnEsc(){return !locked;}
        }
        var locked=new Locked();client.gui.setScreen(locked);
        var close=new MenuCloseButton(0,0,locked);
        check(!close.visible&&!close.active,"受限页面不得显示关闭按钮");
        check(!YzuiMenuScreen.handleEscape(locked,new KeyEvent(41,false)),"受限页面 Esc 不能关闭");
        close.onClick(new MouseButtonEvent(2,2,1),true);
        check(client.gui.screen()==locked,"受限页面不得通过按钮关闭");
        locked.locked=false;close.refresh();
        check(close.visible&&close.active,"解除锁定后恢复关闭按钮");
        close.onClick(new MouseButtonEvent(2,2,1),true);
        check(client.gui.screen()==null,"关闭按钮应回到游戏");
        for(var field:MdiIcon.class.getFields()) {
            if (field.getType()!=MdiIcon.class) continue;
            var icon=(MdiIcon)field.get(null);
            var button=new MenuNavigationButton(20,20,112,56,"mail",icon,()->{});
            var g=new GuiGraphicsExtractor();button.extractRenderState(g,25,25,0);
            check(g.blits.isEmpty(),"菜单入口不再依赖图片中的文字");
            check(g.boxes.stream().anyMatch(b->b.kind().equals("mdi") && b.text().codePointAt(0)==MdiFont.codepoint(icon.toString())),"导航使用指定 MDI 图标");
            check(g.boxes.stream().anyMatch(b->b.kind().equals("text")),"导航必须显示本地化文字");
        }
    }
    static void contrast() {
        for(var style:top.csituka.youzaiworldcore.client.config.YzuiVisualStyle.values()) {
            YzuiTheme.style=style;
            float opacity=YzuiMenuPanel.opacity();
            check(opacity<=0.74f,"菜单表面不应退回厚重底板");
            for(var palette:new YzuiPalette[]{YzuiPalette.LIGHT,YzuiPalette.DARK}) {
                YzuiTheme.colors=palette;
                for(float state:new float[]{0.08f,0.26f,0.34f}) {
                    int surface=YzuiTheme.mix(palette.surface(),palette.primaryContainer(),state);
                    int foreground=YzuiMenuPanel.textOn(palette.text(),surface);
                    for(int world:new int[]{0,0xffffff}) {
                        check(YzuiPalette.contrast(foreground,YzuiPalette.composite(surface,world,opacity))>=4.5,
                                "悬停和焦点状态的卡片文字对比度不足");
                    }
                }
                for(int color:new int[]{palette.text(),palette.textMuted(),palette.error(),palette.success(),palette.warning(),palette.info()}) {
                    int readable=palette.translucentText(color,opacity);
                    for(int background:new int[]{0,0xFFFFFF,0x336633,0x6699FF}) {
                        int surface=YzuiPalette.composite(palette.surface(),background,opacity);
                        check(YzuiPalette.contrast(readable,surface)>=4.5,"通透表面上的文字对比度不足");
                    }
                }
            }
        }
    }
    static void keyboard()throws Exception{
        var home=new MainMenuElements();var menu=new Menu(home);menu.setup(854,480);
        var client=Minecraft.getInstance();client.gui.setScreen(menu);
        menu.keyPressed(new KeyEvent(79,false));check(menu.registered.get(0).isFocused(),"方向键未建立初始焦点");
        menu.keyPressed(new KeyEvent(79,false));check(menu.registered.get(1).isFocused(),"向右未移到下一张卡片");
        menu.keyPressed(new KeyEvent(81,false));check(menu.registered.get(4).isFocused(),"向下未移到同列卡片");
        menu.keyPressed(new KeyEvent(80,false));check(menu.registered.get(3).isFocused(),"向左未移到同排卡片");
        menu.setup(480,360);check(menu.registered.get(3).isFocused(),"窗口重排丢失当前入口焦点");
        GuiAnimationController.enabled=false;
        menu.switchTo(new AboutMeMenuElements());menu.onClose();
        check(menu.registered.get(3).isFocused(),"返回父菜单后焦点未恢复原入口");
        var plain=new ArrayList<AbstractWidget>();
        for(int i=0;i<3;i++)plain.add(new TransparentButton(i*60,0,50,24,Component.literal("item"+i),()->{}));
        plain.get(0).setFocused(true);plain.get(1).active=false;
        WidgetFocus.moveInGrid(new KeyEvent(79,false),plain);
        check(plain.get(2).isFocused(),"方向键没有跳过禁用控件");
        WidgetFocus.moveInGrid(new KeyEvent(79,false),plain);
        check(plain.get(2).isFocused(),"边缘方向键跳到无关控件");
        var direct=new Menu(new AboutMeMenuElements());direct.setup(480,360);client.gui.setScreen(direct);
        var back=MenuScreen.class.getDeclaredField("backButton");back.setAccessible(true);
        var button=(AbstractWidget)back.get(direct);
        button.mouseClicked(new MouseButtonEvent(button.getX()+1,button.getY()+1,1),true);
        check(client.gui.screen()==null,"直接打开子页的返回按钮无效");
        GuiAnimationController.enabled=true;
    }
    static void accountActions(){
        var client=Minecraft.getInstance();
        var menu=new Menu(new AboutMeMenuElements());menu.setup(480,360);client.gui.setScreen(menu);
        var cosmetics=menu.registered.get(1);
        var click=new MouseButtonEvent(cosmetics.getX()+1,cosmetics.getY()+1,1);
        check(cosmetics.mouseClicked(click,true),"装扮设置按钮无法点击");
        check(client.gui.screen() instanceof CosmeticSettingsScreen appearance&&appearance.parent==menu,
                "装扮设置应直接打开并返回我的账户");
        client.gui.setScreen(menu);
        top.csituka.youzaiworldcore.client.cosmetic.CosmeticClientManager.official=true;
        cosmetics.mouseClicked(click,true);
        check(client.gui.screen()==menu&&com.mojang.blaze3d.Blaze3D.opened!=null
                &&"www.minecraft.net".equals(com.mojang.blaze3d.Blaze3D.opened.getHost()),
                "正版装扮应打开官网并保留我的账户页");
        top.csituka.youzaiworldcore.client.cosmetic.CosmeticClientManager.official=false;
        var account=menu.registered.get(0);
        account.mouseClicked(new MouseButtonEvent(account.getX()+1,account.getY()+1,1),true);
        check(client.gui.screen() instanceof AccountManagementScreen,"账户管理入口仍打开账户管理");
    }
    static void upgrades()throws Exception{
        var client=Minecraft.getInstance();
        var data=top.csituka.youzaiworldcore.client.skill.ClientAttributeData.class;
        var group=new AdventureLevelMenuElements();var menu=new Menu(group);menu.setup(480,360);
        ClientAttributeData.maxHealth=20;ClientAttributeData.points=1;group.updateButtons(menu.registered);
        check(!menu.registered.get(1).active&&menu.registered.get(0).active,"满属性仍可加点或不可降点");ClientAttributeData.maxHealth=0;
        top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.submit("maxHealth");
        var sent=(top.csituka.youzaiworldcore.network.AttributeUpgradePayload)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last;
        check(top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.waiting(),"加点没有等待服务端结果");
        top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.submit("luck");
        check(net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.last==sent,"加点等待期间重复提交");
        top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.receive(new top.csituka.youzaiworldcore.network.AttributeUpgradeResultPayload(sent.requestId()+1,true),client.getConnection());
        check(top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.waiting(),"迟到加点结果误匹配");
        top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.receive(new top.csituka.youzaiworldcore.network.AttributeUpgradeResultPayload(sent.requestId(),true),new Object());
        check(top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.waiting(),"旧连接加点结果误匹配");
        top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.receive(new top.csituka.youzaiworldcore.network.AttributeUpgradeResultPayload(sent.requestId(),false),client.getConnection());
        check(!top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.waiting(),"拒绝加点后按钮未恢复");
        top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.submit("luck");
        var deadline=top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.class.getDeclaredField("deadline");deadline.setAccessible(true);deadline.setLong(null,0);
        check(!top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.waiting(),"加点请求未超时");
    }
    static void playerSettings() throws Exception {
        var page = new SettingsMenuElements();
        var menu = new Menu(page);
        menu.setup(480, 360);
        var query = (PlayerSettingsRequestPayload) ClientPlayNetworking.last;
        var doors = (CheckboxButton) menu.registered.get(2);
        var numbers = (CheckboxButton) menu.registered.get(3);
        check(query.option() == PlayerSettingsRequestPayload.Option.QUERY, "进入设置页未查询服务端设置");
        check(!doors.active && !numbers.active, "等待服务端期间可点击玩法设置");

        menu.applyPlayerSettings(new PlayerSettingsStatePayload(UUID.randomUUID(), true, true));
        page.updateButtons(menu.registered);
        check(!doors.active && !numbers.active, "设置页采用了过期响应");
        menu.applyPlayerSettings(new PlayerSettingsStatePayload(query.requestId(), true, false));
        page.updateButtons(menu.registered);
        check(doors.active && doors.isChecked() && numbers.active && !numbers.isChecked(), "开关未显示服务端配置");

        numbers.onClick(null, true);
        var write = (PlayerSettingsRequestPayload) ClientPlayNetworking.last;
        check(write.option() == PlayerSettingsRequestPayload.Option.DAMAGE_NUMBERS && write.enabled(), "未请求开启伤害跳字");
        numbers.onClick(null, true);
        check(ClientPlayNetworking.last == write, "同一开关请求重复发送");
        menu.setup(320, 180);
        widgets(menu.registered.subList(0, 7), 320, MenuLayout.CONTENT_TOP, new MenuLayout(320, 180).contentBottom());
        numbers = (CheckboxButton) menu.registered.get(3);
        check(ClientPlayNetworking.last == write && !numbers.active, "窗口重排丢失在途请求");
        menu.applyPlayerSettings(new PlayerSettingsStatePayload(write.requestId(), true, true));
        page.updateButtons(menu.registered);
        check(numbers.active && numbers.isChecked(), "设置确认后未显示伤害跳字状态");
        menu.registered.get(2).onClick(null, true);
        var doorWrite = (PlayerSettingsRequestPayload) ClientPlayNetworking.last;
        check(doorWrite.option() == PlayerSettingsRequestPayload.Option.DOUBLE_DOORS && !doorWrite.enabled(),
                "未请求关闭双开门");
        var sentAt = SettingsMenuElements.class.getDeclaredField("sentAt");
        sentAt.setAccessible(true);
        sentAt.setLong(page, System.nanoTime() - java.util.concurrent.TimeUnit.SECONDS.toNanos(16));
        page.updateButtons(menu.registered);
        check(numbers.active && numbers.getTooltip() != null, "超时后未恢复操作及提示");

        ClientPlayNetworking.supported = false;
        page.onShown();
        page.updateButtons(menu.registered);
        check(ClientPlayNetworking.last == doorWrite && !numbers.active, "旧服务端未禁用玩法开关");
        var chat = Minecraft.getInstance().gui.hud.getChat();
        menu.registered.get(0).onClick(null, true);
        menu.registered.get(1).onClick(null, true);
        page.updateButtons(menu.registered);
        check(chat.rescales == 1 && !((CheckboxButton) menu.registered.get(0)).isChecked(), "切换配色未重绘聊天");
        check(!Configurator.TOGGLE && !((CheckboxButton) menu.registered.get(1)).isChecked(), "物品高亮未读写本机配置");
        var keyBindings = menu.registered.stream()
                .filter(button -> button.getMessage().getString().equals("controls.keybinds.title"))
                .findFirst().orElseThrow();
        check(keyBindings.active, "缺少服务端设置通道时仍应能配置本机按键");
        var client = Minecraft.getInstance();
        var previous = client.gui.screen();
        keyBindings.onClick(null, true);
        check(client.gui.screen() instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen keys
                && keys.parent == menu && keys.options == client.options, "按键绑定未复用当前选项或未返回设置菜单");
        check(ClientPlayNetworking.last == doorWrite, "打开按键绑定发出了服务端请求");
        client.gui.setScreen(previous);
        ClientPlayNetworking.supported = true;
    }
    static Optional<AbstractWidget> menuEntry(Menu menu, String id) {
        return menu.registered.stream().filter(button -> button.getMessage().getString()
                .equals("screen.youzaiworldcore.navigation." + id)).findFirst();
    }
    static void reply(Menu menu, AdminMenuRequestPayload request, int allowed, Result result) {
        menu.applyAdminMenuState(new AdminMenuStatePayload(request.requestId(), allowed, 5, result, Optional.empty()));
    }
    static AdminMenuRequestPayload adminRequest(Action action) {
        var request = (AdminMenuRequestPayload) ClientPlayNetworking.last;
        check(request.action() == action, "管理菜单发送了错误的操作");
        return request;
    }
    static void adminMenu() throws Exception {
        var client = Minecraft.getInstance();
        GuiAnimationController.enabled = false;
        var ordinary = new Menu(new MoreMenuElements());
        ordinary.setup(320,180);
        client.gui.setScreen(ordinary);
        ClientPlayNetworking.last = null;
        ClientPlayNetworking.supported = false;
        ordinary.tick();
        check(ClientPlayNetworking.last == null && menuEntry(ordinary,"management").isEmpty(), "旧服务端显示管理入口");
        ClientPlayNetworking.supported = true;
        ordinary.tick();
        reply(ordinary, adminRequest(Action.STATUS), 0, Result.DENIED);
        check(menuEntry(ordinary,"management").isEmpty(), "普通玩家显示管理入口");
        var last = ClientPlayNetworking.last;
        ordinary.requestAdminAction(Action.OPEN);
        check(ClientPlayNetworking.last == last, "未授权页面发送了打开请求");

        var menu = new Menu(new MainMenuElements());
        menu.setup(320,180);
        client.gui.setScreen(menu);
        menu.registered.stream().filter(button -> button.getMessage().getString().equals("screen.youzaiworldcore.home.more"))
                .findFirst().orElseThrow().onClick(null, true);
        check(menuEntry(menu,"management").isEmpty(), "服务端确认前显示了管理入口");
        menu.tick();
        var status = adminRequest(Action.STATUS);
        int allowed = Action.STATUS.bit() | Action.OPEN.bit() | Action.MAIL_SENT.bit() | Action.RELOAD.bit();
        reply(menu, new AdminMenuRequestPayload(UUID.randomUUID(), Action.STATUS), allowed, Result.SUCCESS);
        check(menuEntry(menu,"management").isEmpty(), "迟到的权限回复显示了管理入口");
        reply(menu, status, allowed, Result.SUCCESS);
        menuEntry(menu,"management").orElseThrow().onClick(null, true);
        var open = adminRequest(Action.OPEN);
        check(menuEntry(menu,"admin_server").isEmpty(), "未等待打开管理页的服务端确认");
        reply(menu, open, allowed, Result.SUCCESS);
        check(menuEntry(menu,"admin_mail").isPresent() && menuEntry(menu,"admin_server").isPresent()
                && menuEntry(menu,"admin_players_worlds").isEmpty(), "管理首页未按模块权限显示分类");
        widgets(menu.registered.stream().filter(MenuNavigationButton.class::isInstance).toList(),320,
                MenuLayout.CONTENT_TOP,new MenuLayout(320,180).contentBottom());

        menuEntry(menu,"admin_mail").orElseThrow().onClick(null, true);
        check(menuEntry(menu,"admin_mail_compose").isEmpty(), "缺少操作权限仍显示发布邮件");
        menuEntry(menu,"admin_mail_sent").orElseThrow().onClick(null, true);
        var sent = adminRequest(Action.MAIL_SENT);
        menu.goBack();
        var mail = Optional.of(new MailSentListPayload(List.of("公告")));
        MailClientState.currentSentList = List.of();
        menu.applyAdminMenuState(new AdminMenuStatePayload(sent.requestId(), allowed, 5, Result.SUCCESS, mail));
        check(client.gui.screen() == menu && MailClientState.currentSentList.isEmpty(), "离开邮件入口后迟到响应打开了邮箱");
        menuEntry(menu,"admin_mail").orElseThrow().onClick(null, true);
        menuEntry(menu,"admin_mail_sent").orElseThrow().onClick(null, true);
        sent = adminRequest(Action.MAIL_SENT);
        menu.applyAdminMenuState(new AdminMenuStatePayload(sent.requestId(), allowed, 5, Result.SUCCESS, mail));
        check(client.gui.screen() instanceof MailSentScreen result && result.parent == menu
                && MailClientState.currentSentList.equals(List.of("公告")), "管理员无法打开真实的已发送邮件列表");
        client.gui.setScreen(menu);
        menu.goBack();

        menuEntry(menu,"admin_server").orElseThrow().onClick(null, true);
        ClientPlayNetworking.last = null;
        menuEntry(menu,"admin_reload").orElseThrow().onClick(null, true);
        check(menu.hasDialog() && ClientPlayNetworking.last == null, "重载配置跳过了确认");
        menu.onClose();
        check(!menu.hasDialog() && ClientPlayNetworking.last == null, "取消确认仍然发送了重载");
        menuEntry(menu,"admin_reload").orElseThrow().onClick(null, true);
        var dialogField = MenuScreen.class.getDeclaredField("currentDialog");
        dialogField.setAccessible(true);
        ((ConfirmationDialog) dialogField.get(menu)).confirm.run();
        var reload = adminRequest(Action.RELOAD);
        reply(menu, reload, 0, Result.DENIED);
        check(menuEntry(menu,"management").isEmpty() && menuEntry(menu,"website").isPresent()
                && !menu.hasDialog(), "运行时撤权后未回到普通的更多菜单");
        menu.goBack();
        check(menu.registered.stream().anyMatch(button -> button.getMessage().getString().equals("screen.youzaiworldcore.home.more"))
                        && !(client.gui.screen() instanceof ChatScreen),
                "撤权后聊天窗口被打开或返回路径丢失");
        GuiAnimationController.enabled = true;
    }
    static AbstractWidget eventControl(Menu menu,String key) {
        return menu.registered.stream().filter(widget -> widget.visible && widget.getMessage().getString()
                .equals("screen.youzaiworldcore.admin_events." + key)).findFirst().orElseThrow();
    }
    static void renderMenu(Menu menu) {
        menu.extractRenderState(new GuiGraphicsExtractor(),0,0,0);
    }
    static void replyEvent(Menu menu, AdminEventRequestPayload request, int enabled, double chance, int seconds) {
        menu.applyAdminEventState(new AdminEventStatePayload(request.requestId(), AdminEventStatePayload.Result.SUCCESS,
                enabled, chance, seconds));
        renderMenu(menu);
    }
    static void adminEvents() throws Exception {
        var client = Minecraft.getInstance();
        GuiAnimationController.enabled = false;
        var menu = new Menu(new MoreMenuElements());
        menu.setup(320,180);
        client.gui.setScreen(menu);
        menu.tick();
        int allowed = Action.STATUS.bit() | Action.OPEN.bit() | Action.EVENTS.bit() | Action.RELOAD.bit();
        reply(menu, adminRequest(Action.STATUS), allowed, Result.SUCCESS);
        menuEntry(menu,"management").orElseThrow().onClick(null, true);
        reply(menu, adminRequest(Action.OPEN), allowed, Result.SUCCESS);
        menuEntry(menu,"admin_server").orElseThrow().onClick(null, true);
        menuEntry(menu,"admin_events").orElseThrow().onClick(null, true);
        reply(menu, adminRequest(Action.EVENTS), allowed, Result.SUCCESS);
        var query = (AdminEventRequestPayload) ClientPlayNetworking.last;
        check(query.change() instanceof AdminEventRequestPayload.Query && client.gui.screen() == menu,
                "全局事件没有留在管理菜单内读取配置");
        check(menu.registered.stream().filter(CheckboxButton.class::isInstance).noneMatch(widget -> widget.visible),
                "确认前显示了事件状态");
        replyEvent(menu, query,0,0.125,180);
        var checkbox = (CheckboxButton) eventControl(menu,"naturally_charged_creepers");
        checkbox.onClick(null, true);
        var toggle = (AdminEventRequestPayload) ClientPlayNetworking.last;
        check(toggle.change().equals(new AdminEventRequestPayload.Toggle(ManagedEvent.NATURALLY_CHARGED_CREEPERS,true)),
                "开关未发送明确的目标状态");
        renderMenu(menu);
        check(!checkbox.isChecked() && !checkbox.active, "等待时显示了未经确认的开关状态");
        replyEvent(menu,new AdminEventRequestPayload(UUID.randomUUID(),toggle.change()),1,0.125,180);
        check(!checkbox.isChecked(), "过期回包改变了开关");
        replyEvent(menu,toggle,1,0.125,180);
        check(checkbox.isChecked() && checkbox.active, "开关未显示服务端确认结果");

        var visited = new HashSet<String>();
        for(int page=0;page<3;page++) {
            var controls = menu.registered.stream().filter(widget -> widget.visible
                    && widget.getMessage().getString().startsWith("screen.youzaiworldcore.admin_events.")).toList();
            widgets(controls,320,MenuLayout.CONTENT_TOP,new MenuLayout(320,180).contentBottom());
            controls.stream().filter(CheckboxButton.class::isInstance).map(widget -> widget.getMessage().getString())
                    .forEach(visited::add);
            if(page<2){eventControl(menu,"next").onClick(null,true);renderMenu(menu);}
        }
        check(visited.size()==ManagedEvent.values().length, "窄屏分页漏掉事件");
        eventControl(menu,"parameters").onClick(null,true);
        replyEvent(menu,(AdminEventRequestPayload) ClientPlayNetworking.last,1,0.125,180);
        var fields = menu.registered.stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
        var chance = fields.get(0);
        var cooldown = fields.get(1);
        check(chance.getValue().equals("12.5") && cooldown.getValue().equals("180"), "表单未加载当前值");
        chance.setValue("");
        chance.setFocused(true);
        for(int code : "25,75".codePoints().toArray()) {
            check(menu.charTyped(new CharacterEvent(code,0)), "数字未送入当前输入框");
        }
        cooldown.setValue("300");
        renderMenu(menu);
        var save = eventControl(menu,"save");
        save.onClick(null,true);
        var edit = (AdminEventRequestPayload) ClientPlayNetworking.last;
        check(edit.change().equals(new AdminEventRequestPayload.SetChance(0.2575)), "百分比保存值不正确");
        menu.setup(427,240);
        replyEvent(menu,edit,1,0.2575,180);
        fields = menu.registered.stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
        check(fields.get(0).getValue().equals("25.75") && fields.get(1).getValue().equals("300"),
                "重排或提交一项时丢失另一项未保存参数");
        fields.get(1).setValue("59");
        renderMenu(menu);
        var saveCooldown = menu.registered.stream().filter(widget -> widget.visible
                && widget.getMessage().getString().equals("screen.youzaiworldcore.admin_events.save")).toList().getLast();
        ClientPlayNetworking.last = null;
        saveCooldown.onClick(null,true);
        check(ClientPlayNetworking.last == null, "客户端向服务端发送了无效冷却");
        fields.get(1).setValue("360");
        saveCooldown.onClick(null,true);
        var editCooldown = (AdminEventRequestPayload) ClientPlayNetworking.last;
        check(editCooldown.change().equals(new AdminEventRequestPayload.SetCooldown(360)), "冷却修改请求不正确");
        replyEvent(menu,editCooldown,1,0.2575,360);
        check(client.gui.screen()==menu && fields.get(1).getValue().equals("360"), "保存参数离开了界面");

        var session = MenuScreen.class.getDeclaredField("adminMenu");
        session.setAccessible(true);
        var refreshAfter = AdminMenuSession.class.getDeclaredField("refreshAfter");
        refreshAfter.setAccessible(true);
        refreshAfter.setLong(session.get(menu),0L);
        menu.tick();
        reply(menu,adminRequest(Action.STATUS),allowed & ~Action.EVENTS.bit(),Result.SUCCESS);
        check(menuEntry(menu,"admin_events").isEmpty() && menuEntry(menu,"admin_reload").isPresent(),
                "撤销单项权限后未回到可访问的服务器维护页面");
        GuiAnimationController.enabled = true;
    }
    public static void main(String[] args)throws Exception{
        geometry();forms();images();lifecycle();mailActions();petActions();titleActions();worldActions();closure();toastCards();contrast();keyboard();accountActions();
        upgrades();playerSettings();adminMenu();adminEvents();
        System.out.println("Shift+F 回归通过，共 "+viewports+" 组页面/窗口组合，覆盖布局、导航、邮件、宠物、称号、维度池、个人设置和管理菜单。");
    }
}
"""


def check_navigation():
    import json
    names = []
    for filename in ("MainMenuElements.java", "MoreMenuElements.java"):
        source = (CLIENT / "screen/element" / filename).read_text(encoding="utf-8")
        entries = re.search(r"String\[\] ENTRIES = \{(.*?)\};", source, re.S).group(1)
        names.extend(re.findall(r'"([^"]+)"', entries))
    names.append("management")
    admin_menu = (CLIENT / "screen/element/AdminMenuElements.java").read_text(encoding="utf-8")
    admin_names = set(re.findall(r'"([a-z_]+)", MdiIcon\.', admin_menu))
    assert len(admin_names) == 13, admin_names
    world_menu = (CLIENT / "screen/element/SwitchWorldMenuElements.java").read_text(encoding="utf-8")
    worlds = re.findall(r'new Destination\("([^"]+)"', world_menu)
    assert len(worlds) == 8 and not {"overworld", "the_nether", "the_end"}.intersection(worlds), worlds
    names.extend(worlds)
    assert len(names) == len(set(names)) == 20, "导航入口数量不符"
    settings = (CLIENT / "screen/element/SettingsMenuElements.java").read_text(encoding="utf-8")
    labels = set(re.findall(r'(?:text|WAITING|UNAVAILABLE|TIMED_OUT)\("([a-z_]+)"\)', settings))
    assert len(labels) == 7, "未找到完整的个人设置语言键"
    event_screen = (CLIENT / "screen/element/AdminEventMenuElements.java").read_text(encoding="utf-8")
    event_enum = (ROOT / "src/main/java/top/csituka/youzaiworldcore/event/ManagedEvent.java").read_text(encoding="utf-8")
    event_keys = set(re.findall(r'text\("([a-z_]+)"\)', event_screen))
    event_keys.update(name.lower() for name in re.findall(r"^    ([A-Z_]+)\(", event_enum, re.M))
    event_keys.update({"page", "chance", "cooldown", "cooldown_range"})
    for path in (ROOT / "src/main/resources/assets/youzaiworldcore/lang").glob("*.json"):
        language = json.loads(path.read_text(encoding="utf-8"))
        assert all("screen.youzaiworldcore.navigation." + name in language for name in names), path
        assert all(language.get("screen.youzaiworldcore.settings.player." + key) for key in labels), path
        assert all(language.get("screen.youzaiworldcore.navigation.admin_" + name) for name in admin_names), path
        admin_text = admin_names | {"checking", "online", "requesting", "denied", "failed", "timeout", "empty", "reload_confirm"}
        assert all(language.get("screen.youzaiworldcore.admin_menu." + key) for key in admin_text), path
        assert all(language.get("screen.youzaiworldcore.admin_events." + key) for key in event_keys), path
    print("导航入口、个人设置及管理菜单的十种语言检查通过。")


def add_notices(stubs):
    """在各页面自己的客户端替身上记录原版队列调用，实际运行 ClientNotice。"""
    mc = 'net/minecraft/client/Minecraft.java'
    stubs[mc] = stubs[mc].replace('public static class Gui {', '''public static class Gui {
        public final java.util.Map<Object,String> notices = new java.util.HashMap<>();
        public int submissions;
        public Gui toastManager(){return this;}
    ''')
    stubs['net/minecraft/client/gui/components/toasts/SystemToast.java'] = """
package net.minecraft.client.gui.components.toasts;
import net.minecraft.network.chat.Component;
public class SystemToast {
    public static class SystemToastId {}
    public static void addOrUpdate(net.minecraft.client.Minecraft.Gui gui, SystemToastId id, Component title, Component message){
        gui.submissions++;
        gui.notices.put(id, title.getString()+"/"+message.getString());
    }
}
"""
    stubs[(C + '.ClientNotice').replace('.', '/') + '.java'] = (CLIENT / 'ClientNotice.java').read_text()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home")
    args = parser.parse_args()
    binary = Path(args.java_home) / "bin" if args.java_home else None
    suffix = ".exe" if os.name == "nt" else ""
    javac = str(binary / ("javac" + suffix)) if binary else "javac"
    java = str(binary / ("java" + suffix)) if binary else "java"
    form_sources()
    dialog_stubs(STUBS)
    pet_stubs()
    add_notices(STUBS)
    stub(P + ".network.TitleStateRequestPayload", "public record TitleStateRequestPayload() {}")
    stub(P + ".network.TitleEquipPayload", "public record TitleEquipPayload(String titleId) {}")
    stub(P + ".network.TitleStatePayload", """
import java.util.List;
import top.csituka.youzaiworldcore.title.TitleDefinition;
public record TitleStatePayload(List<TitleDefinition> definitions, List<String> ownedTitleIds, String equippedTitleId,
        List<EquippedPlayer> equippedPlayers, String message) {
    public record EquippedPlayer(java.util.UUID playerUuid, String titleId) {}
}
""")
    # 收件箱本体和真实邮件回包分别由 verify_mail_ui / verify_mail_navigation 执行。
    stub(C + ".screen.MailInbox", """
public class MailInbox {
    public static int requests,button,returns;
    private boolean detail;
    public static void request(){requests++;}
    public void render(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h,boolean compact,int mx,int my){}
    public boolean click(double x,double y,int b){button=b;detail=b==1;return true;}
    public boolean scroll(double x,double y,double wheel){return x==60 && y==150 && wheel==-1;}
    public boolean backToList(){if(!detail)return false;returns++;detail=false;return true;}
}""")
    stub(C + ".screen.MailNavigationRequests", """
public class MailNavigationRequests {
    public static MenuScreen origin;
    public static void cancel(MenuScreen menu){if(origin==menu)origin=null;}
    public static void compose(MenuScreen menu){origin=menu;}
    public static void sent(MenuScreen menu){origin=menu;}
}""")
    stub(C + ".screen.MailToast", """
public class MailToast {
    public static int renders;
    public static void clear(){}
    public static void render(net.minecraft.client.gui.GuiGraphicsExtractor g,net.minecraft.client.gui.Font f,int width){renders++;}
}""")
    stub(C + ".screen.CosmeticSettingsScreen", """
public class CosmeticSettingsScreen extends net.minecraft.client.gui.screens.Screen {
    public final net.minecraft.client.gui.screens.Screen parent;
    public CosmeticSettingsScreen(net.minecraft.client.gui.screens.Screen parent){
        super(net.minecraft.network.chat.Component.literal("Appearance"));this.parent=parent;
    }
}
""")
    stub(C + ".cosmetic.CosmeticClientManager", """
public class CosmeticClientManager {
    public static boolean official;
    public static boolean usesOfficialAppearance(){return official;}
}
""")
    stub("com.mojang.blaze3d.Blaze3D", """
public class Blaze3D {public static java.net.URI opened;public static void openUri(java.net.URI uri){opened=uri;}}
""")
    production = [
        "animation/YzuiScroll.java", "animation/YzuiHover.java", "animation/YzuiMotion.java", "config/YzuiVisualStyle.java", "chat/ChatStyleMode.java",
        "render/YzuiLayout.java", "render/RoundedRect.java", "render/YzuiPalette.java", "render/YzuiToast.java",
        "render/MdiIcon.java", "render/MdiFont.java", "render/YzuiMenuPanel.java", "render/YzuiBrandLogo.java", "render/YzuiDialog.java", "screen/AccountDialogScreen.java", "screen/YzuiPopupScreen.java", "screen/YzuiMenuScreen.java",
        "render/YzuiListRow.java", "screen/widget/YzuiListButton.java",
        "screen/widget/MenuNavigationButton.java", "screen/widget/MenuCloseButton.java",
        "screen/MenuScreen.java", "screen/AdminMenuSession.java", "screen/widget/TransparentButton.java",
        "screen/widget/TextureTileButton.java", "screen/widget/YzuiScrollButton.java",
        "screen/widget/WidgetFocus.java", "skill/AttributeUpgradeRequests.java", "title/TitleClientState.java",
        *["screen/element/" + name + ".java" for name in (
            "MenuLayout", "MenuElementGroup", "MenuWorkspace", "MainMenuElements", "MailMenuElements", "PetMenuElements", "MoreMenuElements", "SwitchWorldMenuElements",
            "AboutMeMenuElements", "AdventureLevelMenuElements", "TitleMenuElements", "SettingsMenuElements", "AdminMenuElements",
            "AdminEventMenuElements")],
    ]
    with tempfile.TemporaryDirectory(prefix=".tmp-yzui-menu-", dir=ROOT) as directory:
        temporary = Path(directory)
        sources = []
        for path, source in STUBS.items():
            file = temporary / path
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(source, encoding="utf-8")
            sources.append(str(file))
        driver = temporary / "MenuChecks.java"
        driver.write_text(HARNESS, encoding="utf-8")
        common = ROOT / "src/main/java/top/csituka/youzaiworldcore"
        subprocess.run([javac, "--release", "25", "-encoding", "UTF-8", "-d", str(temporary),
                        *sources, *[str(CLIENT / path) for path in production], str(driver),
                        str(common / "util/LogValues.java"), str(common / "title/TitleDefinition.java")], cwd=ROOT, check=True)
        subprocess.run([java, "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                        "-cp", os.pathsep.join([str(temporary), str(ROOT / "src/client/resources")]), "MenuChecks"], cwd=ROOT, check=True)
    check_navigation()


if __name__ == "__main__":
    main()
