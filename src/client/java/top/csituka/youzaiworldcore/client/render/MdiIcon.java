package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** MDI 图标统一入口。只缓存单个码点的排版信息，字形纹理由原版按需烘焙并随资源包重载。 */
@SuppressWarnings("null")
public final class MdiIcon {
    // 字体的上升部为 7/8 em，与原版 GUI 字形基线一致，正方形视口无需逐图标补偿。
    private static final float EM = 8;
    private static final Style STYLE = Style.EMPTY.withFont(YzuiTypography.MDI);

    public static final MdiIcon WORLD = of("earth");
    public static final MdiIcon MAIL = of("email-outline");
    public static final MdiIcon LEVEL = of("chart-bar");
    public static final MdiIcon ACCOUNT = of("account-circle-outline");
    public static final MdiIcon LOCK = of("lock-outline");
    public static final MdiIcon REGISTER = of("account-plus-outline");
    public static final MdiIcon CROWN = of("crown-outline");
    public static final MdiIcon SETTINGS = of("cog-outline");
    public static final MdiIcon OPEN_IN_NEW = of("open-in-new");
    public static final MdiIcon WEBSITE = of("web");
    public static final MdiIcon BOOK = of("book-open-page-variant-outline");
    public static final MdiIcon EVENTS = of("calendar-month-outline");
    public static final MdiIcon SURVEY = of("clipboard-text-outline");
    public static final MdiIcon REPORT = of("alert-octagon-outline");
    public static final MdiIcon ADMIN = of("shield-account-outline");
    public static final MdiIcon HOME = of("home-outline");
    public static final MdiIcon GAME = of("gamepad-variant-outline");
    public static final MdiIcon BUILD = of("hammer-wrench");
    public static final MdiIcon COMMAND = of("console");
    public static final MdiIcon PORTAL = of("transit-connection-variant");
    public static final MdiIcon CLOSE = of("close");
    public static final MdiIcon BACK = of("arrow-left");
    public static final MdiIcon MAP = of("map-outline");
    public static final MdiIcon EXIT = of("logout");
    public static final MdiIcon CHEVRON_LEFT = of("chevron-left");
    public static final MdiIcon CHEVRON_RIGHT = of("chevron-right");
    public static final MdiIcon COPY = of("content-copy");
    public static final MdiIcon SHARE = of("share-variant-outline");
    public static final MdiIcon EDIT = of("pencil-outline");
    public static final MdiIcon TRASH = of("trash-can-outline");
    public static final MdiIcon CHECK = of("check");
    public static final MdiIcon PLUS = of("plus");
    public static final MdiIcon MINUS = of("minus");
    public static final MdiIcon PIN = of("map-marker-outline");
    public static final MdiIcon ROUTE = of("map-marker-path");
    public static final MdiIcon TARGET = of("crosshairs-gps");
    public static final MdiIcon NAVIGATE = of("navigation-variant-outline");
    public static final MdiIcon STOP = of("stop");
    public static final MdiIcon EYE = of("eye-outline");
    public static final MdiIcon EYE_OFF = of("eye-off-outline");
    public static final MdiIcon ARROW_UP = of("arrow-up");
    public static final MdiIcon ARROW_DOWN = of("arrow-down");
    public static final MdiIcon ARROW_RIGHT = of("arrow-right");
    public static final MdiIcon CHEVRON_DOWN = of("chevron-down");
    public static final MdiIcon CHEVRON_UP = of("chevron-up");
    public static final MdiIcon SEARCH = of("magnify");
    public static final MdiIcon NOTE = of("music-note");
    public static final MdiIcon QUEUE = of("playlist-music-outline");
    public static final MdiIcon HISTORY = of("history");
    public static final MdiIcon HEART = of("heart-outline");
    public static final MdiIcon LYRICS = of("text-box-outline");
    public static final MdiIcon PLAY = of("play");
    public static final MdiIcon NEXT = of("skip-next");
    public static final MdiIcon PAUSE = of("pause");
    public static final MdiIcon VOLUME = of("volume-high");
    public static final MdiIcon PLAYERS = of("account-multiple-outline");
    public static final MdiIcon RADAR = of("radar");
    public static final MdiIcon DIMENSION = of("layers-outline");
    public static final MdiIcon SWAP = of("swap-horizontal");
    public static final MdiIcon STAR = of("star");
    public static final MdiIcon MORE = of("dots-horizontal");
    public static final MdiIcon LIST = of("format-list-bulleted");
    public static final MdiIcon REFRESH = of("refresh");
    public static final MdiIcon REWARD = of("gift-outline");
    public static final MdiIcon NOTICE = of("bullhorn-outline");
    public static final MdiIcon SEND = of("send");
    public static final MdiIcon MAIL_OPEN = of("email-open-outline");
    public static final MdiIcon BOOK_OFF = of("book-off-outline");
    public static final MdiIcon BEACON = of("pyramid");
    public static final MdiIcon CIRCLE = of("circle-outline");
    public static final MdiIcon NAV_ARROW = of("navigation");
    public static final MdiIcon CHECK_CIRCLE = of("check-circle-outline");
    public static final MdiIcon ERROR = of("alert-circle-outline");
    public static final MdiIcon RENAME = of("rename-box-outline");
    public static final MdiIcon RECYCLE = of("recycle");
    public static final MdiIcon ATTACHMENT = of("paperclip");
    public static final MdiIcon BELL = of("bell-outline");

    private final String name;
    private final FormattedCharSequence glyph;

    private MdiIcon(String name) {
        this.name = name;
        this.glyph = FormattedCharSequence.codepoint(MdiFont.codepoint(name), STYLE);
    }

    /** 可按完整库中任意名称创建图标；固定用途应在控件初始化时取一次。 */
    public static MdiIcon of(String name) {
        return new MdiIcon(name);
    }

    /** 按实际可用区域居中，窄控件取短边限宽，不改变点击区。 */
    public void renderCentered(GuiGraphicsExtractor g, float x, float y, float width, float height, int color) {
        renderAt(g, x + width / 2, y + height / 2, MdiFont.sizeFor(width, height), 0, color);
    }

    /** 独立标记、列表或开关内部已经预留的正方形图标槽。 */
    public void render(GuiGraphicsExtractor g, float x, float y, float size, int color) {
        renderAt(g, x + size / 2, y + size / 2, size, 0, color);
    }

    /** 绕图标中心旋转，使用弧度；下拉箭头和地图朝向与各自的动画共用角度。 */
    public void renderAt(GuiGraphicsExtractor g, float cx, float cy, float size, float radians, int color) {
        if (!(size > 0) || (color >>> 24) == 0) return;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(cx, cy);
            if (radians != 0) pose.rotate(radians);
            pose.scale(size / EM, size / EM);
            g.text(Minecraft.getInstance().font, glyph, -4, -4, color, false);
        } finally {
            pose.popMatrix();
        }
    }

    @Override
    public String toString() {
        return name;
    }
}
