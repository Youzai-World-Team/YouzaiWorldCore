package top.csituka.youzaiworldcore.mixin.client.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.overlay.ingredients.IngredientGridBackgroundRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 对齐 JEI 已计算的排除区域，主题底板不会盖住背包升级和其它容器插件。 */
@Mixin(value = IngredientGridBackgroundRenderer.class, remap = false)
public abstract class JeiGridExclusionsYzuiMixin {
    @WrapMethod(method = "draw")
    private void youzaiworldcore$exclusions(GuiGraphicsExtractor g, List<IngredientGridBackgroundRenderer.Panel> panels,
            Set<ImmutableRect2i> exclusions, Operation<Void> original) {
        if (!YzuiJeiStyle.enabled() || exclusions == null) {
            original.call(g, panels, exclusions);
            return;
        }
        List<YzuiJeiStyle.Bounds> areas = new ArrayList<>();
        for (ImmutableRect2i area : exclusions) {
            if (area != null && !area.isEmpty()) areas.add(new YzuiJeiStyle.Bounds(area.x(), area.y(), area.width(), area.height()));
        }
        List<YzuiJeiStyle.Bounds> previous = YzuiJeiStyle.beginExclusions(areas);
        try {
            original.call(g, panels, exclusions);
        } finally {
            YzuiJeiStyle.restoreExclusions(previous);
        }
    }
}
