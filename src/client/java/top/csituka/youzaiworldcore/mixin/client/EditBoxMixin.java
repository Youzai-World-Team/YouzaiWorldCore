package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mezz.jei.gui.input.GuiTextFieldFilter;
import net.minecraft.client.gui.components.IMEPreeditOverlay;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.render.YzuiSearchField;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import top.csituka.youzaiworldcore.client.screen.widget.SecretEditBox;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

/**
 * 完全替换原版输入框渲染，使其与 {@code TransparentButton} 视觉一致。
 * 自行绘制背景 + 文字 + 光标，避免原版精灵/textY 依赖问题。
 */
@Mixin(EditBox.class)
@SuppressWarnings("null")
public class EditBoxMixin {

    private static int textColor() {
        return YzuiTheme.text();
    }

    private static int textColorDisabled() {
        return YzuiTheme.textMuted();
    }

    private static int cursorColor() {
        return YzuiTheme.primary();
    }

    /** 选中文本高亮色：半透明蓝（ARGB），适配 YZUI 白色背景（原版 0xFF0000FF 不透明蓝会完全盖住白底） */
    private static int highlightColor() {
        return YzuiTheme.selection();
    }

    private static final int PADDING = 4;

    @Unique
    private final YzuiHover yzwc$hover = new YzuiHover();

    @Shadow
    private String value;
    @Shadow
    private net.minecraft.client.gui.Font font;
    @Shadow
    private boolean isEditable;
    @Shadow
    private int cursorPos;
    @Shadow
    private int highlightPos;
    @Shadow
    private int displayPos;
    @Shadow
    private long focusedTime;
    @Shadow
    private String suggestion;
    @Shadow
    private net.minecraft.network.chat.Component hint;

    @Shadow private int textX;
    @Shadow private int textY;
    @Shadow private IMEPreeditOverlay preeditOverlay;

    // 原版按原字符串计算点击与滚动位置。密钥框实际显示圆点，必须按同一串圆点测宽。
    @ModifyExpressionValue(method = {"findClickedPositionInText", "scrollTo", "getScreenX", "updateTextPosition",
            "extractWidgetRenderState"}, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/EditBox;value:Ljava/lang/String;", opcode = 180))
    private String youzaiworldcore$visibleText(String text) {
        return (Object) this instanceof SecretEditBox ? SecretEditBox.mask(text) : text;
    }

    @Unique
    private boolean youzaiworldcore$search() {
        EditBox box = (EditBox) (Object) this;
        if (!YzuiTheme.styleWidgets() || box instanceof GuiTextFieldFilter) return false;
        if (box instanceof YzuiSearchBox) return true;
        // 原版配方书、世界列表等使用语义明确的翻译键，不匹配显示出来的字符串。
        return box.getMessage() != null && box.getMessage().getContents() instanceof TranslatableContents key
                && switch (key.getKey()) {
                    case "itemGroup.search", "gui.search", "selectWorld.search", "gui.recipebook.search_hint" -> true;
                    default -> false;
                };
    }

    @Inject(method = "getInnerWidth", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$searchWidth(CallbackInfoReturnable<Integer> cir) {
        if (!youzaiworldcore$search()) return;
        var box = (EditBox) (Object) this;
        int width = box.getWidth(), height = box.getHeight();
        cir.setReturnValue(Math.max(1, width - YzuiSearchField.leading(width, height)
                - YzuiSearchField.trailing(width, height)));
    }

    @Inject(method = "updateTextPosition", at = @At("TAIL"))
    private void youzaiworldcore$searchOrigin(CallbackInfo ci) {
        if (!youzaiworldcore$search()) return;
        var box = (EditBox) (Object) this;
        textX = box.getX() + YzuiSearchField.leading(box.getWidth(), box.getHeight());
        textY = box.getY() + (box.getHeight() - 8) / 2;
    }

    @ModifyExpressionValue(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/EditBox;isBordered()Z"))
    private boolean youzaiworldcore$searchBorder(boolean bordered) {
        return bordered && !youzaiworldcore$search();
    }

    @Inject(method = "onClick", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$clearSearch(MouseButtonEvent event, boolean doubleClick, CallbackInfo ci) {
        var box = (EditBox) (Object) this;
        if (isEditable && box.isActive() && !value.isEmpty() && youzaiworldcore$search()
                && YzuiSearchField.overClear(box.getX(), box.getY(), box.getWidth(), box.getHeight(), event.x(), event.y())) {
            box.setValue("");
            box.setFocused(true);
            ci.cancel();
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$escapeSearch(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        var box = (EditBox) (Object) this;
        if (event.isEscape() && box.canConsumeInput() && preeditOverlay == null && !value.isEmpty() && youzaiworldcore$search()) {
            box.setValue("");
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true)
    private void yzwc$replaceAll(
            GuiGraphicsExtractor gfx, int mx, int my, float pt, CallbackInfo ci) {
        EditBox self = (EditBox) (Object) this;
        // JEI 的框体和正文是两次独立提取，内部 EditBox 已平移到正文起点。
        // 保留它的原生正文、格式化和光标，外层框体由 JEI 的主题入口绘制一次。
        if (self instanceof GuiTextFieldFilter)
            return;
        if (!self.isVisible())
            return;

        // YZUI 禁用时回退到原版渲染，让资源包可以替换 UI（模组自定义屏幕除外）
        if (!YzuiTheme.styleWidgets()) {
            return;
        }

        // 搜索正文交还原版，保留光标滚动、双击选词、IME 预编辑及格式化。
        if (youzaiworldcore$search()) {
            int x = self.getX(), y = self.getY(), w = self.getWidth(), h = self.getHeight();
            textX = x + YzuiSearchField.leading(w, h);
            textY = y + (h - 8) / 2;
            boolean filled = isEditable && !value.isEmpty();
            float radius = self instanceof YzuiSearchBox search ? search.radius() : h / 2f;
            YzuiSearchField.draw(gfx, x, y, w, h, radius, yzwc$hover.sample(self.isMouseOver(mx, my)), self.isFocused(),
                    self.isActive(), self.getAlpha(), filled, YzuiSearchField.overClear(x, y, w, h, mx, my));
            self.setTextShadow(false);
            self.setTextColor(YzuiTheme.text());
            self.setTextColorUneditable(YzuiTheme.textMuted());
            if (!self.isFocused() && value.isEmpty() && hint != null && preeditOverlay == null) {
                YzuiTheme.label(gfx, font, hint, textX, textY, self.getInnerWidth(),
                        YzuiTheme.alpha(YzuiTheme.textMuted(), self.getAlpha()), false);
                ci.cancel();
            } else if (!self.isFocused() && font.width(value) > self.getInnerWidth()) {
                YzuiTheme.label(gfx, font, net.minecraft.network.chat.Component.literal(value), textX, textY,
                        self.getInnerWidth(), YzuiTheme.alpha(YzuiTheme.text(), self.getAlpha()), false);
                ci.cancel();
            }
            return;
        }

        // 保留原版工作方块输入框的样式（告示牌/聊天/创造搜索/铁砧等），
        // 但容许 YZUI 自定义物品栏屏幕中的搜索框（配方书搜索）应用 YZUI 样式
        net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().gui.screen();
        if (screen instanceof ChatScreen
                || screen instanceof CreativeModeInventoryScreen
                || (screen instanceof AbstractContainerScreen
                        && !YzuiTheme.isModScreen(screen))) {
            return;
        }

        int x = self.getX(), y = self.getY(), w = self.getWidth(), h = self.getHeight();
        YzuiTheme.field(gfx, x, y, w, h, yzwc$hover.sample(self.isActive() && self.isMouseOver(mx, my)),
                self.isFocused(), self.isActive(), self.getAlpha());
        int fg = self.isActive() ? textColor() : textColorDisabled();
        int a = (int) (self.getAlpha() * 255);
        int textColor = (a << 24) | (fg & 0x00FFFFFF);

        String text = this.value != null ? this.value : "";
        if (self instanceof SecretEditBox) text = SecretEditBox.mask(text);
        int textY = y + (h - 8) / 2;

        // ---- 文字 ----
        int maxW = w - PADDING * 2;
        String clipped = this.font.plainSubstrByWidth(
                text.length() > this.displayPos ? text.substring(this.displayPos) : "", maxW);
        int textX = x + PADDING;

        // ---- 选中文本高亮（复刻原版 renderHighlight：选中范围 = cursorPos..highlightPos，
        // 裁剪到可视区；半透明蓝适配 YZUI 白底，绘制在文本下层） ----
        if (!text.isEmpty() && !clipped.isEmpty()) {
            int selStart = Math.min(this.cursorPos, this.highlightPos);
            int selEnd = Math.max(this.cursorPos, this.highlightPos);
            int visStart = Math.max(selStart, this.displayPos);
            int visEnd = Math.min(selEnd, this.displayPos + clipped.length());
            if (visStart < visEnd) {
                int hlX1 = textX + this.font.width(text.substring(this.displayPos, visStart));
                int hlX2 = textX + this.font.width(text.substring(this.displayPos, visEnd));
                int hx1 = Math.min(hlX1, textX + w);
                int hx2 = Math.min(hlX2, textX + w);
                gfx.fill(RenderPipelines.GUI_TEXT_HIGHLIGHT, hx1, textY - 1, hx2 - 1, textY + 9, highlightColor());
            }
        }

        if (!clipped.isEmpty()) {
            gfx.text(this.font, clipped, textX, textY, textColor, false);
        }

        // ---- 占位提示 ----
        if (clipped.isEmpty() && this.hint != null && !self.isFocused()) {
            int hintColor = (a << 24) | (YzuiTheme.textMuted() & 0xFFFFFF); // 深灰（避免与白底背景混色）
            String hintStr = this.hint.getString();
            String hintClipped = this.font.plainSubstrByWidth(hintStr, maxW);
            gfx.text(this.font, hintClipped, textX, textY, hintColor, false);
        }

        // ---- 光标 ----
        if (self.isFocused() && cursorVisible()) {
            int relCursor = Mth.clamp(this.cursorPos - this.displayPos, 0, clipped.length());
            int cursorX = textX + (relCursor > 0 ? this.font.width(clipped.substring(0, relCursor)) : 0);
            gfx.fill(cursorX, textY - 1, cursorX + 1, textY + 8, cursorColor());
        }

        // ---- 补全建议 ----
        if (this.suggestion != null && !this.suggestion.isEmpty() && !text.isEmpty()) {
            int sugX = textX + this.font.width(clipped);
            int sugColor = (a << 24) | (YzuiTheme.textMuted() & 0xFFFFFF);
            String sugClipped = this.font.plainSubstrByWidth(this.suggestion, maxW - this.font.width(clipped));
            if (!sugClipped.isEmpty()) {
                gfx.text(this.font, sugClipped, sugX, textY, sugColor, false);
            }
        }

        // ---- 光标样式 ----
        if (self.isHovered()) {
            gfx.requestCursor(self.isActive()
                    ? com.mojang.blaze3d.platform.cursor.CursorTypes.IBEAM
                    : com.mojang.blaze3d.platform.cursor.CursorTypes.NOT_ALLOWED);
        }

        ci.cancel();
    }

    @Unique
    private boolean cursorVisible() {
        return (net.minecraft.util.Util.getMillis() - this.focusedTime) / 500L % 2L == 0L;
    }
}
