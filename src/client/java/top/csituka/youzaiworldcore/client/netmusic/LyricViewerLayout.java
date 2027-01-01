package top.csituka.youzaiworldcore.client.netmusic;

/** 参考 SPlayer FullPlayer 的封面、歌词双栏和纯歌词视图。绘制与鼠标命中共用同一帧的坐标。 */
record LyricViewerLayout(int coverX, int coverY, int coverSize, float textLeft, int top, float textWidth, int bottom,
                         boolean canSplit, float titleScale, float alignment, int column, float coverTravel) {
    private static final float COVER_FADE_END = 0.72f;
    private static final float COVER_SHRINK = 0.12f;

    static LyricViewerLayout fit(MusicMenuLayout menu, float scale, float pure) {
        int w = menu.width(), top = 37, bottom = menu.playerY() - 14, h = bottom - top;
        int span = Math.min(w - 32, Math.min(1440, Math.round(menu.height() * 1.75f)));
        boolean split = Math.round(w * scale) >= 480 && h >= 160 && span >= 420;
        int full = Math.min(span, Math.max(280, Math.round(h * 1.45f)));
        if (!split) {
            return new LyricViewerLayout(0, 0, 0, (w - full) / 2f, top, full, bottom, false, 1f, 1f, capacity(full, h), 0);
        }
        int left = (w - span) / 2;
        float title = Math.clamp(h / 180f, 1.15f, 2.1f);
        int caption = 29 + Math.round(title * 9);
        int size = Math.min(Math.round(span * 0.36f), h - caption - 8);
        int x = left + (Math.round(span * 0.44f) - size) / 2;
        int y = top + (h - size - caption) / 2;
        int lyrics = left + Math.round(span * 0.49f);
        int normal = w - left - lyrics;
        // 两种模式按共同可容纳的字宽分行，过渡期间不重复测量和重排整列。
        int column = Math.min(capacity(normal, h), capacity(full, h));
        // 预先算好封面消失时要让出的宽度，整段按同一进度滑动，横向长句也不会盖住封面。
        float shift = (w - full) / 2f - lyrics;
        float limit = lyrics + shift * COVER_FADE_END - 8;
        float travel = Math.max(size * 0.05f, x + size * (1 - COVER_SHRINK) - limit);
        return new LyricViewerLayout(x, y, size, lyrics + shift * pure, top,
                normal + (full - normal) * pure, bottom, true, title, pure, column, travel);
    }

    private static int capacity(int width, int height) {
        return (int) (width / scale(width, height)) - 10;
    }

    private static float scale(float width, int height) {
        return Math.clamp(Math.min(width / 176f, height / 151f), 1f, 3.4f);
    }

    float coverProgress() { return Math.min(1, alignment / COVER_FADE_END); }
    float coverShrink() { return COVER_SHRINK * coverProgress(); }
    float scale() { return scale(textWidth, bottom - top); }
    int left() { return Math.round(textLeft); }
    int width() { return Math.round(textWidth); }
    boolean centered() { return alignment == 1; }
    int titleY() { return coverY + coverSize + 11; }
    int artistY() { return titleY() + Math.round(9 * titleScale) + 4; }
    int centerY() { return (top + bottom) / 2; }

    boolean contains(double x, double y) {
        return x >= textLeft && x < textLeft + textWidth && y >= top && y < bottom;
    }
}
