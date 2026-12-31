package top.csituka.youzaiworldcore.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 将翻页正文作为一张预乘透明图片合成。中间保留原像素，横纵渐隐分别由顶点透明度和红色通道插值。 */
@SuppressWarnings("null")
public record YzuiPageLayer(ScreenRectangle bounds, float fade, float topFade, float bottomFade,
        TextureSetup textureSetup, float u, float v)
        implements GuiElementRenderState {
    private static final RenderPipeline PIPELINE = createPipeline();

    private static RenderPipeline createPipeline() {
        var base = RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;
        var builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "pipeline/yzui_page"))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader(Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "core/yzui_page"))
                .withColorTargetState(base.getColorTargetStates().getFirst())
                .withVertexBinding(0, base.getVertexFormatBinding(0))
                .withPrimitiveTopology(base.getPrimitiveTopology());
        base.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
        return builder.build();
    }

    /** 独立分层保证原版按材质排序及延后生成字形时，正文不会和标题、滚动条混在同一批。 */
    public static void boundary(GuiRenderState state, ActiveTextCollector.Parameters parameters,
            boolean begin, int fade, int top, int bottom) {
        ScreenRectangle clip = parameters.scissor();
        if (clip == null || clip.width() <= 0 || clip.height() <= 0)
            return;
        state.nextStratum();
        float scaleY = parameters.pose().m11();
        state.addGuiElement(new Boundary(clip, Math.min(clip.width() / 2f, fade * parameters.pose().m00()),
                Math.min(clip.height() / 2f, top * scaleY), Math.min(clip.height() / 2f, bottom * scaleY), begin));
        state.nextStratum();
    }

    /** 提交到透明纹理的连续绘制批次，含起点、不含终点。 */
    public record DrawRange(int start, int end) { }

    /** 在原版整理绘制批次时由分页渲染器消费，标记自身不产生几何。 */
    public record Boundary(ScreenRectangle bounds, float fade, float topFade, float bottomFade, boolean begin) implements GuiElementRenderState {
        @Override public void buildVertices(VertexConsumer out) { }
        @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public ScreenRectangle scissorArea() { return bounds; }

        /** 取实际帧缓冲尺寸换算纹理坐标，避免窗口宽高不能被 GUI 比例整除时文字发虚。 */
        public YzuiPageLayer composite(RenderTarget target, int scale) {
            var texture = TextureSetup.singleTexture(target.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            return new YzuiPageLayer(bounds, fade, topFade, bottomFade, texture, (float) scale / target.width, (float) scale / target.height);
        }
    }

    @Override public RenderPipeline pipeline() { return PIPELINE; }
    @Override public ScreenRectangle scissorArea() { return bounds; }

    @Override
    public void buildVertices(VertexConsumer out) {
        float top = bounds.top(), bottom = bounds.bottom();
        if (topFade > 0) strip(out, top, top + topFade, 0, 255);
        strip(out, top + topFade, bottom - bottomFade, 255, 255);
        if (bottomFade > 0) strip(out, bottom - bottomFade, bottom, 255, 0);
    }

    private void strip(VertexConsumer out, float top, float bottom, int start, int end) {
        if (top >= bottom) return;
        float left = bounds.left(), right = bounds.right();
        if (fade > 0) quad(out, left, left + fade, top, bottom, 0, 255, start, end);
        quad(out, left + fade, right - fade, top, bottom, 255, 255, start, end);
        if (fade > 0) quad(out, right - fade, right, top, bottom, 255, 0, start, end);
    }

    private void quad(VertexConsumer out, float left, float right, float top, float bottom,
            int l, int r, int t, int b) {
        if (left >= right) return;
        vertex(out, left, top, l, t);
        vertex(out, left, bottom, l, b);
        vertex(out, right, bottom, r, b);
        vertex(out, right, top, r, t);
    }

    private void vertex(VertexConsumer out, float x, float y, int horizontal, int vertical) {
        out.addVertex(x, y, 0).setUv(x * u, 1 - y * v).setColor(horizontal << 24 | vertical << 16);
    }
}
