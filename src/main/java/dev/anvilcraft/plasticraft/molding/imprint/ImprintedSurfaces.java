package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** 区块保存和同步的压印表面，按宿主位置索引碰撞和支撑面。 */
public final class ImprintedSurfaces {
    public static final ImprintedSurfaces EMPTY = new ImprintedSurfaces(List.of());
    public static final Codec<ImprintedSurfaces> CODEC = ImprintTile.CODEC.listOf()
        .xmap(ImprintedSurfaces::new, data -> data.tiles);
    // 跨格斜贴会产生较多小片，直接传输各格的紧凑像素数据，避免重复构建标签树。
    private static final StreamCodec<ByteBuf, ImprintTile> GRID = StreamCodec.of(
        (buf, tile) -> {
            BlockPos.STREAM_CODEC.encode(buf, tile.pos);
            BlockPos.STREAM_CODEC.encode(buf, tile.anchor);
            UUIDUtil.STREAM_CODEC.encode(buf, tile.sheetId);
            Direction.STREAM_CODEC.encode(buf, tile.face);
            buf.writeDouble(tile.depth);
            buf.writeBoolean(tile.wallpaper);
            ByteBufCodecs.STRING_UTF8.encode(buf, tile.material().key());
            DyeColor.STREAM_CODEC.encode(buf, tile.color());
            ImprintGrid.STREAM_CODEC.encode(buf, tile.areas());
        },
        buf -> new ImprintTile(
            BlockPos.STREAM_CODEC.decode(buf), BlockPos.STREAM_CODEC.decode(buf), UUIDUtil.STREAM_CODEC.decode(buf),
            Direction.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readBoolean(),
            PlasticMaterial.fromKey(ByteBufCodecs.STRING_UTF8.decode(buf)).orElseThrow(), DyeColor.STREAM_CODEC.decode(buf),
            ImprintGrid.STREAM_CODEC.decode(buf)
        )
    );
    private static final StreamCodec<ByteBuf, List<ImprintTile>> NETWORK = ByteBufCodecs.either(
        GRID, ByteBufCodecs.fromCodec(ImprintTile.CODEC)
    ).<ImprintTile>map(Either::unwrap, tile -> tile.areas() instanceof ImprintGrid ? Either.left(tile) : Either.right(tile))
        .apply(ByteBufCodecs.list());
    public static final AttachmentSyncHandler<ImprintedSurfaces> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buf, ImprintedSurfaces data, boolean initialSync) {
            boolean delta = !initialSync && !data.changedPositions.isEmpty();
            buf.writeBoolean(delta);
            if (delta) {
                buf.writeCollection(data.changedPositions, (out, pos) -> out.writeBlockPos(pos));
                NETWORK.encode(buf, data.changedPositions.stream().flatMap(pos -> data.tilesAt(pos).stream()).toList());
            } else {
                NETWORK.encode(buf, data.tiles);
            }
        }

        @Override
        public ImprintedSurfaces read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable ImprintedSurfaces old) {
            boolean delta = buf.readBoolean();
            Set<BlockPos> replaced = delta ? new HashSet<>(buf.readList(input -> input.readBlockPos())) : Set.of();
            List<ImprintTile> decoded = NETWORK.decode(buf);
            if (delta && old != null) {
                List<ImprintTile> merged = new ArrayList<>(old.tiles.size());
                for (ImprintTile tile : old.tiles) {
                    if (!replaced.contains(tile.pos)) {
                        merged.add(tile);
                    }
                }
                merged.addAll(decoded);
                decoded = merged;
            }
            ImprintedSurfaces data = new ImprintedSurfaces(old == null ? decoded : old.reuseTiles(decoded));
            if (holder instanceof LevelChunk chunk) {
                data.invalidateMesh(chunk.getLevel(), old);
            }
            return data;
        }
    };
    private final List<ImprintTile> tiles;
    private final Map<BlockPos, List<ImprintTile>> at;
    private final Map<BlockPos, VoxelShape> collision = new ConcurrentHashMap<>();
    private final Map<Integer, List<ImprintTile>> sections;

    private final Set<BlockPos> changedPositions;

    ImprintedSurfaces(List<ImprintTile> tiles) {
        this(tiles, null);
    }

    ImprintedSurfaces(List<ImprintTile> tiles, @Nullable ImprintedSurfaces previous) {
        this.tiles = List.copyOf(tiles);
        this.at = this.tiles.stream().collect(Collectors.groupingBy(tile -> tile.pos, Collectors.toUnmodifiableList()));
        if (previous == null) {
            this.changedPositions = Set.of();
        } else {
            Set<BlockPos> changed = new HashSet<>(previous.at.keySet());
            changed.addAll(this.at.keySet());
            changed.removeIf(pos -> previous.tilesAt(pos).equals(this.tilesAt(pos)));
            this.changedPositions = Set.copyOf(changed);
        }
        this.sections = this.tiles.stream().filter(tile -> tile.depth <= 1 && !tile.areas().isEmpty())
            .collect(Collectors.groupingBy(tile -> SectionPos.blockToSectionCoord(tile.pos.getY()), Collectors.toUnmodifiableList()));
    }

    private List<ImprintTile> reuseTiles(List<ImprintTile> decoded) {
        var result = new ArrayList<ImprintTile>(decoded.size());
        Map<BlockPos, Integer> offsets = new HashMap<>();
        for (var incoming : decoded) {
            int index = offsets.merge(incoming.pos, 1, Integer::sum) - 1;
            var previous = tilesAt(incoming.pos);
            result.add(index < previous.size() && incoming.sameContents(previous.get(index)) ? previous.get(index) : incoming);
        }
        return result;
    }

    private void invalidateMesh(Level level, @Nullable ImprintedSurfaces old) {
        Set<BlockPos> changed = new HashSet<>(this.at.keySet());
        if (old != null) {
            changed.addAll(old.at.keySet());
        }
        for (BlockPos pos : changed) {
            if (old != null && tilesAt(pos).equals(old.tilesAt(pos))) {
                continue;
            }
            var state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_IMMEDIATE);
        }
    }

    public List<ImprintTile> section(int minimumY) {
        // 空锚片只跟踪跨格裁片，跨法向边界的后片只补充邻格碰撞。
        if ((minimumY & 15) == 0) {
            return this.sections.getOrDefault(SectionPos.blockToSectionCoord(minimumY), List.of());
        }
        return tiles.stream().filter(tile -> tile.depth <= 1 && !tile.areas().isEmpty()
            && tile.pos.getY() >= minimumY && tile.pos.getY() < minimumY + 16).toList();
    }

    public List<ImprintTile> tilesAt(BlockPos pos) {
        return this.at.getOrDefault(pos, List.of());
    }

    public static @Nullable ImprintedSurfaces get(BlockGetter getter, BlockPos pos) {
        LevelChunk chunk;
        if (getter instanceof LevelChunk levelChunk) {
            chunk = levelChunk;
        } else if (getter instanceof Level level) {
            chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        } else {
            return null;
        }
        return chunk == null ? null : chunk.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
    }

    private VoxelShape collisionAt(BlockPos pos) {
        var parts = at.get(pos);
        if (parts == null) {
            return Shapes.empty();
        }
        return collision.computeIfAbsent(pos.immutable(), ignored -> {
            VoxelShape shape = Shapes.empty();
            for (var tile : parts) {
                if (tile.wallpaper) {
                    shape = Shapes.joinUnoptimized(shape, tile.selectionShape(), BooleanOp.OR);
                }
            }
            return shape.optimize();
        });
    }

    public static VoxelShape withCollision(VoxelShape base, BlockGetter level, BlockPos pos) {
        if (base == Shapes.block()) {
            return base;
        }
        ImprintedSurfaces data = get(level, pos);
        VoxelShape extra = data == null ? null : data.collisionAt(pos);
        return extra == null || extra.isEmpty() ? base : Shapes.or(base, extra);
    }

    public static boolean supports(BlockGetter level, BlockPos pos, Direction face) {
        ImprintedSurfaces data = get(level, pos);
        VoxelShape shape = data == null ? null : data.collisionAt(pos);
        return shape != null && Block.isFaceFull(shape, face);
    }

    public static boolean hitWallpaper(Level level, BlockHitResult hit) {
        return tileAtHit(level, hit, tile -> tile.wallpaper) != null;
    }

    boolean overlaps(BlockPos pos, Direction face, double depth, List<Area> placed) {
        for (ImprintTile tile : this.tilesAt(pos)) {
            if (tile.matchesPlane(face, depth)) {
                if (Area.anyOverlap(placed, tile.coverageAreas())) {
                    return true;
                }
            } else if (tile.wallpaper && ImprintPlacement.crossesWallpaper(tile, face, depth, placed)) {
                return true;
            }
        }
        return false;
    }

    public static void place(Level level, List<ImprintTile> tiles) {
        Map<LevelChunk, List<ImprintTile>> additions = tiles.stream().collect(Collectors.groupingBy(tile -> level.getChunkAt(tile.pos)));
        Map<LevelChunk, List<ImprintTile>> updates = new HashMap<>();
        Map<UUID, BlockPos> trimmed = new HashMap<>();
        additions.forEach((chunk, parts) -> {
            var present = read(chunk);
            Map<BlockPos, List<ImprintTile>> masks = parts.stream().filter(tile -> !tile.wallpaper && !tile.areas().isEmpty())
                .collect(Collectors.groupingBy(tile -> tile.pos));
            List<ImprintTile> next = new ArrayList<>();
            for (var old : present) {
                var remaining = old.areas();
                if (!old.wallpaper && !remaining.isEmpty()) {
                    for (var patch : masks.getOrDefault(old.pos, List.of())) {
                        if (old.matchesPlane(patch.face, patch.depth)) {
                            remaining = Area.subtract(remaining, patch.coverageAreas());
                        }
                    }
                }
                if (!remaining.equals(old.areas())) {
                    trimmed.put(old.sheetId, old.anchor);
                    if (!remaining.isEmpty() || old.pos.equals(old.anchor)) {
                        next.add(old.withAreas(remaining));
                    }
                } else {
                    next.add(old);
                }
            }
            updates.put(chunk, next);
        });
        clearEmptyAnchors(level, updates, trimmed);
        additions.forEach((chunk, parts) -> updates.get(chunk).addAll(parts));
        updates.forEach(ImprintedSurfaces::save);
        tiles.forEach(tile -> level.getBlockState(tile.pos).updateNeighbourShapes(level, tile.pos, Block.UPDATE_ALL));
    }

    private static List<ImprintTile> read(LevelChunk chunk) {
        var data = chunk.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
        return data == null ? List.of() : data.tiles;
    }

    private static void clearEmptyAnchors(Level level, Map<LevelChunk, List<ImprintTile>> updates, Map<UUID, BlockPos> trimmed) {
        if (trimmed.isEmpty()) {
            return;
        }
        Set<UUID> empty = new HashSet<>(trimmed.keySet());
        updates.values().forEach(parts -> parts.forEach(tile -> {
            if (!tile.areas().isEmpty()) {
                empty.remove(tile.sheetId);
            }
        }));
        Set<LevelChunk> checked = new HashSet<>(updates.keySet());
        for (UUID sheet : List.copyOf(empty)) {
            if (!empty.contains(sheet)) {
                continue;
            }
            BlockPos anchor = trimmed.get(sheet);
            for (int x = (anchor.getX() - 3) >> 4; x <= (anchor.getX() + 3) >> 4; x++) {
                for (int z = (anchor.getZ() - 3) >> 4; z <= (anchor.getZ() + 3) >> 4; z++) {
                    LevelChunk chunk = level.getChunk(x, z);
                    if (checked.add(chunk)) {
                        for (var tile : read(chunk)) {
                            if (!tile.areas().isEmpty()) {
                                empty.remove(tile.sheetId);
                            }
                        }
                    }
                }
            }
        }
        Set<LevelChunk> anchors = new HashSet<>();
        for (UUID sheet : empty) {
            anchors.add(level.getChunkAt(trimmed.get(sheet)));
        }
        for (LevelChunk chunk : anchors) {
            updates.computeIfAbsent(chunk, key -> new ArrayList<>(read(key))).removeIf(tile -> empty.contains(tile.sheetId));
        }
    }

    public static void hostChanged(LevelChunk chunk, BlockPos pos, BlockState previous, BlockState current) {
        Level level = chunk.getLevel();
        ImprintedSurfaces data = chunk.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
        if (data == null) {
            return;
        }
        if (level.isClientSide) {
            return;
        }
        if (!data.at.containsKey(pos) || (previous.getBlock() == current.getBlock()
            && !Shapes.joinIsNotEmpty(previous.getCollisionShape(level, pos), current.getCollisionShape(level, pos), BooleanOp.NOT_SAME)
            && !Shapes.joinIsNotEmpty(previous.getShape(level, pos), current.getShape(level, pos), BooleanOp.NOT_SAME))) {
            return;
        }
        var removed = data.tilesAt(pos);
        Map<UUID, BlockPos> trimmed = new HashMap<>();
        boolean anchor = false;
        for (var tile : removed) {
            if (tile.anchor.equals(pos)) {
                anchor = true;
            } else if (!tile.wallpaper) {
                trimmed.put(tile.sheetId, tile.anchor);
            }
        }
        if (!anchor) {
            Map<LevelChunk, List<ImprintTile>> updates = new HashMap<>();
            List<ImprintTile> next = new ArrayList<>(data.tiles);
            next.removeIf(tile -> tile.pos.equals(pos));
            updates.put(chunk, next);
            clearEmptyAnchors(level, updates, trimmed);
            updates.forEach(ImprintedSurfaces::save);
            removeUnsupportedStickers(level, removed);
            return;
        }
        removeNear(level, pos, tile -> tile.anchor.equals(pos) || tile.pos.equals(pos), null, trimmed);
    }

    public static @Nullable ImprintTile tileAtHit(Level level, BlockHitResult hit) {
        return tileAtHit(level, hit, tile -> true);
    }

    private static @Nullable ImprintTile tileAtHit(Level level, BlockHitResult hit, Predicate<ImprintTile> filter) {
        ImprintTile tile = tileAtHit(level, hit.getBlockPos(), hit, filter);
        if (tile != null) {
            return tile;
        }
        // 共面时，模型命中的宿主格与保存薄片的格子可能位于格界两侧。
        Vec3 point = hit.getLocation();
        double epsilon = ImprintTile.EPSILON;
        BlockPos min = BlockPos.containing(point.add(-epsilon, -epsilon, -epsilon));
        BlockPos max = BlockPos.containing(point.add(epsilon, epsilon, epsilon));
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!pos.equals(hit.getBlockPos())) {
                tile = tileAtHit(level, pos, hit, filter);
                if (tile != null) {
                    return tile;
                }
            }
        }
        return null;
    }

    private static @Nullable ImprintTile tileAtHit(Level level, BlockPos pos, BlockHitResult hit, Predicate<ImprintTile> filter) {
        ImprintedSurfaces data = get(level, pos);
        if (data == null) {
            return null;
        }
        Vec3 point = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        ImprintTile picked = null;
        // 方块交互包将相对命中位置编码为 float，比较时留出传输的舍入误差。
        double hitTolerance = 1e-5;
        double closest = hitTolerance * hitTolerance;
        for (ImprintTile tile : data.tilesAt(pos).reversed()) {
            double normal = ImprintPlacement.along(tile.face, point);
            if (!filter.test(tile) || normal < tile.backDepth() - hitTolerance - ImprintTile.EPSILON
                || normal > tile.depth + hitTolerance + ImprintTile.EPSILON) {
                continue;
            }
            double distance;
            if (tile.angled && hit.getDirection().getAxis() == tile.face.getAxis()) {
                if (!tile.containsFacePoint(point)) {
                    continue;
                }
                double delta = normal - Math.clamp(normal, tile.backDepth(), tile.depth);
                distance = delta * delta;
            } else {
                var surface = tile.selectionShape().closestPointTo(point);
                if (surface.isEmpty()) {
                    continue;
                }
                distance = surface.get().distanceToSqr(point);
            }
            if (distance < closest || distance == closest && picked != null
                && (tile.face == hit.getDirection() && picked.face != hit.getDirection()
                || tile.face == picked.face && !tile.wallpaper && picked.wallpaper)) {
                picked = tile;
                closest = distance;
            }
        }
        return picked;
    }

    /** 精细模型可能使准星穿过覆盖开口的墙纸。斧头仍可命中视线中最靠近的贴面。 */
    public static HitResult pickForAxe(Level level, Vec3 from, Vec3 direction, double reach, HitResult original) {
        return pickForAxe(level, from, direction, reach, original, 1);
    }

    public static HitResult pickForAxe(Level level, Vec3 from, Vec3 direction, double reach, HitResult original, float partialTick) {
        var source = InteractionSpace.at(level, from, partialTick);
        Vec3 start = source.world(from);
        Vec3 look = source.world(from.add(direction)).subtract(start).normalize();
        double distance = original.getType() == HitResult.Type.MISS ? reach
            : Math.min(reach, start.distanceTo(InteractionSpace.world(level, original.getLocation(), partialTick)));
        Vec3 end = start.add(look.scale(distance + ImprintTile.EPSILON));
        HitResult nearest = original;
        double best = Double.POSITIVE_INFINITY;
        for (var space : InteractionSpace.intersecting(level, new AABB(start, end).inflate(ImprintTile.EPSILON), partialTick)) {
            var hit = clipTiles(level, space.local(start), space.local(end));
            if (hit != null) {
                double d = start.distanceToSqr(space.world(hit.getLocation()));
                if (d < best) {
                    best = d;
                    nearest = hit;
                }
            }
        }
        return nearest;
    }

    private static @Nullable BlockHitResult clipTiles(Level level, Vec3 from, Vec3 end) {
        return BlockGetter.traverseBlocks(from, end, level, (world, pos) -> {
            var data = get(world, pos);
            if (data == null) {
                return null;
            }
            BlockHitResult closest = null;
            double best = Double.POSITIVE_INFINITY;
            for (var tile : data.tilesAt(pos)) {
                var hit = tile.clipSelection(from, end);
                if (hit != null) {
                    double d = hit.getLocation().distanceToSqr(from);
                    if (d < best) {
                        best = d;
                        closest = hit;
                    }
                }
            }
            return closest;
        }, world -> null);
    }

    public static boolean removeSheet(Level level, ImprintTile target, Player player) {
        return removeNear(level, target.anchor, tile -> tile.sheetId().equals(target.sheetId()), player, Map.of());
    }

    private static boolean removeNear(Level level, BlockPos anchor, Predicate<ImprintTile> remove, @Nullable Player player,
                                      Map<UUID, BlockPos> trimmed) {
        Map<LevelChunk, List<ImprintTile>> updates = new HashMap<>();
        Set<BlockPos> changed = new HashSet<>();
        List<ImprintTile> removedWallpaper = new ArrayList<>();
        for (int x = (anchor.getX() - 3) >> 4; x <= (anchor.getX() + 3) >> 4; x++) {
            for (int z = (anchor.getZ() - 3) >> 4; z <= (anchor.getZ() + 3) >> 4; z++) {
                LevelChunk affected = level.getChunk(x, z);
                ImprintedSurfaces surfaces = affected.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
                if (surfaces == null) {
                    continue;
                }
                List<ImprintTile> removed = surfaces.tiles.stream().filter(remove).toList();
                if (!removed.isEmpty()) {
                    for (ImprintTile tile : removed) {
                        if (player != null && !level.mayInteract(player, tile.pos)) {
                            return false;
                        }
                        if (tile.wallpaper) {
                            removedWallpaper.add(tile);
                        }
                        changed.add(tile.pos);
                    }
                    List<ImprintTile> next = new ArrayList<>(surfaces.tiles);
                    next.removeAll(new HashSet<>(removed));
                    updates.put(affected, next);
                }
            }
        }
        // 邻居可能依赖多个格子的墙纸支撑，先更新整张纸，再通知红石粉等方块。
        clearEmptyAnchors(level, updates, trimmed);
        updates.forEach(ImprintedSurfaces::save);
        removeUnsupportedStickers(level, removedWallpaper);
        changed.forEach(pos -> level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_ALL));
        return !updates.isEmpty();
    }

    private static void removeUnsupportedStickers(Level level, List<ImprintTile> removed) {
        Map<LevelChunk, List<ImprintTile>> updates = new HashMap<>();
        Map<UUID, BlockPos> trimmed = new HashMap<>();
        Map<ImprintTile, List<Area>> candidates = new HashMap<>();
        for (var wallpaper : removed) {
            if (!wallpaper.wallpaper || wallpaper.areas().isEmpty()) {
                continue;
            }
            for (BlockPos pos : BlockPos.betweenClosed(wallpaper.pos.offset(-1, -1, -1), wallpaper.pos.offset(1, 1, 1))) {
                var data = get(level, pos);
                if (data != null) {
                    for (var sticker : data.tilesAt(pos)) {
                        if (sticker.wallpaper || sticker.areas().isEmpty()) {
                            continue;
                        }
                        var support = ImprintPlacement.wallpaperSupport(sticker, wallpaper);
                        if (!support.isEmpty()) {
                            candidates.computeIfAbsent(sticker, tile -> new ArrayList<>()).addAll(support);
                        }
                    }
                }
            }
        }
        Map<LevelChunk, Map<ImprintTile, List<Area>>> replacements = new HashMap<>();
        candidates.forEach((sticker, covered) -> {
            var unsupported = Area.subtract(sticker.coverageAreas(), ImprintPlacement.supportedAreas(level, sticker));
            var lost = Area.intersect(unsupported, ImprintTile.coverageOf(covered));
            var remaining = Area.subtract(sticker.areas(), lost);
            if (!remaining.equals(sticker.areas())) {
                LevelChunk chunk = level.getChunkAt(sticker.pos);
                replacements.computeIfAbsent(chunk, key -> new HashMap<>()).put(sticker, remaining);
                trimmed.put(sticker.sheetId, sticker.anchor);
            }
        });
        replacements.forEach((chunk, changes) -> {
            List<ImprintTile> next = new ArrayList<>();
            for (var tile : read(chunk)) {
                var remaining = changes.get(tile);
                if (remaining == null) {
                    next.add(tile);
                } else if (!remaining.isEmpty() || tile.pos.equals(tile.anchor)) {
                    next.add(tile.withAreas(remaining));
                }
            }
            updates.put(chunk, next);
        });
        clearEmptyAnchors(level, updates, trimmed);
        updates.forEach(ImprintedSurfaces::save);
    }

    private static void save(LevelChunk chunk, List<ImprintTile> tiles) {
        if (tiles.isEmpty()) {
            // 客户端读到空数据时会按旧附件位置重烘焙区段，随后移除附件。
            chunk.setData(PlasticraftAttachments.IMPRINTED_SURFACES, EMPTY);
            chunk.removeData(PlasticraftAttachments.IMPRINTED_SURFACES);
        } else {
            var previous = chunk.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
            chunk.setData(PlasticraftAttachments.IMPRINTED_SURFACES, new ImprintedSurfaces(tiles, previous));
        }
        chunk.setUnsaved(true);
    }
}
