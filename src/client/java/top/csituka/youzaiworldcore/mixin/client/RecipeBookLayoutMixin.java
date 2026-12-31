package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.animation.RecipeBookReveal;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;

/** 全新布局调整配方书分类和搜索；两种 YZUI 布局共用展开动效。 */
@Mixin(RecipeBookComponent.class)
public class RecipeBookLayoutMixin implements YzuiRecipeBook.Panel {

    @Shadow private EditBox searchBox;
    @Shadow protected CycleButton<Boolean> filterButton;
    @Shadow @Final private List<RecipeBookTabButton> tabButtons;
    @Shadow private boolean visible;
    @Shadow private int getXOrigin() { throw new AssertionError(); }
    @Shadow private int getYOrigin() { throw new AssertionError(); }

    @Unique private final RecipeBookReveal youzaiworldcore$reveal = new RecipeBookReveal();
    @Unique private static final int YOUZAIWORLDCORE_BOOK_WIDTH = RecipeBookComponent.IMAGE_WIDTH + YzuiRecipeBook.STRIP;

    @Inject(method = "updateTabs", at = @At("TAIL"))
    private void youzaiworldcore$layoutTabs(boolean animate, CallbackInfo ci) {
        if (YzuiRecipeBook.newLayout()) YzuiRecipeBook.layoutTabs(tabButtons, getXOrigin(), getYOrigin());
    }

    @Inject(method = "initVisuals", at = @At("TAIL"))
    private void yzwc$adjustLayout(CallbackInfo ci) {
        youzaiworldcore$reveal.reset();
        if (!YzuiRecipeBook.newLayout()) return;
        if (this.searchBox != null) {
            // 搜索框左移 14px
            this.searchBox.setX(this.searchBox.getX() - 14);
        }
        if (this.filterButton != null) {
            // 按钮同步左移 14px，加宽 10px（贴图 32×16 不变，居中显示）
            this.filterButton.setX(this.filterButton.getX() - 14);
            this.filterButton.setWidth(this.filterButton.getWidth() + 10);
        }
    }

    @Override
    public RecipeBookReveal youzaiworldcore$motion() {
        return youzaiworldcore$reveal;
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void youzaiworldcore$finishBeforeResize(CallbackInfo ci) {
        youzaiworldcore$reveal.finish();
    }

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void youzaiworldcore$clearMotion(boolean open, CallbackInfo ci) {
        if (!open) youzaiworldcore$reveal.reset();
    }

    @WrapMethod(method = "extractRenderState")
    private void youzaiworldcore$revealBook(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick,
            Operation<Void> original) {
        int left = getXOrigin() - YzuiRecipeBook.STRIP;
        boolean clip = visible && youzaiworldcore$reveal.active();
        if (clip) youzaiworldcore$reveal.clip(g, left, getYOrigin(), YOUZAIWORLDCORE_BOOK_WIDTH, RecipeBookComponent.IMAGE_HEIGHT);
        try {
            if (clip && (youzaiworldcore$reveal.blocks(mouseX, left, YOUZAIWORLDCORE_BOOK_WIDTH)
                    || youzaiworldcore$reveal.beyondEdge(mouseX, left + YOUZAIWORLDCORE_BOOK_WIDTH))) mouseX = -10000;
            original.call(g, mouseX, mouseY, tick);
        } finally {
            if (clip) g.disableScissor();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$ignoreHidden(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (visible && youzaiworldcore$reveal.beyondEdge(event.x(), getXOrigin() + RecipeBookComponent.IMAGE_WIDTH)) {
            cir.setReturnValue(false);
            return;
        }
        if (visible && event.y() >= getYOrigin() && event.y() < getYOrigin() + RecipeBookComponent.IMAGE_HEIGHT
                && youzaiworldcore$reveal.blocks(event.x(), getXOrigin() - YzuiRecipeBook.STRIP, YOUZAIWORLDCORE_BOOK_WIDTH))
            cir.setReturnValue(true);
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$includeCard(double x, double y, int left, int top, int width, int height,
            CallbackInfoReturnable<Boolean> cir) {
        if (visible && YzuiRecipeBook.newLayout() && x >= getXOrigin() - YzuiRecipeBook.STRIP
                && x < getXOrigin() + RecipeBookComponent.IMAGE_WIDTH && y >= getYOrigin()
                && y < getYOrigin() + RecipeBookComponent.IMAGE_HEIGHT) cir.setReturnValue(false);
    }
}
