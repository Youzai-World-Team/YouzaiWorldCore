package top.csituka.youzaiworldcore.client.renderer.youzai;

import java.util.function.Consumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import top.csituka.youzaiworldcore.client.renderer.youzai.YouzaiMobRenderer.State;

/** 按物种烘焙独立的 64×64 模型。动作仅使用渲染状态，不读取客户端世界。 */
@SuppressWarnings("null")
final class YouzaiMobModel extends EntityModel<State> {
    enum Shape {
        BUD(YouzaiMobModel::bud), SNAIL(YouzaiMobModel::snail), RAY(YouzaiMobModel::ray),
        SENTINEL(YouzaiMobModel::sentinel), BLOOM(YouzaiMobModel::bloom), WRAITH(YouzaiMobModel::wraith);

        private final Consumer<PartDefinition> build;

        Shape(Consumer<PartDefinition> build) {
            this.build = build;
        }

        private ModelPart bake() {
            var mesh = new MeshDefinition();
            build.accept(mesh.getRoot());
            return LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
    }

    private final Shape shape;
    private final ModelPart[] roots;

    YouzaiMobModel(Shape shape) {
        super(shape.bake());
        this.shape = shape;
        roots = shape == Shape.BLOOM ? new ModelPart[6] : new ModelPart[0];
        for (int i = 0; i < roots.length; ++i) roots[i] = root.getChild("root" + i);
    }

    @Override
    public void setupAnim(State state) {
        super.setupAnim(state);
        float age = state.ageInTicks;
        float drift = (float) Math.sin(age * 0.12F);
        float walk = (float) Math.sin(state.walkAnimationPos * 0.9F) * state.walkAnimationSpeed;
        float strike = (float) Math.sin(state.swing * Math.PI);
        float yaw = (float) Math.toRadians(state.yRot);
        float pitch = (float) Math.toRadians(state.xRot);
        switch (shape) {
            case BUD -> {
                var head = root.getChild("head");
                head.yRot = yaw * 0.75F;
                head.xRot = pitch * 0.55F;
                head.y += drift * 0.35F;
                root.getChild("leftLeaf").zRot += drift * 0.18F + walk * 0.5F;
                root.getChild("rightLeaf").zRot -= drift * 0.18F + walk * 0.5F;
                root.getChild("leftFoot").xRot = walk;
                root.getChild("rightFoot").xRot = -walk;
                root.y -= Math.abs(walk) * 0.8F;
            }
            case SNAIL -> {
                var head = root.getChild("head");
                head.yRot = yaw * 0.45F;
                head.z -= walk * 0.9F;
                head.getChild("leftEye").xRot += pitch * 0.55F + drift * 0.14F;
                head.getChild("rightEye").xRot += pitch * 0.55F - drift * 0.14F;
                root.getChild("shell").zRot = walk * 0.12F;
            }
            case RAY -> {
                float flap = (float) Math.sin(age * 0.28F);
                float tip = (float) Math.sin(age * 0.28F - 0.9F);
                root.y += drift * 0.85F;
                root.getChild("leftWing").zRot = flap * 0.42F;
                root.getChild("rightWing").zRot = -flap * 0.42F;
                root.getChild("leftWing").getChild("leftTip").zRot = tip * 0.62F;
                root.getChild("rightWing").getChild("rightTip").zRot = -tip * 0.62F;
                root.getChild("tail").yRot = drift * 0.3F;
                root.getChild("tail").xRot = tip * 0.18F;
            }
            case SENTINEL -> {
                root.getChild("head").yRot = yaw * 0.6F;
                root.getChild("head").xRot = pitch * 0.55F;
                root.getChild("base").yRot = age * 0.04F;
                root.getChild("core").y += drift * 0.48F;
                root.getChild("leftArm").xRot = walk * 0.52F - strike * 1.5F;
                root.getChild("rightArm").xRot = -walk * 0.52F - strike * 1.5F;
            }
            case BLOOM -> {
                var head = root.getChild("head");
                head.yRot = yaw;
                head.xRot = pitch;
                head.zRot = drift * 0.13F + strike * 0.5F;
                head.z += strike * 1.85F;
                for (int i = 0; i < roots.length; ++i) {
                    roots[i].xRot = (i % 2 == 0 ? walk : -walk) * 0.36F;
                }
            }
            case WRAITH -> {
                root.y += drift * 0.9F;
                root.z -= strike * 3;
                root.getChild("head").yRot = yaw * 0.65F;
                root.getChild("leftFlame").y += (float) Math.sin(age * 0.22F) * 1.65F;
                root.getChild("rightFlame").y -= (float) Math.sin(age * 0.22F) * 1.65F;
                root.getChild("leftThread").zRot = drift * 0.35F - 0.22F;
                root.getChild("rightThread").zRot = drift * 0.35F + 0.22F;
                root.getChild("wick").xRot = 0.24F + walk * 0.62F;
            }
        }
    }

    // 星铃芽 · 星瓣围绕花心，足与叶片独立摆动。
    private static void bud(PartDefinition root) {
        root.addOrReplaceChild("stem", CubeListBuilder.create()
                .texOffs(44, 0).addBox(-2, 0, -2, 4, 4, 4)
                .texOffs(28, 16).addBox(-3, 0, -2.5F, 6, 1, 5)
                .texOffs(38, 12).addBox(-1, 1, -2.5F, 2, 2, 1),
                PartPose.offset(0, 18, 0));
        var head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -3, -3, 8, 6, 6)
                .texOffs(32, 22).addBox(-1, -8, -1, 2, 3, 2)
                .texOffs(20, 22).addBox(-1.5F, -9, -1.5F, 3, 2, 3),
                PartPose.offset(0, 15, 0));
        head.addOrReplaceChild("rightPetal", CubeListBuilder.create()
                .texOffs(28, 0).addBox(-2, -4, -2, 4, 5, 4)
                .texOffs(40, 22).addBox(-1, -5, -1.5F, 2, 1, 3),
                PartPose.offsetAndRotation(-3, -1, 0, 0, 0, -0.7F));
        root.addOrReplaceChild("rightLeaf", CubeListBuilder.create()
                .texOffs(28, 9).addBox(-1, -1, -1, 2, 4, 3)
                .texOffs(38, 9).addBox(-0.5F, 3, 0, 1, 1, 2),
                PartPose.offsetAndRotation(-2, 19, 0, 0, 0, 0.96F));
        root.addOrReplaceChild("rightFoot", CubeListBuilder.create()
                .texOffs(50, 16).addBox(-1, 0, -1.5F, 2, 3, 3),
                PartPose.offset(-1.5F, 21, 0));
        head.addOrReplaceChild("leftPetal", CubeListBuilder.create()
                .texOffs(28, 0).addBox(-2, -4, -2, 4, 5, 4)
                .texOffs(40, 22).addBox(-1, -5, -1.5F, 2, 1, 3),
                PartPose.offsetAndRotation(3, -1, 0, 0, 0, 0.7F));
        root.addOrReplaceChild("leftLeaf", CubeListBuilder.create()
                .texOffs(28, 9).addBox(-1, -1, -1, 2, 4, 3)
                .texOffs(38, 9).addBox(-0.5F, 3, 0, 1, 1, 2),
                PartPose.offsetAndRotation(2, 19, 0, 0, 0, -0.96F));
        root.addOrReplaceChild("leftFoot", CubeListBuilder.create()
                .texOffs(50, 16).addBox(-1, 0, -1.5F, 2, 3, 3),
                PartPose.offset(1.5F, 21, 0));
        head.addOrReplaceChild("petals", CubeListBuilder.create()
                .texOffs(44, 8).addBox(-2, -6, -2, 4, 4, 4)
                .texOffs(0, 12).addBox(-5, 0, -1.9F, 10, 3, 4)
                .texOffs(0, 19).addBox(-3, 2, -2.1F, 6, 2, 4),
                PartPose.offset(0, 0, 0));
    }

    // 潮珠螺 · 两面螺纹和带珠光的眼柄。
    private static void snail(PartDefinition root) {
        root.addOrReplaceChild("foot", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-4, -1, -5, 8, 3, 12)
                .texOffs(38, 7).addBox(-3, 0, 7, 6, 2, 2),
                PartPose.offset(0, 22, 0));
        root.addOrReplaceChild("shell", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, -4, -4.5F, 10, 8, 9)
                .texOffs(0, 32).addBox(-4, -5, -3.5F, 8, 1, 7)
                .texOffs(38, 11).addBox(-2, -6, -1, 4, 1, 3),
                PartPose.offset(0, 17, 2));
        var head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(38, 0).addBox(-4, -2, -2.5F, 8, 4, 3),
                PartPose.offset(0, 20, -5));
        head.addOrReplaceChild("rightEye", CubeListBuilder.create()
                .texOffs(60, 0).addBox(-0.5F, -4, -0.5F, 1, 4, 1)
                .texOffs(54, 7).addBox(-1, -5, -1, 2, 2, 2),
                PartPose.offsetAndRotation(-2, -2, 0, 0.16F, 0, -0.2F));
        head.addOrReplaceChild("leftEye", CubeListBuilder.create()
                .texOffs(60, 0).addBox(-0.5F, -4, -0.5F, 1, 4, 1)
                .texOffs(54, 7).addBox(-1, -5, -1, 2, 2, 2),
                PartPose.offsetAndRotation(2, -2, 0, 0.16F, 0, 0.2F));
    }

    // 云帆鳐 · 分节双翼和拖尾。
    private static void ray(PartDefinition root) {
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -2, -6, 8, 4, 11)
                .texOffs(20, 19).addBox(-2, -3, -2, 4, 1, 6)
                .texOffs(20, 15).addBox(-2, -1, 5, 4, 2, 2),
                PartPose.offset(0, 18, 0));
        var rightWing = root.addOrReplaceChild("rightWing", CubeListBuilder.create()
                .texOffs(38, 0).addBox(-5, -1, -4, 5, 2, 8)
                .texOffs(0, 22).addBox(-4, -0.5F, 4, 4, 1, 2),
                PartPose.offset(-4, 18, 0));
        rightWing.addOrReplaceChild("rightTip", CubeListBuilder.create()
                .texOffs(0, 15).addBox(-4, -0.5F, -2, 4, 1, 6)
                .texOffs(40, 19).addBox(-5, -0.5F, 1, 2, 1, 4),
                PartPose.offset(-5, 0, 0));
        var leftWing = root.addOrReplaceChild("leftWing", CubeListBuilder.create()
                .texOffs(38, 0).addBox(0, -1, -4, 5, 2, 8)
                .texOffs(0, 22).addBox(0, -0.5F, 4, 4, 1, 2),
                PartPose.offset(4, 18, 0));
        leftWing.addOrReplaceChild("leftTip", CubeListBuilder.create()
                .texOffs(0, 15).addBox(0, -0.5F, -2, 4, 1, 6)
                .texOffs(40, 19).addBox(3, -0.5F, 1, 2, 1, 4),
                PartPose.offset(5, 0, 0));
        root.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(38, 10).addBox(-1, -0.5F, 0, 2, 1, 8)
                .texOffs(52, 19).addBox(-1.5F, -1, 7, 3, 2, 3),
                PartPose.offset(0, 18, 6));
    }

    // 裂面卫 · 碎石底座、悬臂和金缮面具。
    private static void sentinel(PartDefinition root) {
        root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-5, -3, -3, 10, 9, 6)
                .texOffs(34, 14).addBox(-3, 4, -2, 6, 6, 4)
                .texOffs(54, 8).addBox(-2, 0, -4, 4, 4, 1),
                PartPose.offset(0, 12, 0));
        root.addOrReplaceChild("base", CubeListBuilder.create()
                .texOffs(32, 24).addBox(-4, -1, -3, 8, 3, 6)
                .texOffs(16, 39).addBox(-3, 2, -2, 6, 1, 4),
                PartPose.offset(0, 20, 0));
        var head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, -5, -4, 10, 10, 7)
                .texOffs(16, 33).addBox(-4, -6, -3, 8, 1, 5),
                PartPose.offset(0, 3, -2));
        head.addOrReplaceChild("rightHorn", CubeListBuilder.create()
                .texOffs(54, 0).addBox(-1, -5, -1, 2, 6, 2),
                PartPose.offsetAndRotation(-4, -3, 0, 0, 0, -0.48F));
        root.addOrReplaceChild("rightArm", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-2, -2, -2, 4, 4, 4)
                .texOffs(34, 0).addBox(-2, 3, -3, 4, 8, 6)
                .texOffs(42, 33).addBox(-1.5F, 11, -2, 3, 2, 4),
                PartPose.offset(-7, 8, 0));
        head.addOrReplaceChild("leftHorn", CubeListBuilder.create()
                .texOffs(54, 0).addBox(-1, -5, -1, 2, 6, 2),
                PartPose.offsetAndRotation(4, -3, 0, 0, 0, 0.48F));
        root.addOrReplaceChild("leftArm", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-2, -2, -2, 4, 4, 4)
                .texOffs(34, 0).addBox(-2, 3, -3, 4, 8, 6)
                .texOffs(42, 33).addBox(-1.5F, 11, -2, 3, 2, 4),
                PartPose.offset(7, 8, 0));
    }

    // 暮棘花 · 轮生棘瓣和六足状支根。
    private static void bloom(PartDefinition root) {
        root.addOrReplaceChild("stem", CubeListBuilder.create()
                .texOffs(34, 0).addBox(-2, -5, -2, 4, 9, 4)
                .texOffs(34, 13).addBox(-3, 1, -3, 6, 3, 6),
                PartPose.offset(0, 17, 0));
        var head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, -5, -4, 10, 10, 7)
                .texOffs(16, 17).addBox(-3, -3, 3, 6, 6, 2),
                PartPose.offset(0, 9, 0));
        head.addOrReplaceChild("petal0", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-2, -9, -3, 4, 5, 4)
                .texOffs(50, 7).addBox(-1, -10, -2, 2, 1, 2),
                PartPose.offset(0, 0, 0));
        root.addOrReplaceChild("root0", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-1, -1, 1, 2, 2, 5)
                .texOffs(32, 22).addBox(-1, 0, 4, 2, 5, 2),
                PartPose.offsetAndRotation(0, 19, 0, 0, 0.524F, 0));
        head.addOrReplaceChild("petal1", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-2, -9, -3, 4, 5, 4)
                .texOffs(50, 7).addBox(-1, -10, -2, 2, 1, 2),
                PartPose.offsetAndRotation(0, 0, 0, 0, 0, 1.047F));
        root.addOrReplaceChild("root1", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-1, -1, 1, 2, 2, 5)
                .texOffs(32, 22).addBox(-1, 0, 4, 2, 5, 2),
                PartPose.offsetAndRotation(0, 19, 0, 0, 1.571F, 0));
        head.addOrReplaceChild("petal2", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-2, -9, -3, 4, 5, 4)
                .texOffs(50, 7).addBox(-1, -10, -2, 2, 1, 2),
                PartPose.offsetAndRotation(0, 0, 0, 0, 0, 2.094F));
        root.addOrReplaceChild("root2", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-1, -1, 1, 2, 2, 5)
                .texOffs(32, 22).addBox(-1, 0, 4, 2, 5, 2),
                PartPose.offsetAndRotation(0, 19, 0, 0, 2.618F, 0));
        head.addOrReplaceChild("petal3", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-2, -9, -3, 4, 5, 4)
                .texOffs(50, 7).addBox(-1, -10, -2, 2, 1, 2),
                PartPose.offsetAndRotation(0, 0, 0, 0, 0, 3.142F));
        root.addOrReplaceChild("root3", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-1, -1, 1, 2, 2, 5)
                .texOffs(32, 22).addBox(-1, 0, 4, 2, 5, 2),
                PartPose.offsetAndRotation(0, 19, 0, 0, 3.665F, 0));
        head.addOrReplaceChild("petal4", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-2, -9, -3, 4, 5, 4)
                .texOffs(50, 7).addBox(-1, -10, -2, 2, 1, 2),
                PartPose.offsetAndRotation(0, 0, 0, 0, 0, 4.189F));
        root.addOrReplaceChild("root4", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-1, -1, 1, 2, 2, 5)
                .texOffs(32, 22).addBox(-1, 0, 4, 2, 5, 2),
                PartPose.offsetAndRotation(0, 19, 0, 0, 4.712F, 0));
        head.addOrReplaceChild("petal5", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-2, -9, -3, 4, 5, 4)
                .texOffs(50, 7).addBox(-1, -10, -2, 2, 1, 2),
                PartPose.offsetAndRotation(0, 0, 0, 0, 0, 5.236F));
        root.addOrReplaceChild("root5", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-1, -1, 1, 2, 2, 5)
                .texOffs(32, 22).addBox(-1, 0, 4, 2, 5, 2),
                PartPose.offsetAndRotation(0, 19, 0, 0, 5.76F, 0));
    }

    // 蚀灯魇 · 笼灯、离焰与摆动的流苏。
    private static void wraith(PartDefinition root) {
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.5F, -3, -3, 7, 7, 6)
                .texOffs(26, 0).addBox(-5, -4, -4, 10, 1, 8)
                .texOffs(0, 17).addBox(-4, -5, -3, 8, 1, 6)
                .texOffs(26, 9).addBox(-4, 4, -3.5F, 8, 1, 7)
                .texOffs(32, 17).addBox(-2, -6, -2, 4, 1, 4)
                .texOffs(0, 13).addBox(-1, -8, -1, 2, 2, 2),
                PartPose.offset(0, 13, 0));
        root.addOrReplaceChild("rightFlame", CubeListBuilder.create()
                .texOffs(56, 9).addBox(-1, -2, -1, 2, 4, 2)
                .texOffs(48, 17).addBox(-0.5F, -4, -0.5F, 1, 2, 1),
                PartPose.offset(-6.5F, 14, 0));
        root.addOrReplaceChild("rightThread", CubeListBuilder.create()
                .texOffs(56, 15).addBox(-1, 0, -1, 2, 4, 2)
                .texOffs(16, 13).addBox(-1, 4, -1, 2, 1, 2),
                PartPose.offset(-2, 18, 0));
        root.addOrReplaceChild("leftFlame", CubeListBuilder.create()
                .texOffs(56, 9).addBox(-1, -2, -1, 2, 4, 2)
                .texOffs(48, 17).addBox(-0.5F, -4, -0.5F, 1, 2, 1),
                PartPose.offset(6.5F, 14, 0));
        root.addOrReplaceChild("leftThread", CubeListBuilder.create()
                .texOffs(56, 15).addBox(-1, 0, -1, 2, 4, 2)
                .texOffs(16, 13).addBox(-1, 4, -1, 2, 1, 2),
                PartPose.offset(2, 18, 0));
        root.addOrReplaceChild("wick", CubeListBuilder.create()
                .texOffs(28, 17).addBox(-0.5F, 0, -0.5F, 1, 5, 1)
                .texOffs(8, 13).addBox(-1, 4, -1, 2, 2, 2),
                PartPose.offset(0, 17, 0));
    }
}
