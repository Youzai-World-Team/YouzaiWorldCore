package top.csituka.youzaiworldcore.client.render;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;

/** 启动窗口和游戏共用的完整 MDI 名称索引。此处不能依赖尚未初始化的 Minecraft。 */
public final class MdiFont {
    private static final String BASE = "/assets/youzaiworldcore/font/mdi";
    public static final String RESOURCE = BASE + ".ttf";
    private static final Properties NAMES = new Properties();

    static {
        try (var input = MdiFont.class.getResourceAsStream(BASE + ".properties")) {
            if (input == null) throw new IllegalStateException("缺少 MDI 图标索引");
            NAMES.load(input);
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取 MDI 图标索引", error);
        }
    }

    private MdiFont() { }

    /** 支持官方名称（如 map-marker）及带 mdi- 前缀的名称。图标位于补充私用区，不能截成 char。 */
    public static int codepoint(String name) {
        String hex = NAMES.getProperty(name.startsWith("mdi-") ? name.substring(4) : name);
        if (hex == null) throw new IllegalArgumentException("未知 MDI 图标：" + name);
        return Integer.parseInt(hex, 16);
    }

    /** 对应小号 16/10、常规 20/12；小于标准尺寸的控件仍在每边留出至少两个单位。 */
    public static float sizeFor(float width, float height) {
        float edge = Math.min(width, height);
        // 8 × 6 倍采样时，个别图形的栅格边界向两侧各扩展 1 像素。
        float safe = (edge - 4) * 48 / 50;
        return Math.max(0, Math.min(12, Math.min(edge * 0.625f, safe)));
    }
}
