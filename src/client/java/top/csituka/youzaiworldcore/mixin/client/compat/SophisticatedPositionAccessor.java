package top.csituka.youzaiworldcore.mixin.client.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Position", remap = false)
public interface SophisticatedPositionAccessor {
    @Invoker("x") int youzaiworldcore$x();
    @Invoker("y") int youzaiworldcore$y();
}
