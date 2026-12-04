package dev.anvilcraft.plasticraft.entity.physics;

import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** 让碰撞顶面与世界网格对齐的塑料实体支撑普通下落方块。 */
public final class PlasticFallingBlockSupport {
    private static final double ALIGNMENT_EPSILON = 1.0E-3D;
    private static final double PROBE_DEPTH = 0.05D;
    /** 实体注册尺寸只用于宽阶段检索，实际支撑始终由独立碰撞子箱决定。 */
    private static final double COLLISION_QUERY_MARGIN = 1.0D;

    private PlasticFallingBlockSupport() {
    }

    public static boolean hasSupport(Level level, BlockPos fallingBlockPos, @Nullable Entity fallingEntity) {
        return PlasticFaceSupport.hasBelow(level, fallingBlockPos) || hasEntitySupport(level, fallingBlockPos, fallingEntity, false);
    }

    /** 方块态还可由占据下方整格的非对齐碰撞面支撑。 */
    public static boolean hasScheduledSupport(Level level, BlockPos pos) {
        return hasEntitySupport(level, pos, null, true);
    }

    private static boolean hasEntitySupport(Level level, BlockPos pos, @Nullable Entity fallingEntity, boolean checkOccupiedCell) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        double minY = y - (checkOccupiedCell ? 1 : PROBE_DEPTH);
        double maxY = y + ALIGNMENT_EPSILON;
        if (!PlasticFaceSupport.mayIntersect(level, x, minY, z, x + 1, maxY, z + 1)) {
            return false;
        }
        AABB probe = new AABB(x, minY, z, x + 1, maxY, z + 1);
        for (AbstractPlasticEntity candidate : level.getEntitiesOfClass(
            AbstractPlasticEntity.class, probe.inflate(COLLISION_QUERY_MARGIN))) {
            if (candidate == fallingEntity || !candidate.isAlive()) {
                continue;
            }
            for (AABB component : candidate.plasticraft$getCollisionBox().components()) {
                if (Math.abs(component.maxY - y) <= ALIGNMENT_EPSILON && hasHorizontalOverlap(component, probe)
                    || checkOccupiedCell && component.intersects(x, y - 1, z, x + 1, y, z + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 区分整格顶面着陆、弹性反弹和非整格顶面碎裂，避免继续进入 AnvilCraft 的实体碎裂判定。 */
    public static LandingAction resolveLanding(FallingBlockEntity fallingEntity) {
        double velocityY = fallingEntity.getDeltaMovement().y;
        AABB fallingBox = fallingEntity.getBoundingBox();
        double currentBottom = fallingBox.minY;
        double previousBottom = currentBottom - Math.min(velocityY, 0.0D);
        double supportTop = findHighestSupportTop(
            fallingEntity,
            fallingBox,
            currentBottom - PROBE_DEPTH,
            previousBottom + ALIGNMENT_EPSILON
        );
        BlockPos pos = fallingEntity.blockPosition();
        if (!Double.isFinite(supportTop)
            && fallingEntity.verticalCollisionBelow
            && PlasticFaceSupport.mayIntersect(fallingEntity.level(), fallingBox.minX, pos.getY() - 1, fallingBox.minZ,
                fallingBox.maxX, Math.min(currentBottom, pos.getY()) + ALIGNMENT_EPSILON, fallingBox.maxZ)
            && FallingBlock.isFree(fallingEntity.level().getBlockState(pos.below()))) {
            supportTop = findHighestSupportTop(
                fallingEntity,
                fallingBox,
                pos.getY() - 1,
                Math.min(currentBottom, pos.getY()) + ALIGNMENT_EPSILON
            );
        }
        if (!Double.isFinite(supportTop)) return LandingAction.NONE;

        double landingY = Math.rint(supportTop);
        if (Math.abs(supportTop - landingY) > ALIGNMENT_EPSILON) {
            fallingEntity.setPos(fallingEntity.getX(), supportTop, fallingEntity.getZ());
            return LandingAction.BREAK;
        }
        if (velocityY > 0.0D) {
            fallingEntity.setOnGround(false);
            return LandingAction.BOUNCE;
        }

        fallingEntity.setPos(fallingEntity.getX(), landingY, fallingEntity.getZ());
        fallingEntity.setOnGround(true);
        return LandingAction.LAND;
    }

    private static double findHighestSupportTop(
        FallingBlockEntity fallingEntity,
        AABB fallingBox,
        double minimumTop,
        double maximumTop
    ) {
        if (maximumTop < minimumTop || !PlasticFaceSupport.mayIntersect(fallingEntity.level(),
            fallingBox.minX, minimumTop, fallingBox.minZ, fallingBox.maxX, maximumTop, fallingBox.maxZ)) {
            return Double.NEGATIVE_INFINITY;
        }
        AABB probe = new AABB(
            fallingBox.minX,
            minimumTop,
            fallingBox.minZ,
            fallingBox.maxX,
            maximumTop,
            fallingBox.maxZ
        );
        double supportTop = Double.NEGATIVE_INFINITY;
        for (AbstractPlasticEntity candidate : fallingEntity.level().getEntitiesOfClass(
            AbstractPlasticEntity.class,
            probe.inflate(COLLISION_QUERY_MARGIN),
            candidate -> candidate != fallingEntity && candidate.isAlive()
        )) {
            for (AABB component : candidate.plasticraft$getCollisionBox().components()) {
                double componentTop = component.maxY;
                if (componentTop < minimumTop
                    || componentTop > maximumTop
                    || !hasHorizontalOverlap(fallingBox, component)
                    || componentTop <= supportTop) {
                    continue;
                }
                supportTop = componentTop;
            }
        }
        return supportTop;
    }

    private static boolean hasHorizontalOverlap(AABB first, AABB second) {
        double overlapX = Math.min(first.maxX, second.maxX) - Math.max(first.minX, second.minX);
        double overlapZ = Math.min(first.maxZ, second.maxZ) - Math.max(first.minZ, second.minZ);
        return overlapX > ALIGNMENT_EPSILON && overlapZ > ALIGNMENT_EPSILON;
    }

    public enum LandingAction {
        NONE,
        BOUNCE,
        LAND,
        BREAK
    }
}
