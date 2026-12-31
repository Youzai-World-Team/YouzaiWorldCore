package top.csituka.youzaiworldcore.mixin.client;

import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.RecipeBookType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 配方书开关和翻页按钮共用 MDI 图标槽，图标随实际控件尺寸缩放。 */
@Mixin(ImageButton.class)
public class ImageButtonYzuiMixin {
    @Unique private YzuiHover youzaiworldcore$imageButtonHover;

    /** 配方书按钮首次绘制时初始化，避免依赖 Mixin 字段初始化覆盖全部构造路径。 */
    @Unique
    private YzuiHover youzaiworldcore$getImageButtonHover() {
        if (youzaiworldcore$imageButtonHover == null) {
            youzaiworldcore$imageButtonHover = new YzuiHover();
            DebugLogger.CLIENT.debug("ImageButtonYzui", "初始化配方书按钮悬停动画");
        }
        return youzaiworldcore$imageButtonHover;
    }

    /** 配方书翻页按钮尺寸（RecipeBookPage.init 中 forwardButton/backButton 为 12×17） */
    @Unique
    private static final int YZWC_PAGE_BTN_W = 12;
    @Unique
    private static final int YZWC_PAGE_BTN_H = 17;
    @Unique
    private static final String YZWC_PAGE_BTN_DBG = "ImageButtonYzui";
    /**
     * 「下一页」按钮的 message，用于区分翻页方向。
     * <p>
     * 提为常量：原先写成
     * {@code Component.translatable("gui.recipebook.next_page").equals(msg)}，
     * 每次比较都要新建一个 {@code MutableComponent} + {@code TranslatableContents}，
     * 而这段代码在<b>每个翻页按钮、每帧</b>都会执行。常量与临时对象的
     * {@code equals} 结果完全一致（比较 contents / style / siblings）。
     * </p>
     */
    @Unique
    private static final Component YZWC_NEXT_PAGE_MSG = Component.translatable("gui.recipebook.next_page");

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void yzwc$imageButton(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if (!YzuiRecipeBook.styleButtons())
            return;

        ImageButton self = (ImageButton) (Object) this;
        int x = self.getX(), y = self.getY(), w = self.getWidth(), h = self.getHeight();
        boolean hovered = self.isHovered();
        float hover = youzaiworldcore$getImageButtonHover().sample(self.active && hovered);

        // 配方书翻页按钮使用圆角底色与 MDI 箭头图标。
        if (w == YZWC_PAGE_BTN_W && h == YZWC_PAGE_BTN_H) {
            yzwc$renderPageButton(self, g, x, y, w, h, hover);
            ci.cancel();
            return;
        }

        if (w != 20 || h != 18) return;
        LocalPlayer player = Minecraft.getInstance().player;
        boolean open = player != null && yzwc$isRecipeBookOpen(player);
        YzuiTheme.button(g, x, y, w, h, hover, self.isFocused(), self.active, self.getAlpha(), YzuiTheme.ButtonStyle.TEXT);
        (open ? MdiIcon.BOOK : MdiIcon.BOOK_OFF).renderCentered(g, x, y, w, h,
                YzuiTheme.alpha(open ? YzuiTheme.primary() : YzuiTheme.textMuted(), self.getAlpha()));
        ci.cancel();
    }

    /**
     * YZUI 风格配方书翻页按钮：半透明圆角矩形背景 + 居中 MDI 箭头图标。
     * 前后方向通过按钮 message（原版 NEXT_PAGE_TEXT / PREVIOUS_PAGE_TEXT）区分。
     * <p>
     * 位置与悬浮态由调用方传入，避免重复调用 {@code getX/getY/getWidth/getHeight/isHovered}。
     * </p>
     */
    @Unique
    private static void yzwc$renderPageButton(ImageButton self, GuiGraphicsExtractor g,
            int x, int y, int w, int h, float hover) {
        // 原版构造翻页按钮时第 7 参传入 NEXT_PAGE_TEXT / PREVIOUS_PAGE_TEXT 作为 message
        boolean forward = YZWC_NEXT_PAGE_MSG.equals(self.getMessage());

        YzuiRipple.button(g, self, x, y, w, h, hover, self.isFocused(), self.active, self.getAlpha(), YzuiTheme.ButtonStyle.TONAL);

        MdiIcon arrow = forward ? MdiIcon.CHEVRON_RIGHT : MdiIcon.CHEVRON_LEFT;
        arrow.renderCentered(g, x, y, w, h, YzuiTheme.alpha(YzuiTheme.text(), self.getAlpha()));

        // 先判等级再取参数：本方法每个翻页按钮每帧各跑一次，
        // 4 个 int + 2 个 boolean 装箱与 varargs 数组在日志关闭时是白扔的垃圾。
        // 另降级为 trace：原先用 info（仅需 LEVEL_BASIC），一开日志就会以帧率刷屏。
        if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DEBUG)) {
            DebugLogger.CLIENT.trace(YZWC_PAGE_BTN_DBG, "YZUI page button at ({},{}) {}x{} forward={} hovered={}", x, y, w, h, forward, hover > 0f);
        }
    }


    /**
     * 判定当前配方书开关按钮对应的配方书是否处于"打开"状态。
     * <p>
     * 26.2 中 {@code RecipeBook.isOpen(RecipeBookType)} 按<b>配方书类型</b>区分开合状态，
     * 而每种 RecipeBookMenu 的类型不同：工作台/物品栏 = {@link RecipeBookType#CRAFTING}、
     * 熔炉 = {@link RecipeBookType#FURNACE}、高炉 =
     * {@link RecipeBookType#BLAST_FURNACE}、
     * 烟熏炉 = {@link RecipeBookType#SMOKER}。此前硬编码 CRAFTING 导致熔炉类屏幕打开
     * 配方书后按钮图标不变，这里改为从当前屏幕菜单动态获取类型。
     * <p>
     * 兜底：当前屏幕不是 {@link AbstractRecipeBookScreen} 时按 CRAFTING 处理
     * （非配方书屏幕不存在该按钮，仅防御未知调用路径）。
     */
    @SuppressWarnings("null")
    @Unique
    private static boolean yzwc$isRecipeBookOpen(LocalPlayer player) {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen instanceof AbstractRecipeBookScreen<?> arb) {
            return player.getRecipeBook().isOpen(arb.getMenu().getRecipeBookType());
        }
        return player.getRecipeBook().isOpen(RecipeBookType.CRAFTING);
    }
}
