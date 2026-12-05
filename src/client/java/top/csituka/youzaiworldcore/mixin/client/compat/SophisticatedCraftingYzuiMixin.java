package top.csituka.youzaiworldcore.mixin.client.compat;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 只替换结果选择弹层底板，保留模组的覆盖槽位判定、悬停、提示和结果点击。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeTab", remap = false)
public abstract class SophisticatedCraftingYzuiMixin {
    @Inject(method = "renderResultSelectionBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private static void youzaiworldcore$resultPanel(GuiGraphicsExtractor g, List<ItemStack> results,
            int width, int height, int x, int y, CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || results == null) return;
        YzuiTheme.card(g, x, y, width, height);
        YzuiSophisticatedStyle.slots(g, x + 3, y + 3, 3, results.size() / 3);
        YzuiSophisticatedStyle.slots(g, x + 3, y + 3 + results.size() / 3 * 18, results.size() % 3, 1);
        ci.cancel();
    }
}
