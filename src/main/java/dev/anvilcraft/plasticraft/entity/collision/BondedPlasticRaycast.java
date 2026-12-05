package dev.anvilcraft.plasticraft.entity.collision;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 在一条射线所属的坐标系内，补上粘合制品和瓶盖的精确命中。 */
public final class BondedPlasticRaycast {
    private BondedPlasticRaycast() {
    }

    public static BlockHitResult clip(BlockGetter getter, ClipContext context, BlockHitResult original) {
        Vec3 from = context.getFrom();
        Vec3 to = context.getTo();
        AABB rayBounds = new AABB(from, to).inflate(1.0E-7D);
        BlockHitResult nearest = original;
        double nearestDistance = from.distanceToSqr(original.getLocation());
        if (context instanceof PlasticProjectileClipContext exact && exact.plasticraft$usesExactPlasticCollision()) {
            for (BondedPlasticShapeIndex.Entry entry : BondedPlasticShapeIndex.collisionEntries(getter, rayBounds)) {
                if (!BondedPlasticShapeIndex.isCurrent(getter, entry.anchor())) {
                    continue;
                }
                BlockHitResult candidate = PlasticProjectileCollision.clip(entry, from, to);
                if (candidate == null) {
                    continue;
                }
                double distance = from.distanceToSqr(candidate.getLocation());
                if (distance > nearestDistance) {
                    continue;
                }
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        for (BondedPlasticShapeIndex.Entry entry : BondedPlasticShapeIndex.rayEntries(
            getter,
            rayBounds
        )) {
            BlockPos anchor = entry.anchor();
            if (!BondedPlasticShapeIndex.isCurrent(getter, anchor)) {
                continue;
            }
            BlockState state = getter.getBlockState(anchor);
            BlockHitResult candidate;
            if (entry.travel() != null && context instanceof PlasticProjectileClipContext exact && exact.plasticraft$clipsBottleCaps()) {
                candidate = PlasticProjectileCollision.clip(entry, from, to);
            } else {
                VoxelShape shape = context.getBlockShape(state, getter, anchor);
                candidate = getter.clipWithInteractionOverride(from, to, anchor, shape, state);
            }
            if (candidate == null) {
                continue;
            }
            double candidateDistance = from.distanceToSqr(candidate.getLocation());
            if (candidateDistance >= nearestDistance) {
                continue;
            }
            nearest = candidate;
            nearestDistance = candidateDistance;
        }
        return nearest;
    }
}
