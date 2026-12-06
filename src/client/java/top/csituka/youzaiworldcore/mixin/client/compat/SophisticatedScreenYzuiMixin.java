package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 主背包和设置页共用的提取上下文；继续运行升级、模板、搜索和插件原有流程。 */
@Pseudo
@Mixin(targets = {"net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase",
        "net.p3pp3rf1y.sophisticatedcore.client.gui.SettingsScreen"}, remap = false)
public abstract class SophisticatedScreenYzuiMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    @Shadow(remap = false) protected int guiWidth;
    protected SophisticatedScreenYzuiMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @WrapMethod(method = "extractRenderState")
    private void youzaiworldcore$renderContext(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta,
            Operation<Void> original) {
        youzaiworldcore$withTheme(g, mouseX, mouseY, delta, original);
    }

    @WrapMethod(method = "extractBackground")
    private void youzaiworldcore$backgroundContext(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta,
            Operation<Void> original) {
        // 26.3 将背景提取放在正文之前；主底板、槽位和升级页签都在这个阶段绘制。
        youzaiworldcore$withTheme(g, mouseX, mouseY, delta, original);
    }

    @Unique
    private void youzaiworldcore$withTheme(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta,
            Operation<Void> original) {
        Minecraft client = Minecraft.getInstance();
        // 世界退出时原背包/插件可能读取 player 或 level；不在无世界状态继续提取旧容器。
        if (YzuiSophisticatedStyle.isBackpack(this)
                && (client == null || client.player == null || client.level == null)) return;
        boolean previous = YzuiSophisticatedStyle.begin(this);
        try {
            original.call(g, mouseX, mouseY, delta);
        } finally {
            YzuiSophisticatedStyle.restore(previous);
        }
    }

    @WrapOperation(method = "extractLabels", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"), require = 0)
    private void youzaiworldcore$labels(@Coerce AbstractContainerScreen<?> screen, GuiGraphicsExtractor g,
            int mouseX, int mouseY, Operation<Void> original) {
        if (!YzuiSophisticatedStyle.active() || font == null) {
            original.call(screen, g, mouseX, mouseY);
            return;
        }
        int available = Math.max(0, guiWidth - titleLabelX - 32);
        // 展开搜索时模组会临时隐藏标题，遵守其布局，不在输入框后重复画标题。
        if (titleLabelY >= 0 && available > 0) {
            YzuiTheme.label(g, font, title, titleLabelX, titleLabelY, available, YzuiTheme.primary(), false);
            RoundedRect.fill(g, titleLabelX, titleLabelY + font.lineHeight,
                    Math.min(font.width(title), available), 1, 0, YzuiTheme.primary());
        }
        if (playerInventoryTitle != null && inventoryLabelY >= 0) {
            YzuiTheme.label(g, font, playerInventoryTitle, inventoryLabelX, inventoryLabelY,
                    Math.max(0, guiWidth - inventoryLabelX - 8), YzuiTheme.textMuted(), false);
        }
    }

    @Inject(method = "extractSlot", at = @At("HEAD"), require = 0)
    private void youzaiworldcore$slot(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || slot == null || !slot.isActive()
                || slot.x < -256 || slot.y < -256
                || !(slot.container instanceof Inventory || slot.x < 0)) return;
        // 当前 pose 已由原模组平移至内容区；保持滚动裁切与插件的槽位坐标。
        YzuiTheme.drawSlot(g, slot.x, slot.y, 16, 16, 3, false);
    }
}
