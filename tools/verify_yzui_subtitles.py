"""隔离运行声音捕获与三类字幕绘制，记录底板、图文布局、颜色和模型变换。"""

import argparse
from pathlib import Path
import subprocess
import tempfile
from verify_logging import java_bin

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / 'src/client/java/top/csituka/youzaiworldcore/client'
P = 'top.csituka.youzaiworldcore'
C = P + '.client'

STUBS = {
    'org.jspecify.annotations.NonNull': '@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE) public @interface NonNull {}',
    'net.minecraft.ChatFormatting': 'public enum ChatFormatting { WHITE, YELLOW, AQUA, LIGHT_PURPLE, GREEN }',
    'net.minecraft.network.chat.Component': '''
public class Component {
    protected String value;
    public net.minecraft.ChatFormatting style;
    public Component(String s) { value = s; }
    public static MutableComponent literal(String s) { return new MutableComponent(s); }
    public MutableComponent copy() { return literal(value); }
    public String getString() { return value; }
    public Component getVisualOrderText() { return this; }
}''',
    'net.minecraft.network.chat.MutableComponent': '''
public class MutableComponent extends Component {
    public MutableComponent(String s) { super(s); }
    public MutableComponent append(Component s) {
        if (value.isEmpty()) style = s.style;
        value += s.value;
        return this;
    }
    public MutableComponent withStyle(net.minecraft.ChatFormatting f) { style = f; return this; }
}''',
    'net.minecraft.resources.Identifier': '''
public record Identifier(String path) {
    public static Identifier fromNamespaceAndPath(String namespace, String path) { return new Identifier(path); }
}''',
    'net.minecraft.client.renderer.RenderPipelines': 'public class RenderPipelines { public static final Object GUI_TEXTURED = new Object(); }',
    'net.minecraft.world.item.Rarity': 'public enum Rarity { COMMON, UNCOMMON, RARE, EPIC }',
    'net.minecraft.world.item.ItemStack': '''
import net.minecraft.network.chat.Component;
public record ItemStack(String getItem, Rarity getRarity, boolean isEnchanted) {
    public static boolean isSameItem(ItemStack a, ItemStack b) { return a.getItem.equals(b.getItem); }
    public boolean isEmpty() { return getItem.isEmpty(); }
    public Component getHoverName() { return Component.literal(getItem); }
}''',
    C+'.hud.CachedItemRenderer': '''
public class CachedItemRenderer {
    public void render(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack item,
            int x, int y, float opacity) {
        var p = g.pose();
        g.icon = item.getItem();
        g.iconX = Math.round(p.x + p.scale * x);
        g.iconY = Math.round(p.y + p.scale * y);
        g.iconSize = Math.round(p.scale * 16);
        g.iconAlpha = Math.round(255 * opacity);
    }
}''',
    'net.minecraft.client.gui.GuiGraphicsExtractor': '''
public class GuiGraphicsExtractor {
    public int cards, width, height, cardX, cardY, iconAlpha, iconX, iconY, iconSize, textX, textY;
    public float backgroundAlpha, textAlpha;
    public net.minecraft.ChatFormatting style;
    public String icon, text;
    private final Pose pose = new Pose();
    public Pose pose() { return pose; }
    public static class Pose {
        public float x, y, scale = 1;
        public int depth;
        public void pushMatrix() { depth++; }
        public void popMatrix() { depth--; x = y = 0; scale = 1; }
        public void translate(float dx, float dy) { x += dx * scale; y += dy * scale; }
        public void scale(float sx, float sy) {
            if (sx != sy) throw new AssertionError("模型变形");
            scale *= sx;
        }
    }
    public void blit(Object pipeline, net.minecraft.resources.Identifier id, int x, int y, float u, float v,
            int w, int h, int tw, int th, int color) {
        if (w != h || w != tw || h != th || u != 0 || v != 0) throw new AssertionError("经验图标裁切");
        icon = id.path(); iconX = x; iconY = y; iconSize = w; iconAlpha = color >>> 24;
    }
}''',
    'net.minecraft.client.Minecraft': '''
import net.minecraft.world.phys.Vec3;
public class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    public static Minecraft getInstance() { return INSTANCE; }
    public final Player player = new Player();
    public final Font font = new Font();
    public static class Player {
        public float yaw;
        public Vec3 position() { return new Vec3(0, 0, 0); }
        public float getYRot() { return yaw; }
    }
    public static class Font {
        public int lineHeight = 9;
        public int width(net.minecraft.network.chat.Component c) { return c.getString().length() * 9; }
    }
}''',
    'net.minecraft.world.phys.Vec3': '''
public class Vec3 {
    public final double x, y, z;
    public Vec3(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
}''',
    'net.minecraft.client.resources.sounds.SoundInstance': 'public record SoundInstance(double getX, double getY, double getZ, boolean isRelative) {}',
    'net.minecraft.client.sounds.WeighedSoundEvents': 'public record WeighedSoundEvents(net.minecraft.network.chat.Component getSubtitle) {}',
    'net.minecraft.client.sounds.SoundEventListener': '''
public interface SoundEventListener {
    void onPlaySound(net.minecraft.client.resources.sounds.SoundInstance s, WeighedSoundEvents e, float range);
}''',
    'net.minecraft.client.sounds.SoundManager': '''
public class SoundManager {
    public void addListener(SoundEventListener l) {}
    public void removeListener(SoundEventListener l) {}
}''',
    P+'.util.LogValues': 'public class LogValues { public static float decimal(float v, int p) { return v; } }',
    P+'.util.DebugLogger': '''
public class DebugLogger {
    public static final DebugLogger CLIENT = new DebugLogger();
    public static final int LEVEL_DEBUG = 3;
    public boolean isEnabled(int level) { return false; }
    public void trace(Object... args) {}
    public void debug(Object... args) {}
}''',
    C+'.animation.GuiAnimationController': '''
public class GuiAnimationController {
    public static boolean enabled = true;
    public static boolean isEnabled() { return enabled; }
}''',
    C+'.pickup.DrawEntriesHandler': '''
import top.csituka.youzaiworldcore.client.pickup.display.SubtitleDisplayEntry;
public class DrawEntriesHandler {
    public static final DrawEntriesHandler INSTANCE = new DrawEntriesHandler();
    public SubtitleDisplayEntry entry;
    public void addEntry(Object key, SubtitleDisplayEntry next) { entry = next; }
}''',
    C+'.render.MdiIcon': '''
public enum MdiIcon {
    CHEVRON_LEFT, CHEVRON_RIGHT, CHEVRON_UP, CHEVRON_DOWN, VOLUME;
    public void render(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int size, int color) {
        g.icon = name(); g.iconX = x; g.iconY = y; g.iconSize = size; g.iconAlpha = color >>> 24;
    }
}''',
    C+'.render.YzuiTheme': '''
import net.minecraft.client.gui.GuiGraphicsExtractor;
public class YzuiTheme {
    public static int text() { return -1; }
    public static int primary() { return -1; }
    public static int alpha(int color, float value) { return Math.round(value * 255) << 24; }
    public static boolean frosted() { return false; }
    public static void hudCard(Object... args) { throw new AssertionError("多余的外层卡片"); }
    public static void hudLabel(Object... args) { throw new AssertionError("文字嵌套了第二层底色"); }
    public static void hudTextCard(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        g.cards++; g.cardX = x; g.cardY = y; g.width = w; g.height = h; g.backgroundAlpha = opacity;
    }
    public static void hudText(GuiGraphicsExtractor g, Object font, net.minecraft.network.chat.Component text,
            int x, int y, int color, float opacity) {
        g.text = text.getString(); g.style = text.style; g.textX = x; g.textY = y; g.textAlpha = opacity;
    }
}''',
}

CHECK = '''
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.pickup.*;
import top.csituka.youzaiworldcore.client.pickup.display.*;
public class SubtitleChecks {
    private static int checks;
    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
        checks++;
    }
    private static SubtitleDisplayEntry sound(float yaw, double x, double z, boolean relative) {
        Minecraft.getInstance().player.yaw = yaw;
        SubtitleCaptureHandler.INSTANCE.onPlaySound(new SoundInstance(x, 10, z, relative),
                new WeighedSoundEvents(Component.literal("脚步声")), 16);
        return DrawEntriesHandler.INSTANCE.entry;
    }
    private static void draw(DisplayEntry<?> entry, String icon, String text, ChatFormatting style) {
        var g = new GuiGraphicsExtractor();
        entry.render(g, 30, 20, 123);
        check(g.cards == 1 && g.height == 16 && g.width == entry.getWidth(), "一行只有一块底板");
        check(g.cardX == 30 && g.cardY == 21 && g.textY == 25, "行内垂直居中");
        check(g.icon.equals(icon) && g.text.equals(text) && g.style == style, "图标、正文与颜色");
        check(g.iconSize == (entry instanceof SubtitleDisplayEntry ? 10 : 12)
                && g.iconX * 2 + g.iconSize == 80 && g.iconY * 2 + g.iconSize == 58, "图标居中");
        check(g.pose().depth == 0 && g.pose().scale == 1, "模型变换不影响后续绘制");
        check(g.textX == 48 && g.iconX + g.iconSize < g.textX
                && g.textX + 9 * text.length() + 6 == g.cardX + g.width, "图文间距和右侧留白");
        check(g.iconAlpha == 123 && g.textAlpha == g.backgroundAlpha && g.textAlpha == 123 / 255f, "三者同步淡入");
    }
    private static void draw(SubtitleDisplayEntry entry, String icon) {
        draw(entry, icon, "脚步声", null);
    }
    private static float sample(DisplayEntry<?> entry, int ms) throws Exception {
        var f = DisplayEntry.class.getDeclaredField("started");
        f.setAccessible(true);
        f.setLong(entry, System.nanoTime() - ms * 1_000_000L);
        return entry.getFadeAlpha();
    }
    public static void main(String[] args) throws Exception {
        var entry = sound(0, 4, 0, false);
        draw(entry, "CHEVRON_LEFT");
        draw(sound(0, -4, 0, false), "CHEVRON_RIGHT");
        draw(sound(0, 0, 4, false), "CHEVRON_UP");
        draw(sound(90, 4, 0, false), "CHEVRON_DOWN");
        draw(sound(90, 0, 4, true), "VOLUME");
        draw(sound(10, 0, 0, false), "VOLUME");
        check(sample(entry, 40) > 0 && entry.getMoveOffset() > 0, "入场滑动");
        check(sample(entry, 300) == 1 && entry.getMoveOffset() == 0, "入场稳定");
        for (int i = 0; i < 42; i++) entry.tick();
        entry.mergeWith(sound(0, -4, 0, false));
        check(entry.getRelativeRemainingTime() == 1 && entry.getFadeAlpha() == 1, "重复声音续时不闪烁");
        draw(entry, "CHEVRON_RIGHT");
        for (int i = 0; i < 60; i++) entry.tick();
        entry.startMovingOut();
        float alpha = sample(entry, 100);
        check(alpha > 0.45 && alpha < 0.55 && entry.getMoveOffset() == 6, "退出中间帧");
        entry.mergeWith(sound(0, 0, 4, false));
        check(!entry.isMovingOut() && Math.abs(sample(entry, 0) - alpha) < 0.02, "中途恢复从原亮度续播");
        check(sample(entry, 300) == 1, "恢复到稳定显示");
        entry.startMovingOut();
        check(sample(entry, 210) == 0 && entry.getMoveOffset() == 12, "退出完全透明");
        var grass = new ItemStack("草方块", Rarity.COMMON, false);
        var item = new ItemDisplayEntry(grass, 1, 80);
        draw(item, "草方块", "草方块", ChatFormatting.WHITE);
        check(sample(item, 40) > 0 && item.getMoveOffset() > 0, "拾取随整行入场");
        check(sample(item, 300) == 1, "拾取稳定显示");
        for (int i = 0; i < 52; i++) item.tick();
        var more = new ItemDisplayEntry(grass, 3, 80);
        check(item.getKey().equals(more.getKey()), "同类物品按原键合并");
        item.mergeWith(more);
        draw(item, "草方块", "草方块 ×4", ChatFormatting.WHITE);
        check(item.getRelativeRemainingTime() == 1 && item.getFadeAlpha() == 1, "连续拾取只续时");
        for (int i = 0; i < 80; i++) item.tick();
        item.startMovingOut();
        alpha = sample(item, 100);
        item.mergeWith(more);
        check(!item.isMovingOut() && Math.abs(sample(item, 0) - alpha) < 0.02, "退场时拾取平滑恢复");
        draw(item, "草方块", "草方块 ×7", ChatFormatting.WHITE);
        var rare = new ItemDisplayEntry(new ItemStack("附魔书", Rarity.RARE, true), 2, 80);
        draw(rare, "附魔书", "附魔书 ×2", ChatFormatting.AQUA);
        var xp = new ExperienceDisplayEntry(5, 80);
        xp.mergeWith(new ExperienceDisplayEntry(12, 80));
        draw(xp, "textures/gui/experience_orb.png", "经验 +17", ChatFormatting.GREEN);
        for (int i = 0; i < 80; i++) xp.tick();
        xp.startMovingOut();
        for (int i = 0; i < 4; i++) {
            check(!xp.shouldDiscard(), "退场动画保留四个游戏刻");
            xp.tick();
            xp.startMovingOut();
        }
        check(xp.shouldDiscard(), "经验提示按期移除");
        GuiAnimationController.enabled = false;
        item = new ItemDisplayEntry(grass, 1, 80);
        check(item.getFadeAlpha() == 1 && item.getMoveOffset() == 0, "关闭动画时物品立即显示");
        draw(item, "草方块", "草方块", ChatFormatting.WHITE);
        entry = sound(0, 0, 4, false);
        check(entry.getFadeAlpha() == 1 && entry.getMoveOffset() == 0, "关闭动画直接显示");
        for (int i = 0; i < 60; i++) entry.tick();
        entry.startMovingOut();
        check(entry.shouldDiscard() && entry.getFadeAlpha() == 0, "关闭动画直接移除");
        System.out.println("声音、物品和经验字幕的底板、图文、动效、合并与静态模式通过，共 " + checks + " 项断言。");
    }
}
'''


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java-home', type=Path)
    binary = java_bin(parser.parse_args().java_home)
    with tempfile.TemporaryDirectory(prefix='yzwc-subtitles-') as directory:
        out = Path(directory)
        sources = [CLIENT / source for source in (
            'animation/YzuiSpring.java', 'pickup/SubtitleCaptureHandler.java',
            'pickup/display/DisplayEntry.java', 'pickup/display/SubtitleDisplayEntry.java',
            'pickup/display/ItemDisplayEntry.java', 'pickup/display/ExperienceDisplayEntry.java')]
        for name, source in STUBS.items():
            path = out / (name.replace('.', '/') + '.java')
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text('package ' + name.rpartition('.')[0] + ';\n' + source)
            sources.append(path)
        driver = out / 'SubtitleChecks.java'
        driver.write_text(CHECK)
        subprocess.run([str(binary / 'javac'), '--release', '25', '-encoding', 'UTF-8', '-d', str(out),
                        *map(str, sources), str(driver)], check=True)
        subprocess.run([str(binary / 'java'), '-cp', str(out), 'SubtitleChecks'], check=True)


if __name__ == '__main__':
    main()
