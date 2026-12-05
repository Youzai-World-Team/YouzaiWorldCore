package top.csituka.youzaiworldcore.mixin.client.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 调用虚方法，页签展开、搜索扩展和插件调整尺寸后立即读取实际值。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.WidgetBase", remap = false)
public interface SophisticatedWidgetAccessor {
    @Invoker("getX") int youzaiworldcore$x();
    @Invoker("getY") int youzaiworldcore$y();
    @Invoker("getWidth") int youzaiworldcore$width();
    @Invoker("getHeight") int youzaiworldcore$height();
    @Invoker("isFocused") boolean youzaiworldcore$focused();
}
