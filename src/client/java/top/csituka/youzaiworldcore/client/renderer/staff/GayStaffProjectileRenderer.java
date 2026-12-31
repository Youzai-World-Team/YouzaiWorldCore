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
import org.joml.Vector3fc;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.entity.staff.GayStaffProjectile;

/** 让飞行中的小写文字和目标头顶的大写文字、箭头始终面向相机。 */
@SuppressWarnings("null")
public final class GayStaffProjectileRenderer extends EntityRenderer<GayStaffProjectile, EntityRenderState> {
    private static final Identifier BULLET = texture("bullet");
    private static final Identifier MARKER = texture("marker");

    /** 使用原版实体位置插值，不随弹道旋转字形。 */
    public GayStaffProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "textures/entity/gay_staff/" + name + ".png");
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }

    @Override
    public void submit(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        billboard(poses, collector, camera, BULLET, 0, -0.15F, 0, 0.66F, 0.30F);
        super.submit(state, poses, collector, camera);
    }

    static void marker(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
            CameraRenderState camera, Vector3fc hatTop) {
        float bottom = Math.max(state.boundingBoxHeight, hatTop.y()) + 0.15F;
        if (state.nameTagAttachment != null && state.nameTag != null) {
            // 给原版名字牌和称号各留出一行，不替换它们的内容。
            bottom = Math.max(bottom, (float) state.nameTagAttachment.y + 0.58F + (state.scoreText == null ? 0 : 0.26F));
        }
        billboard(poses, collector, camera, MARKER, hatTop.x(), bottom, hatTop.z(), 0.99F, 0.75F);
    }

    private static void billboard(PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera,
            Identifier texture, float x, float bottom, float z, float width, float height) {
        poses.pushPose();
        poses.translate(x, bottom, z);
        poses.rotate(camera.orientation);
        poses.scale(width, height, 1);
        collector.submitCustomGeometry(poses, RenderTypes.entityCutout(texture), GayStaffProjectileRenderer::quad);
        poses.popPose();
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
