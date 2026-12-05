package top.csituka.youzaiworldcore.client.netmusic;

/** 音乐工作区的逻辑坐标；小窗口改用顶部导航，给歌曲列表保留宽度。 */
record MusicMenuLayout(int x, int y, int width, int height, int navigationWidth, boolean horizontal) {
    static MusicMenuLayout fit(int screenWidth, int screenHeight) {
        int width = Math.min(800, Math.max(1, screenWidth - 12));
        int height = Math.min(480, Math.max(1, screenHeight - 12));
        boolean horizontal = height < 330;
        int navigation = horizontal ? 0 : width < 560 ? 42 : 128;
        return new MusicMenuLayout((screenWidth - width) / 2, (screenHeight - height) / 2,
                width, height, navigation, horizontal);
    }

    int contentX() { return x + navigationWidth + 12; }
    int contentWidth() { return width - navigationWidth - 24; }
    int bodyY() { return y + (horizontal ? 56 : 70); }
    int playerHeight() { return height < 280 ? 50 : 58; }
    int playerY() { return y + height - playerHeight(); }
    int footerY() { return playerY() - 33; }
    int rowStep() { return height < 280 ? 25 : 31; }
    boolean rail() { return navigationWidth > 0 && navigationWidth < 80; }
}
