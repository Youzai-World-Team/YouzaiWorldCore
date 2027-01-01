package top.csituka.youzaiworldcore.client.realm;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/** 将出口半空间离轴投影到矩形门面。主世界深度缓冲仍负责遮挡，门框、粒子及前方实体正常绘制。 */
@SuppressWarnings("null")
final class GateRenderer {
    private static final RenderPipeline SKY = pipeline("sky", false, "Sun", "Moon", "Clouds");
    private static final RenderPipeline OPAQUE = pipeline("terrain", false, "Atlas", "Lightmap");
    private static final RenderPipeline TRANSLUCENT = pipeline("terrain", true, "Atlas", "Lightmap");
    private static final RenderPipeline SURFACE = pipeline("surface", false, "Scene");
    private static final Map<Integer, GateTerrain> CACHE = new HashMap<>();
    private static TextureTarget scene;
    private static boolean failed;

    private GateRenderer() {}

    private static RenderPipeline pipeline(String name, boolean blend, String... samplers) {
        var shader = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "core/cloud_gate_" + name);
        var bindings = BindGroupLayout.builder().withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER);
        if (name.equals("surface")) bindings.withUniform("Projection", UniformType.UNIFORM_BUFFER);
        for (String sampler : samplers) bindings.withUniform(sampler, UniformType.COMBINED_IMAGE_SAMPLER);
        var builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID,
                        "pipeline/cloud_gate_" + name + (blend ? "_translucent" : "")))
                .withVertexShader(shader).withFragmentShader(shader).withBindGroupLayout(bindings.build())
                .withCull(false)
                .withColorTargetState(blend ? new ColorTargetState(BlendFunction.TRANSLUCENT) : ColorTargetState.DEFAULT)
                .withDepthStencilState(blend ? new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)
                        : DepthStencilState.DEFAULT);
        if (name.equals("terrain")) {
            builder.withVertexBinding(0, DefaultVertexFormat.BLOCK).withPrimitiveTopology(PrimitiveTopology.QUADS);
        } else {
            builder.withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP);
        }
        return builder.build();
    }

    static void draw(LevelTerrainRenderContext context) {
        var state = context.levelState();
        var windows = ((FabricRenderState) state).getDataOrDefault(CloudGateWindows.FRAME, List.of());
        if (windows.isEmpty()) {
            if (failed || !CACHE.isEmpty() || scene != null) clear();
            return;
        }
        if (failed) return;
        var client = Minecraft.getInstance();
        CACHE.entrySet().removeIf(entry -> {
            for (var window : windows) {
                if (entry.getKey() == window.view().token() && entry.getValue().matches(client, window.view().exit())) return false;
            }
            entry.getValue().close();
            return true;
        });
        try {
            for (var window : windows) {
                if (!window.visible()) continue;
                var terrain = CACHE.computeIfAbsent(window.view().token(), key ->
                        new GateTerrain(client.getModelManager(), client.getBlockColors(), window.view().exit()));
                float reveal = terrain.prepare(window.region(), state.gameTime, state.worldPartialTicks);
                if (reveal <= 0) continue;
                var camera = Camera.at(window, state.cameraRenderState);
                if (camera == null) continue;
                renderScene(state, camera, window, terrain, client.getTextureManager(),
                        client.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getTextureView(),
                        context.gameRenderer().levelLightmap());
                composite(context.gameRenderer().mainRenderTarget(), camera, reveal);
            }
        } catch (RuntimeException error) {
            clear();
            failed = true;
            DebugLogger.CLIENT.exception("CloudGateWindows", "云渡门实景绘制失败，保留原有旋涡", error);
        }
    }

    /** 局部横轴指向观察者右手侧，门后朝向相当于两门朝向相差再旋转半周。 */
    record Camera(Matrix4f surface, Matrix4f basis, Matrix4f projection, Vector3f eye) {
        static Camera at(CloudGateWindows.Window window, CameraRenderState camera) {
            var center = Vec3.atBottomCenterOf(window.source()).add(0, 2, 0);
            var delta = camera.pos.subtract(center);
            var front = window.facing();
            var out = window.view().facing();
            if (dot(delta, front) < 0) {
                front = front.getOpposite();
                out = out.getOpposite();
            }
            // 比原旋涡表面略靠前，避免远处深度冲突。
            double distance = dot(delta, front) - 0.13;
            if (distance < 0.05) return null;
            var right = front.getCounterClockWise();
            var surface = new Matrix4f(camera.viewRotationMatrix)
                    .translate((float) (0.13 * front.getStepX() - delta.x), (float) -delta.y,
                            (float) (0.13 * front.getStepZ() - delta.z))
                    .mul(axes(right, front)).scale(1.5F, 2, 1);
            var basis = axes(out.getClockWise(), out);
            float d = (float) distance;
            var eye = new Vector3f((float) dot(delta, right), (float) delta.y, -d);
            // 视锥四边穿过门框，反向深度 z/w = d/(d+纵深)，出口平面即近裁剪面。
            // 同一矩阵同时用于 CPU 分节剔除和显卡顶点变换。
            var projection = new Matrix4f().zero().m00(d / 1.5F).m11(d / 2)
                    .m20(eye.x / 1.5F).m21(eye.y / 2).m23(1).m32(d).m33(d)
                    .mul(new Matrix4f(basis).transpose());
            return new Camera(surface, basis, projection, basis.transformDirection(eye));
        }

        private static double dot(Vec3 delta, Direction direction) {
            return delta.x * direction.getStepX() + delta.z * direction.getStepZ();
        }

        private static Matrix4f axes(Direction right, Direction normal) {
            return new Matrix4f().m00(right.getStepX()).m02(right.getStepZ())
                    .m20(normal.getStepX()).m22(normal.getStepZ());
        }
    }

    static void renderScene(LevelRenderState state, Camera camera, CloudGateWindows.Window window,
                            GateTerrain terrain, TextureManager textures, GpuTextureView atlas, GpuTextureView lightmap) {
        if (scene == null) scene = new TextureTarget("云渡门", 576, 768, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        var view = window.view();
        var meshes = terrain.visible(camera.projection, camera.eye);
        var quads = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        int largest = 0;
        for (var mesh : meshes) largest = Math.max(largest, mesh.indices());
        var indices = quads.getBuffer(Math.max(largest, 6));
        var offset = new Vector3f(view.exit().getX() % 3072 + 0.5F + (state.gameTime % 102400 + state.worldPartialTicks) * 0.03F,
                view.cloudHeight() - view.exit().getY() - 2, view.exit().getZ() % 3072 + 0.5F).add(camera.eye);
        var environment = new Matrix4f()
                .setColumn(0, new Vector4f(view.sky(), (float) Math.toRadians(view.sunAngle())))
                .setColumn(1, new Vector4f(view.fog(), view.rain()))
                .setColumn(2, new Vector4f(offset, 0));
        var eye = new Vector4f(camera.eye, 0);
        var uniforms = RenderSystem.getDynamicUniforms();
        var samplers = RenderSystem.getSamplerCache();
        // 首次请求独立天空纹理会向显卡上传数据，必须在打开绘制通道之前完成。
        var sun = skyTexture(textures, "celestial/sun");
        var moon = skyTexture(textures, "celestial/moon/" + view.moon().getSerializedName());
        var clouds = skyTexture(textures, "clouds");
        var nearest = samplers.getClampToEdge(FilterMode.NEAREST);
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var pass = encoder.createRenderPass(() -> "云渡门内景", scene.getColorTextureView(), Optional.empty(),
                scene.getDepthTextureView(), OptionalDouble.of(0))) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(SKY));
            pass.setUniform("DynamicTransforms", uniforms.writeTransform(camera.basis, eye, new Vector3f(), environment));
            pass.setUniform("Sun", sun, nearest);
            pass.setUniform("Moon", moon, nearest);
            pass.setUniform("Clouds", clouds, nearest);
            pass.draw(4, 1, 0, 0);

            pass.setIndexBuffer(indices, quads.type());
            RenderPipeline current = null;
            for (var mesh : meshes) {
                var pipeline = mesh.layer().translucent() ? TRANSLUCENT : OPAQUE;
                if (pipeline != current) {
                    pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
                    pass.setUniform("Atlas", atlas, samplers.getClampToEdge(FilterMode.NEAREST, true));
                    pass.setUniform("Lightmap", lightmap, samplers.getClampToEdge(FilterMode.LINEAR));
                    current = pipeline;
                }
                pass.setUniform("DynamicTransforms", uniforms.writeTransform(camera.projection,
                        new Vector4f(camera.eye, mesh.layer().ordinal()), mesh.offset(), environment));
                pass.setVertexBuffer(0, mesh.buffer().slice());
                pass.drawIndexed(mesh.indices(), 1, 0, 0, 0);
            }
        }
    }

    private static GpuTextureView skyTexture(TextureManager textures, String path) {
        return textures.getTexture(Identifier.withDefaultNamespace("textures/environment/" + path + ".png")).getTextureView();
    }

    static void composite(RenderTarget target, Camera camera, float reveal) {
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var pass = encoder.createRenderPass(() -> "云渡门门面", target.getColorTextureView(), Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(SURFACE));
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms()
                    .writeTransform(camera.surface, new Vector4f(1, 1, 1, reveal)));
            pass.setUniform("Scene", scene.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(4, 1, 0, 0);
        }
    }

    static void clear() {
        CACHE.values().forEach(GateTerrain::close);
        CACHE.clear();
        if (scene != null) scene.destroyBuffers();
        scene = null;
        failed = false;
    }
}
