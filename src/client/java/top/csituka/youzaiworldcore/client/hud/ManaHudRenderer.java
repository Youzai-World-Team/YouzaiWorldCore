package top.csituka.youzaiworldcore.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.item.ModItems;
import top.csituka.youzaiworldcore.item.tool.FlameStaffItem;
import top.csituka.youzaiworldcore.mana.ManaManager;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 客户端魔力条与法杖蓄力条渲染器。
 *
 * <p>YZUI 启用时，魔力条位于饱食度栏上方；氧气条显示时继续向上堆叠。
 * YZUI 未启用或状态栏不可用时保留左下角布局。</p>
 */
@SuppressWarnings("null")
public final class ManaHudRenderer {

    // 左下角布局与状态栏上方布局共用同一套魔力条绘制。
    private static final int CORNER_BAR_WIDTH = 100;
    private static final int CORNER_BAR_HEIGHT = 4;
    /** YZUI 状态条相邻两行的间距，与 HealthBarMixin 保持一致。 */
    private static final int YZUI_ROW_GAP = 12;

    // 蓝条显隐动画
    private static final int SHOW_MS = 300;
    private static final int HIDE_MS = 200;
    private static final int SLIDE_DIST = 15;

    private enum AnimState { HIDDEN, SHOWING, HIDEING, VISIBLE }
    private static AnimState animState = AnimState.HIDDEN;
    private static float animProgress = 0.0f;

    // 魔力消耗缓动
    private static float displayMana = 100.0f;
    private static long lastManaDecreaseTime = 0;
    private static final int LOSS_DELAY_MS = 200;
    private static final int LOSS_SHRINK_MS = 400;

    private static long prevFrameTime = 0;

    private ManaHudRenderer() {
    }

    /**
     * 更新动画并渲染魔力条与法杖蓄力条。
     *
     * @param graphics HUD 图形提取器
     */
    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        long now = System.currentTimeMillis();
        if (prevFrameTime == 0) prevFrameTime = now;
        float deltaMs = now - prevFrameTime;
        prevFrameTime = now;
        if (deltaMs > 100) deltaMs = 16;

        int actualMana = ManaManager.getClientMana();
        boolean show = isHoldingAnyStaff(client) || actualMana < 100;

        // 蓝条显隐动画
        if (!GuiAnimationController.isEnabled()) {
            animProgress = show ? 1.0f : 0.0f;
            animState = show ? AnimState.VISIBLE : AnimState.HIDDEN;
            displayMana = actualMana;
            lastManaDecreaseTime = 0;
        } else {
            if (show && animState == AnimState.HIDDEN) {
                animState = AnimState.SHOWING;
                animProgress = 0.0f;
            } else if (!show && animState == AnimState.VISIBLE) {
                animState = AnimState.HIDEING;
            }
            if (animState == AnimState.SHOWING) {
                animProgress += deltaMs / SHOW_MS;
                if (animProgress >= 1.0f) { animProgress = 1.0f; animState = AnimState.VISIBLE; }
            } else if (animState == AnimState.HIDEING) {
                animProgress -= deltaMs / HIDE_MS;
                if (animProgress <= 0.0f) { animProgress = 0.0f; animState = AnimState.HIDDEN; }
            }
        }

        // 魔力消耗缓动
        if (GuiAnimationController.isEnabled() && actualMana < displayMana) {
            if (lastManaDecreaseTime == 0) lastManaDecreaseTime = now;
            long elapsed = now - lastManaDecreaseTime;
            if (elapsed > LOSS_DELAY_MS) {
                float t = Math.min(1.0f, (elapsed - LOSS_DELAY_MS) / (float) LOSS_SHRINK_MS);
                displayMana = actualMana + (displayMana - actualMana) * (1.0f - t);
                if (displayMana <= actualMana + 0.5f) displayMana = actualMana;
            }
        } else if (!GuiAnimationController.isEnabled() || actualMana > displayMana) {
            displayMana = actualMana;
            lastManaDecreaseTime = 0;
        } else {
            lastManaDecreaseTime = 0;
        }

        int alpha = Math.min(255, Math.max(0, (int) (animProgress * 255)));
        int slide = (int) ((1.0f - animProgress) * SLIDE_DIST);
        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();

        if (animState != AnimState.HIDDEN) {
            if (usesYzuiStatusLayout(client)) {
                int barWidth = HealthBarRenderer.BAR_WIDTH;
                int totalWidth = barWidth * 2 + HealthBarRenderer.BAR_GAP;
                int statusStartX = (sw - totalWidth) / 2;
                int foodX = statusStartX + barWidth + HealthBarRenderer.BAR_GAP;

                int rowStep = HealthBarRenderer.BAR_HEIGHT + YZUI_ROW_GAP;
                int manaY = sh - HealthBarRenderer.Y_OFFSET_FROM_BOTTOM - rowStep;
                if (client.player.getAirSupply() < client.player.getMaxAirSupply()) {
                    manaY -= rowStep;
                }

                // 从上方滑入，避免显隐动画穿过下方的饱食度栏。
                renderManaBar(graphics, foodX, manaY - slide,
                        barWidth, HealthBarRenderer.BAR_HEIGHT, alpha, actualMana);
            } else {
                renderManaBar(graphics, 4, sh - 15 + slide,
                        CORNER_BAR_WIDTH, CORNER_BAR_HEIGHT, alpha, actualMana);
            }
        }
        renderChargeBar(graphics, client, sw, sh, deltaMs);
    }

    /**
     * 判断魔力条当前是否占用 YZUI 饱食度栏上方的状态行。
     */
    static boolean isYzuiManaBarVisible() {
        return animState != AnimState.HIDDEN && usesYzuiStatusLayout(Minecraft.getInstance());
    }

    private static boolean usesYzuiStatusLayout(Minecraft client) {
        return ClientExternalSettings.usesNewLayout()
                && client.player != null
                && client.player.isAlive()
                && !client.player.isCreative()
                && !client.player.isSpectator();
    }

    private static boolean isHoldingAnyStaff(Minecraft client) {
        var main = client.player.getMainHandItem().getItem();
        var off = client.player.getOffhandItem().getItem();
        return main == ModItems.FLAME_STAFF || main == ModItems.SKY_STAR_STAFF || main == ModItems.VOID_STAFF
            || off  == ModItems.FLAME_STAFF || off  == ModItems.SKY_STAR_STAFF || off  == ModItems.VOID_STAFF;
    }

    private static void renderManaBar(GuiGraphicsExtractor g, int x, int y,
            int barWidth, int barHeight, int alpha, int mana) {
        long elapsed = System.currentTimeMillis() - ManaManager.getLastInsufficientManaTime();
        boolean flash = elapsed < 1500;
        boolean flashOn = flash && (!GuiAnimationController.isEnabled() || (elapsed / 200) % 2 == 0);
        float opacity = alpha / 255f;

        int actualW = (int) ((mana / 100.0f) * barWidth);
        int displayW = (int) ((displayMana / 100.0f) * barWidth);
        boolean hasLossTrail = displayW > actualW;
        int filled = Math.max(actualW, displayW);
        int rest = filled > 0 ? filled + 2 : 0;
        fillManaBarLayer(g, x, y, rest, barWidth, barWidth, barHeight,
                YzuiTheme.multiplyAlpha(YzuiTheme.hudSurface(), opacity));

        // 黄色消耗残影
        if (hasLossTrail) {
            int ya = alpha;
            if (displayMana > mana) {
                float ratio = (displayMana - mana) / (100.0f - mana);
                ya = (int) (alpha * Math.max(0.3f, 1.0f - ratio * 0.5f));
            }
            fillManaBarLayer(g, x, y, actualW, displayW, barWidth, barHeight,
                    YzuiTheme.alpha(YzuiTheme.warning(), ya / 255f));
        }

        // 魔力使用主题的信息色，魔力不足保留红色反馈。
        int color;
        if (flash && flashOn) color = YzuiTheme.alpha(YzuiTheme.error(), opacity);
        else if (flash) color = YzuiTheme.alpha(YzuiTheme.mix(YzuiTheme.error(), YzuiTheme.surfaceHigh(), 0.35f), opacity);
        else color = YzuiTheme.alpha(getManaColor(mana), opacity);
        if (actualW > 0) {
            fillManaBarLayer(g, x, y, 0, actualW, barWidth, barHeight,
                    color);
        }

        var font = Minecraft.getInstance().font;
        int ty = y - 10;
        String t = mana + " / 100" + (flash ? " 魔力不足" : "");
        int textX = Math.max(4, x + (barWidth - font.width(t)) / 2);
        YzuiTheme.hudLabel(g, font, t, textX, ty, flash ? YzuiTheme.error() : YzuiTheme.text(), opacity);
    }

    /**
     * 绘制魔力条中的一个水平色层；与其他状态条使用相同的圆头。
     */
    private static void fillManaBarLayer(GuiGraphicsExtractor g, int x, int y,
            int startOffset, int endOffset, int barWidth, int barHeight,
            int color) {
        int start = Math.max(0, Math.min(barWidth, startOffset));
        int end = Math.max(start, Math.min(barWidth, endOffset));
        if (end <= start) {
            return;
        }

        RoundedRect.fill(g, x + start, y, end - start, barHeight, barHeight, color);
    }

    // 蓄力条
    private static float chargeDisplay = 0.0f;
    private static boolean wasCharging = false;
    private static final int CHG_W = 40, CHG_H = 3;
    private static final float CHG_GROW = 0.08f, CHG_SHRINK = 0.12f;

    private static void renderChargeBar(GuiGraphicsExtractor g, Minecraft client, int sw, int sh, float dt) {
        boolean charging = client.player.isUsingItem()
                && client.player.getUseItem().getItem() instanceof FlameStaffItem;
        if (charging && !wasCharging) chargeDisplay = 0.0f;
        wasCharging = charging;

        float target = charging
                ? Math.min(1.0f, Math.min(FlameStaffItem.MAX_CHARGE_TICKS, client.player.getTicksUsingItem())
                        / (float) FlameStaffItem.MAX_CHARGE_TICKS)
                : 0.0f;
        float f = charging ? CHG_GROW : CHG_SHRINK;
        float t = 1.0f - (float) Math.pow(1.0 - f, dt / 16.67);
        chargeDisplay = GuiAnimationController.isEnabled() ? chargeDisplay + (target - chargeDisplay) * t : target;
        if (Math.abs(chargeDisplay) < 0.001f) chargeDisplay = 0.0f;
        if (chargeDisplay <= 0.001f) return;

        int bx = (sw - CHG_W) / 2, by = sh / 2 + 15;
        YzuiTheme.hudProgress(g, bx, by, CHG_W, CHG_H, chargeDisplay * CHG_W, YzuiTheme.hudSurface(),
                YzuiTheme.mix(YzuiTheme.primary(), YzuiTheme.warning(), chargeDisplay));
    }

    private static int getManaColor(int mana) {
        return YzuiTheme.mix(YzuiTheme.info(), YzuiTheme.primary(), Math.clamp(mana / 100f, 0f, 1f));
    }

    public static void register() {
        DebugLogger.CLIENT.debug("ManaHudRenderer", "魔力条已接入 YZUI 主题，保留状态栏布局与左下角回退位置");
    }
}
