package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 读取 26.4 容器中的悬停控件，供相似物品高亮使用。 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerHoveredSlotAccessor {
    @Invoker("getHoveredSlot")
    SlotWidget youzaiworldcore$getHoveredSlot();
}
