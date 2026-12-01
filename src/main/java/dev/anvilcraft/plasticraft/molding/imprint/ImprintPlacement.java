package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 预览与实际放置按真实命中点居中，将着色区域按宿主格和可见碰撞面连续裁切。 */
public final class ImprintPlacement {
    private static final Area CELL = new Area(0, 0, ImprintTile.SIZE, ImprintTile.SIZE, -1);
    // 精细模型可能为避免共面闪烁而偏离碰撞面少量距离，例如横向简易溜槽的管壁。
    private static final double MODEL_FACE_TOLERANCE = 1d / 256;

    private ImprintPlacement() {
    }

    public static List<ImprintTile> plan(UseOnContext context) {
        Layout layout = layout(context);
        if (layout == null) {
            return List.of();
        }
        var stack = context.getItemInHand();
        UUID sheetId = context.getLevel().isClientSide() ? Util.NIL_UUID : UUID.randomUUID();
        var material = PlasticMaterial.fromKey(PlasticItemData.getMaterial(stack)).orElse(PlasticMaterial.UNIVERSAL);
        var dye = PlasticMeltColor.get(stack);
        List<ImprintTile> tiles = new ArrayList<>();
        for (var entry : layout.pieces.entrySet()) {
            BlockPos pos = entry.getKey();
            tiles.add(new ImprintTile(pos, context.getClickedPos(), sheetId, layout.frame.face, layout.frame.depth,
                layout.wallpaper, material, dye, entry.getValue()));
            if (layout.wallpaper && !entry.getValue().isEmpty() && layout.frame.depth < ImprintTile.THICKNESS) {
                tiles.add(new ImprintTile(pos.relative(layout.frame.face.getOpposite()), context.getClickedPos(), sheetId,
                    layout.frame.face, layout.frame.depth + 1, true, material, dye, entry.getValue()));
            }
        }
        return tiles;
    }

    public static boolean canPlace(UseOnContext context) {
        return layout(context) != null;
    }

    private static @Nullable Layout layout(UseOnContext context) {
        var stack = context.getItemInHand();
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (!(stack.getItem() instanceof ImprintedSheetItem item) || pattern == null) {
            return null;
        }
        Level level = context.getLevel();
        BlockPos anchor = context.getClickedPos();
        if (!canUseAt(context, anchor)) {
            return null;
        }
        if (level.getBlockState(anchor).isAir()) {
            var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), anchor, context.isInside());
            var support = ImprintedSurfaces.tileAtHit(level, hit);
            if (support == null || !support.wallpaper) {
                return null;
            }
        }
        Frame frame = frame(context, pattern);
        Direction right = ImprintTile.right(frame.face);
        Direction down = ImprintTile.down(frame.face);
        List<Area> image = ImprintTile.rectangles(pattern);
        double contact = contactDepth(context, frame, item.wallpaper());
        Map<BlockPos, List<Area>> pieces = new LinkedHashMap<>();
        Map<BlockPos, HostShapes> hosts = new HashMap<>();
        int endX = (int) Math.ceil((frame.x + pattern.width()) / ImprintTile.SIZE);
        int endY = (int) Math.ceil((frame.y + pattern.height()) / ImprintTile.SIZE);
        for (int row = (int) Math.floor(frame.y / ImprintTile.SIZE); row < endY; row++) {
            for (int column = (int) Math.floor(frame.x / ImprintTile.SIZE); column < endX; column++) {
                var footprint = new ArrayList<Area>();
                double dx = frame.x - column * ImprintTile.SIZE;
                double dy = frame.y - row * ImprintTile.SIZE;
                for (Area area : image) {
                    Area part = area.move(dx, dy).clip(CELL);
                    if (part != null) {
                        footprint.add(part);
                    }
                }
                if (footprint.isEmpty()) {
                    continue;
                }
                BlockPos pos = frame.pos.relative(right, column).relative(down, row);
                if (!canUseAt(context, pos) || (item.wallpaper() && frame.depth < ImprintTile.THICKNESS
                    && !canUseAt(context, pos.relative(frame.face.getOpposite())))) {
                    return null;
                }
                Surface surface = Surface.read(level, pos, frame.face, contact, item.wallpaper(), hosts);
                List<Area> placed;
                if (item.wallpaper()) {
                    if (footprint.stream().anyMatch(area -> surface.blocked.stream().anyMatch(box -> area.clip(box) != null))) {
                        return null;
                    }
                    placed = footprint;
                } else {
                    placed = surface.stickerAreas(footprint);
                }
                if (placed.isEmpty()) {
                    continue;
                }
                ImprintedSurfaces existing = ImprintedSurfaces.get(level, pos);
                if (existing != null && existing.overlaps(pos, frame.face, frame.depth, placed)) {
                    return null;
                }
                pieces.put(pos, placed);
            }
        }
        if (pieces.isEmpty()) {
            return null;
        }
        // 图案中心可以透明。空锚片使宿主被拆除时仍能找到跨格部分。
        pieces.putIfAbsent(anchor, List.of());
        return new Layout(frame, item.wallpaper(), pieces);
    }

    private record Layout(Frame frame, boolean wallpaper, Map<BlockPos, List<Area>> pieces) {
    }

    private static boolean canUseAt(UseOnContext context, BlockPos pos) {
        Level level = context.getLevel();
        var player = context.getPlayer();
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos)
            && (player == null || (level.mayInteract(player, pos)
            && player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())));
    }

    public static Frame frame(UseOnContext context, ImprintPattern pattern) {
        Direction face = context.getClickedFace();
        BlockPos pos = context.getClickedPos();
        Vec3 local = context.getClickLocation().subtract(Vec3.atLowerCornerOf(pos));
        double rawDepth = along(face, local);
        int normalOffset = (int) Math.ceil(rawDepth) - 1;
        return new Frame(pos.relative(face, normalOffset), face,
            along(ImprintTile.right(face), local) * ImprintTile.SIZE - pattern.width() / 2d,
            along(ImprintTile.down(face), local) * ImprintTile.SIZE - pattern.height() / 2d,
            rawDepth - normalOffset);
    }

    public record Frame(BlockPos pos, Direction face, double x, double y, double depth) {
    }

    static double along(Direction dir, Vec3 point) {
        double value = point.get(dir.getAxis());
        return dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? value : 1 - value;
    }

    private static double contactDepth(UseOnContext context, Frame frame, boolean wallpaper) {
        BlockPos anchor = context.getClickedPos();
        Vec3 hit = context.getClickLocation().subtract(Vec3.atLowerCornerOf(anchor));
        Direction right = ImprintTile.right(frame.face);
        Direction down = ImprintTile.down(frame.face);
        double depth = along(frame.face, hit);
        double nearest = MODEL_FACE_TOLERANCE;
        double result = frame.depth;
        var state = context.getLevel().getBlockState(anchor);
        var shape = wallpaper ? state.getCollisionShape(context.getLevel(), anchor) : state.getShape(context.getLevel(), anchor);
        for (AABB box : shape.toAabbs()) {
            double delta = outer(box, frame.face) - depth;
            if (Math.abs(delta) < nearest && inside(box, right, along(right, hit)) && inside(box, down, along(down, hit))) {
                result = frame.depth + delta;
                nearest = Math.abs(delta);
            }
        }
        return result;
    }

    private static boolean inside(AABB box, Direction dir, double at) {
        return at >= 1 - outer(box, dir.getOpposite()) - MODEL_FACE_TOLERANCE && at <= outer(box, dir) + MODEL_FACE_TOLERANCE;
    }

    private static double outer(AABB box, Direction dir) {
        return dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(dir.getAxis()) : 1 - box.min(dir.getAxis());
    }

    private record Surface(List<Area> contact, List<Area> blocked) {
        private static Surface read(Level level, BlockPos pos, Direction face, double depth, boolean wallpaper,
                                    Map<BlockPos, HostShapes> hosts) {
            Surface surface = new Surface(new ArrayList<>(), new ArrayList<>());
            // 栅栏等碰撞箱可以从切向邻格伸进纸面；同一次规划只读取每个宿主形状一次。
            for (int n = -1; n <= 1; n++) {
                for (int v = -1; v <= 1; v++) {
                    for (int u = -1; u <= 1; u++) {
                        BlockPos owner = pos.relative(face, n).relative(ImprintTile.right(face), u).relative(ImprintTile.down(face), v);
                        var host = hosts.computeIfAbsent(owner, key -> HostShapes.read(level, key, wallpaper));
                        if (!wallpaper) {
                            surface.collect(host.outline, face, n, u, v, depth, true);
                        }
                        if (wallpaper || host.collision != host.outline) {
                            surface.collect(host.collision, face, n, u, v, depth, false);
                        }
                    }
                }
            }
            return surface;
        }

        private void collect(List<AABB> boxes, Direction face, int offset, int u, int v, double depth, boolean stickToFace) {
            Direction right = ImprintTile.right(face);
            Direction down = ImprintTile.down(face);
            for (AABB box : boxes) {
                double front = offset + outer(box, face);
                double back = offset + 1 - outer(box, face.getOpposite());
                boolean flush = stickToFace && Math.abs(front - depth) <= ImprintTile.EPSILON;
                boolean obstructs = front > depth + ImprintTile.EPSILON && back < depth + ImprintTile.THICKNESS - ImprintTile.EPSILON;
                if (flush || obstructs) {
                    var extent = new Area((u + 1 - outer(box, right.getOpposite())) * ImprintTile.SIZE,
                        (v + 1 - outer(box, down.getOpposite())) * ImprintTile.SIZE, (u + outer(box, right)) * ImprintTile.SIZE,
                        (v + outer(box, down)) * ImprintTile.SIZE, -1);
                    var projection = extent.clip(CELL);
                    if (projection == null) {
                        continue;
                    }
                    if (flush) {
                        // 多个宿主的越界面可能重叠，半透明像素只能保留一层。
                        contact.addAll(subtract(List.of(projection), contact));
                    } else {
                        blocked.add(projection);
                    }
                }
            }
        }

        private List<Area> stickerAreas(List<Area> footprint) {
            List<Area> placed = new ArrayList<>();
            for (Area paint : footprint) {
                for (Area face : contact) {
                    Area part = paint.clip(face);
                    if (part != null) {
                        placed.add(part);
                    }
                }
            }
            return subtract(placed, blocked);
        }

        private static List<Area> subtract(List<Area> placed, List<Area> obstacles) {
            for (Area obstacle : obstacles) {
                List<Area> visible = new ArrayList<>();
                for (Area part : placed) {
                    part.subtract(obstacle, visible);
                }
                if (visible.isEmpty()) {
                    return List.of();
                }
                placed = visible;
            }
            return placed;
        }
    }

    private record HostShapes(List<AABB> collision, List<AABB> outline) {
        private static HostShapes read(Level level, BlockPos pos, boolean wallpaper) {
            if (!level.hasChunkAt(pos)) {
                return new HostShapes(List.of(), List.of());
            }
            var state = level.getBlockState(pos);
            VoxelShape solid = state.getCollisionShape(level, pos);
            var boxes = solid.toAabbs();
            VoxelShape outline = wallpaper ? solid : state.getShape(level, pos);
            return new HostShapes(boxes, outline == solid ? boxes : outline.toAabbs());
        }
    }
}
