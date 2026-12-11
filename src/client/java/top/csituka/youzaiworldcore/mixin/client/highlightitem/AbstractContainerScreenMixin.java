package top.csituka.youzaiworldcore.mixin.client.highlightitem;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.highlightitem.Configurator;
import top.csituka.youzaiworldcore.highlightitem.ItemComparator;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 在容器/物品栏界面的渲染状态提取阶段，为与悬停物品“相似”的槽位绘制重着色高亮。
 * <p>
 * 直接于每个 {@code extractSlot(...)} 返回后，把着色矩形绘入 {@link GuiGraphicsExtractor}
 * （与原版高亮同一管线），无需拦截 {@code blitSprite} 或引入信号量字段，规避了 26.2 中已变更的精灵绘制细节。
 * 这里把 {@code slot} 作为原方法形参直接注入到处理器，避免依赖 {@code @Local} 注解。
 */
@Mixin(net.minecraft.client.gui.components.inventory.SlotWidget.class)
public abstract class AbstractContainerScreenMixin {


    @Inject(method = "extractWidgetRenderState",
            at = @At("RETURN"))
    private void afterExtractSlot(GuiGraphicsExtractor gui, CallbackInfo ci) {
        var self = (net.minecraft.client.gui.components.inventory.SlotWidget) (Object) this;
        Slot slot = self.slot();
        var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
        var hovered = screen instanceof AbstractContainerScreen<?> container
                ? ((top.csituka.youzaiworldcore.mixin.client.ContainerHoveredSlotAccessor) container).youzaiworldcore$getHoveredSlot()
                : null;
        Slot hoveredSlot = hovered == null ? null : hovered.slot();
        if (!Configurator.TOGGLE || hoveredSlot == null) {
            return;
        }

        // 悬停的是空槽位时不作任何高亮，避免所有空格子被连带着高亮
        if (hoveredSlot.getItem().isEmpty()) {
            DebugLogger.CLIENT.trace("HighlightItem", "悬停槽位为空，跳过高亮");
            return;
        }

        // 悬停物品本身一律不着色（保留原版白色高亮），无论任何设置
        if (slot == hoveredSlot) {
            return;
        }

        if (slot.isActive()
                && ItemComparator.test(Configurator.COMPARATOR, hoveredSlot.getItem(), slot.getItem())) {
            // 先判等级：getDescriptionId() 与 varargs 数组在「每槽位每帧」路径上是白扔的垃圾
            if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DEBUG)) {
                DebugLogger.CLIENT.trace("HighlightItem", "绘制高亮槽位: {} (mode={})", slot.getItem().getItem().getDescriptionId(), Configurator.COMPARATOR.name());
            }
            gui.fillGradient(self.getX() + 1, self.getY() + 1, self.getX() + 17, self.getY() + 17, Configurator.COLOR, Configurator.COLOR);
        }
    }
}
