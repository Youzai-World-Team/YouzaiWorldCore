package top.csituka.youzaiworldcore.client.map;

import top.csituka.youzaiworldcore.client.render.MdiIcon;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.map.MapWaypointGroup;
import top.csituka.youzaiworldcore.map.MapWaypointIcon;

/** 分组只持久化原有标识，实际图形由客户端统一解析。 */
public final class MapGroupIcons {
    private static final MdiIcon MINERALS = MdiIcon.of("pickaxe");
    private static final MdiIcon COMBAT = MdiIcon.of("sword-cross");
    private static final MdiIcon RUINS = MdiIcon.of("pillar");
    private static final MdiIcon COLLECTIBLES = MdiIcon.of("treasure-chest");
    private static final MdiIcon DEATH = MdiIcon.of("skull-outline");

    private MapGroupIcons() {
    }

    /** 管理器、提示、搜索及辅助朗读共用名称；内置分组随客户端语言变化。 */
    @SuppressWarnings("null")
    public static Component label(MapWaypointGroup group) {
        return group.editable() ? Component.literal(group.name())
                : MapTexts.text(group.equals(MapWaypointGroup.DEATH) ? "category.death" : "ungrouped");
    }

    /** 在分组行预留的图标槽中居中显示。 */
    public static void render(GuiGraphicsExtractor g, MapWaypointGroup group, int x, int y, int size, int color) {
        render(g, group.icon(), x, y, size, color);
    }

    /** 图标库、分组管理器和提示共用一份映射。 */
    public static void render(GuiGraphicsExtractor g, MapWaypointIcon icon, int x, int y, int size, int color) {
        MdiIcon glyph = switch (icon) {
            case MINERALS -> MINERALS;
            case COMBAT -> COMBAT;
            case RUINS -> RUINS;
            case STARRED -> MdiIcon.STAR;
            case COLLECTIBLES -> COLLECTIBLES;
            case BUILDINGS -> MdiIcon.HOME;
            case OTHER -> MdiIcon.MORE;
            case DEATH -> DEATH;
        };
        glyph.renderCentered(g, x, y, size, size, color);
    }
}
