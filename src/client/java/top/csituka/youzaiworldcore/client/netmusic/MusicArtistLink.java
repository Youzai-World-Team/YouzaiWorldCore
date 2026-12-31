package top.csituka.youzaiworldcore.client.netmusic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiScrollButton;

/** 歌手署名只在可见文字范围内响应点击，沿用列表的裁切和键盘导航。 */
@SuppressWarnings("null")
final class MusicArtistLink extends YzuiScrollButton {
    MusicArtistLink(int x, int y, int w, int top, int bottom, String label, String hint, Runnable action) {
        super(x, y, w, 12, Component.literal(label), action, top, bottom);
        setTooltip(Tooltip.create(Component.literal(hint)));
    }

    @Override
    protected void drawRow(GuiGraphicsExtractor g, int mx, int my, float delta) {
        boolean highlight = active && (isMouseOver(mx, my) || isFocused());
        var font = Minecraft.getInstance().font;
        YzuiTheme.label(g, font, getMessage(), getX(), getY() + 1, getWidth(),
                highlight ? YzuiTheme.primary() : YzuiTheme.textMuted(), false);
        if (highlight) g.fill(getX(), getBottom() - 1, getRight(), getBottom(), YzuiTheme.primary());
    }
}
