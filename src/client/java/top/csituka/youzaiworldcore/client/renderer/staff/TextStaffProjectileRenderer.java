package top.csituka.youzaiworldcore.client.renderer.staff;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.entity.staff.TextStaffProjectile;

/** 让两种法杖的文字弹和标记始终面向相机。 */
@SuppressWarnings("null")
public final class TextStaffProjectileRenderer extends EntityRenderer<TextStaffProjectile, EntityRenderState> {
    private final Identifier bullet;
    private final float width;

    /** 使用原版实体位置插值，不随弹道旋转字形。 */
    public TextStaffProjectileRenderer(EntityRendererProvider.Context context, String staff, float width) {
        super(context);
        this.bullet = texture(staff + "/bullet");
        this.width = width;
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "textures/entity/" + name + ".png");
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }

    @Override
    public void submit(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        billboard(poses, collector, camera, bullet, 0, -0.15F, 0, width, 0.30F);
        super.submit(state, poses, collector, camera);
    }

    static void billboard(PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera,
            Identifier texture, float x, float bottom, float z, float width, float height) {
        poses.pushPose();
        poses.translate(x, bottom, z);
        poses.rotate(camera.orientation);
        poses.scale(width, height, 1);
        submitSprite(poses, collector, texture);
        poses.popPose();
    }

    static void submitSprite(PoseStack poses, SubmitNodeCollector collector, Identifier texture) {
        collector.submitCustomGeometry(poses, RenderTypes.entityCutout(texture), TextStaffProjectileRenderer::quad);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vertices) {
        vertex(pose, vertices, 0, 1);
        vertex(pose, vertices, 1, 1);
        vertex(pose, vertices, 1, 0);
        vertex(pose, vertices, 0, 0);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vertices, float u, float v) {
        vertices.addVertex(pose, u - 0.5F, 1 - v, 0).setColor(-1).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, 0, 0, 1);
    }
}
