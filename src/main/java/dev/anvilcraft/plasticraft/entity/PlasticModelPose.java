package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveTransit;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** 选择与绘制共用的模型姿态，以实体位置为原点避免远离世界原点时损失精度。 */
public record PlasticModelPose(Vec3 position, Matrix4f matrix) {
    private static final int TURNS_PER_FACE = 4;
    private static final Quaternionf[] ROTATIONS = createRotations();

    public static PlasticModelPose of(AbstractPlasticEntity entity, @Nullable BondedEntityBlockEntity bonded, float partialTick) {
        Vec3 position = bonded == null && entity.level().isClientSide() ? entity.getPosition(partialTick) : entity.position();
        var matrix = new Matrix4f();
        float wobble = bonded == null ? hitWobbleAngle(entity, partialTick) : 0;
        if (wobble != 0) {
            Vec3 center = entity.getBoundingBox().getCenter().subtract(entity.position());
            matrix.translate((float) center.x, (float) center.y, (float) center.z).rotateY(wobble * Mth.DEG_TO_RAD)
                .translate((float) -center.x, (float) -center.y, (float) -center.z);
        }
        var geometry = entity.plasticraft$getGeometry();
        Vec3 pivot = geometry.rotationPivot();
        Vec3 offset = pivot.subtract(geometry.entityOrigin());
        var animation = bonded == null ? null : bonded.getHammerRotationAnimation(partialTick);
        var rotation = animation == null ? rotation(entity, partialTick)
            : interpolate(animation.from(), animation.to(), animation.progress());
        matrix.translate((float) offset.x, (float) offset.y, (float) offset.z).rotate(rotation);
        if (entity instanceof ResinAnvilEntity) {
            matrix.scale(ResinAnvilEntity.MODEL_SCALE);
        }
        matrix.translate((float) -pivot.x, (float) -pivot.y, (float) -pivot.z);
        return new PlasticModelPose(position, matrix);
    }

    public static float hitWobbleAngle(AbstractPlasticEntity entity, float partialTick) {
        float elapsed = (float) (entity.level().getGameTime() - entity.lastHit()) + partialTick;
        if (elapsed >= 0 && elapsed < AbstractPlasticEntity.WOBBLE_DURATION_TICKS) {
            return Mth.sin(elapsed / 1.5f * Mth.PI) * 3f;
        }
        return 0;
    }

    public static Quaternionfc rotation(PlasticEntityOrientation orientation) {
        return ROTATIONS[rotationIndex(orientation)];
    }

    public static Quaternionfc rotation(AbstractPlasticEntity entity, float partialTick) {
        var hammer = entity.getHammerRotationAnimation(partialTick);
        if (hammer != null) {
            return interpolate(hammer.from(), hammer.to(), hammer.progress());
        }
        AdhesiveTransit transit = entity.getExistingDataOrNull(PlasticraftAttachments.ADHESIVE_TRANSIT.get());
        if (transit != null && transit.plastic()) {
            return interpolate(PlasticEntityOrientation.unpack(transit.startOrientation()),
                PlasticEntityOrientation.unpack(transit.targetOrientation()),
                (float) transit.rotationProgress(entity.level().getGameTime(), partialTick));
        }
        return rotation(entity.getOrientation());
    }

    public static Quaternionf interpolate(PlasticEntityOrientation from, PlasticEntityOrientation to, float progress) {
        return new Quaternionf(rotation(from)).slerp(rotation(to), progress);
    }

    public Vec3 world(Vec3 point) {
        Vector3f offset = matrix.transformPosition(point.toVector3f());
        return position.add(offset.x, offset.y, offset.z);
    }

    private static Quaternionf[] createRotations() {
        Quaternionf[] rotations = new Quaternionf[Direction.values().length * TURNS_PER_FACE];
        for (Direction face : Direction.values()) {
            for (int turn = 0; turn < TURNS_PER_FACE; turn++) {
                PlasticEntityOrientation orientation = new PlasticEntityOrientation(face, turn);
                rotations[rotationIndex(orientation)] = createRotation(orientation);
            }
        }
        return rotations;
    }

    private static Quaternionf createRotation(PlasticEntityOrientation orientation) {
        Direction orthogonal = orientation.orthogonalAxis();
        Direction up = orientation.attachmentFace();
        Direction longitudinal = orientation.longAxis();
        Matrix3f basis = new Matrix3f()
            .setColumn(0, orthogonal.getStepX(), orthogonal.getStepY(), orthogonal.getStepZ())
            .setColumn(1, up.getStepX(), up.getStepY(), up.getStepZ())
            .setColumn(2, longitudinal.getStepX(), longitudinal.getStepY(), longitudinal.getStepZ());
        return new Quaternionf().setFromNormalized(basis);
    }

    private static int rotationIndex(PlasticEntityOrientation orientation) {
        return orientation.attachmentFace().get3DDataValue() * TURNS_PER_FACE + orientation.quarterTurn();
    }
}
