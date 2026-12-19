package top.csituka.youzaiworldcore.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

@SuppressWarnings("null")
public class AdventureLevelHudRenderer {

    private static final int BAR_WIDTH = 182;
    private static final int BAR_HEIGHT = 2;
    private static final int SLIDE_DIST = 20;
    private static final int SHOW_MS = 250;
    private static final int HIDE_MS = 300;
    private static final long DISPLAY_DURATION_MS = 5000;

    private static long displayLevel = 1;
    private static long displayCurrentExp = 0;
    private static long displayNeededExp = 200;
    private static long lastGainedExp = 0;

    public static long getLevel() { return displayLevel; }
    public static long getCurrentExp() { return displayCurrentExp; }
    public static long getNeededExp() { return displayNeededExp; }

    private enum AnimState { HIDDEN, SHOWING, VISIBLE, HIDING }
    private static AnimState animState = AnimState.HIDDEN;
    private static float animProgress = 0.0f;
    private static long prevFrameTime = 0;
    private static long lastExpGainTime = 0;

    private static long lastLevelUpTime = 0;
    private static final int LEVEL_UP_CROSSFADE_MS = 500;
    private static final int LEVEL_UP_HOLD_MS = 2000;

    private static String cachedNormalText = "";
    private static String cachedLevelUpText = "";
    private static long cachedLevel = -1;
    private static long cachedCurrentExp = -1;
    private static long cachedNeededExp = -1;
    private static final int LEVEL_UP_TOTAL_MS = LEVEL_UP_CROSSFADE_MS * 2 + LEVEL_UP_HOLD_MS;

    private static float smoothDisplayExp = 0.0f;
    private static long smoothLastUpdate = 0;

    public static void onExpGained(long level, long currentExp, long neededExp, long gainedExp, boolean leveledUp) {
        displayLevel = level;
        displayCurrentExp = currentExp;
        displayNeededExp = neededExp;
        lastGainedExp = gainedExp;
        if (gainedExp <= 0 && !leveledUp) {
            return;
        }
        lastExpGainTime = System.currentTimeMillis();

        if (leveledUp) {
            lastLevelUpTime = lastExpGainTime;
        }

        if (animState == AnimState.HIDDEN || animState == AnimState.HIDING) {
            if (animState == AnimState.HIDDEN) {
                animProgress = 0.0f;
            }
            animState = AnimState.SHOWING;
        }
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        long now = System.currentTimeMillis();
        if (prevFrameTime == 0) prevFrameTime = now;
        float deltaMs = Math.min(now - prevFrameTime, 100);
        prevFrameTime = now;

        if (!GuiAnimationController.isEnabled()) {
            if (lastExpGainTime == 0 || now - lastExpGainTime > DISPLAY_DURATION_MS) {
                animState = AnimState.HIDDEN;
                animProgress = 0.0f;
                smoothDisplayExp = 0.0f;
                return;
            }
            animState = AnimState.VISIBLE;
            animProgress = 1.0f;
        } else switch (animState) {
            case SHOWING:
                animProgress += deltaMs / SHOW_MS;
                if (animProgress >= 1.0f) {
                    animProgress = 1.0f;
                    animState = AnimState.VISIBLE;
                }
                break;
            case VISIBLE:
                if (now - lastExpGainTime > DISPLAY_DURATION_MS) {
                    animState = AnimState.HIDING;
                }
                break;
            case HIDING:
                animProgress -= deltaMs / HIDE_MS;
                if (animProgress <= 0.0f) {
                    animProgress = 0.0f;
                    animState = AnimState.HIDDEN;
                    smoothDisplayExp = 0.0f;
                    return;
                }
                break;
            case HIDDEN:
            default:
                smoothDisplayExp = 0.0f;
                return;
        }

        if (smoothLastUpdate == 0) smoothLastUpdate = now;
        float smoothDelta = Math.min(now - smoothLastUpdate, 100) / 1000.0f;
        smoothLastUpdate = now;
        float targetExp = displayNeededExp > 0 ? (float) ((double) displayCurrentExp / displayNeededExp) : 0.0f;
        smoothDisplayExp = GuiAnimationController.isEnabled()
                ? smoothDisplayExp + (targetExp - smoothDisplayExp) * Math.min(1.0f, smoothDelta * 8.0f)
                : targetExp;
        if (Math.abs(smoothDisplayExp - targetExp) < 0.001f) smoothDisplayExp = targetExp;

        int alpha = Math.min(255, Math.max(0, (int) (animProgress * 255)));
        int slide = (int) ((1.0f - animProgress) * SLIDE_DIST);

        renderExpBar(graphics, client, slide, alpha);
    }

    private static void renderExpBar(GuiGraphicsExtractor g, Minecraft client, int slide, int alpha) {
        int sw = g.guiWidth();
        int sh = g.guiHeight();

        int row1BarY = sh - HealthBarRenderer.Y_OFFSET_FROM_BOTTOM;
        int yzuiTextTop = row1BarY - HealthBarRenderer.BAR_HEIGHT - 10 - 9;

        Player player = client.player;
        if (player != null) {
            boolean armorVisible = player.getArmorValue() > 0;
            boolean oxygenVisible = player.getAirSupply() < player.getMaxAirSupply();
            boolean manaVisible = ManaHudRenderer.isYzuiManaBarVisible();

            int upperRows = (armorVisible || oxygenVisible || manaVisible) ? 1 : 0;
            if (oxygenVisible && manaVisible) {
                upperRows = 2;
            }

            if (upperRows > 0) {
                int firstRowOffset = HealthBarRenderer.BAR_HEIGHT + 12 + 10 + 9;
                int additionalRowOffset = (upperRows - 1) * (HealthBarRenderer.BAR_HEIGHT + 12);
                yzuiTextTop -= firstRowOffset + additionalRowOffset;
            }
        }

        int barX = (sw - BAR_WIDTH) / 2;
        int barY = yzuiTextTop - 2 - BAR_HEIGHT + slide;

        g.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT,
                YzuiTheme.multiplyAlpha(YzuiTheme.hudSurface(), alpha / 255f));

        int fillWidth = (int) (smoothDisplayExp * BAR_WIDTH);
        if (fillWidth > 0) {
            int fillColor = YzuiTheme.alpha(YzuiTheme.primary(), alpha / 255f);
            g.fill(barX, barY, barX + fillWidth, barY + BAR_HEIGHT, fillColor);
        }

        if (displayLevel != cachedLevel || displayCurrentExp != cachedCurrentExp || displayNeededExp != cachedNeededExp) {
            cachedLevel = displayLevel;
            cachedCurrentExp = displayCurrentExp;
            cachedNeededExp = displayNeededExp;
            cachedNormalText = "冒险等级 Lv." + displayLevel + "  " + displayCurrentExp + " / " + displayNeededExp;
            cachedLevelUpText = "等级提升：" + displayLevel + "级";
        }
        String normalText = cachedNormalText;
        String levelUpText = cachedLevelUpText;

        int textY = barY - 12;

        long now = System.currentTimeMillis();
        long elapsed = now - lastLevelUpTime;
        boolean inLevelUpWindow = elapsed < LEVEL_UP_TOTAL_MS;

        float normalAlpha;
        float levelUpAlpha;

        if (!inLevelUpWindow || elapsed < 0) {
            normalAlpha = 1.0f;
            levelUpAlpha = 0.0f;
        } else if (!GuiAnimationController.isEnabled()) {
            normalAlpha = 0.0f;
            levelUpAlpha = 1.0f;
        } else if (elapsed < LEVEL_UP_CROSSFADE_MS) {
            float t = (float) elapsed / LEVEL_UP_CROSSFADE_MS;
            normalAlpha = 1.0f - t;
            levelUpAlpha = t;
        } else if (elapsed < LEVEL_UP_CROSSFADE_MS + LEVEL_UP_HOLD_MS) {
            normalAlpha = 0.0f;
            levelUpAlpha = 1.0f;
        } else {
            float t = (float) (elapsed - LEVEL_UP_CROSSFADE_MS - LEVEL_UP_HOLD_MS) / LEVEL_UP_CROSSFADE_MS;
            normalAlpha = t;
            levelUpAlpha = 1.0f - t;
        }

        int labelWidth = Math.max(normalAlpha > 0.01f ? client.font.width(normalText) : 0,
                levelUpAlpha > 0.01f ? client.font.width(levelUpText) : 0);
        YzuiTheme.hudLabelBackground(g, client.font, labelWidth,
                barX + (BAR_WIDTH - labelWidth) / 2, textY, alpha / 255f);

        if (normalAlpha > 0.01f) {
            int normalTextWidth = client.font.width(normalText);
            int normalTextX = barX + (BAR_WIDTH - normalTextWidth) / 2;
            int na = (int) (alpha * normalAlpha);
            YzuiTheme.hudText(g, client.font, normalText, normalTextX, textY,
                    YzuiTheme.text(), na / 255f);
        }

        if (levelUpAlpha > 0.01f) {
            int levelUpTextWidth = client.font.width(levelUpText);
            int levelUpTextX = barX + (BAR_WIDTH - levelUpTextWidth) / 2;
            int la = (int) (alpha * levelUpAlpha);
            YzuiTheme.hudText(g, client.font, levelUpText, levelUpTextX, textY,
                    YzuiTheme.primary(), la / 255f);
        }

        if (lastGainedExp > 0 && animState != AnimState.HIDDEN) {
            long elapsedSinceGain = System.currentTimeMillis() - lastExpGainTime;
            if (elapsedSinceGain < 2000) {
                String gainText = "+" + lastGainedExp + " 冒险经验";
                int gainAlpha = alpha;
                if (GuiAnimationController.isEnabled() && elapsedSinceGain > 1000) {
                    gainAlpha = (int) (alpha * (1.0f - (elapsedSinceGain - 1000) / 1000.0f));
                }
                int gainWidth = client.font.width(gainText);
                int gainX = barX + (BAR_WIDTH - gainWidth) / 2;
                int gainY = textY - 12;
                YzuiTheme.hudLabel(g, client.font, gainText, gainX, gainY,
                        YzuiTheme.success(), Math.max(0, gainAlpha) / 255f);
            }
        }
    }

    @SuppressWarnings("EmptyMethod")
    public static void register() {
    }
}
