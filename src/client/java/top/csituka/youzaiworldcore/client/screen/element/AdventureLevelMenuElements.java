package top.csituka.youzaiworldcore.client.screen.element;

import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.RoundedRect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.language.I18n;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.hud.AdventureLevelHudRenderer;
import top.csituka.youzaiworldcore.client.skill.ClientAttributeData;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("null")
public class AdventureLevelMenuElements implements MenuElementGroup {

    private static final int CONTENT_HEIGHT = 254;
    private static final int HEADER_HEIGHT = 68;
    private static final int GRID_TOP = 112;
    private static final int ROW_PITCH = 42;
    private static final int CELL_HEIGHT = 36;
    private static final int MAX_POINTS = 20;

    private static final AttrDef[] ATTRS = {
            new AttrDef("maxHealth", "生命上限", "+%d 生命上限", 1),
            new AttrDef("healingAmplification", "恢复速度", "+%d%% 恢复速度", 1),
            new AttrDef("miningSpeed", "挖掘速度", "+%d%% 挖掘速度", 1),
            new AttrDef("movementSpeed", "移动速度", "+%d%% 移动速度", 1),
            new AttrDef("luck", "幸运", "+%d 幸运值", 1),
            new AttrDef("jumpAmplitude", "跳跃高度", "+%d%% 跳跃高度", 1),
            new AttrDef("oxygenConsumption", "氧气消耗", "-%d%% 氧气消耗", 1),
            new AttrDef("satietyConsumption", "饱食消耗", "-%d%% 饱食消耗", 1),
    };

    private record AttrDef(String key, String shortName, String format, int stepPercent) {
    }

    @Override
    public String getTitleText() {
        return I18n.get("youzaiworldcore.message.gui.title_adventure_level");
    }

    @Override
    public String getSubtitleText() {
        return null;
    }

    @Override
    public boolean isRoot() {
        return false;
    }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int screenWidth, int screenHeight, float scale,
            float alpha) {
        List<AbstractWidget> buttons = new ArrayList<>();
        int w = new MenuLayout(screenWidth, screenHeight).contentWidth(560);
        int cellWidth = (w - 16) / 3;
        int startX = (screenWidth - w) / 2;
        int gridY = contentTop(screenWidth, screenHeight) + GRID_TOP;
        for (int i = 0; i < ATTRS.length; i++) {
            AttrDef attr = ATTRS[i];
            int cellX = startX + (i % 3) * (cellWidth + 8);
            int cellY = gridY + (i / 3) * ROW_PITCH;
            PlusButton minus = new PlusButton(cellX + cellWidth - 54, cellY + 7, 22, 22,
                    "-", () -> preview(screen, attr, true));
            minus.setExternalAlpha(alpha);
            buttons.add(minus);
            PlusButton plus = new PlusButton(cellX + cellWidth - 28, cellY + 7, 22, 22,
                    "+", () -> preview(screen, attr, false));
            plus.setExternalAlpha(alpha);
            buttons.add(plus);
        }
        updateButtons(buttons);
        return buttons;
    }

    @Override
    public void updateButtons(List<AbstractWidget> buttons) {
        long points = ClientAttributeData.getSkillPointsAvailable();
        boolean waiting = AttributeUpgradeRequests.waiting();
        for (int i = 0; i < ATTRS.length; i++) {
            if (i * 2 + 1 >= buttons.size()) break;
            AttrDef attr = ATTRS[i];
            int value = ClientAttributeData.get(attr.key);
            AbstractWidget minus = buttons.get(i * 2);
            AbstractWidget plus = buttons.get(i * 2 + 1);
            boolean canUpgrade = !waiting && points > 0 && value < MAX_POINTS;
            boolean canDowngrade = !waiting && value > 0;
            minus.active = canDowngrade;
            plus.active = canUpgrade;
            minus.setTooltip(Tooltip.create(Component.translatable(
                    "screen.youzaiworldcore.upgrade." + (value <= 0 ? "min" : "downgrade_preview"),
                    attr.shortName, attr.format.formatted(attr.stepPercent))));
            String plusKey = value >= MAX_POINTS ? "cap" : points <= 0 ? "no_points" : "preview";
            plus.setTooltip(Tooltip.create(Component.translatable(
                    "screen.youzaiworldcore.upgrade." + plusKey,
                    attr.shortName, attr.format.formatted(attr.stepPercent))));
            if (!minus.active) minus.setFocused(false);
            if (!plus.active) plus.setFocused(false);
        }
    }

    @Override
    public void renderCustomContent(GuiGraphicsExtractor guiGraphics, int screenWidth, int screenHeight,
            float alpha, float xOffset, int mouseX, int mouseY) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null)
            return;
        var font = client.font;
        long level = AdventureLevelHudRenderer.getLevel();
        long currentExp = AdventureLevelHudRenderer.getCurrentExp();
        long neededExp = AdventureLevelHudRenderer.getNeededExp();
        float progress = neededExp <= 0 ? 0 : Math.clamp(currentExp / (float) neededExp, 0, 1);
        int w = new MenuLayout(screenWidth, screenHeight).contentWidth(560), x = (screenWidth - w) / 2 + (int) xOffset;
        int top = contentTop(screenWidth, screenHeight);
        int normal = YzuiTheme.alpha(YzuiTheme.text(), alpha);
        int muted = YzuiTheme.alpha(YzuiTheme.textMuted(), alpha);
        guiGraphics.pose().pushMatrix();
        String levelText = "Lv." + level;
        float levelScale = Math.min(2f, 104f / Math.max(1, font.width(levelText)));
        guiGraphics.pose().translate(x + 16, top + (HEADER_HEIGHT - font.lineHeight * levelScale) / 2);
        guiGraphics.pose().scale(levelScale, levelScale);
        guiGraphics.text(font, levelText, 0, 0, YzuiTheme.alpha(YzuiTheme.primary(), alpha), false);
        guiGraphics.pose().popMatrix();
        int barX = x + 132, barWidth = w - 150;
        YzuiTheme.label(guiGraphics, font, Component.translatable(
                "youzaiworldcore.message.gui.adventure_level_label"), barX, top + 13, barWidth, muted, false);
        RoundedRect.fill(guiGraphics,
                barX, top + 31, barWidth, 6, 3, YzuiTheme.multiplyAlpha(YzuiTheme.surfaceHigh(), alpha));
        RoundedRect.fill(guiGraphics,
                barX, top + 31, Math.round(barWidth * progress), 6, 3, YzuiTheme.alpha(YzuiTheme.primary(), alpha));
        YzuiTheme.label(guiGraphics, font, Component.literal(
                currentExp + " / " + neededExp + "  ·  " + (int) (progress * 100) + "%"),
                barX, top + 47, barWidth, normal, false);
        long points = ClientAttributeData.getSkillPointsAvailable();
        YzuiTheme.label(guiGraphics, font, Component.translatable(
                "youzaiworldcore.message.gui.skill_points_available", points),
                x, top + 78, w, YzuiTheme.alpha(YzuiTheme.primary(), alpha), true);
        if (!AttributeUpgradeRequests.status().getString().isBlank()) {
            YzuiTheme.label(guiGraphics, font, AttributeUpgradeRequests.status(), x, top + 94, w, muted, true);
        } else {
            YzuiTheme.label(guiGraphics, font, Component.translatable(
                    "youzaiworldcore.message.gui.attribute_point_hint"), x, top + 94, w, muted, true);
        }
        int cellWidth = (w - 16) / 3;
        for (int i = 0; i < ATTRS.length; i++) {
            AttrDef attr = ATTRS[i];
            int cellX = x + (i % 3) * (cellWidth + 8);
            int cellY = top + GRID_TOP + (i / 3) * ROW_PITCH;
            int value = ClientAttributeData.get(attr.key);
            YzuiTheme.label(guiGraphics, font, Component.literal(attr.shortName),
                    cellX + 8, cellY + 5, cellWidth - 64, normal, false);
            YzuiTheme.label(guiGraphics, font,
                    Component.literal(attr.format.formatted(value * attr.stepPercent)),
                    cellX + 8, cellY + 21, cellWidth - 64,
                    value > 0 ? YzuiTheme.alpha(YzuiTheme.success(), alpha) : muted, false);
        }
        YzuiTheme.label(guiGraphics, font, Component.translatable(
                "youzaiworldcore.message.gui.exp_from_activities"), x, top + 244, w, muted, true);
    }

    private void preview(MenuScreen screen, AttrDef attr, boolean downgrade) {
        int value = ClientAttributeData.get(attr.key);
        if (AttributeUpgradeRequests.waiting()) return;
        if (downgrade && value <= 0) return;
        if (!downgrade && (value >= MAX_POINTS || ClientAttributeData.getSkillPointsAvailable() <= 0)) return;
        int from = value * attr.stepPercent;
        int to = (downgrade ? value - 1 : value + 1) * attr.stepPercent;
        screen.showDialog(new ConfirmationDialog(
                I18n.get(downgrade
                        ? "screen.youzaiworldcore.upgrade.downgrade_title"
                        : "screen.youzaiworldcore.upgrade.title", attr.shortName),
                new String[] {
                        I18n.get(downgrade
                                ? "screen.youzaiworldcore.upgrade.downgrade_cost"
                                : "screen.youzaiworldcore.upgrade.cost"),
                        I18n.get("screen.youzaiworldcore.upgrade.change",
                                attr.format.formatted(from), attr.format.formatted(to)) },
                I18n.get(downgrade
                        ? "screen.youzaiworldcore.upgrade.downgrade_confirm"
                        : "screen.youzaiworldcore.upgrade.confirm"),
                I18n.get("gui.cancel"),
                () -> {
                    if (downgrade) AttributeUpgradeRequests.submitDowngrade(attr.key);
                    else AttributeUpgradeRequests.submit(attr.key);
                }, null));
    }

    private static class PlusButton extends TransparentButton {
        public PlusButton(int x, int y, int width, int height, String label, Runnable onPress) {
            super(x, y, width, height, Component.literal(label), onPress);
            this.setStyle(YzuiTheme.ButtonStyle.TONAL);
        }
    }

    private static int contentTop(int width, int height) {
        return new MenuLayout(width, height).centeredTop(CONTENT_HEIGHT);
    }

    @Override
    public void renderCustomBackground(GuiGraphicsExtractor g, int width, int height, float alpha, float xOffset) {
        int w = new MenuLayout(width, height).contentWidth(560), x = (width - w) / 2 + (int) xOffset,
                y = contentTop(width, height);
        YzuiTheme.card(g, x, y, w, HEADER_HEIGHT, alpha);
        int cellWidth = (w - 16) / 3;
        for (int i = 0; i < ATTRS.length; i++) {
            YzuiTheme.card(g, x + (i % 3) * (cellWidth + 8), y + GRID_TOP + (i / 3) * ROW_PITCH,
                    cellWidth, CELL_HEIGHT, alpha);
        }
    }
}
