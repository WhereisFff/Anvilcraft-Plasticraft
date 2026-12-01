package dev.anvilcraft.plasticraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 各种材料在提取阶段解算外形和内容物，黏合方块也可以按自身光照提取相同网格。 */
public abstract class PlasticEntityRenderer<T extends AbstractPlasticEntity> extends EntityRenderer<T, PlasticRenderGeometry.EntityState> {
    protected PlasticEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    @Override
    public final PlasticRenderGeometry.EntityState createRenderState() {
        return new PlasticRenderGeometry.EntityState();
    }

    @Override
    public final void extractRenderState(T entity, PlasticRenderGeometry.EntityState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        if (state.packedLightOverride >= 0) {
            state.lightCoords = state.packedLightOverride;
        }
        PoseStack pose = new PoseStack();
        applyHitWobble(entity, partialTick, pose);
        this.extractGeometry(entity, partialTick, pose, state.geometry, state.lightCoords);
    }

    /** 普通实体与延迟提交的透明实体共用同一摇晃姿态。 */
    public static void applyHitWobble(AbstractPlasticEntity entity, float partialTick, PoseStack pose) {
        float rotation = hitWobbleAngle(entity, partialTick);
        if (rotation != 0) {
            Vec3 center = entity.getBoundingBox().getCenter().subtract(entity.position());
            pose.translate(center.x, center.y, center.z);
            pose.mulPose(Axis.YP.rotationDegrees(rotation));
            pose.translate(-center.x, -center.y, -center.z);
        }
    }

    static float hitWobbleAngle(AbstractPlasticEntity entity, float partialTick) {
        float elapsed = (float) (entity.level().getGameTime() - entity.lastHit()) + partialTick;
        if (elapsed >= 0 && elapsed < AbstractPlasticEntity.WOBBLE_DURATION_TICKS) {
            return Mth.sin(elapsed / 1.5f * Mth.PI) * 3f;
        }
        return 0;
    }

    @Override
    public final void submit(PlasticRenderGeometry.EntityState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        state.geometry.submit(pose, collector, camera);
        super.submit(state, pose, collector, camera);
    }

    public abstract void extractGeometry(T entity, float partialTick, PoseStack pose, PlasticRenderGeometry geometry, int light);
}
