"""使用真实依赖验证手册接入、数据、网络、客户端缓存与 Mixin；本工具不执行 Gradle 构建。"""
import argparse
import json
import os
import platform
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZipFile

from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
P = "top/csituka/youzaiworldcore"


def libraries(temporary):
    properties = dict(re.findall(r"^([^#\s=]+)=(.*)$", (ROOT / "gradle.properties").read_text(), re.M))
    cache = Path.home() / ".gradle/caches/modules-2/files-2.1"
    result = []
    manifest = ROOT / "minecraft_jar" / properties["minecraft_version"] / (properties["minecraft_version"] + ".json")
    if not manifest.is_file(): manifest = Path.home() / ".gradle/caches/fabric-loom" / properties["minecraft_version"] / "mojang_minecraft_info.json"
    mojang = json.loads(manifest.read_text())["libraries"]
    minecraft_modules = set()
    for entry in mojang:
        allowed = not entry.get("rules")
        for rule in entry.get("rules", []):
            condition = rule.get("os", {})
            if condition.get("name", "linux") != "linux": continue
            if "arch" in condition and not re.search(condition["arch"], "amd64" if platform.machine() == "x86_64" else platform.machine()): continue
            if rule.get("features"): continue
            allowed = rule["action"] == "allow"
        if not allowed: continue
        if "artifact" not in entry.get("downloads", {}): continue
        group, module, version, *_ = entry["name"].split(":")
        minecraft_modules.add((group, module))
        filename = Path(entry["downloads"]["artifact"]["path"]).name
        candidates = list((cache / group / module / version).rglob(filename))
        if not candidates: raise RuntimeError("缺少目标 Minecraft 库：" + entry["name"])
        result.append(candidates[0])
    # 采用项目指定 Fabric API 内嵌模块，避免本机缓存的下一版 API 抢先进入类路径。
    fabric = next(path for path in (cache / "net.fabricmc.fabric-api/fabric-api" / properties["fabric_version"]).rglob("*.jar")
                  if not path.name.endswith(("-sources.jar", "-javadoc.jar")))
    target = Path(temporary) / "fabric"
    target.mkdir()
    with ZipFile(fabric) as archive:
        for name in archive.namelist():
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                path = target / Path(name).name
                path.write_bytes(archive.read(name))
                result.append(path)
    for group in cache.iterdir():
        if not group.is_dir() or group.name == "net.fabricmc.fabric-api":
            continue
        for module in group.iterdir():
            if (group.name, module.name) in minecraft_modules or group.name == "com.github.oshi": continue
            candidates = [path for path in module.rglob("*.jar")
                          if not path.name.endswith(("-sources.jar", "-javadoc.jar"))
                          and "natives" not in path.name and "26.4" not in str(path)]
            if candidates:
                if group.name == "org.lwjgl":
                    mojang = [path for path in candidates if "-mojang" in path.name]
                    candidates = mojang or candidates
                result.append(max(candidates, key=lambda path: path.stat().st_mtime))
    minecraft = ROOT / ".gradle/loom-cache/minecraftMaven/net/minecraft"
    for name in ("minecraft-common", "minecraft-clientOnly"):
        paths = [path for path in minecraft.glob(name + "*/" + properties["minecraft_version"] + "/*.jar")
                 if not path.name.endswith("-sources.jar")]
        result.insert(0, max(paths, key=lambda path: path.stat().st_mtime))
    return result


def sources():
    main = ROOT / "src/main/java" / P
    client = ROOT / "src/client/java" / P
    result = [*sorted((main / "guidebook").glob("*.java")), *sorted((client / "client/guidebook").glob("*.java"))]
    result += sorted((main / "mixin/guidebook").glob("*.java"))
    result += [main / name for name in ["YouzaiworldCore.java", "config/GlobalSettings.java", "luckperms/LuckPermsHelper.java",
                                      "network/GuideBookPackets.java", "network/ModNetworking.java", "network/ModPayloadTypes.java"]]
    result += [client / name for name in ["client/Client.java", "client/config/YzHudComponent.java", "client/hud/YzHudLayout.java",
                                         "client/screen/YzHudSettingsScreen.java", "mixin/client/InventoryHudMixin.java",
                                         "mixin/client/GuideBookKeyMixin.java", "network/ClientNetworking.java"]]
    # 编辑器直接调用各组件的预览入口，隔离验证不能依赖 IDE 之前产出的旧版类。
    result += [client / ("client/" + name + ".java") for name in (
        "config/ClientExternalSettings", "config/UiPreference",
        "render/MdiIcon", "render/MdiFont", "render/YzuiTypography", "screen/widget/TransparentButton", "screen/YzuiSettingsPage",
        "render/YzuiTheme", "render/RoundedRect", "render/YzuiControls", "render/YzuiSlider", "render/YzuiRipple",
        "config/YzuiVisualStyle", "animation/YzuiScroll", "screen/widget/YzuiTabBar", "screen/widget/YzuiStyleOverride", "screen/widget/YzuiSearchBox",
        "map/MapRenderer", "hud/ScoreboardSidebarRenderer", "netmusic/MusicHudRenderer")]
    return result


def verify_images(binary, temporary):
    output = temporary / "image-boundaries"
    output.mkdir()
    stubs = {
        "com/mojang/blaze3d/platform/NativeImage.java": '''package com.mojang.blaze3d.platform;
public final class NativeImage implements AutoCloseable {
 public static int live; private boolean closed; private int width,height;
 public static NativeImage read(byte[] bytes) throws Exception {
  var pixels=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
  var image=new NativeImage();image.width=pixels.getWidth();image.height=pixels.getHeight();live++;return image; }
 public int getWidth(){return width;}public int getHeight(){return height;}
 public void close(){if(!closed){closed=true;live--;}}
}''',
        "net/minecraft/resources/Identifier.java": '''package net.minecraft.resources;
public record Identifier(String value){public static Identifier fromNamespaceAndPath(String namespace,String path){return new Identifier(namespace+":"+path);}}
''',
        "net/minecraft/client/renderer/texture/DynamicTexture.java": '''package net.minecraft.client.renderer.texture;
import com.mojang.blaze3d.platform.NativeImage;
public final class DynamicTexture implements AutoCloseable {
 public static int live;public static boolean failConstructor;private final NativeImage image;private boolean closed;
 public DynamicTexture(java.util.function.Supplier<String> label,NativeImage image){if(failConstructor)throw new IllegalStateException("创建失败");this.image=image;live++;}
 public void close(){if(!closed){closed=true;image.close();live--;}}
}''',
        "net/minecraft/client/Minecraft.java": '''package net.minecraft.client;
import net.minecraft.resources.Identifier;import net.minecraft.client.renderer.texture.DynamicTexture;
public final class Minecraft {
 private static final Minecraft INSTANCE=new Minecraft();private final TextureManager textures=new TextureManager();
 public static Minecraft getInstance(){return INSTANCE;}public void execute(Runnable task){task.run();}
 public TextureManager getTextureManager(){return textures;}
 public static final class TextureManager {
  public boolean failRegister;private final java.util.Map<Identifier,DynamicTexture> registered=new java.util.HashMap<>();
  public void register(Identifier id,DynamicTexture texture){if(failRegister)throw new IllegalStateException("注册失败");registered.put(id,texture);}
  public void release(Identifier id){var texture=registered.remove(id);if(texture!=null)texture.close();}
 }
}''',
        P + "/util/DebugLogger.java": '''package top.csituka.youzaiworldcore.util;
public final class DebugLogger {public static final DebugLogger CLIENT=new DebugLogger();public void exception(String module,String method,Throwable error){}}
''',
    }
    files = []
    for name, source in stubs.items():
        path = output / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(source)
        files.append(path)
    files += [ROOT / "src/client/java" / P / "client/guidebook/GuideBookImages.java", ROOT / "src/verification/java/top/csituka/youzaiworldcore/client/guidebook/GuideImageChecks.java"]
    subprocess.run([str(binary / "javac"), "--release", "25", "-encoding", "UTF-8", "-d", str(output), *map(str, files)], check=True)
    subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-Djava.awt.headless=true", "-cp", str(output),
                    "top.csituka.youzaiworldcore.client.guidebook.GuideImageChecks"], check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path)
    parser.add_argument("--classpath-file", type=Path)
    args = parser.parse_args()
    binary = java_bin(args.java_home)
    with tempfile.TemporaryDirectory(prefix="yzwc-guide-runtime-") as directory:
        temporary = Path(directory)
        verify_images(binary, temporary)
        libs = args.classpath_file.read_text().splitlines() if args.classpath_file else libraries(temporary)
        output = temporary / "classes"
        output.mkdir()
        classpath = os.pathsep.join(map(str, [output, ROOT / "src/client/resources", ROOT / "build/classes/java/main", ROOT / "build/classes/java/client", *libs]))
        production = sources()
        files = [*production, ROOT / "src/verification/java/GuideRuntimeChecks.java", ROOT / "src/verification/java/GuideDataChecks.java",
                 ROOT / "src/verification/java/GuideClientChecks.java", ROOT / "src/verification/java/yzui/audit/GuideMixinChecks.java", ROOT / "src/verification/java/yzui/audit/YzuiMixinService.java"]
        subprocess.run([str(binary / "javac"), "--release", "25", "-encoding", "UTF-8", "-proc:none", "-cp", classpath,
                        "-d", str(output), *map(str, files)], check=True)
        print(f"真实依赖隔离编译通过：{len(production)} 个手册及接入源文件。", flush=True)
        subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", classpath, "GuideRuntimeChecks"], cwd=temporary, check=True)
        subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", classpath, "GuideClientChecks"], cwd=temporary, check=True)
        data = ROOT / "src/main/resources/data/youzaiworldcore/guide_book"
        if data.is_dir(): subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", classpath, "GuideDataChecks", str(data)], cwd=temporary, check=True)
        for name, package, mixins in [
            ("guide-client.mixins.json", "top.csituka.youzaiworldcore.mixin.client", ["GuideBookKeyMixin", "InventoryHudMixin"]),
            ("guide-server.mixins.json", "top.csituka.youzaiworldcore.mixin.guidebook",
             ["GuideAdvancementMixin", "GuideCraftingMixin", "GuideInventoryMixin", "GuidePickupMixin"]),
        ]:
            (output / name).write_text(json.dumps({"required": True, "minVersion": "0.8", "compatibilityLevel": "JAVA_25",
                                                  "package": package, "mixins": mixins, "injectors": {"defaultRequire": 1}}))
        for service in ("IMixinService", "IGlobalPropertyService"):
            path = output / ("META-INF/services/org.spongepowered.asm.service." + service)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text("yzui.audit.YzuiMixinService\n")
        subprocess.run([str(binary / "java"), "-XX:-UsePerfData", "-cp", classpath, "yzui.audit.GuideMixinChecks"], cwd=temporary, check=True)
        names = json.loads((ROOT / "src/client/resources/youzaiworldcore.client.mixins.json").read_text())["client"]
        assert "GuideBookKeyMixin" in names
        keys = set(json.loads((ROOT / "src/main/resources/assets/youzaiworldcore/lang/zh_cn.json").read_text()))
        guide_keys = {key for key in keys if key.startswith("guide_book.youzaiworldcore.")}
        for path in (ROOT / "src/main/resources/assets/youzaiworldcore/lang").glob("*.json"):
            assert guide_keys <= set(json.loads(path.read_text())), path
        print("按键 Mixin 注册与十种语言文案检查通过。", flush=True)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f"指引运行验证失败，退出码 {error.returncode}，原因见上方输出。") from None
