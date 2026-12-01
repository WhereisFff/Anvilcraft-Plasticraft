package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.serialization.Codec;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** 区块保存和同步的压印表面，按宿主位置索引碰撞和支撑面。 */
public final class ImprintedSurfaces {
    public static final ImprintedSurfaces EMPTY = new ImprintedSurfaces(List.of());
    public static final Codec<ImprintedSurfaces> CODEC = ImprintTile.CODEC.listOf()
        .xmap(ImprintedSurfaces::new, data -> data.tiles);
    public static final AttachmentSyncHandler<ImprintedSurfaces> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buf, ImprintedSurfaces data, boolean initialSync) {
            ByteBufCodecs.fromCodec(CODEC).encode(buf, data);
        }

        @Override
        public ImprintedSurfaces read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable ImprintedSurfaces old) {
            ImprintedSurfaces data = ByteBufCodecs.fromCodec(CODEC).decode(buf);
            if (holder instanceof LevelChunk chunk) {
                Set<Integer> changed = new HashSet<>(data.sectionYs);
                if (old != null) {
                    old.invalidateMesh(chunk.getLevel());
                    changed.addAll(old.sectionYs);
                }
                for (int sectionY : changed) {
                    int index = chunk.getSectionIndexFromSectionY(sectionY);
                    if (chunk.getSection(index).hasOnlyAir()) {
                        chunk.getLevel().getChunkSource().onSectionEmptinessChanged(chunk.getPos().x(), sectionY, chunk.getPos().z(),
                            !data.sectionYs.contains(sectionY));
                    }
                }
                data.invalidateMesh(chunk.getLevel());
            }
            return data;
        }
    };
    private final List<ImprintTile> tiles;
    private final Map<BlockPos, List<ImprintTile>> at;
    private final Map<BlockPos, VoxelShape> collision = new HashMap<>();
    private final Set<Integer> sectionYs;

    private ImprintedSurfaces(List<ImprintTile> tiles) {
        this.tiles = List.copyOf(tiles);
        this.at = this.tiles.stream().collect(Collectors.groupingBy(tile -> tile.pos, Collectors.toUnmodifiableList()));
        this.sectionYs = this.at.keySet().stream().map(pos -> SectionPos.blockToSectionCoord(pos.getY())).collect(Collectors.toSet());
        for (ImprintTile tile : tiles) {
            if (!tile.shape.isEmpty()) {
                this.collision.merge(tile.pos, tile.shape, Shapes::or);
            }
        }
    }

    private void invalidateMesh(Level level) {
        for (BlockPos pos : this.at.keySet()) {
            var state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_IMMEDIATE);
        }
    }

    public List<ImprintTile> section(int minimumY) {
        // 跨法向边界的后片只补充邻格的碰撞，外观由其正面片一次画全。
        return this.tiles.stream().filter(tile -> tile.depth <= 1 && tile.pos.getY() >= minimumY && tile.pos.getY() < minimumY + 16).toList();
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

    public static VoxelShape withCollision(VoxelShape base, BlockGetter level, BlockPos pos) {
        if (base == Shapes.block()) {
            return base;
        }
        ImprintedSurfaces data = get(level, pos);
        VoxelShape extra = data == null ? null : data.collision.get(pos);
        return extra == null ? base : Shapes.or(base, extra);
    }

    public static boolean supports(BlockGetter level, BlockPos pos, Direction face) {
        ImprintedSurfaces data = get(level, pos);
        VoxelShape shape = data == null ? null : data.collision.get(pos);
        return shape != null && Block.isFaceFull(shape, face);
    }

    public static boolean hitWallpaper(Level level, BlockHitResult hit) {
        var tile = tileAtHit(level, hit);
        return tile != null && tile.wallpaper;
    }

    boolean overlaps(BlockPos pos, Direction face, double depth, List<ImprintTile.Area> placed) {
        for (ImprintTile tile : this.tilesAt(pos)) {
            if (tile.face == face && Math.abs(tile.depth - depth) < ImprintTile.EPSILON) {
                for (var present : tile.areas()) {
                    if (placed.stream().anyMatch(area -> area.clip(present) != null)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static void place(Level level, List<ImprintTile> tiles) {
        Map<LevelChunk, List<ImprintTile>> additions = tiles.stream().collect(Collectors.groupingBy(tile -> level.getChunkAt(tile.pos)));
        additions.forEach((chunk, parts) -> {
            var data = chunk.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
            List<ImprintTile> next = new ArrayList<>(data == null ? List.of() : data.tiles);
            next.addAll(parts);
            save(chunk, next);
        });
        tiles.forEach(tile -> level.getBlockState(tile.pos).updateNeighbourShapes(level, tile.pos, Block.UPDATE_ALL));
    }

    public static void hostChanged(LevelChunk chunk, BlockPos pos, BlockState previous, BlockState current) {
        Level level = chunk.getLevel();
        ImprintedSurfaces data = chunk.getExistingDataOrNull(PlasticraftAttachments.IMPRINTED_SURFACES.get());
        if (data == null) {
            return;
        }
        if (level.isClientSide()) {
            int sectionY = SectionPos.blockToSectionCoord(pos.getY());
            if (current.isAir() && data.sectionYs.contains(sectionY) && chunk.getSection(chunk.getSectionIndex(pos.getY())).hasOnlyAir()) {
                level.getChunkSource().onSectionEmptinessChanged(chunk.getPos().x(), sectionY, chunk.getPos().z(), false);
            }
            return;
        }
        if (!data.at.containsKey(pos) || (previous.getBlock() == current.getBlock()
            && !Shapes.joinIsNotEmpty(previous.getCollisionShape(level, pos), current.getCollisionShape(level, pos), BooleanOp.NOT_SAME)
            && !Shapes.joinIsNotEmpty(previous.getShape(level, pos), current.getShape(level, pos), BooleanOp.NOT_SAME))) {
            return;
        }
        boolean anchor = data.at.get(pos).stream().anyMatch(tile -> tile.anchor.equals(pos));
        if (!anchor) {
            save(chunk, data.tiles.stream().filter(tile -> !tile.pos.equals(pos)).toList());
            return;
        }
        removeNear(level, pos, tile -> tile.anchor.equals(pos) || tile.pos.equals(pos), null);
    }

    public static @Nullable ImprintTile tileAtHit(Level level, BlockHitResult hit) {
        ImprintTile tile = tileAtHit(level, hit.getBlockPos(), hit);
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
                tile = tileAtHit(level, pos, hit);
                if (tile != null) {
                    return tile;
                }
            }
        }
        return null;
    }

    private static @Nullable ImprintTile tileAtHit(Level level, BlockPos pos, BlockHitResult hit) {
        ImprintedSurfaces data = get(level, pos);
        if (data == null) {
            return null;
        }
        Vec3 point = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        ImprintTile picked = null;
        // 方块交互包将相对命中位置编码为 float，比较时留出传输的舍入误差。
        double closest = 1e-10;
        for (ImprintTile tile : data.at.getOrDefault(pos, List.of())) {
            var surface = tile.selectionShape().closestPointTo(point);
            if (surface.isEmpty()) {
                continue;
            }
            double distance = surface.get().distanceToSqr(point);
            if (distance < closest || distance == closest && tile.face == hit.getDirection()) {
                picked = tile;
                closest = distance;
            }
        }
        return picked;
    }

    /** 精细模型可能使准星穿过覆盖开口的墙纸。斧头仍可命中视线中最靠近的贴面。 */
    public static HitResult pickForAxe(Level level, Vec3 from, Vec3 direction, double reach, HitResult original) {
        double distance = original.getType() == HitResult.Type.MISS ? reach : Math.min(reach, from.distanceTo(original.getLocation()));
        Vec3 end = from.add(direction.scale(distance + ImprintTile.EPSILON));
        return BlockGetter.traverseBlocks(from, end, level, (world, pos) -> {
            var data = get(world, pos);
            if (data == null) {
                return null;
            }
            BlockHitResult closest = null;
            double best = Double.POSITIVE_INFINITY;
            for (var tile : data.tilesAt(pos)) {
                var hit = tile.selectionShape().clip(from, end, tile.pos);
                if (hit != null) {
                    double d = hit.getLocation().distanceToSqr(from);
                    if (d < best) {
                        best = d;
                        closest = hit;
                    }
                }
            }
            return closest;
        }, world -> original);
    }

    public static boolean removeSheet(Level level, ImprintTile target, Player player) {
        return removeNear(level, target.anchor, tile -> tile.sheetId().equals(target.sheetId()), player);
    }

    private static boolean removeNear(Level level, BlockPos anchor, Predicate<ImprintTile> remove, @Nullable Player player) {
        Map<LevelChunk, List<ImprintTile>> updates = new HashMap<>();
        Set<BlockPos> changed = new HashSet<>();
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
                        changed.add(tile.pos);
                    }
                    List<ImprintTile> next = new ArrayList<>(surfaces.tiles);
                    next.removeAll(removed);
                    updates.put(affected, next);
                }
            }
        }
        // 邻居可能依赖多个格子的墙纸支撑，先更新整张纸，再通知红石粉等方块。
        updates.forEach(ImprintedSurfaces::save);
        changed.forEach(pos -> level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_ALL));
        return !updates.isEmpty();
    }

    private static void save(LevelChunk chunk, List<ImprintTile> tiles) {
        chunk.setData(PlasticraftAttachments.IMPRINTED_SURFACES, tiles.isEmpty() ? EMPTY : new ImprintedSurfaces(tiles));
        chunk.markUnsaved();
    }
}
