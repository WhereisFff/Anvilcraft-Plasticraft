package dev.anvilcraft.plasticraft.entity.collision;

import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.LongConsumer;

/** 将方块化塑料和按钮瓶盖登记在其碰撞与交互轮廓实际占用的区块中。 */
public final class BondedPlasticShapeIndex {
    private static final double SHAPE_EPSILON = 1.0E-7D;
    private static final Map<Level, LevelIndex> LEVELS = new WeakHashMap<>();

    private BondedPlasticShapeIndex() {
    }

    public static boolean refresh(BondedEntityBlockEntity bonded) {
        Level level = bonded.getLevel();
        if (level == null) {
            return false;
        }
        BlockPos anchor = bonded.getBlockPos().immutable();
        Entry entry = createEntry(bonded, anchor);
        replace(level, anchor, entry);
        return entry != null;
    }

    public static void replace(Level level, BlockPos anchor, @Nullable Entry replacement) {
        synchronized (LEVELS) {
            LevelIndex index = LEVELS.get(level);
            if (index != null) {
                index.remove(anchor);
                if (index.isEmpty()) {
                    LEVELS.remove(level);
                }
            }
            if (replacement == null) {
                return;
            }
            LEVELS.computeIfAbsent(level, ignored -> new LevelIndex()).put(replacement);
        }
    }

    public static void remove(Level level, BlockPos anchor) {
        synchronized (LEVELS) {
            LevelIndex index = LEVELS.get(level);
            if (index == null) {
                return;
            }
            index.remove(anchor);
            if (index.isEmpty()) {
                LEVELS.remove(level);
            }
        }
    }

    public static List<Entry> collisionEntries(BlockGetter getter, AABB bounds) {
        return entries(getter, bounds, QueryKind.COLLISION);
    }

    public static List<Entry> extendedCollisionEntries(BlockGetter getter, AABB bounds) {
        return entries(getter, bounds, QueryKind.EXTENDED_COLLISION);
    }

    public static List<Entry> interactionEntries(BlockGetter getter, AABB bounds) {
        return entries(getter, bounds, QueryKind.INTERACTION);
    }

    public static List<Entry> rayEntries(BlockGetter getter, AABB bounds) {
        return entries(getter, bounds, QueryKind.EXTENDED_INTERACTION);
    }

    public static boolean isCurrent(BlockGetter getter, BlockPos anchor) {
        BlockState state = getter.getBlockState(anchor);
        if (state.getBlock() instanceof BigRedButtonBlock) {
            return getter.getBlockEntity(anchor) instanceof BigRedButtonBlockEntity button
                && MountedBottleCap.get(button).installed();
        }
        return state.getBlock() instanceof AbstractPlasticEntityBlock<?>
            && state.hasProperty(AbstractPlasticEntityBlock.BONDED)
            && state.getValue(AbstractPlasticEntityBlock.BONDED)
            && getter.getBlockEntity(anchor) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized()
            && bonded.isPlastic();
    }

    public static @Nullable Entry entryAt(BlockGetter getter, BlockPos anchor) {
        if (!(getter instanceof Level level)) {
            return null;
        }
        synchronized (LEVELS) {
            LevelIndex index = LEVELS.get(level);
            return index == null ? null : index.get(anchor);
        }
    }

    private static List<Entry> entries(BlockGetter getter, AABB bounds, QueryKind kind) {
        if (!(getter instanceof Level level)) {
            return List.of();
        }
        synchronized (LEVELS) {
            LevelIndex index = LEVELS.get(level);
            return index == null ? List.of() : index.query(bounds, kind);
        }
    }

    private static @Nullable Entry createEntry(BondedEntityBlockEntity bonded, BlockPos anchor) {
        Level level = bonded.getLevel();
        if (!bonded.isInitialized()
            || !bonded.isPlastic()
            || level == null
            || !isCurrent(level, anchor)
            || !(bonded.getOrCreateRenderEntity() instanceof AbstractPlasticEntity product)) {
            return null;
        }
        PlasticEntityGeometry geometry = product.plasticraft$getGeometry();
        Vec3 position = geometry.placementPosition(
            anchor,
            bonded.getPlasticOrientation(),
            bonded.getAdhesiveLocalFace()
        );
        PlasticEntityCollisionBox collisionBox = geometry.collisionBoxAt(position, bonded.getPlasticOrientation());
        VoxelShape interaction = geometry.interactionShapeAt(position, bonded.getPlasticOrientation());
        return createEntry(anchor, collisionBox, interaction, null);
    }

    public static Entry createEntry(
        BlockPos anchor, PlasticEntityCollisionBox collisionBox, VoxelShape interaction, MountedBottleCap.@Nullable Travel travel
    ) {
        VoxelShape collision = collisionBox.shape();
        List<PlasticConvexShape> convexShapes = collisionBox.convexComponents();
        AABB collisionBounds = convexBounds(convexShapes);
        if (collisionBounds == null) {
            collisionBounds = worldBounds(collision);
        }
        AABB interactionBounds = worldBounds(interaction);
        return new Entry(
            anchor,
            collisionBox,
            collision,
            interaction,
            convexShapes,
            collisionBounds,
            interactionBounds,
            collisionBounds != null && !isInsideAnchorBlock(collisionBounds, anchor),
            interactionBounds != null && !isInsideAnchorBlock(interactionBounds, anchor),
            travel
        );
    }

    private static boolean isInsideAnchorBlock(AABB bounds, BlockPos anchor) {
        return bounds.minX >= anchor.getX() - SHAPE_EPSILON
            && bounds.minY >= anchor.getY() - SHAPE_EPSILON
            && bounds.minZ >= anchor.getZ() - SHAPE_EPSILON
            && bounds.maxX <= anchor.getX() + 1.0D + SHAPE_EPSILON
            && bounds.maxY <= anchor.getY() + 1.0D + SHAPE_EPSILON
            && bounds.maxZ <= anchor.getZ() + 1.0D + SHAPE_EPSILON;
    }

    private static @Nullable AABB worldBounds(VoxelShape shape) {
        return shape.isEmpty() ? null : shape.bounds();
    }

    private static @Nullable AABB convexBounds(List<PlasticConvexShape> shapes) {
        AABB bounds = null;
        for (PlasticConvexShape shape : shapes) {
            bounds = bounds == null ? shape.bounds() : bounds.minmax(shape.bounds());
        }
        return bounds;
    }

    public record Entry(
        BlockPos anchor,
        PlasticEntityCollisionBox collisionBox,
        VoxelShape collisionShape,
        VoxelShape interactionShape,
        List<PlasticConvexShape> convexShapes,
        @Nullable AABB collisionBounds,
        @Nullable AABB interactionBounds,
        boolean collisionExtendsAnchor,
        boolean interactionExtendsAnchor,
        MountedBottleCap.@Nullable Travel travel
    ) {
        public Entry {
            Objects.requireNonNull(anchor, "anchor");
            Objects.requireNonNull(collisionBox, "collisionBox");
            Objects.requireNonNull(collisionShape, "collisionShape");
            Objects.requireNonNull(interactionShape, "interactionShape");
            convexShapes = List.copyOf(convexShapes);
        }

        public List<PlasticConvexShape> obstaclesFor(List<PlasticConvexShape> moving, Vec3 movement) {
            return this.travel == null ? this.convexShapes : this.travel.obstaclesFor(moving, movement, this.convexShapes);
        }
    }

    private enum QueryKind {
        COLLISION,
        EXTENDED_COLLISION,
        INTERACTION,
        EXTENDED_INTERACTION
    }

    private static final class LevelIndex {
        private final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<Entry>> entriesByChunk = new Long2ObjectOpenHashMap<>();

        private void put(Entry entry) {
            visitChunks(entry, key -> this.entriesByChunk.computeIfAbsent(key, ignored -> new Long2ObjectOpenHashMap<>())
                .put(entry.anchor.asLong(), entry));
        }

        private void remove(BlockPos anchor) {
            Entry entry = this.get(anchor);
            if (entry == null) {
                return;
            }
            visitChunks(entry, key -> {
                Long2ObjectOpenHashMap<Entry> entries = this.entriesByChunk.get(key);
                entries.remove(anchor.asLong());
                if (entries.isEmpty()) {
                    this.entriesByChunk.remove(key);
                }
            });
        }

        private static void visitChunks(Entry entry, LongConsumer visitor) {
            // 锚点可在模型外，仍保留入口供卸载、更新和方块位置查询。
            AABB bounds = new AABB(entry.anchor());
            if (entry.collisionBounds != null) {
                bounds = bounds.minmax(entry.collisionBounds);
            }
            if (entry.interactionBounds != null) {
                bounds = bounds.minmax(entry.interactionBounds);
            }
            int maxX = section(bounds.maxX);
            int maxZ = section(bounds.maxZ);
            for (int x = section(bounds.minX); x <= maxX; x++) {
                for (int z = section(bounds.minZ); z <= maxZ; z++) {
                    visitor.accept(ChunkPos.asLong(x, z));
                }
            }
        }

        private static int section(double coordinate) {
            return SectionPos.blockToSectionCoord(Mth.floor(coordinate));
        }

        private @Nullable Entry get(BlockPos anchor) {
            Long2ObjectOpenHashMap<Entry> entries = this.entriesByChunk.get(chunkKey(anchor));
            return entries == null ? null : entries.get(anchor.asLong());
        }

        private boolean isEmpty() {
            return this.entriesByChunk.isEmpty();
        }

        private List<Entry> query(AABB bounds, QueryKind kind) {
            int minChunkX = section(bounds.minX);
            int maxChunkX = section(bounds.maxX);
            int minChunkZ = section(bounds.minZ);
            int maxChunkZ = section(bounds.maxZ);
            List<Entry> result = null;
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                    Long2ObjectOpenHashMap<Entry> entries = this.entriesByChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                    if (entries == null) {
                        continue;
                    }
                    for (Entry entry : entries.values()) {
                        AABB entryBounds = switch (kind) {
                            case COLLISION, EXTENDED_COLLISION -> entry.collisionBounds;
                            case INTERACTION, EXTENDED_INTERACTION -> entry.interactionBounds;
                        };
                        if (kind == QueryKind.EXTENDED_COLLISION && !entry.collisionExtendsAnchor
                            || kind == QueryKind.EXTENDED_INTERACTION && !entry.interactionExtendsAnchor && entry.travel == null) {
                            continue;
                        }
                        // 同一轮廓在查询与模型重叠的首个区块返回一次。
                        if (entryBounds != null && entryBounds.intersects(bounds)
                            && chunkX == Math.max(minChunkX, section(entryBounds.minX))
                            && chunkZ == Math.max(minChunkZ, section(entryBounds.minZ))) {
                            if (result == null) {
                                result = new ArrayList<>();
                            }
                            result.add(entry);
                        }
                    }
                }
            }
            return result == null ? List.of() : Collections.unmodifiableList(result);
        }

        private static long chunkKey(BlockPos anchor) {
            return ChunkPos.asLong(
                SectionPos.blockToSectionCoord(anchor.getX()),
                SectionPos.blockToSectionCoord(anchor.getZ())
            );
        }
    }
}
