package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiPageLayer;

/** 将翻页和列表渐隐边界之间的正文绘制到透明目标，随后按原顺序合成，保留底层场景。 */
@SuppressWarnings("null")
@Mixin(GuiRenderer.class)
public abstract class GuiRendererPageMixin {
    @Shadow @Final private List<?> draws;
    @Shadow private RenderPipeline previousPipeline;
    @Shadow private void addElementToMesh(GuiElementRenderState element) { throw new AssertionError(); }

    // JOML 无参构造的 w 为 1，会把正文空白处清成不透明黑色，遮住设置页的背景。
    @Unique private static final Vector4fc youzaiworldcore$transparent = new Vector4f(0f, 0f, 0f, 0f);
    @Unique private final List<YzuiPageLayer.DrawRange> youzaiworldcore$pages = new ArrayList<>();
    @Unique private int youzaiworldcore$pageStart = -1;
    @Unique private TextureTarget youzaiworldcore$pageTarget;

    @Inject(method = "prepare", at = @At("HEAD"))
    private void youzaiworldcore$resetPages(CallbackInfo ci) {
        // 连续合成复用纹理；上一帧未使用时释放，避免常驻整屏显存。
        if (youzaiworldcore$pages.isEmpty())
            youzaiworldcore$releasePageTarget();
        youzaiworldcore$pages.clear();
        youzaiworldcore$pageStart = -1;
    }

    @Inject(method = "addElementToMesh", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$markPage(GuiElementRenderState element, CallbackInfo ci) {
        if (!(element instanceof YzuiPageLayer.Boundary marker))
            return;
        ci.cancel();
        // 阻止原版将相同材质的邻接绘制跨边界合批。
        previousPipeline = null;
        if (marker.begin()) {
            youzaiworldcore$pageStart = draws.size();
            return;
        }
        int start = youzaiworldcore$pageStart;
        youzaiworldcore$pageStart = -1;
        if (start < 0 || start == draws.size())
            return;
        var renderer = Minecraft.getInstance().gameRenderer;
        RenderTarget main = renderer.mainRenderTarget();
        if (youzaiworldcore$pageTarget == null)
            youzaiworldcore$pageTarget = new TextureTarget("YZUI 翻页", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
        else if (youzaiworldcore$pageTarget.width != main.width || youzaiworldcore$pageTarget.height != main.height)
            youzaiworldcore$pageTarget.resize(main.width, main.height);
        youzaiworldcore$pages.add(new YzuiPageLayer.DrawRange(start, draws.size()));
        addElementToMesh(marker.composite(youzaiworldcore$pageTarget, renderer.gameRenderState().windowRenderState.guiScale));
    }

    @WrapMethod(method = "executeDrawRange")
    private void youzaiworldcore$renderPages(Supplier<String> label, RenderTarget target, GpuBufferSlice transform,
            int start, int end, Operation<Void> original) {
        int cursor = start;
        for (var page : youzaiworldcore$pages) {
            // 原版按背景模糊分两轮提交，另一轮的批次不在当前范围内。
            if (page.start() < start || page.end() > end)
                continue;
            if (cursor < page.start())
                original.call(label, target, transform, cursor, page.start());
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                    youzaiworldcore$pageTarget.getColorTexture(), youzaiworldcore$transparent);
            original.call(label, youzaiworldcore$pageTarget, transform, page.start(), page.end());
            // 下一段从合成四边形开始，在下一次复用透明目标之前先写回主画面。
            cursor = page.end();
        }
        if (cursor < end)
            original.call(label, target, transform, cursor, end);
    }

    @WrapOperation(method = "enableScissor", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/RenderPass;enableScissor(IIII)V"))
    private void youzaiworldcore$clampVulkanScissor(RenderPass pass, int x, int y, int width, int height,
            Operation<Void> original) {
        var device = RenderSystem.tryGetDevice();
        if (device == null || !"Vulkan".equals(device.getDeviceInfo().backendName())) {
            original.call(pass, x, y, width, height);
            return;
        }
        // 原版只限制右侧和底部。动画及滚动可把左侧或顶部移到屏幕外，Vulkan 禁止负偏移。
        var window = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState;
        int left = Math.clamp(x, 0, window.width);
        int bottom = Math.clamp(y, 0, window.height);
        int right = (int) Math.clamp((long) x + width, left, window.width);
        int top = (int) Math.clamp((long) y + height, bottom, window.height);
        original.call(pass, left, bottom, right - left, top - bottom);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void youzaiworldcore$closePageTarget(CallbackInfo ci) {
        youzaiworldcore$releasePageTarget();
    }

    @Unique
    private void youzaiworldcore$releasePageTarget() {
        if (youzaiworldcore$pageTarget != null) {
            youzaiworldcore$pageTarget.destroyBuffers();
            youzaiworldcore$pageTarget = null;
        }
    }
}
