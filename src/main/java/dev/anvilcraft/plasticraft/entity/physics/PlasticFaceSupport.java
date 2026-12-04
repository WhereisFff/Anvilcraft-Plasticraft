package dev.anvilcraft.plasticraft.entity.physics;

import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.entity.redstone.MoldedPlasticRedstoneConductor;
import dev.dubhe.anvilcraft.block.RedstoneWireBlock;
import dev.dubhe.anvilcraft.block.RedstoneWireNetworkManager;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMaps;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 每个世界按格发布六面的支撑位，只有多个载体覆盖同一面时才额外保存计数。 */
public final class PlasticFaceSupport {
    public static final double GRID_TOLERANCE = 1d / 16;
    static final byte ALL = 63;
    static final byte CONDUCTOR = 64;
    private static final Direction[] SIDES = Direction.values();
    private static final int SHARDS = 32;
    private static final Long2ByteOpenHashMap[] EMPTY = new Long2ByteOpenHashMap[0];
    private volatile Long2ByteOpenHashMap[] published = EMPTY;
    private @Nullable Long2ObjectOpenHashMap<int[]> overlaps;
    private final Long2IntOpenHashMap occupiedSections = new Long2IntOpenHashMap();

    /** 按壁饰接触中心所在区段筛选载体，局部碰撞面也参与登记。 */
    public static boolean mayContact(Level level, BlockPos support, Direction face) {
        int x = SectionPos.blockToSectionCoord(support.getX() + Math.max(0, face.getStepX()));
        int y = SectionPos.blockToSectionCoord(support.getY() + Math.max(0, face.getStepY()));
        int z = SectionPos.blockToSectionCoord(support.getZ() + Math.max(0, face.getStepZ()));
        PlasticFaceSupport index = ((Access) level).plasticraft$faceSupport();
        synchronized (index) {
            return index.occupiedSections.containsKey(SectionPos.asLong(x, y, z));
        }
    }

    static boolean mayIntersect(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        PlasticFaceSupport index = ((Access) level).plasticraft$faceSupport();
        synchronized (index) {
            if (index.occupiedSections.isEmpty()) {
                return false;
            }
            long min = Registration.section(minX, minY, minZ);
            long max = Registration.section(maxX, maxY, maxZ);
            for (int x = SectionPos.x(min); x <= SectionPos.x(max); x++) {
                for (int y = SectionPos.y(min); y <= SectionPos.y(max); y++) {
                    for (int z = SectionPos.z(min); z <= SectionPos.z(max); z++) {
                        if (index.occupiedSections.containsKey(SectionPos.asLong(x, y, z))) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
    }

    private void changeSections(long min, long max, int delta) {
        for (int x = SectionPos.x(min); x <= SectionPos.x(max); x++) {
            for (int y = SectionPos.y(min); y <= SectionPos.y(max); y++) {
                for (int z = SectionPos.z(min); z <= SectionPos.z(max); z++) {
                    long key = SectionPos.asLong(x, y, z);
                    if (this.occupiedSections.addTo(key, delta) + delta == 0) {
                        this.occupiedSections.remove(key);
                    }
                }
            }
        }
    }

    /** 方块查询通过所属世界读取快照，无需持有实体或区块。 */
    public interface Access {
        PlasticFaceSupport plasticraft$faceSupport();
    }

    static int bit(Direction side) {
        return 1 << side.ordinal();
    }

    public static boolean has(BlockGetter level, BlockPos pos, Direction side) {
        return level instanceof Access access && (access.plasticraft$faceSupport().mask(pos.asLong()) & bit(side)) != 0;
    }

    public static boolean hasAll(BlockGetter level, BlockPos pos) {
        return level instanceof Access access && (access.plasticraft$faceSupport().mask(pos.asLong()) & ALL) == ALL;
    }

    public static boolean conducts(BlockGetter level, BlockPos pos) {
        return level instanceof Access access && (access.plasticraft$faceSupport().mask(pos.asLong()) & CONDUCTOR) != 0;
    }

    public static boolean hasBelow(BlockGetter level, BlockPos above) {
        return hasAdjacent(level, above, Direction.DOWN);
    }

    public static boolean hasAdjacent(BlockGetter level, BlockPos attached, Direction towardSupport) {
        if (!(level instanceof Access access)) {
            return false;
        }
        Long2ByteOpenHashMap[] snapshot = access.plasticraft$faceSupport().published;
        if (snapshot == EMPTY) {
            return false;
        }
        long key = BlockPos.asLong(attached.getX() + towardSupport.getStepX(), attached.getY() + towardSupport.getStepY(),
            attached.getZ() + towardSupport.getStepZ());
        return (mask(snapshot, key) & bit(towardSupport.getOpposite())) != 0;
    }

    private int mask(long key) {
        Long2ByteOpenHashMap[] snapshot = this.published;
        return snapshot == EMPTY ? 0 : mask(snapshot, key);
    }

    private static int mask(Long2ByteOpenHashMap[] snapshot, long key) {
        Long2ByteOpenHashMap shard = snapshot[(int) HashCommon.mix(key) & (SHARDS - 1)];
        return shard == null ? 0 : shard.get(key);
    }

    private synchronized Long2ByteOpenHashMap[] replace(Long2ByteMap before, Long2ByteMap after) {
        Long2ByteOpenHashMap[] old = this.published;
        Long2ByteOpenHashMap[] next = old == EMPTY ? new Long2ByteOpenHashMap[SHARDS] : old.clone();
        var removed = Long2ByteMaps.fastIterator(before);
        while (removed.hasNext()) {
            var entry = removed.next();
            long key = entry.getLongKey();
            this.change(old, next, key, entry.getByteValue(), after.get(key));
        }
        var added = Long2ByteMaps.fastIterator(after);
        while (added.hasNext()) {
            var entry = added.next();
            long key = entry.getLongKey();
            if (!before.containsKey(key)) {
                this.change(old, next, key, 0, entry.getByteValue());
            }
        }
        for (Long2ByteOpenHashMap map : next) {
            if (map != null) {
                this.published = next;
                return old;
            }
        }
        this.published = EMPTY;
        return old;
    }

    private void change(Long2ByteOpenHashMap[] old, Long2ByteOpenHashMap[] next, long key, int before, int after) {
        if (before == after) {
            return;
        }
        int slot = (int) HashCommon.mix(key) & (SHARDS - 1);
        Long2ByteOpenHashMap map = next[slot];
        int current = map == null ? 0 : map.get(key);
        int added = after & ~before;
        int removed = before & ~after;
        int duplicated = current & added;
        int[] counts = this.overlaps == null ? null : this.overlaps.get(key);
        if (duplicated != 0 && counts == null) {
            if (this.overlaps == null) {
                this.overlaps = new Long2ObjectOpenHashMap<>(2);
            }
            counts = new int[SIDES.length + 1];
            this.overlaps.put(key, counts);
        }
        if (counts != null) {
            int remaining = 0;
            for (int i = 0; i < counts.length; i++) {
                int flag = 1 << i;
                if ((flag & duplicated) != 0) {
                    counts[i]++;
                } else if ((flag & removed) != 0 && counts[i] > 0) {
                    counts[i]--;
                    removed &= ~flag;
                }
                remaining |= counts[i];
            }
            if (remaining == 0 && this.overlaps != null) {
                this.overlaps.remove(key);
                if (this.overlaps.isEmpty()) {
                    this.overlaps = null;
                }
            }
        }
        int result = (current | added) & ~removed;
        if (result == current) {
            return;
        }
        if (result == 0 && map != null && map.size() == 1) {
            next[slot] = null;
            return;
        }
        if (map == null) {
            map = new Long2ByteOpenHashMap(2);
            next[slot] = map;
        } else if (old != EMPTY && old[slot] == map) {
            map = map.clone();
            next[slot] = map;
        }
        if (result != 0) {
            map.put(key, (byte) result);
        } else {
            map.remove(key);
        }
    }

    private void notifyChanged(ServerLevel level, Long2ByteOpenHashMap[] old, long key) {
        int before = old == EMPTY ? 0 : mask(old, key);
        int after = this.mask(key);
        if (before == after) {
            return;
        }
        BlockPos support = BlockPos.of(key);
        if (!level.hasChunkAt(support)) {
            return;
        }
        BlockState base = level.getBlockState(support);
        for (Direction side : SIDES) {
            BlockPos pos = support.relative(side);
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            // 回调可能更新相邻制品，破坏前再次读取当前格的支撑位。
            boolean lost = (before & ~this.mask(key) & bit(side)) != 0;
            if (lost && side == Direction.UP && state.getBlock() instanceof BedBlock && !base.isFaceSturdy(level, support, side)) {
                level.destroyBlock(pos, true);
                continue;
            }
            boolean wire = state.getBlock() instanceof RedstoneWireBlock;
            if (lost || ((wire || state.is(Blocks.REDSTONE_WIRE)) && state.canSurvive(level, pos))) {
                level.neighborShapeChanged(side.getOpposite(), base, pos, support, Block.UPDATE_ALL, Block.UPDATE_LIMIT);
                level.neighborChanged(pos, base.getBlock(), support);
                if (wire && level.getBlockState(pos).getBlock() instanceof RedstoneWireBlock) {
                    RedstoneWireNetworkManager.topologyChanged(level, pos);
                }
            }
        }
    }

    /** 实体与粘合方块分别持有登记；静止期间保留上一组世界格和面。 */
    public static final class Registration {
        private Long2ByteMap cells = Long2ByteMaps.EMPTY_MAP;
        private @Nullable PlasticEntityGeometry geometry;
        private @Nullable PlasticEntityOrientation orientation;
        private @Nullable PlasticSupportFaces faces;
        private @Nullable Vec3 position;
        private boolean conductive;
        private long minSection;
        private long maxSection;
        private boolean occupiesSections;

        public void update(AbstractPlasticEntity entity) {
            this.update(entity, false);
        }

        public void update(AbstractPlasticEntity entity, boolean materialChanged) {
            PlasticEntityGeometry model = entity.plasticraft$getGeometry();
            PlasticEntityOrientation rotation = entity.getOrientation();
            Vec3 location = entity.position();
            boolean rebuild = this.geometry != model || this.orientation != rotation || this.faces == null;
            boolean supplies = materialChanged || rebuild ? MoldedPlasticRedstoneConductor.canSupplyWire(entity) : this.conductive;
            if (rebuild || supplies != this.conductive) {
                this.conductive = supplies;
                this.faces = new PlasticSupportFaces(model.oriented(rotation), supplies);
                this.geometry = model;
                this.orientation = rotation;
            } else if (this.position == location) {
                return;
            }
            this.position = location;
            Vec3 origin = model.entityOrigin();
            AABB bounds = model.oriented(rotation).bounds();
            double dx = location.x - origin.x;
            double dy = location.y - origin.y;
            double dz = location.z - origin.z;
            // 局部面查询向接触面的两侧各取样，再为包围盒外扩一次。
            double padding = 2 * PlasticEntityPhysics.FACE_EPSILON;
            long min = section(bounds.minX + dx - padding, bounds.minY + dy - padding, bounds.minZ + dz - padding);
            long max = section(bounds.maxX + dx + padding, bounds.maxY + dy + padding, bounds.maxZ + dz + padding);
            this.updateSections(entity.level(), min, max);
            Long2ByteMap next = this.faces.cells(dx, dy, dz, this.cells);
            this.publish(entity.level(), next, true);
        }

        /** 伸出网格的边缘仍属于原支撑格；优先使用准星正下方的格面。 */
        public @Nullable BlockPos outside(Vec3 hit, Direction side) {
            if (this.cells.isEmpty()) {
                return null;
            }
            double n = PlasticSupportFaces.normal(side, hit.x, hit.y, hit.z);
            double u = PlasticSupportFaces.across(side, hit.x, hit.y);
            double v = PlasticSupportFaces.along(side, hit.y, hit.z);
            double delta = GRID_TOLERANCE;
            int plane = Mth.floor(n + 0.5);
            if (Math.abs(n - plane) > delta) {
                return null;
            }
            long nominal = PlasticSupportFaces.cellKey(side, Mth.floor(u), plane, Mth.floor(v));
            if ((this.cells.get(nominal) & bit(side)) != 0) {
                return BlockPos.of(nominal).relative(side);
            }
            for (int col = Mth.ceil(u - delta) - 1; col <= Mth.floor(u + delta); col++) {
                for (int row = Mth.ceil(v - delta) - 1; row <= Mth.floor(v + delta); row++) {
                    long candidate = PlasticSupportFaces.cellKey(side, col, plane, row);
                    if ((this.cells.get(candidate) & bit(side)) != 0) {
                        return BlockPos.of(candidate).relative(side);
                    }
                }
            }
            return null;
        }

        public boolean hasFullPatch(Vec3 worldPoint, Direction side) {
            if (this.geometry == null || this.position == null || this.faces == null) {
                return false;
            }
            Vec3 origin = this.geometry.entityOrigin();
            return this.faces.hasFullPatch(side, worldPoint.x - this.position.x + origin.x,
                worldPoint.y - this.position.y + origin.y, worldPoint.z - this.position.z + origin.z);
        }

        public boolean has(BlockPos pos, Direction side) {
            return (this.cells.get(pos.asLong()) & bit(side)) != 0;
        }

        private static long section(double x, double y, double z) {
            return SectionPos.asLong(SectionPos.blockToSectionCoord(Mth.floor(x)),
                SectionPos.blockToSectionCoord(Mth.floor(y)), SectionPos.blockToSectionCoord(Mth.floor(z)));
        }

        private void updateSections(Level level, long min, long max) {
            if (this.occupiesSections && min == this.minSection && max == this.maxSection) {
                return;
            }
            PlasticFaceSupport index = ((Access) level).plasticraft$faceSupport();
            synchronized (index) {
                if (this.occupiesSections) {
                    index.changeSections(this.minSection, this.maxSection, -1);
                }
                index.changeSections(min, max, 1);
            }
            this.minSection = min;
            this.maxSection = max;
            this.occupiesSections = true;
        }

        public void clear(Level level, boolean notify) {
            if (this.occupiesSections) {
                PlasticFaceSupport index = ((Access) level).plasticraft$faceSupport();
                synchronized (index) {
                    index.changeSections(this.minSection, this.maxSection, -1);
                }
                this.occupiesSections = false;
            }
            this.geometry = null;
            this.orientation = null;
            this.faces = null;
            this.position = null;
            this.publish(level, Long2ByteMaps.EMPTY_MAP, notify);
        }

        private void publish(Level level, Long2ByteMap next, boolean notify) {
            Long2ByteMap previous = this.cells;
            if (previous == next) {
                return;
            }
            this.cells = next;
            PlasticFaceSupport index = ((Access) level).plasticraft$faceSupport();
            Long2ByteOpenHashMap[] old = index.replace(previous, next);
            if (notify && level instanceof ServerLevel server) {
                var removed = previous.keySet().iterator();
                while (removed.hasNext()) {
                    long key = removed.nextLong();
                    if (previous.get(key) != next.get(key)) {
                        index.notifyChanged(server, old, key);
                    }
                }
                var added = next.keySet().iterator();
                while (added.hasNext()) {
                    long key = added.nextLong();
                    if (!previous.containsKey(key)) {
                        index.notifyChanged(server, old, key);
                    }
                }
            }
        }
    }
}
