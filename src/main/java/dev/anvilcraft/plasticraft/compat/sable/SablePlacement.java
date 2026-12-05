package dev.anvilcraft.plasticraft.compat.sable;

import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityCollisionBox;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.UnaryOperator;

/** 将运动结构上的放置查询与塑料实体的真实几何统一到同一坐标系。 */
public final class SablePlacement {
    private static final double CONTACT_EPSILON = 1e-5;

    private SablePlacement() {
    }

    /** Sable 移出下落方块时以半高处为锚点，实体本身的碰撞体保持直立。 */
    public static Vec3 projectPosition(AbstractPlasticEntity entity, Pose3dc pose) {
        return projectPosition(entity, entity.position(), pose);
    }

    private static Vec3 projectPosition(AbstractPlasticEntity entity, Vec3 position, Pose3dc pose) {
        double offset = entity.getBbHeight() / 2d;
        return pose.transformPosition(position.add(0, offset, 0)).add(0, -offset, 0);
    }

    /** 在加入世界前取得该实体最终占用的位置。 */
    public static Vec3 spawnPosition(AbstractPlasticEntity entity, Vec3 position) {
        SubLevel structure = Sable.HELPER.getContaining(entity.level(), position);
        if (structure == null || !EntitySubLevelUtil.shouldKick(entity)) {
            return position;
        }
        return projectPosition(entity, position, structure.logicalPose());
    }

    /** 船上新增的塑料已换算到生成位置，不能再用船内的格点位置比对世界实体。 */
    public static boolean clearOfEntities(AbstractPlasticEntity entity, PlasticEntityCollisionBox worldBox) {
        List<Entity> candidates = entity.level().getEntities(entity, worldBox.bounds(),
            other -> EntitySelector.NO_SPECTATORS.test(other) && entity.canCollideWith(other));
        if (candidates.isEmpty()) {
            return true;
        }
        List<PlasticConvexShape> parts = solids(worldBox);
        for (Entity candidate : candidates) {
            List<PlasticConvexShape> obstacles = PlasticConvexCollisionResolver.collisionShapes(
                candidate, candidate.getBoundingBox());
            SubLevel owner = Sable.HELPER.getContaining(candidate);
            if (owner == null ? PlasticConvexCollisionResolver.intersects(parts, obstacles)
                : intersectsAcrossFrames(parts, obstacles, owner, null)) {
                return false;
            }
        }
        return true;
    }

    private static List<PlasticConvexShape> solids(PlasticEntityCollisionBox box) {
        return box.hasConvexComponents()
            ? box.convexComponents()
            : box.components().stream().map(PlasticConvexShape::box).toList();
    }

    /** 盒体仅用于筛选候选。旋转结构上的窄缝和塑料斜面按实际形状求交。 */
    public static boolean intersects(VoxelShape query, Entity entity, ShapedCollisionEntity shaped) {
        if (query.isEmpty()) {
            return false;
        }
        var source = Sable.HELPER.getContaining(entity.level(), query.bounds().getCenter());
        var destination = Sable.HELPER.getContaining(entity);
        PlasticEntityCollisionBox plastic = shaped.plasticraft$getCollisionBox();
        if (source == destination) {
            if (!query.bounds().intersects(plastic.bounds())) {
                return false;
            }
            if (!plastic.hasConvexComponents()) {
                return Shapes.joinIsNotEmpty(query, plastic.shape(), BooleanOp.AND);
            }
            for (AABB part : query.toAabbs()) {
                if (PlasticConvexCollisionResolver.intersects(PlasticConvexShape.box(part), plastic.convexComponents())) {
                    return true;
                }
            }
            return false;
        }
        if (!boundsIn(query.bounds(), source, destination).intersects(plastic.bounds())) {
            return false;
        }
        return intersectsAcrossFrames(solids(plastic), query.toAabbs().stream().map(PlasticConvexShape::box).toList(),
            source, destination);
    }

    private static boolean intersectsAcrossFrames(
        List<PlasticConvexShape> stationary, List<PlasticConvexShape> moving, @Nullable SubLevel source, @Nullable SubLevel destination
    ) {
        UnaryOperator<Vec3> transform = point -> {
            Vec3 world = source == null ? point : source.logicalPose().transformPosition(point);
            return destination == null ? world : destination.logicalPose().transformPositionInverse(world);
        };
        for (PlasticConvexShape part : moving) {
            AABB bounds = boundsIn(part.bounds(), source, destination);
            for (PlasticConvexShape solid : stationary) {
                if (bounds.intersects(solid.bounds()) && solid.intersectsTransformed(part, transform, CONTACT_EPSILON)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static AABB boundsIn(AABB bounds, @Nullable SubLevel source, @Nullable SubLevel destination) {
        BoundingBox3d box = new BoundingBox3d(bounds);
        if (source != null) {
            box.transform(source.logicalPose(), box);
        }
        if (destination != null) {
            box.transformInverse(destination.logicalPose(), box);
        }
        return box.toMojang();
    }
}
