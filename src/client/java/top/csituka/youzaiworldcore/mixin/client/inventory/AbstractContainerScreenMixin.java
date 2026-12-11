package top.csituka.youzaiworldcore.mixin.client.inventory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.inventory.CreativeItemGroupRenderer;
import top.csituka.youzaiworldcore.client.inventory.CreativeItemGroupScreen;
import top.csituka.youzaiworldcore.client.inventory.CreativeItemGroups;

import java.util.Optional;

/** 创造物品分组随 26.4 槽位控件绘制，图标、边框与提示共用实际控件坐标。 */
@SuppressWarnings("null")
@Mixin(SlotWidget.class)
public abstract class AbstractContainerScreenMixin {
    @Unique
    private CreativeItemGroups.Entry youzaiworldcore$entry(Slot slot) {
        var screen = Minecraft.getInstance().gui.screen();
        return screen instanceof CreativeItemGroupScreen groups ? groups.youzaiworldcore$getGroupEntry(slot) : null;
    }

    @WrapMethod(method = "extractWidgetRenderState")
    private void youzaiworldcore$animateGroupSlot(GuiGraphicsExtractor graphics, Operation<Void> original) {
        SlotWidget self = (SlotWidget) (Object) this;
        CreativeItemGroups.Entry entry = youzaiworldcore$entry(self.slot());
        if (entry == null || entry.group() == null) { original.call(graphics); return; }
        int x = self.getX() + 1, y = self.getY() + 1;
        if (!CreativeItemGroupRenderer.beginSlot(graphics, entry, x, y)) return;
        try {
            CreativeItemGroupRenderer.background(graphics, entry, x, y);
            original.call(graphics);
            CreativeItemGroupRenderer.badge(graphics, entry, x, y, self.isHovered());
        } finally {
            CreativeItemGroupRenderer.endSlot(graphics);
        }
    }

    @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
    private ItemStack youzaiworldcore$previewGroup(Slot slot, Operation<ItemStack> original) {
        CreativeItemGroups.Entry entry = youzaiworldcore$entry(slot);
        return entry != null && entry.header() ? CreativeItemGroupRenderer.displayStack(entry) : original.call(slot);
    }

    @Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$groupTooltip(GuiGraphicsExtractor graphics, CallbackInfo callback) {
        var self = (SlotWidget) (Object) this;
        if (!self.isHovered()) return;
        CreativeItemGroups.Entry entry = youzaiworldcore$entry(self.slot());
        if (entry != null && !entry.canTake()) {
            if (entry.header()) graphics.setTooltipForNextFrame(Minecraft.getInstance().font,
                    CreativeItemGroupRenderer.tooltip(entry), Optional.empty(), graphics.mouseX(), graphics.mouseY(), null);
            callback.cancel();
        }
    }
}
