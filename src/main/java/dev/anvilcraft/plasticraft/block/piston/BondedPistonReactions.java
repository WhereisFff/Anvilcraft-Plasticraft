package dev.anvilcraft.plasticraft.block.piston;

import dev.anvilcraft.plasticraft.block.BlockAdhesionState;
import dev.anvilcraft.plasticraft.block.BondedFallingBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 让树脂胶连接的 DESTROY 方块按普通可推方块加入活塞和滑轨结构。 */
public final class BondedPistonReactions {
    private BondedPistonReactions() {
    }

    public static boolean isAdhesivelyGrouped(Level level, BlockPos pos) {
        return groupedAdhesion(level, pos, null) != null;
    }

    public static boolean shouldTreatAsPushable(Level level, BlockPos pos, BlockState state) {
        return shouldTreatAsPushable(level, pos, state, null);
    }

    public static boolean shouldTreatAsPushable(
        Level level,
        BlockPos pos,
        BlockState state,
        @Nullable Direction pushDirection
    ) {
        return state.getPistonPushReaction() == PushReaction.POPPED
            && groupedAdhesion(level, pos, state, pushDirection) != null;
    }

    public static PushReaction pushReaction(Level level, BlockPos pos, BlockState state, PushReaction original) {
        return pushReaction(level, pos, state, original, null);
    }

    public static PushReaction pushReaction(
        Level level,
        BlockPos pos,
        BlockState state,
        PushReaction original,
        @Nullable Direction pushDirection
    ) {
        return original == PushReaction.POPPED && groupedAdhesion(level, pos, state, pushDirection) != null
            ? PushReaction.PUSH_PULL
            : original;
    }

    public static List<Direction> blockBondFaces(Level level, BlockPos pos, Direction pushDirection) {
        BlockAdhesionState adhesion = groupedAdhesion(level, pos, level.getBlockState(pos), pushDirection);
        if (adhesion == null) return List.of();
        ArrayList<Direction> result = new ArrayList<>();
        for (Direction face : Direction.values()) {
            if (adhesion.hasBlockBond(face)) result.add(face);
        }
        return result;
    }

    public static boolean hasBlockBond(
        Level level,
        BlockPos pos,
        Direction face,
        @Nullable Direction pushDirection
    ) {
        BlockAdhesionState adhesion = groupedAdhesion(level, pos, level.getBlockState(pos), pushDirection);
        return adhesion != null && adhesion.hasBlockBond(face);
    }

    public static boolean claimDestroyBlock(
        Level level,
        List<BlockPos> toPush,
        List<BlockPos> toDestroy,
        BlockPos pos,
        Direction pushDirection
    ) {
        if (toPush.contains(pos)) return true;
        if (!shouldTreatAsPushable(level, pos, level.getBlockState(pos), pushDirection)) return false;
        toDestroy.remove(pos);
        toPush.add(pos.immutable());
        return true;
    }

    public static void claimDestroyBlocks(
        Level level,
        List<BlockPos> toPush,
        List<BlockPos> toDestroy,
        Direction pushDirection
    ) {
        for (BlockPos pos : List.copyOf(toDestroy)) {
            claimDestroyBlock(level, toPush, toDestroy, pos, pushDirection);
        }
    }

    public static BlockState settleState(
        LevelAccessor level,
        BlockPos pos,
        BlockState movedState,
        BlockState updated
    ) {
        if (!updated.isAir() || !(level instanceof Level world) || !isAdhesivelyGrouped(world, pos)) {
            return updated;
        }
        return movedState;
    }

    public static boolean shouldSkipSettleNeighborUpdate(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return isAdhesivelyGrouped(level, pos) && !state.canSurvive(level, pos);
    }

    /** 活塞先搬走支撑时，源位置上的胶粘 DESTROY 方块不能再按原版打碎掉落。 */
    public static boolean shouldSuppressMovementBreakDrop(Level level, BlockPos pos) {
        if (!PistonAdhesionController.isMovingPosition(level, pos)) return false;
        return level.getBlockState(pos).getPistonPushReaction() == PushReaction.POPPED;
    }

    private static @Nullable BlockAdhesionState groupedAdhesion(
        Level level,
        BlockPos pos,
        @Nullable BlockState state
    ) {
        return groupedAdhesion(level, pos, state, null);
    }

    private static @Nullable BlockAdhesionState groupedAdhesion(
        Level level,
        BlockPos pos,
        @Nullable BlockState state,
        @Nullable Direction pushDirection
    ) {
        BlockAdhesionState current = matchingGroupedAdhesion(level, pos, state);
        if (pushDirection == null) {
            return current;
        }
        if (!level.isClientSide()) {
            return PistonAdhesionController.hasShiftedAdhesion(level, pos, pushDirection)
                ? matchingGroupedAdhesion(level, pos.relative(pushDirection), state) : current;
        }
        BlockPos destination = pos.relative(pushDirection);
        BlockAdhesionState shifted = matchingGroupedAdhesion(level, destination, state);
        if (shifted != null && precedesBlocks(level, destination, shifted, pushDirection)) {
            return shifted;
        }
        return current != null && precedesBlocks(level, pos, current, pushDirection) ? null : current;
    }

    // 客户端可能先收到区块附件。原位和胶面对端都已匹配时，不能借用相邻方块的连接。
    private static boolean precedesBlocks(Level level, BlockPos pos, BlockAdhesionState state, Direction pushDirection) {
        if (!state.matches(level.getBlockState(pos))) {
            return true;
        }
        for (Direction face : Direction.values()) {
            if (!state.hasBlockBond(face)) {
                continue;
            }
            BlockPos partner = pos.relative(face);
            BlockAdhesionState other = matchingGroupedAdhesion(level, partner, null);
            if (other != null && other.hasBlockBond(face.getOpposite()) && !other.matches(level.getBlockState(partner))
                && other.matches(level.getBlockState(partner.relative(pushDirection.getOpposite())))) {
                return true;
            }
        }
        return false;
    }

    private static @Nullable BlockAdhesionState matchingGroupedAdhesion(
        Level level,
        BlockPos pos,
        @Nullable BlockState state
    ) {
        if (!level.hasChunkAt(pos)) return null;
        BlockAdhesionState adhesion = BondedFallingBlocks.getAdhesion(level, pos);
        if (adhesion == null || adhesion.blockBondMask() == 0) return null;
        if (state != null && !adhesion.matches(state)) return null;
        return adhesion;
    }
}
