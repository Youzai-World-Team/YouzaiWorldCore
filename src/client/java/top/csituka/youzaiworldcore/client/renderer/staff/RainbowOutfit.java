package top.csituka.youzaiworldcore.client.renderer.staff;

import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.SheepRenderState;
import net.minecraft.client.renderer.entity.state.SlimeRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import top.csituka.youzaiworldcore.entity.staff.ModStaffEntities;

/** 变GAY法杖的临时装扮。只随本帧的渲染状态传递，不修改实体模型、皮肤或装备。 */
@SuppressWarnings("null")
public final class RainbowOutfit {
    private static final RenderStateDataKey<RainbowOutfit> KEY = RenderStateDataKey.create(
            () -> "youzaiworldcore:rainbow_outfit");
    private static final Identifier TEXTURE = TextStaffProjectileRenderer.texture("gay_staff/outfit");
    private static final Identifier MARKER = TextStaffProjectileRenderer.texture("gay_staff/marker");
    private static final Model.Simple HAT = model(CubeListBuilder.create()
            .texOffs(0, 0).addBox(-5, -7, -5, 10, 6, 10)
            .texOffs(0, 16).addBox(-6, -1, -6, 12, 1, 12));
    private static final Model.Simple SHIRT = model(CubeListBuilder.create()
            .texOffs(0, 30).addBox(-4, -6, -2, 8, 12, 4));
    private static final Model.Simple SLEEVE = model(CubeListBuilder.create()
            .texOffs(24, 30).addBox(-2, -3, -2, 4, 6, 4));

    private final float bodyRotation;
    private Matrix4f hatPose;
    private boolean hasShirt;

    private RainbowOutfit(float bodyRotation) {
        this.bodyRotation = bodyRotation;
    }

    private static Model.Simple model(CubeListBuilder builder) {
        var cubes = builder.getCubes().stream().map(definition -> definition.bake(64, 64)).toList();
        return new Model.Simple(new ModelPart(cubes, Map.of()), RenderTypes::entityCutout);
    }

    /** 只为当前可见且标记仍有效的目标记录朝向，不在绘制阶段读取世界。 */
    public static void extract(Entity entity, float partialTick, EntityRenderState state) {
        if (entity instanceof LivingEntity living && !state.isInvisible && ModStaffEntities.hasOutfit(living)
                && living.isAlive() && !living.isSpectator()) {
            ((FabricRenderState) state).setData(KEY, new RainbowOutfit(living.getPreciseBodyRotation(partialTick)));
            if (state.nameTag != null && state.nameTagAttachment != null) {
                state.nameTagAttachment = state.nameTagAttachment.add(0, 0.30, 0);
            }
        }
    }

    /** 判断本帧是否需要为彩虹装扮准备模型姿势。 */
    public static boolean isActive(LivingEntityRenderState state) {
        return ((FabricRenderState) state).getData(KEY) != null;
    }

    /** 在原版生物的模型坐标系内沿部件树取姿势，保留幼年缩放、转头、潜行和摆臂。 */
    public static <S extends LivingEntityRenderState> void submitModel(S state, EntityModel<? super S> model,
            PoseStack poses, SubmitNodeCollector collector) {
        RainbowOutfit outfit = ((FabricRenderState) state).getData(KEY);
        if (outfit == null) return;
        outfit.hatPose = null;
        outfit.hasShirt = false;
        model.root().visit(poses, (pose, path, index, cube) -> {
            if (index != 0) return;
            float w = cube.maxX - cube.minX;
            float h = cube.maxY - cube.minY;
            float d = cube.maxZ - cube.minZ;
            if (w <= 0 || h <= 0 || d <= 0) return;
            float x = (cube.minX + cube.maxX) / 32;
            float z = (cube.minZ + cube.maxZ) / 32;
            // 小鸡和恶魂等模型把脸画在方形身体上，衣服只包住下部。
            boolean body = path.endsWith("/body");
            boolean singleCube = body && w == h && w == d && !model.root().hasChild("head");
            if ((path.endsWith("/head") || singleCube) && outfit.hatPose == null) {
                float extra = state instanceof HumanoidRenderState human && !human.headEquipment.isEmpty() ? 2.5F : 1.4F;
                outfit.draw(HAT, state, poses, collector, x, (cube.minY + 0.6F) / 16, z,
                        (w + extra) / 10, Math.clamp(w / 9, 0.45F, 1.25F), (d + extra) / 10);
            }
            if (body && !outfit.hasShirt) {
                float extra = padding(state);
                float height = singleCube ? h * 0.35F : h + extra;
                float y = singleCube ? cube.maxY - height / 2 : cube.minY + h / 2;
                outfit.draw(SHIRT, state, poses, collector, x, y / 16, z,
                        (w + extra) / 8, height / 12, (d + extra) / 4);
                outfit.hasShirt = true;
            } else if (path.endsWith("/left_arm") || path.endsWith("/right_arm")) {
                // 袖子略高于衣身，避免手臂贴近身体时两个表面重叠闪烁。
                float extra = padding(state) + 0.15F;
                outfit.draw(SLEEVE, state, poses, collector, x, (cube.minY + h / 4) / 16, z,
                        (w + extra) / 4, (h / 2 + extra) / 6, (d + extra) / 4);
            }
        });
    }

    private static float padding(LivingEntityRenderState state) {
        if (state instanceof HumanoidRenderState human) return human.chestEquipment.isEmpty() ? 0.9F : 2.4F;
        if (state instanceof SheepRenderState sheep && !sheep.isSheared) return 4.0F;
        // 给村民等模型已有的外衣保留每侧半个像素以上的间距。
        return 1.3F;
    }

    /** 回到实体脚下的坐标系后补齐缺失的部件，再在头顶显示箭头。 */
    public static void submitMarker(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
            CameraRenderState camera) {
        RainbowOutfit outfit = ((FabricRenderState) state).getData(KEY);
        if (outfit == null) return;
        if (outfit.hatPose == null || !outfit.hasShirt) {
            // GeckoLib 猫等自定义渲染器不一定提供原版头部或身体，按实体尺寸绘制。
            float w = Math.clamp(state.boundingBoxWidth, 0.2F, 3.0F);
            float h = state.boundingBoxHeight;
            poses.pushPose();
            poses.rotate(Axis.YP.rotationDegrees(180 - outfit.bodyRotation));
            poses.scale(-1, -1, 1);
            if (outfit.hatPose == null) {
                float size = Math.min(w * 1.25F, 2.0F);
                if (state instanceof CatRenderState cat) {
                    // 本模组猫模型的头顶在第 11 像素，坐姿动画向上和向后各移 3 像素。
                    float offset = cat.isSitting ? 3 : 0;
                    outfit.draw(HAT, state, poses, collector, 0, -(11 + offset) * cat.scale / 16,
                            (-9.5F + offset) * cat.scale / 16, size, size, size);
                } else {
                    outfit.draw(HAT, state, poses, collector, 0, -h, 0, size, size, size);
                }
            }
            if (!outfit.hasShirt) {
                float center = state instanceof SlimeRenderState ? 0.22F : 0.50F;
                outfit.draw(SHIRT, state, poses, collector, 0, -h * center, 0,
                        w * 2.1F, h * center * 1.2F, w * 4.2F);
            }
            poses.popPose();
        }
        // 还原到实体局部坐标。对准帽顶中心，并给低头时翘起的帽角留出空间。
        Matrix4f hat = poses.last().pose().invertAffine(new Matrix4f()).mulAffine(outfit.hatPose);
        Vector3f top = hat.transformPosition(0, -7.0F / 16, 0, new Vector3f());
        top.y = Math.max(hat.m31(), top.y) + (Math.abs(hat.m01()) + Math.abs(hat.m21())) * 5 / 16;
        float bottom = Math.max(state.boundingBoxHeight, top.y()) + 0.15F;
        if (state.nameTagAttachment != null && state.nameTag != null) {
            // 给原版名字牌和称号各留出一行，不替换它们的内容。
            bottom = Math.max(bottom, (float) state.nameTagAttachment.y + 0.58F + (state.scoreText == null ? 0 : 0.26F));
        }
        TextStaffProjectileRenderer.billboard(poses, collector, camera, MARKER, top.x(), bottom, top.z(), 0.99F, 0.75F);
    }

    private void draw(Model.Simple model, EntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
            float x, float y, float z, float width, float height, float depth) {
        poses.pushPose();
        poses.translate(x, y, z);
        poses.scale(width, height, depth);
        if (model == HAT) {
            hatPose = new Matrix4f(poses.last().pose());
        }
        collector.submitModel(model, Unit.INSTANCE, poses, RenderTypes.entityCutout(TEXTURE), state.lightCoords,
                OverlayTexture.NO_OVERLAY, -1, null, 0);
        poses.popPose();
    }
}
