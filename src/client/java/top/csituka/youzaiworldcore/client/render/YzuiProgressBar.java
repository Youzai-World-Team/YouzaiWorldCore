package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 游戏加载遮罩和音乐播放器共用的 MD3 Expressive 波浪进度条。 */
public final class YzuiProgressBar {
    private YzuiProgressBar() {}

    /** 以轨道左端和水平中线定位，不依赖字体、贴图或加载界面的初始化。 */
    public static void draw(GuiGraphicsExtractor g, float x, float cy, float width, LoadingProgress.Frame frame, float alpha) {
        var palette = YzuiTheme.palette();
        int tint = YzuiTheme.alpha(palette.primary(), alpha);
        float remaining = width - frame.track();
        if (remaining > 0) {
            RoundedRect.pill(g, x + frame.track(), cy - 1, remaining, 2, YzuiTheme.alpha(palette.secondaryContainer(), alpha));
            float dot = frame.stop();
            RoundedRect.pill(g, x + width - dot, cy - dot / 2, dot, dot, tint);
        }
        if (frame.amplitude() > 0 && frame.end() > 3 && (Object) g instanceof YzuiWave.Canvas canvas)
            canvas.youzaiworldcore$wave(x, cy, frame, tint);
        else if (frame.end() > 0)
            RoundedRect.pill(g, x, cy - 1, frame.end(), 2, tint);
    }
}
