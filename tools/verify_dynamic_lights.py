"""离线验证动态光源数学、多人实体采集、配置和生命周期，并核对真实 26.3 Mixin 签名。

不运行 Gradle 或启动游戏。生命周期使用世界和事件替身，完整类型检查另运行 verify_java_types.py。
"""
from pathlib import Path
from zipfile import ZipFile
import argparse
import json
import re
import subprocess
import tempfile
from verify_logging import java_bin
from verify_java_types import minecraft_jar as current_minecraft_jar
from verify_yzui_settings import ClassFile, unique_object

ROOT = Path(__file__).resolve().parents[1]
P = 'top/csituka/youzaiworldcore'
CLIENT = ROOT / 'src/client/java'
STUBS = {
    'net/minecraft/world/level/BlockAndLightGetter.java': '''package net.minecraft.world.level;
public interface BlockAndLightGetter {}''',
    'net/minecraft/core/BlockPos.java': '''package net.minecraft.core;
public record BlockPos(int getX,int getY,int getZ) {}''',
    'net/minecraft/world/phys/Vec3.java': '''package net.minecraft.world.phys;
public class Vec3 {public final double x,y,z;public Vec3(double a,double b,double c){x=a;y=b;z=c;}}''',
    'net/minecraft/client/multiplayer/ClientLevel.java': '''package net.minecraft.client.multiplayer;
import java.util.*;import net.minecraft.world.entity.Entity;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightField.Section;
public class ClientLevel implements net.minecraft.world.level.BlockAndLightGetter {
 public final List<Entity> entities=new ArrayList<>();public final Set<Section> dirty=new HashSet<>();public int scans;
 public Iterable<Entity> entitiesForRendering(){scans++;return entities;}
 public int getMinSectionY(){return -4;}public int getMaxSectionY(){return 19;}
}''',
    'net/minecraft/client/Minecraft.java': '''package net.minecraft.client;
import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.world.entity.LivingEntity;
import top.csituka.youzaiworldcore.client.dynamiclight.DynamicLightField.Section;
public class Minecraft {
 private static final Minecraft INSTANCE=new Minecraft();public static Minecraft getInstance(){return INSTANCE;}
 public ClientLevel level;public LivingEntity player;public final Extractor levelExtractor=new Extractor();
 public class Extractor {public void setSectionDirty(int x,int y,int z){level.dirty.add(new Section(x,y,z));}}
}''',
    'net/minecraft/world/entity/Entity.java': '''package net.minecraft.world.entity;
import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.world.phys.Vec3;
public class Entity {
 public double x,y,z;public boolean removed,spectator,invisible,onFire;private final int id;private final ClientLevel level;
 public Entity(int id,ClientLevel level,double x,double y,double z){this.id=id;this.level=level;this.x=x;this.y=y;this.z=z;}
 public int getId(){return id;}public ClientLevel level(){return level;}public boolean isRemoved(){return removed;}
 public boolean isSpectator(){return spectator;}public boolean isInvisible(){return invisible;}public boolean isOnFire(){return onFire;}
 public double getX(){return x;}public double getY(){return y;}public double getZ(){return z;}public float getBbHeight(){return 2;}
 public Vec3 getLightProbePosition(float tick){return new Vec3(x,y+1,z);}
}''',
    'net/minecraft/world/entity/EquipmentSlot.java': '''package net.minecraft.world.entity;
public enum EquipmentSlot {HEAD}''',
    'net/minecraft/world/entity/LivingEntity.java': '''package net.minecraft.world.entity;
import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.world.item.ItemStack;
public class LivingEntity extends Entity {
 public ItemStack mainhand=ItemStack.EMPTY,offhand=ItemStack.EMPTY,head=ItemStack.EMPTY;
 public LivingEntity(int id,ClientLevel level,double x,double y,double z){super(id,level,x,y,z);}
 public ItemStack getMainHandItem(){return mainhand;}public ItemStack getOffhandItem(){return offhand;}
 public ItemStack getItemBySlot(EquipmentSlot slot){return head;}
}''',
    'net/minecraft/world/entity/item/ItemEntity.java': '''package net.minecraft.world.entity.item;
import net.minecraft.client.multiplayer.ClientLevel;import net.minecraft.world.item.ItemStack;
public class ItemEntity extends net.minecraft.world.entity.Entity {
 private final ItemStack item;
 public ItemEntity(int id,ClientLevel level,double x,double y,double z,ItemStack item){super(id,level,x,y,z);this.item=item;}
 public ItemStack getItem(){return item;}
}''',
    'net/minecraft/world/item/Item.java': '''package net.minecraft.world.item;public class Item {}''',
    'net/minecraft/world/item/ItemStack.java': '''package net.minecraft.world.item;
public class ItemStack {
 public static final ItemStack EMPTY=new ItemStack(null);private final Item item;public ItemStack(Item item){this.item=item;}
 public boolean isEmpty(){return item==null;}public Item getItem(){return item;}public boolean is(Item target){return item==target;}
}''',
    'net/minecraft/world/item/BlockItem.java': '''package net.minecraft.world.item;
public class BlockItem extends Item {
 private final Block block;public BlockItem(int light){block=new Block(light);}public Block getBlock(){return block;}
 public record Block(int light){public Block defaultBlockState(){return this;}public int getLightEmission(){return light;}}
}''',
    'net/minecraft/world/item/Items.java': '''package net.minecraft.world.item;
public class Items {public static final Item TORCH=new BlockItem(14),LAVA_BUCKET=new Item(),GLOWSTONE_DUST=new Item(),
 BLAZE_ROD=new Item(),BLAZE_POWDER=new Item(),GLOW_INK_SAC=new Item(),STICK=new Item();}''',
    'net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents.java': '''package net.fabricmc.fabric.api.client.event.lifecycle.v1;
import java.util.function.Consumer;import net.minecraft.client.Minecraft;
public class ClientTickEvents {public static final Event END_CLIENT_TICK=new Event();
 public static class Event {private Consumer<Minecraft> listener;public void register(Consumer<Minecraft> l){listener=l;}
 public void fire(Minecraft client){listener.accept(client);}}}''',
    'net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents.java': '''package net.fabricmc.fabric.api.client.networking.v1;
import java.util.function.BiConsumer;import net.minecraft.client.Minecraft;
public class ClientPlayConnectionEvents {public static final Event DISCONNECT=new Event();
 public static class Event {private BiConsumer<Object,Minecraft> listener;public void register(BiConsumer<Object,Minecraft> l){listener=l;}
 public void fire(Minecraft client){listener.accept(null,client);}}}''',
    P + '/item/ModItems.java': '''package top.csituka.youzaiworldcore.item;
public class ModItems {public static final net.minecraft.world.item.Item FLAME_STAFF=new net.minecraft.world.item.Item();}''',
    P + '/config/ConfigSection.java': '''package top.csituka.youzaiworldcore.config;
public class ConfigSection {private final java.util.Map<String,Object> values=new java.util.HashMap<>();
 public boolean isEmpty(){return values.isEmpty();}public boolean getBoolean(String key,boolean fallback){return (boolean)values.getOrDefault(key,fallback);}
 public void set(String key,Object value){values.put(key,value);}}''',
    P + '/client/config/ClientGlobalSettings.java': '''package top.csituka.youzaiworldcore.client.config;
import top.csituka.youzaiworldcore.config.ConfigSection;
public class ClientGlobalSettings {public static final String DYNAMIC_LIGHTS_MODULE="dynamic_lights_module";
 private static final ConfigSection SECTION=new ConfigSection();public static ConfigSection section(String module){return SECTION;}
 public static void save() {}}''',
    P + '/util/DebugLogger.java': '''package top.csituka.youzaiworldcore.util;
public class DebugLogger {public static final DebugLogger CLIENT=new DebugLogger();
 public void info(String module,String message,Object... args){}public void stateChange(String module,String who,String key,Object before,Object after){}}''',
}


def check_resources(minecraft):
    mixins = ('LightCoordsUtilMixin', 'EntityRendererDynamicLightMixin', 'RenderSectionRegionMixin')
    registration = json.loads((ROOT / 'src/client/resources/youzaiworldcore.client.mixins.json').read_text())
    targets = ('net/minecraft/util/LightCoordsUtil', 'net/minecraft/client/renderer/entity/EntityRenderer',
               'net/minecraft/client/renderer/chunk/RenderSectionRegion')
    with ZipFile(minecraft) as archive:
        for mixin, target in zip(mixins, targets):
            assert registration['client'].count('dynamiclight.' + mixin) == 1, mixin
            source = (CLIENT / P / 'mixin/client/dynamiclight' / (mixin + '.java')).read_text()
            selector = re.search(r'@(?:Inject|ModifyReturnValue)\(method\s*=\s*(.*?),\s*at\s*=', source, re.S)[1]
            method = ''.join(re.findall(r'"([^"]*)"', selector))
            native = ClassFile(archive.read(target + '.class'))
            if method == '<init>':
                assert len([name for name, descriptor in native.methods if name == '<init>']) == 1
                assert native.fields[('level', 'Lnet/minecraft/client/multiplayer/ClientLevel;')] & 0x0010
            else:
                name, descriptor = method.split('(', 1)
                assert (name, '(' + descriptor) in native.methods, method
        for renderer in ('net/minecraft/client/renderer/block/FluidRenderer',
                         'net/minecraft/client/renderer/block/BlockModelLighter$Cache'):
            assert b'net/minecraft/util/LightCoordsUtil' in archive.read(renderer + '.class'), renderer
    keys = ('screen.youzaiworldcore.settings.toggle_dynamic_lights',
            'screen.youzaiworldcore.settings.dynamic_lights_hint',
            'youzaiworldcore.message.command.function.dynamic_lights.label')
    locales = list((ROOT / 'src/main/resources/assets/youzaiworldcore/lang').glob('*.json'))
    assert len(locales) == 10
    for path in locales:
        data = json.loads(path.read_text(), object_pairs_hook=unique_object)
        assert all(data.get(key, '').strip() for key in keys), path
        for action in ('set', 'query'):
            for state in ('enabled', 'disabled'):
                assert data['youzaiworldcore.message.command.function.' + action + '_' + state].count('%s') == 1, path
    print('PASS 当前 Minecraft：三个 Mixin 目标、方块/流体调用链及十种语言')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    parser.add_argument('--minecraft-jar', type=Path,
                        default=current_minecraft_jar())
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    check_resources(args.minecraft_jar)
    with tempfile.TemporaryDirectory(prefix='yzwc-dynamic-lights-') as directory:
        temporary = Path(directory)
        files = []
        for relative, source in STUBS.items():
            path = temporary / relative
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source)
            files.append(path)
        files.extend((CLIENT / P / 'client/dynamiclight').glob('*.java'))
        files.extend([CLIENT / P / 'client/config/DynamicLightsConfig.java', ROOT / 'tools/DynamicLightChecks.java'])
        subprocess.run([str(binary / 'javac'), '-J-XX:-UsePerfData', '--release', '25', '-encoding', 'UTF-8', '-proc:none',
                        '-d', directory, *map(str, files)], check=True)
        subprocess.run([str(binary / 'java'), '-XX:-UsePerfData', '-cp', directory, 'DynamicLightChecks'], check=True)


if __name__ == '__main__':
    main()
