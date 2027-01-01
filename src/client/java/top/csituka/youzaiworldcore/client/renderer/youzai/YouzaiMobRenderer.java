package top.csituka.youzaiworldcore.client.renderer.youzai;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import top.csituka.youzaiworldcore.client.renderer.youzai.YouzaiMobModel.Shape;
import top.csituka.youzaiworldcore.entity.youzai.ModYouzaiMobs;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 悠哉生物共用原版生物渲染流程。模型、阴影半径和自发光下限按物种选择。 */
@SuppressWarnings({ "null", "deprecation" })
public final class YouzaiMobRenderer<T extends Mob> extends MobRenderer<T, YouzaiMobRenderer.State, YouzaiMobModel> {
    private final Identifier texture;
    private final int glow;

    static final class State extends LivingEntityRenderState {
        float swing;
    }

    private YouzaiMobRenderer(EntityRendererProvider.Context context, Shape shape, Identifier texture, float shadow, int glow) {
        super(context, new YouzaiMobModel(shape), shadow);
        this.texture = texture;
        this.glow = glow;
    }

    /** 在客户端初始注册时按实体 ID 绑定独立贴图。 */
    public static void initialize() {
        register(ModYouzaiMobs.STARBELL_BUD, Shape.BUD, 0.28F, 5);
        register(ModYouzaiMobs.PEARL_SNAIL, Shape.SNAIL, 0.42F, 0);
        register(ModYouzaiMobs.CLOUD_RAY, Shape.RAY, 0.45F, 4);
        register(ModYouzaiMobs.MASK_SENTINEL, Shape.SENTINEL, 0.52F, 2);
        register(ModYouzaiMobs.DUSK_BLOOM, Shape.BLOOM, 0.4F, 3);
        register(ModYouzaiMobs.WICK_WRAITH, Shape.WRAITH, 0.3F, 9);
        DebugLogger.CLIENT.debug("YouzaiMobRenderer", "已注册悠哉世界生物渲染器");
    }

    private static <T extends Mob> void register(EntityType<T> type, Shape shape, float shadow, int glow) {
        Identifier texture = EntityType.getKey(type).withPath(path -> "textures/entity/youzai/" + path + ".png");
        EntityRendererRegistry.register(type, context -> new YouzaiMobRenderer<>(context, shape, texture, shadow, glow));
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State state) { return texture; }

    @Override
    public void extractRenderState(T entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.swing = entity.getSwingAnimation(partialTick);
    }

    @Override
    protected int getBlockLightLevel(T entity, BlockPos pos) {
        // 只影响模型亮度，灯魇本身不会照亮地牢或抑制刷怪。
        return Math.max(glow, super.getBlockLightLevel(entity, pos));
    }
}
