package top.csituka.youzaiworldcore.client.pickup.display;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiSpring;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/**
 * 右下角的物品、经验与声音字幕共用一行布局和进退动画。
 * 每行只绘制一块底板，图标和文字跟随整行移动与淡入淡出。
 *
 * @param <T> 图标需要的条目数据，没有额外数据时使用 Void
 */
@SuppressWarnings("null")
public abstract class DisplayEntry<T> {

    /** 含上下行间距的行高。 */
    public static final int ELEMENT_HEIGHT = 18;

    protected static final int ICON_SIZE = 12;
    private static final int CARD_HEIGHT = 16;
    private static final int ICON_LEFT = 4;
    private static final int TEXT_LEFT = ICON_LEFT + ICON_SIZE + 2;
    private static final int PADDING_RIGHT = 6;
    private static final int EXIT_TICKS = 4;

    protected final T data;
    protected int displayAmount;
    protected Component displayComponent;
    protected int remainingTicks;
    private final int maxDisplayTime;

    private boolean movingOut;
    private int exitTicks;
    private long started = System.nanoTime();
    private float from, visibility;

    /** 子类在设置条目数据后构造带样式的正文。 */
    protected DisplayEntry(T data, int amount, int displayTime) {
        this.data = data;
        this.displayAmount = amount;
        this.remainingTicks = displayTime;
        this.maxDisplayTime = displayTime;
    }

    /** 获取用于合并同类条目的键。 */
    public abstract Object getKey();

    /** 合并同类条目并刷新显示时间。 */
    public abstract void mergeWith(DisplayEntry<?> other);

    /** 在预留的图标区域内绘制，透明度范围为 0 到 255。 */
    protected abstract void renderSprite(GuiGraphicsExtractor graphics, int x, int y, int alpha);

    /** 按游戏刻管理显示时长，动画由渲染帧单独采样。 */
    public void tick() {
        if (remainingTicks > 0) remainingTicks--;
        if (movingOut) exitTicks++;
    }

    /** 动画关闭时直接移除到期条目。 */
    public boolean shouldDiscard() {
        return remainingTicks <= 0 && (!GuiAnimationController.isEnabled() || exitTicks >= EXIT_TICKS);
    }

    /** 从当前亮度开始退场，重复调用不会重启动画。 */
    public void startMovingOut() {
        setMovingOut(true);
    }

    /** 连续拾取或重复声音只续时，退场中再次触发时从当前亮度恢复。 */
    protected void refreshDisplay(int newRemainingTicks) {
        remainingTicks = Math.max(remainingTicks, newRemainingTicks);
        setMovingOut(false);
    }

    private void setMovingOut(boolean next) {
        if (movingOut == next) return;
        movingOut = next;
        exitTicks = 0;
        from = visibility;
        started = System.nanoTime();
    }

    /** 条目是否正在退出。 */
    public boolean isMovingOut() {
        return movingOut;
    }

    /** 获取剩余显示时间的比例。 */
    public float getRelativeRemainingTime() {
        if (maxDisplayTime <= 0) return 1.0f;
        return Math.max(0.0f, (float) remainingTicks / maxDisplayTime);
    }

    /** 采样本帧透明度，同时更新对应的滑动位置。 */
    public float getFadeAlpha() {
        if (!GuiAnimationController.isEnabled()) return visibility = movingOut ? 0 : 1;
        double elapsed = (System.nanoTime() - started) / 1e9;
        if (movingOut) {
            float t = Math.clamp((float) (elapsed * 20 / EXIT_TICKS), 0f, 1f);
            visibility = from * (1 - t * t * (3 - 2 * t));
        } else {
            visibility = from + (1 - from) * YzuiSpring.DEFAULT_EFFECTS.progress(elapsed);
        }
        return visibility;
    }

    /** 使用与本帧透明度相同的进度，向右滑动最多 12 个界面单位。 */
    public int getMoveOffset() {
        return Math.round(12 * (1 - visibility));
    }

    /** 绘制单层圆角底板、居中的图标和保留原始色相的正文。 */
    public final void render(GuiGraphicsExtractor graphics, int x, int y, int alpha) {
        var font = Minecraft.getInstance().font;
        float opacity = alpha / 255f;
        int top = y + (ELEMENT_HEIGHT - CARD_HEIGHT) / 2;
        YzuiTheme.hudTextCard(graphics, x, top, getWidth(), CARD_HEIGHT, opacity);
        renderSprite(graphics, x + ICON_LEFT, top + (CARD_HEIGHT - ICON_SIZE) / 2, alpha);
        YzuiTheme.hudText(graphics, font, displayComponent.getVisualOrderText(), x + TEXT_LEFT,
                top + (CARD_HEIGHT - font.lineHeight + 1) / 2, YzuiTheme.text(), opacity);
    }

    /** 与正文起点共用同一组边距，确保右对齐后仍有足够留白。 */
    public final int getWidth() {
        return TEXT_LEFT + Minecraft.getInstance().font.width(displayComponent) + PADDING_RIGHT;
    }

    @Override
    public abstract boolean equals(Object obj);

    @Override
    public abstract int hashCode();

    /** 物品数量和经验值使用相同的缩写规则。 */
    public String getAmountText() {
        if (displayAmount >= 1_000_000_000) {
            return String.format("%.1fB", displayAmount / 1_000_000_000.0);
        } else if (displayAmount >= 1_000_000) {
            return String.format("%.1fM", displayAmount / 1_000_000.0);
        } else if (displayAmount >= 1000) {
            return String.format("%.1fK", displayAmount / 1000.0);
        }
        return String.valueOf(displayAmount);
    }
}
