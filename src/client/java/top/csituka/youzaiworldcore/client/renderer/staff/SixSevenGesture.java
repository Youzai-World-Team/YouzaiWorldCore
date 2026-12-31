package top.csituka.youzaiworldcore.client.renderer.staff;

import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.entity.staff.ModStaffEntities;

/** 67 法杖的单帧动作。左右掌心朝上，交替托起数字；不持有实体或改动玩家输入。 */
@SuppressWarnings("null")
public final class SixSevenGesture {
    private static final RenderStateDataKey<SixSevenGesture> KEY = RenderStateDataKey.create(
            () -> "youzaiworldcore:67_gesture");
    private static final Identifier SIX = TextStaffProjectileRenderer.texture("67_staff/six");
    private static final Identifier SEVEN = TextStaffProjectileRenderer.texture("67_staff/seven");
    private static final Identifier PALM = TextStaffProjectileRenderer.texture("67_staff/palm");
    private static final Model.Simple RIGHT_HAND = hand(1);
    private static final Model.Simple LEFT_HAND = hand(-1);

    private final float bodyRotation;
    private final float wave;
    private final float blend;
    private Vector3f rightPalm;
    private Vector3f leftPalm;

    private SixSevenGesture(float bodyRotation, float elapsed) {
        this.bodyRotation = bodyRotation;
        // 每 6.7 刻交换一次高低，前后各用 4 刻平滑地抬手、收手。
        wave = (float) Math.sin(elapsed * Math.PI / 6.7);
        float t = Math.clamp(Math.min(elapsed, ModStaffEntities.GESTURE_TICKS - elapsed) / 4, 0, 1);
        blend = t * t * (3 - 2 * t);
    }

    /** 在提取阶段把服务端截止刻换成本帧的姿势，第一人称和旁观者共用同一节奏。 */
    public static void extract(Entity entity, float partialTick, EntityRenderState state) {
        if (state.isInvisible) return;
        int left = ModStaffEntities.gestureTicksLeft(entity);
        if (left <= 0 || !entity.isAlive() || entity.isSpectator()) return;
        float elapsed = ModStaffEntities.GESTURE_TICKS - left + partialTick;
        if (elapsed <= 0 || elapsed >= ModStaffEntities.GESTURE_TICKS) return;
        ((FabricRenderState) state).setData(KEY, new SixSevenGesture(entity.getPreciseBodyRotation(partialTick), elapsed));
    }

    /** 只查询当前渲染状态，未命中或已到期的实体不创建动作对象。 */
    public static @Nullable SixSevenGesture get(EntityRenderState state) {
        return ((FabricRenderState) state).getData(KEY);
    }

    /** 原版模型、装备和手持物分别设置动画后，统一使用相同的肩部角度。 */
    public static void poseArms(LivingEntityRenderState state, Model<?> model) {
        SixSevenGesture gesture = get(state);
        if (gesture != null) gesture.pose(model);
    }

    private boolean pose(Model<?> model) {
        ModelPart root = model.root();
        if (!root.hasChild("right_arm") || !root.hasChild("left_arm")) return false;
        ModelPart right = root.getChild("right_arm");
        ModelPart left = root.getChild("left_arm");
        if (model instanceof IllagerModel<?>) {
            // 灾厄村民每次 setupAnim 都重新选择交叉或分开的手臂。
            root.getChild("arms").visible = false;
            right.visible = left.visible = true;
        }
        if (!right.visible || !left.visible || right.isEmpty() || left.isEmpty()) return false;
        poseArm(right, 1);
        poseArm(left, -1);
        return true;
    }

    private void poseArm(ModelPart arm, int side) {
        // 保留肩膀位置及幼年缩放，先把手向前伸展，再绕手臂自身长轴翻掌。
        arm.setRotation(Mth.lerp(blend, arm.xRot, -1.39F - side * wave * 0.48F),
                Mth.lerp(blend, arm.yRot, side * 0.23F), Mth.lerp(blend, arm.zRot, 0));
        arm.rotateBy(Axis.YP.rotation(side * blend * 1.40F));
    }

    /** 沿真实模型取两只手的末端，包含潜行、骑乘、身体旋转和幼年模型的变换。 */
    public static void captureHands(LivingEntityRenderState state, Model<?> model, PoseStack poses) {
        SixSevenGesture gesture = get(state);
        if (gesture == null || !gesture.pose(model)) return;
        ModelPart root = model.root();
        poses.pushPose();
        root.translateAndRotate(poses);
        gesture.rightPalm = palmPosition(root.getChild("right_arm"), poses);
        gesture.leftPalm = palmPosition(root.getChild("left_arm"), poses);
        poses.popPose();
    }

    private static Vector3f palmPosition(ModelPart arm, PoseStack poses) {
        Vector3f palm = new Vector3f();
        arm.visit(poses, (pose, path, index, cube) -> {
            if (index == 0 && path.isEmpty()) {
                pose.pose().transformPosition((cube.minX + cube.maxX) / 32, Mth.lerp(0.90F, cube.minY, cube.maxY) / 16,
                        (cube.minZ + cube.maxZ) / 32, palm);
            }
        });
        return palm;
    }

    /** 在实体脚下的坐标系内绘制掌心数字，缺少独立手臂时额外绘制魔法手掌。 */
    public static void submit(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        SixSevenGesture gesture = get(state);
        if (gesture == null) return;
        float size = Math.clamp(state.boundingBoxHeight / 1.8F, 0.55F, 1.6F);
        if (gesture.rightPalm != null && gesture.leftPalm != null) {
            Matrix4f local = poses.last().pose().invertAffine(new Matrix4f());
            gesture.digit(poses, collector, camera, SIX, local.transformPosition(gesture.rightPalm, new Vector3f()), size);
            gesture.digit(poses, collector, camera, SEVEN, local.transformPosition(gesture.leftPalm, new Vector3f()), size);
        } else {
            gesture.magicHand(state, poses, collector, camera, 1, size);
            gesture.magicHand(state, poses, collector, camera, -1, size);
        }
    }

    private void digit(PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera, Identifier digit,
            Vector3f palm, float size) {
        TextStaffProjectileRenderer.billboard(poses, collector, camera, digit, palm.x, palm.y + 0.19F * size, palm.z,
                0.19F * size * blend, 0.23F * size * blend);
    }

    private void magicHand(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
            CameraRenderState camera, int side, float size) {
        float reach = Math.clamp(state.boundingBoxWidth * 0.5F, 0.12F, 2.5F);
        float lift = side * wave;
        Vector3f palm = new Vector3f(side * (reach + 0.20F * size),
                state.boundingBoxHeight * 0.54F + lift * 0.24F * size, -reach - 0.14F * size)
                .rotateY((float) Math.toRadians(180 - bodyRotation));
        poses.pushPose();
        poses.translate(palm.x, palm.y, palm.z);
        poses.rotateDegrees(Axis.YP, 180 - bodyRotation + side * 14);
        poses.rotateDegrees(Axis.XP, 12 + lift * 15);
        float scale = size * blend;
        poses.scale(scale, scale, scale);
        collector.submitModel(side > 0 ? RIGHT_HAND : LEFT_HAND, Unit.INSTANCE, poses, RenderTypes.entityCutout(PALM),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, side > 0 ? 0xFF65F5FF : 0xFFFFC353, null, 0);
        poses.popPose();
        digit(poses, collector, camera, side > 0 ? SIX : SEVEN, palm, size);
    }

    private static Model.Simple hand(int side) {
        CubeListBuilder boxes = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2, -1, -1, 4, 2, 4)
                .texOffs(0, 6).addBox(-1.5F, -1.25F, 3, 3, 2.5F, 1)
                .texOffs(10, 6).addBox(side > 0 ? 2 : -3, 0, -1, 1, 1.5F, 2);
        for (int i = 0; i < 4; i++) {
            float length = i == 0 || i == 3 ? 2 : 3;
            boxes.texOffs(0, 10).addBox(i - 2, -0.5F, -1 - length, 0.94F, 1.5F, length);
        }
        var cubes = boxes.getCubes().stream().map(box -> box.bake(16, 16)).toList();
        return new Model.Simple(new ModelPart(cubes, Map.of()), RenderTypes::entityCutout);
    }

    /** 定位第一人称掌心，手持物和皮肤手臂随之升降，保留中央准星位置。 */
    public void positionFirstPersonPalm(PoseStack poses, int side) {
        poses.translate(side * 0.38F, -0.32F + 0.13F * wave * side - (1 - blend) * 0.55F, -0.82F);
    }

    /** 从掌心回推皮肤模型的肩部原点，同时翻转掌心。 */
    public void positionFirstPersonArm(PoseStack poses, int side) {
        poses.rotateDegrees(Axis.YP, side * 16);
        poses.rotateDegrees(Axis.XP, -67 + 11 * wave * side);
        poses.rotateDegrees(Axis.YP, -side * 80);
        poses.translate(side * 6.75F / 16, -12.0F / 16, 0);
    }

    /** 空手时按本机视角从左到右显示 6 和 7，持物时把位置留给物品。 */
    public void submitFirstPersonItem(PoseStack poses, SubmitNodeCollector collector, int side,
            ItemStackRenderState item, int light) {
        if (item.isEmpty()) {
            poses.translate(0, 0.15F, 0);
            poses.scale(0.11F * blend, 0.132F * blend, 1);
            TextStaffProjectileRenderer.submitSprite(poses, collector, side < 0 ? SIX : SEVEN);
        } else {
            poses.translate(0, 0.12F, 0);
            poses.scale(0.45F, 0.45F, 0.45F);
            item.submit(poses, collector, light, OverlayTexture.NO_OVERLAY, 0);
        }
    }
}
