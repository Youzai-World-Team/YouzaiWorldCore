package top.csituka.youzaiworldcore.mixin.client;

import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.resources.Identifier;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;
import top.csituka.youzaiworldcore.client.render.RoundedRect;

/**
 * Mixin 替换 {@link RecipeButton#extractWidgetRenderState} 中的槽位背景 blitSprite，
 * 改为绘制 YZUI 半透明圆角背景。
 * <p>
 * 使用 {@link Redirect} 而非 {@code @Inject(cancellable=true)}：
 * {@code ci.cancel()} 在 INVOKE 点会取消方法剩余部分，导致物品图标（fakeItem）
 * 不渲染。{@code @Redirect} 只替换 blitSprite 调用本身，物品图标正常显示。
 * </p>
 * <ul>
 *   <li>YZUI 开启：替换为半透明圆角槽位背景</li>
 *   <li>YZUI 关闭：调用原版 blitSprite，保留原版槽位纹理</li>
 * </ul>
 */
@SuppressWarnings("null")
@Mixin(RecipeButton.class)
public class RecipeButtonMixin {
    /** 原版格距和按钮尺寸均为 25，四边各内收一格，保留原图标位置和点击范围。 */
    @Unique private static final int YZWC_SLOT_INSET = 1;

    /** 配方条目直接继承 AbstractWidget，原版仅在点击命中后调用此回调。 */
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (!YzuiRecipeBook.styleButtons()) return;
        RecipeButton button = (RecipeButton) (Object) this;
        YzuiRipple.press(button, event.x() - button.getX() - YZWC_SLOT_INSET,
                event.y() - button.getY() - YZWC_SLOT_INSET, button.getWidth() - 2 * YZWC_SLOT_INSET,
                button.getHeight() - 2 * YZWC_SLOT_INSET);
    }

    @Redirect(
            method = "extractWidgetRenderState",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"),
            require = 1
    )
    private void yzwc$recipeSlotBackground(
            GuiGraphicsExtractor g,
            RenderPipeline pipeline,
            Identifier sprite,
            int x, int y,
            int w, int h
    ) {
        if (!YzuiRecipeBook.styleButtons()) {
            // YZUI 关闭：原版 blitSprite 正常执行
            g.blitSprite(pipeline, sprite, x, y, w, h);
            return;
        }

        x += YZWC_SLOT_INSET;
        y += YZWC_SLOT_INSET;
        w -= 2 * YZWC_SLOT_INSET;
        h -= 2 * YZWC_SLOT_INSET;
        if (YzuiTheme.light()) {
            RecipeButton button = (RecipeButton) (Object) this;
            YzuiTheme.drawSlot(g, x, y, w, h, 3, button.isHoveredOrFocused(),
                    button.getCollection().hasCraftable() ? YzuiTheme.SlotStyle.ACCENT : YzuiTheme.SlotStyle.NORMAL);
        } else {
            RoundedRect.fill(g, x, y, w, h, 3, YzuiTheme.slot());
        }
        YzuiRipple.draw(g, this, x, y, w, h, 3, 3, YzuiTheme.text(), 1f);
    }
}
