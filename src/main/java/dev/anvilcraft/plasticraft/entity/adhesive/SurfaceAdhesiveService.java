package dev.anvilcraft.plasticraft.entity.adhesive;

import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.block.BondedFallingBlocks;
import dev.anvilcraft.plasticraft.block.ResinPatch;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 按胶斑的实际形状判定准星命中和实体接触。 */
public final class SurfaceAdhesiveService {
    private static final Direction[] FACES = Direction.values();

    public static Vec3 offset(BlockHitResult hit, boolean free) {
        Direction face = hit.getDirection();
        Vec3 relative = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 offset = relative.subtract(normal.scale(0.5));
        if (free) {
            return offset;
        }
        return new Vec3(
            normal.x == 0 ? Math.round(offset.x * 16) / 16d : offset.x,
            normal.y == 0 ? Math.round(offset.y * 16) / 16d : offset.y,
            normal.z == 0 ? Math.round(offset.z * 16) / 16d : offset.z
        );
    }

    public static AABB patchBounds(BlockPos pos, Direction face, Vec3 offset) {
        return new ResinPatch(face, offset).exposedBounds(pos);
    }

    /** 保存准星最先接触的胶斑，支撑方块可能在射线经过的方块格之外。 */
    public record PatchHit(BlockPos pos, ResinPatch patch, Vec3 point) {
    }

    public static @Nullable PatchHit pick(Level level, Vec3 start, Vec3 end) {
        var range = new AABB(start, end).inflate(ResinPatch.RADIUS);
        var ray = new PatchRay(start, end);
        BondedFallingBlocks.visitAdhesions(level, BlockPos.containing(range.getMinPosition()),
            BlockPos.containing(range.getMaxPosition()), (pos, state) -> {
                for (var patch : state.patches()) {
                    ray.test(pos, patch);
                }
                if ((state.blockBondMask() | state.entityBondMask()) != 0) {
                    for (var face : FACES) {
                        if (state.hasDirectAdhesive(face) && (!state.hasDirectBond(face) || pos.asLong() < pos.relative(face).asLong())) {
                            ray.test(pos, new ResinPatch(face, Vec3.ZERO));
                        }
                    }
                }
                return false;
            });
        return ray.nearest;
    }

    private static final class PatchRay {
        private final Vec3 start;
        private final Vec3 end;
        private @Nullable PatchHit nearest;

        private PatchRay(Vec3 start, Vec3 end) {
            this.start = start;
            this.end = end;
        }

        private void test(BlockPos pos, ResinPatch patch) {
            var box = patch.bounds(pos);
            var point = box.contains(this.start) ? this.start : box.clip(this.start, this.end).orElse(null);
            if (point != null && (this.nearest == null
                || this.start.distanceToSqr(point) < this.start.distanceToSqr(this.nearest.point()))) {
                this.nearest = new PatchHit(pos.immutable(), patch, point);
            }
        }
    }

    private SurfaceAdhesiveService() {
    }

    public static void tickEntity(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level)
            || !entity.isAlive()
            || entity instanceof Player
            || entity.hasData(PlasticraftAttachments.ENTITY_ADHESION)
            || entity.hasData(PlasticraftAttachments.ADHESIVE_TRANSIT)
            || EntityBondManager.hasBonds(entity)) {
            return;
        }
        AABB bounds = entity.getBoundingBox();
        var range = bounds.inflate(ResinPatch.RADIUS);
        BondedFallingBlocks.visitAdhesions(level, BlockPos.containing(range.getMinPosition()),
            BlockPos.containing(range.getMaxPosition()), (pos, state) -> {
                for (var patch : state.patches()) {
                    if (bounds.intersects(patch.exposedBounds(pos)) && state.matches(level.getBlockState(pos))
                        && AdhesiveBondingService.bondEntityFromPatch(level, entity, pos.immutable(), patch)) {
                        return true;
                    }
                }
                return false;
            });
    }

    static boolean hasUncoveredContact(ServerLevel level, Entity target, BlockPos supportPos, Direction face, AABB patch) {
        if (!patch.intersects(target.getBoundingBox())) {
            return false;
        }
        List<Entity> attached = level.getEntities(
            (Entity) null,
            patch,
            entity -> entity != target && isAttachedTo(entity, supportPos, face)
        );
        for (AABB targetBox : ShapedCollisionEntity.interactionComponents(target)) {
            SurfaceRect contact = projectedContact(patch, face, targetBox);
            if (contact == null) {
                continue;
            }

            List<SurfaceRect> covered = new ArrayList<>();
            for (Entity entity : attached) {
                for (AABB attachedBox : ShapedCollisionEntity.interactionComponents(entity)) {
                    SurfaceRect overlap = projectedContact(patch, face, attachedBox);
                    if (overlap == null) {
                        continue;
                    }
                    SurfaceRect intersection = contact.intersection(overlap);
                    if (intersection.hasArea()) {
                        covered.add(intersection);
                    }
                }
            }
            if (hasUncoveredArea(contact, covered)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAttachedTo(Entity entity, BlockPos supportPos, Direction face) {
        EntityAdhesion adhesion = entity.getExistingDataOrNull(PlasticraftAttachments.ENTITY_ADHESION.get());
        return adhesion != null
            && adhesion.supportPos().equals(supportPos)
            && adhesion.attachmentFace() == face;
    }

    private static @Nullable SurfaceRect projectedContact(AABB patch, Direction face, AABB box) {
        if (!patch.intersects(box)) {
            return null;
        }
        AABB overlap = patch.intersect(box);
        return switch (face.getAxis()) {
            case X -> new SurfaceRect(overlap.minY, overlap.maxY, overlap.minZ, overlap.maxZ);
            case Y -> new SurfaceRect(overlap.minX, overlap.maxX, overlap.minZ, overlap.maxZ);
            case Z -> new SurfaceRect(overlap.minX, overlap.maxX, overlap.minY, overlap.maxY);
        };
    }

    private static boolean hasUncoveredArea(SurfaceRect contact, List<SurfaceRect> covered) {
        if (covered.isEmpty()) {
            return true;
        }
        List<Double> firstCuts = new ArrayList<>();
        List<Double> secondCuts = new ArrayList<>();
        firstCuts.add(contact.firstMin());
        firstCuts.add(contact.firstMax());
        secondCuts.add(contact.secondMin());
        secondCuts.add(contact.secondMax());
        for (SurfaceRect rectangle : covered) {
            firstCuts.add(rectangle.firstMin());
            firstCuts.add(rectangle.firstMax());
            secondCuts.add(rectangle.secondMin());
            secondCuts.add(rectangle.secondMax());
        }
        firstCuts.sort(Double::compare);
        secondCuts.sort(Double::compare);
        for (int first = 1; first < firstCuts.size(); first++) {
            double firstMin = firstCuts.get(first - 1);
            double firstMax = firstCuts.get(first);
            if (firstMax - firstMin <= 1.0E-6D) continue;
            double firstCenter = (firstMin + firstMax) * 0.5D;
            for (int second = 1; second < secondCuts.size(); second++) {
                double secondMin = secondCuts.get(second - 1);
                double secondMax = secondCuts.get(second);
                if (secondMax - secondMin <= 1.0E-6D) continue;
                double secondCenter = (secondMin + secondMax) * 0.5D;
                if (covered.stream().noneMatch(rectangle -> rectangle.contains(firstCenter, secondCenter))) {
                    return true;
                }
            }
        }
        return false;
    }

    private record SurfaceRect(double firstMin, double firstMax, double secondMin, double secondMax) {
        private SurfaceRect intersection(SurfaceRect other) {
            return new SurfaceRect(
                Math.max(this.firstMin, other.firstMin),
                Math.min(this.firstMax, other.firstMax),
                Math.max(this.secondMin, other.secondMin),
                Math.min(this.secondMax, other.secondMax)
            );
        }

        private boolean contains(double first, double second) {
            return first >= this.firstMin && first <= this.firstMax
                && second >= this.secondMin && second <= this.secondMax;
        }

        private boolean hasArea() {
            return this.firstMax - this.firstMin > 1.0E-6D
                && this.secondMax - this.secondMin > 1.0E-6D;
        }
    }
}
