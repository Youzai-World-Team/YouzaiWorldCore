package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase", remap = false)
public abstract class SophisticatedUpgradeRailYzuiMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    @Shadow @Final private int numberOfUpgradeSlots;
    @Shadow public abstract int getUpgradeHeight();

    protected SophisticatedUpgradeRailYzuiMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "drawUpgradeBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void youzaiworldcore$rail(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active()) return;
        if (numberOfUpgradeSlots > 0) {
            YzuiSophisticatedStyle.area(g, leftPos - 21, topPos, 25, getUpgradeHeight());
        }
        ci.cancel();
    }
}
