package dev.anvilcraft.plasticraft.block;

import dev.anvilcraft.plasticraft.block.piston.PistonAdhesionController;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

/** 对区块附件中的固定下落方块数据执行查询、增删和活塞迁移。 */
public final class BondedFallingBlocks {
    private BondedFallingBlocks() {
    }

    public static @Nullable BondedFallingBlockInfo get(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        LevelChunk chunk = level.getChunkAt(pos);
        BondedFallingChunkData data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        BondedFallingBlockInfo info = data == null ? null : data.get(pos);
        if (info != null && level instanceof ServerLevel serverLevel) migrateLegacyBond(serverLevel, pos, info);
        return info;
    }

    public static @Nullable BlockAdhesionState getAdhesion(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BondedFallingChunkData data = level.getChunkAt(pos)
            .getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        return data == null ? null : data.getAdhesion(pos);
    }

    public static boolean isBonded(Level level, BlockPos pos) {
        BlockAdhesionState state = getAdhesion(level, pos);
        return state != null && state.hasAnyBond() || get(level, pos) != null;
    }

    public static boolean hasAnyAdhesive(Level level, BlockPos pos) {
        BlockAdhesionState state = getAdhesion(level, pos);
        return state != null && !state.isEmpty() || get(level, pos) != null;
    }

    public static boolean hasPatch(Level level, BlockPos pos, Direction face) {
        BlockAdhesionState state = getAdhesion(level, pos);
        return state != null && state.hasPatch(face);
    }

    public static boolean hasBlockBond(Level level, BlockPos pos, Direction face) {
        BlockAdhesionState state = getAdhesion(level, pos);
        return state != null && state.hasBlockBond(face);
    }

    public static boolean hasEntityBond(Level level, BlockPos pos, Direction face) {
        BlockAdhesionState state = getAdhesion(level, pos);
        return state != null && state.hasEntityBond(face);
    }

    public static List<BlockPos> bondedNeighbors(Level level, BlockPos pos) {
        if (level instanceof ServerLevel) {
            get(level, pos);
        }
        BlockAdhesionState state = getAdhesion(level, pos);
        return state == null ? List.of() : state.neighbors(pos);
    }

    /** 遍历查询范围内的附件，跳过空区块。回调收到的坐标会复用，返回 true 即停止。 */
    public static void visitAdhesions(Level level, BlockPos min, BlockPos max, BiPredicate<BlockPos, BlockAdhesionState> visit) {
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk == null) {
                    continue;
                }
                var data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
                if (data == null || data.adhesions().isEmpty()) {
                    continue;
                }
                for (var pos : BlockPos.betweenClosed(
                    Math.max(min.getX(), x << 4), min.getY(), Math.max(min.getZ(), z << 4),
                    Math.min(max.getX(), (x << 4) + 15), max.getY(), Math.min(max.getZ(), (z << 4) + 15)
                )) {
                    var state = data.getAdhesion(pos);
                    if (state != null && visit.test(pos, state)) {
                        return;
                    }
                }
            }
        }
    }

    public static boolean putPatch(ServerLevel level, BlockPos pos, Direction face) {
        return putPatch(level, pos, face, Vec3.ZERO);
    }

    public static boolean putPatch(ServerLevel level, BlockPos pos, Direction face, Vec3 offset) {
        return putPatch(level, pos, face, offset, null);
    }

    public static boolean putPatch(ServerLevel level, BlockPos pos, Direction face, Vec3 offset, @Nullable Player player) {
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        BlockState blockState = level.getBlockState(pos);
        if (blockState.isAir()) {
            return false;
        }
        BlockAdhesionState state = currentAdhesion(level, pos, blockState);
        if (state.patch(face, offset) != null) {
            return false;
        }
        var patch = new ResinPatch(face, offset);
        var bounds = patch.bounds(pos);
        int contacts = 0;
        for (var other : BlockPos.betweenClosed(
            BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
            BlockPos.containing(Math.nextDown(bounds.maxX), Math.nextDown(bounds.maxY), Math.nextDown(bounds.maxZ))
        )) {
            if (!pos.equals(other) && level.hasChunkAt(other) && touches(level, other, bounds)) {
                contacts |= ResinPatch.bit(pos, other);
            }
        }
        patch = patch.withContacts(contacts);
        if (player != null && !patch.canEditContacts(level, player, pos)) {
            return false;
        }
        var patches = new ArrayList<>(state.patches());
        patches.add(patch);
        storePatches(level, pos, state, patches);
        return true;
    }

    private static boolean touches(ServerLevel level, BlockPos pos, AABB bounds) {
        if (!bounds.intersects(new AABB(pos))) {
            return false;
        }
        var block = level.getBlockState(pos);
        if (block.isAir()) {
            return false;
        }
        var shape = block.getCollisionShape(level, pos);
        for (var box : shape.toAabbs()) {
            if (bounds.intersects(box.move(pos))) {
                return true;
            }
        }
        return false;
    }

    /** 后放的方块可能只碰到胶斑的一角，支撑方块可以位于三轴相邻的任意一格。 */
    public static void blockPlaced(ServerLevel level, BlockPos pos) {
        validate(level, pos);
        visitAdhesions(level, pos.offset(-1, -1, -1), pos.offset(1, 1, 1), (owner, state) -> {
            if (pos.equals(owner) || state.patches().isEmpty() || !state.matches(level.getBlockState(owner))) {
                return false;
            }
            int bit = ResinPatch.bit(owner, pos);
            List<ResinPatch> changed = null;
            for (int i = 0; i < state.patches().size(); i++) {
                var patch = state.patches().get(i);
                boolean touching = touches(level, pos, patch.bounds(owner));
                if (touching == ((patch.contacts() & bit) != 0)) {
                    continue;
                }
                if (changed == null) {
                    changed = new ArrayList<>(state.patches());
                }
                changed.set(i, patch.withContacts(patch.contacts() ^ bit));
            }
            if (changed != null) {
                storePatches(level, owner.immutable(), state, changed);
            }
            return false;
        });
    }

    /** 方块化前的实体已经接触胶斑，部分制品方块的碰撞形状由实体另行提供。 */
    public static boolean attachBlock(ServerLevel level, BlockPos pos, ResinPatch patch, BlockPos other) {
        return replacePatch(level, pos, patch, patch.withContacts(patch.contacts() | ResinPatch.bit(pos, other)));
    }

    public static boolean replacePatch(ServerLevel level, BlockPos pos, ResinPatch patch, @Nullable ResinPatch replacement) {
        var state = getAdhesion(level, pos);
        int index = state == null ? -1 : state.patches().indexOf(patch);
        if (state == null || index < 0) {
            return false;
        }
        var patches = new ArrayList<>(state.patches());
        if (replacement == null) {
            patches.remove(index);
        } else {
            patches.set(index, replacement);
        }
        storePatches(level, pos, state, patches);
        return true;
    }

    private static void storePatches(ServerLevel level, BlockPos pos, BlockAdhesionState before, List<ResinPatch> patches) {
        var after = before.withPatches(patches);
        int contacts = after.contacts();
        // 同一对方块可以共用多块胶，只在第一块接触和最后一块离开时修改反向记录。
        int changed = before.contacts() ^ contacts;
        if (changed == 0) {
            putAdhesion(level, pos, after);
            return;
        }
        Map<BlockPos, BlockAdhesionState> updates = new LinkedHashMap<>();
        updates.put(pos, after);
        for (int mask = changed; mask != 0; mask &= mask - 1) {
            var other = ResinPatch.neighbor(pos, mask);
            if (!level.hasChunkAt(other)) {
                continue;
            }
            int anchor = ResinPatch.bit(other, pos);
            if ((contacts & Integer.lowestOneBit(mask)) != 0) {
                var state = currentAdhesion(level, other, level.getBlockState(other));
                updates.put(other, state.withAnchors(state.anchors() | anchor));
            } else {
                var state = getAdhesion(level, other);
                if (state != null) {
                    updates.put(other, state.withAnchors(state.anchors() & ~anchor));
                }
            }
        }
        storeAdhesions(level, updates);
        for (var other : updates.keySet()) {
            if (!other.equals(pos) && (contacts & ResinPatch.bit(pos, other)) == 0) {
                removeSupportReference(level, other, pos);
            }
        }
    }

    private static void storeAdhesions(ServerLevel level, Map<BlockPos, BlockAdhesionState> updates) {
        Map<LevelChunk, Map<BlockPos, BlockAdhesionState>> chunks = new LinkedHashMap<>();
        updates.forEach((pos, state) -> {
            var entries = chunks.computeIfAbsent(level.getChunkAt(pos), chunk -> {
                var data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
                return data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data.adhesions());
            });
            if (state.isEmpty()) {
                entries.remove(pos);
            } else {
                entries.put(pos.immutable(), state);
            }
        });
        chunks.forEach((chunk, entries) -> {
            var data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
            store(level, chunk, new BondedFallingChunkData(data == null ? Map.of() : data.entries(), entries));
        });
    }

    public static boolean connect(ServerLevel level, BlockPos first, BlockPos second) {
        Direction direction = directionBetween(first, second);
        if (direction == null || !level.hasChunkAt(first) || !level.hasChunkAt(second)) return false;
        BlockState firstBlock = level.getBlockState(first);
        BlockState secondBlock = level.getBlockState(second);
        if (firstBlock.isAir() || secondBlock.isAir()) return false;

        Direction opposite = direction.getOpposite();
        BlockAdhesionState firstState = currentAdhesion(level, first, firstBlock);
        BlockAdhesionState secondState = currentAdhesion(level, second, secondBlock);
        boolean invisible = firstState.isInvisible(direction) || secondState.isInvisible(opposite);
        BlockAdhesionState firstBond = firstState.withBlockBond(direction, true);
        BlockAdhesionState secondBond = secondState.withBlockBond(opposite, true);
        putAdhesion(level, first, invisible ? firstBond.withInvisible(direction) : firstBond);
        putAdhesion(level, second, invisible ? secondBond.withInvisible(opposite) : secondBond);
        return true;
    }

    public static boolean disconnect(ServerLevel level, BlockPos pos, Direction face) {
        BlockAdhesionState state = getAdhesion(level, pos);
        if (state == null || !state.hasDirectBond(face)) {
            return false;
        }
        putAdhesion(level, pos, state.withBlockBond(face, false));
        BlockPos otherPos = pos.relative(face);
        BlockAdhesionState other = getAdhesion(level, otherPos);
        if (other != null) {
            putAdhesion(level, otherPos, other.withBlockBond(face.getOpposite(), false));
        }
        removeSupportReference(level, pos, otherPos);
        removeSupportReference(level, otherPos, pos);
        return true;
    }

    public static boolean setEntityBond(ServerLevel level, BlockPos pos, Direction face, boolean bonded) {
        if (!level.hasChunkAt(pos)) return false;
        BlockAdhesionState state = getAdhesion(level, pos);
        if (!bonded) {
            if (state == null || !state.hasDirectEntityBond(face)) {
                return false;
            }
            putAdhesion(level, pos, state.withEntityBond(face, false));
            return true;
        }
        BlockState blockState = level.getBlockState(pos);
        if (blockState.isAir()) return false;
        if (state == null || !state.matches(blockState)) state = BlockAdhesionState.empty(blockState);
        putAdhesion(level, pos, state.withEntityBond(face, true));
        return true;
    }

    public static boolean setInvisible(ServerLevel level, BlockPos pos, Direction face) {
        BlockAdhesionState state = getAdhesion(level, pos);
        if (state == null || !state.hasDirectAdhesive(face) || state.isInvisible(face)) {
            return false;
        }
        putAdhesion(level, pos, state.withInvisible(face));
        if (!state.hasDirectBond(face)) {
            return true;
        }

        BlockPos otherPos = pos.relative(face);
        BlockAdhesionState other = getAdhesion(level, otherPos);
        if (other != null && other.hasDirectBond(face.getOpposite())) {
            putAdhesion(level, otherPos, other.withInvisible(face.getOpposite()));
        }
        return true;
    }

    public static void put(ServerLevel level, BlockPos pos, BondedFallingBlockInfo info) {
        putRaw(level, pos, info);
    }

    private static void putRaw(Level level, BlockPos pos, BondedFallingBlockInfo info) {
        LevelChunk chunk = level.getChunkAt(pos);
        BondedFallingChunkData data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        if (data == null) data = BondedFallingChunkData.empty();
        chunk.setData(PlasticraftAttachments.BONDED_FALLING_BLOCKS, data.with(pos, info));
        chunk.setUnsaved(true);
    }

    public static @Nullable BondedFallingBlockInfo remove(ServerLevel level, BlockPos pos) {
        return removeRaw(level, pos);
    }

    public static void removeAll(ServerLevel level, BlockPos pos) {
        remove(level, pos);
        var state = getAdhesion(level, pos);
        if (state == null) {
            return;
        }
        if (state.contacts() != 0) {
            storePatches(level, pos, state, List.of());
        }
        removeAdhesionRaw(level, pos);
        for (int mask = state.anchors(); mask != 0; mask &= mask - 1) {
            var owner = ResinPatch.neighbor(pos, mask);
            var support = getAdhesion(level, owner);
            if (support != null) {
                int bit = ResinPatch.bit(owner, pos);
                var remaining = support.patches().stream().map(patch -> patch.withContacts(patch.contacts() & ~bit)).toList();
                putAdhesion(level, owner, support.withPatches(remaining));
            }
        }
        for (Direction face : Direction.values()) {
            if (!state.hasDirectBond(face)) {
                continue;
            }
            BlockPos otherPos = pos.relative(face);
            BlockAdhesionState other = getAdhesion(level, otherPos);
            if (other != null) {
                putAdhesion(level, otherPos, other.withBlockBond(face.getOpposite(), false));
            }
            removeSupportReference(level, otherPos, pos);
        }
    }

    public static void validate(ServerLevel level, BlockPos pos) {
        BlockAdhesionState state = getAdhesion(level, pos);
        if (state == null) return;
        if (!state.matches(level.getBlockState(pos))) {
            removeAll(level, pos);
            return;
        }
        for (Direction face : Direction.values()) {
            if (!state.hasDirectBond(face)) {
                continue;
            }
            BlockPos otherPos = pos.relative(face);
            if (!level.hasChunkAt(otherPos)) {
                continue;
            }
            BlockState otherBlock = level.getBlockState(otherPos);
            BlockAdhesionState other = getAdhesion(level, otherPos);
            if (!otherBlock.isAir()
                && other != null
                && other.matches(otherBlock)
                && other.hasDirectBond(face.getOpposite())) {
                continue;
            }
            disconnect(level, pos, face);
            state = getAdhesion(level, pos);
            if (state == null) {
                return;
            }
        }

        int contacts = state.contacts();
        int anchors = state.anchors();
        int invalid = 0;
        for (int mask = contacts | anchors; mask != 0; mask &= mask - 1) {
            var otherPos = ResinPatch.neighbor(pos, mask);
            if (!level.hasChunkAt(otherPos)) {
                continue;
            }
            var other = getAdhesion(level, otherPos);
            boolean matches = other != null && other.matches(level.getBlockState(otherPos));
            int reverse = ResinPatch.bit(otherPos, pos);
            int bit = Integer.lowestOneBit(mask);
            if ((contacts & bit) != 0 && (!matches || (other.anchors() & reverse) == 0)) {
                invalid |= bit;
            }
            if ((anchors & bit) != 0 && (!matches || (other.contacts() & reverse) == 0)) {
                anchors &= ~bit;
            }
        }
        if (anchors != state.anchors()) {
            state = state.withAnchors(anchors);
            putAdhesion(level, pos, state);
        }
        if (invalid != 0) {
            int keep = ~invalid;
            var patches = state.patches().stream().map(patch -> patch.withContacts(patch.contacts() & keep)).toList();
            storePatches(level, pos, state, patches);
        }
    }

    public static void moveAll(Level level, List<BlockPos> oldPositions, Direction movementDirection) {
        Map<BlockPos, BondedFallingBlockInfo> falling = new LinkedHashMap<>();
        Map<BlockPos, BlockAdhesionState> adhesions = new LinkedHashMap<>();
        for (BlockPos oldPos : oldPositions) {
            BondedFallingBlockInfo info = getRaw(level, oldPos);
            if (info != null) falling.put(oldPos.immutable(), info);
            BlockAdhesionState adhesion = getAdhesion(level, oldPos);
            if (adhesion != null) adhesions.put(oldPos.immutable(), adhesion);
        }

        if (!adhesions.isEmpty()) {
            PistonAdhesionController.recordAdhesionMove(level, oldPositions, movementDirection);
        }
        Map<LevelChunk, BondedFallingChunkData> changedChunks = new LinkedHashMap<>();
        for (BlockPos oldPos : oldPositions) {
            LevelChunk chunk = level.getChunkAt(oldPos);
            BondedFallingChunkData data = movementData(chunk, changedChunks)
                .without(oldPos)
                .withoutAdhesion(oldPos);
            changedChunks.put(chunk, data);
        }
        falling.forEach((oldPos, info) -> {
            BlockPos destination = oldPos.relative(movementDirection);
            LevelChunk chunk = level.getChunkAt(destination);
            changedChunks.put(
                chunk,
                movementData(chunk, changedChunks).with(destination, info.moved(movementDirection))
            );
        });
        adhesions.forEach((oldPos, state) -> {
            BlockPos destination = oldPos.relative(movementDirection);
            LevelChunk chunk = level.getChunkAt(destination);
            changedChunks.put(
                chunk,
                movementData(chunk, changedChunks).withAdhesion(destination, state)
            );
        });
        changedChunks.forEach((chunk, data) -> store(level, chunk, data));
    }

    public static MovementSnapshot takeForMovement(ServerLevel level, List<BlockPos> positions) {
        Map<BlockPos, BondedFallingBlockInfo> falling = new LinkedHashMap<>();
        Map<BlockPos, BlockAdhesionState> adhesions = new LinkedHashMap<>();
        for (BlockPos pos : positions) {
            get(level, pos);
            BondedFallingBlockInfo info = getRaw(level, pos);
            if (info != null) falling.put(pos.immutable(), info);
            BlockAdhesionState state = getAdhesion(level, pos);
            if (state != null) adhesions.put(pos.immutable(), state);
        }
        for (BlockPos pos : positions) {
            removeRaw(level, pos);
            removeAdhesionRaw(level, pos);
        }
        return new MovementSnapshot(falling, adhesions);
    }

    public static void restoreAfterMovement(
        ServerLevel level,
        MovementSnapshot snapshot,
        BlockPos offset
    ) {
        snapshot.falling().forEach((oldPos, info) -> put(
            level,
            oldPos.offset(offset),
            info.translated(offset)
        ));
        snapshot.adhesions().forEach((oldPos, state) -> putAdhesion(
            level,
            oldPos.offset(offset),
            state
        ));
    }

    private static @Nullable BondedFallingBlockInfo getRaw(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BondedFallingChunkData data = level.getChunkAt(pos)
            .getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        return data == null ? null : data.get(pos);
    }

    private static BondedFallingChunkData movementData(
        LevelChunk chunk,
        Map<LevelChunk, BondedFallingChunkData> changedChunks
    ) {
        BondedFallingChunkData changed = changedChunks.get(chunk);
        if (changed != null) return changed;
        BondedFallingChunkData current = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        return current == null ? BondedFallingChunkData.empty() : current;
    }

    private static @Nullable BondedFallingBlockInfo removeRaw(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        LevelChunk chunk = level.getChunkAt(pos);
        BondedFallingChunkData data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        if (data == null) return null;
        BondedFallingBlockInfo removed = data.get(pos);
        if (removed != null) store(level, chunk, data.without(pos));
        return removed;
    }

    private static BlockAdhesionState currentAdhesion(ServerLevel level, BlockPos pos, BlockState blockState) {
        BlockAdhesionState state = getAdhesion(level, pos);
        return state != null && state.matches(blockState) ? state : BlockAdhesionState.empty(blockState);
    }

    private static void putAdhesion(Level level, BlockPos pos, BlockAdhesionState state) {
        if (state.isEmpty()) {
            removeAdhesionRaw(level, pos);
            return;
        }
        LevelChunk chunk = level.getChunkAt(pos);
        BondedFallingChunkData data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        if (data == null) data = BondedFallingChunkData.empty();
        store(level, chunk, data.withAdhesion(pos, state));
    }

    private static @Nullable BlockAdhesionState removeAdhesionRaw(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        LevelChunk chunk = level.getChunkAt(pos);
        BondedFallingChunkData data = chunk.getExistingDataOrNull(PlasticraftAttachments.BONDED_FALLING_BLOCKS.get());
        if (data == null) return null;
        BlockAdhesionState removed = data.getAdhesion(pos);
        if (removed != null) store(level, chunk, data.withoutAdhesion(pos));
        return removed;
    }

    private static void store(Level level, LevelChunk chunk, BondedFallingChunkData data) {
        if (data.entries().isEmpty() && data.adhesions().isEmpty()) {
            chunk.removeData(PlasticraftAttachments.BONDED_FALLING_BLOCKS);
        } else {
            chunk.setData(PlasticraftAttachments.BONDED_FALLING_BLOCKS, data);
        }
        chunk.setUnsaved(true);
    }

    private static void migrateLegacyBond(ServerLevel level, BlockPos pos, BondedFallingBlockInfo info) {
        if (!info.hasSupport(level) || level.getBlockState(pos).isAir()) return;
        Direction face = directionBetween(pos, info.supportPos());
        if (face == null || pos.distManhattan(info.supportPos()) != 1 || hasBlockBond(level, pos, face)) {
            return;
        }
        connect(level, pos, info.supportPos());
    }

    private static void removeSupportReference(ServerLevel level, BlockPos pos, BlockPos removedSupportPos) {
        BondedFallingBlockInfo info = getRaw(level, pos);
        if (info == null || !info.supportPos().equals(removedSupportPos)) return;
        BlockAdhesionState state = getAdhesion(level, pos);
        if (state != null) {
            for (var replacementSupport : state.neighbors(pos)) {
                if (!level.hasChunkAt(replacementSupport)) {
                    continue;
                }
                BlockState replacementState = level.getBlockState(replacementSupport);
                if (replacementState.isAir()) {
                    continue;
                }
                put(level, pos, new BondedFallingBlockInfo(
                    info.blockState(),
                    replacementSupport,
                    BuiltInRegistries.BLOCK.getKey(replacementState.getBlock()),
                    info.pistonMovable()
                ));
                return;
            }
        }
        removeRaw(level, pos);
    }

    private static @Nullable Direction directionBetween(BlockPos first, BlockPos second) {
        return Direction.fromDelta(
            second.getX() - first.getX(),
            second.getY() - first.getY(),
            second.getZ() - first.getZ()
        );
    }

    public record MovementSnapshot(
        Map<BlockPos, BondedFallingBlockInfo> falling,
        Map<BlockPos, BlockAdhesionState> adhesions
    ) {
        public MovementSnapshot {
            falling = Map.copyOf(falling);
            adhesions = Map.copyOf(adhesions);
        }

        public static MovementSnapshot empty() {
            return new MovementSnapshot(Map.of(), Map.of());
        }

        public boolean isEmpty() {
            return this.falling.isEmpty() && this.adhesions.isEmpty();
        }
    }
}
