package top.csituka.youzaiworldcore.client.guidebook;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 当前指引 HUD、局部完成动画和未领取红点，接入统一 YZHUD 的缩放与布局。 */
@SuppressWarnings("null")
public final class GuideBookHud {
    private GuideBookHud() {}
    public static void render(GuiGraphicsExtractor graphics) {
        var node = GuideBookClient.current(); if (node == null || Minecraft.getInstance().gui.hud.isHidden()) return;
        int x = YzHudLayout.defaultLeft(YzHudComponent.GUIDE_BOOK, graphics.guiWidth(), 230);
        int y = YzHudLayout.defaultTop(YzHudComponent.GUIDE_BOOK, graphics.guiHeight(), 78);
        float opacity = YzHudSettings.getOpacity(YzHudComponent.GUIDE_BOOK);
        Font font = Minecraft.getInstance().font; card(graphics, font, x, y, node.title(), node.description(), opacity);
        graphics.item(GuideBookClient.icon(node), x + 10, y + 13);
        boolean complete = GuideBookClient.progress().node(node.id()).completed();
        String reward = node.rewards().isEmpty() ? "" : text("rewards_preview", node.rewards().size()).getString();
        if (complete) reward = text(GuideBookClient.pending(node.id()) ? "reward_pending" : "completed").getString();
        int rewardX = x + 36;
        for (var entry : node.rewards()) if (entry.get("type").getAsString().equals("item") && rewardX < x + 85) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(entry.get("id").getAsString()));
            graphics.item(new net.minecraft.world.item.ItemStack(item), rewardX, y + 54); rewardX += 20;
        }
        YzuiTheme.label(graphics, font, Component.literal(reward), rewardX, y + 59, x + 218 - rewardX, YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), false);
        if (GuideBookClient.anyPending()) graphics.fill(x + 217, y + 6, x + 224, y + 13, YzuiTheme.alpha(YzuiTheme.error(), opacity));
        long age = GuideBookClient.completionAge();
        if (age < 1500 && !GuiAnimationController.prefersStaticVisuals()) {
            float amount = (float) Math.sin(Math.PI * age / 1500.0);
            YzuiTheme.border(graphics, x, y, 230, 78, 8, YzuiTheme.alpha(YzuiTheme.success(), amount * opacity));
        }
    }
    public static void preview(GuiGraphicsExtractor graphics, Font font, float opacity) {
        card(graphics, font, 0, 0, text("title"), text("hud_sample"), opacity);
        graphics.fill(217, 6, 224, 13, YzuiTheme.alpha(YzuiTheme.error(), opacity));
    }
    private static void card(GuiGraphicsExtractor g, Font font, int x, int y, Component title, Component description, float opacity) {
        YzuiTheme.hudCard(g, x, y, 230, 78, opacity);
        YzuiTheme.label(g, font, title, x + 36, y + 10, 180, YzuiTheme.alpha(YzuiTheme.text(), opacity), false);
        YzuiTheme.wrapped(g, font, description, x + 36, y + 25, 180, 2, YzuiTheme.alpha(YzuiTheme.textMuted(), opacity));
    }
    public static Component text(String key, Object... arguments) { return Component.translatable("guide_book.youzaiworldcore." + key, arguments); }
}
