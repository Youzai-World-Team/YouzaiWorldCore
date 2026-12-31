package top.csituka.youzaiworldcore.client.pickup.display;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.pickup.SubtitleCaptureHandler.Direction;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 右下角声音字幕。一行只绘制一次背景，方向、文字与底色一起进出。 */
@SuppressWarnings("null")
public final class SubtitleDisplayEntry extends DisplayEntry<Void> {
    private static final int ICON = 10;
    private Direction direction;

    /** 显示时长沿用声音事件提供的 tick 数，动画按帧采样。 */
    public SubtitleDisplayEntry(Component text, Direction direction, int displayTime) {
        super(null, 0, displayTime);
        this.displayComponent = text;
        this.direction = direction;
    }

    @Override public Object getKey() { return displayComponent.getString(); }

    @Override
    public void mergeWith(DisplayEntry<?> other) {
        if (!(other instanceof SubtitleDisplayEntry sound)) return;
        direction = sound.direction;
        refreshDisplay(sound.remainingTicks);
    }

    @Override
    protected void renderSprite(GuiGraphicsExtractor g, int x, int y, int alpha) {
        var icon = switch (direction) {
            case LEFT -> MdiIcon.CHEVRON_LEFT;
            case RIGHT -> MdiIcon.CHEVRON_RIGHT;
            case FORWARD -> MdiIcon.CHEVRON_UP;
            case BEHIND -> MdiIcon.CHEVRON_DOWN;
            case NONE -> MdiIcon.VOLUME;
        };
        int inset = (ICON_SIZE - ICON) / 2;
        icon.render(g, x + inset, y + inset, ICON, YzuiTheme.alpha(YzuiTheme.primary(), alpha / 255f));
    }

    @Override public boolean equals(Object obj) {
        return this == obj || obj instanceof SubtitleDisplayEntry other && getKey().equals(other.getKey());
    }

    @Override public int hashCode() { return getKey().hashCode(); }
}
