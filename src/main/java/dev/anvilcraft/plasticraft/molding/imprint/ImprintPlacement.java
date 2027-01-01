package dev.anvilcraft.plasticraft.molding.imprint;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 预览与实际放置按真实命中点居中，将着色区域按宿主格和可见碰撞面连续裁切。 */
public final class ImprintPlacement {
    private static final Cache<ImprintPattern, ImprintPattern> CLOCKWISE = CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<Print, List<Area>> ROTATED = CacheBuilder.newBuilder().maximumSize(8).build();
    private static final Cache<Print, List<Area>> MASKS = CacheBuilder.newBuilder().maximumSize(16).build();
    private static final Cache<Footprint, Map<BlockPos, List<Area>>> FOOTPRINTS = CacheBuilder.newBuilder().maximumSize(8).build();
    private static final Area CELL = new Area(0, 0, ImprintTile.SIZE, ImprintTile.SIZE, -1);
    // 精细模型可能为避免共面闪烁而偏离碰撞面少量距离，例如横向简易溜槽的管壁。
    private static final double MODEL_FACE_TOLERANCE = 1d / 256;

    private ImprintPlacement() {
    }

    public static List<ImprintTile> plan(UseOnContext context) {
        var stack = context.getItemInHand();
        var print = print(context.getPlayer(), stack);
        if (print == null) {
            return List.of();
        }
        Frame frame = frame(context, print.pattern);
        var layout = layout(context, frame, print, false);
        if (layout == null) {
            return List.of();
        }
        // 图案中心可以透明。空锚片使宿主被拆除时仍能找到跨格部分。
        layout.pieces.putIfAbsent(context.getClickedPos(), List.of());
        UUID sheetId = context.getLevel().isClientSide() ? Util.NIL_UUID : UUID.randomUUID();
        var material = PlasticMaterial.fromKey(PlasticItemData.getMaterial(stack)).orElse(PlasticMaterial.UNIVERSAL);
        var dye = PlasticMeltColor.get(stack);
        List<ImprintTile> tiles = new ArrayList<>();
        for (var entry : layout.pieces.entrySet()) {
            BlockPos pos = entry.getKey();
            tiles.add(new ImprintTile(pos, context.getClickedPos(), sheetId, frame.face, frame.depth,
                layout.wallpaper, material, dye, entry.getValue()));
            if (layout.wallpaper && !entry.getValue().isEmpty() && frame.depth < ImprintTile.THICKNESS) {
                tiles.add(new ImprintTile(pos.relative(frame.face.getOpposite()), context.getClickedPos(), sheetId,
                    frame.face, frame.depth + 1, true, material, dye, entry.getValue()));
            }
        }
        return tiles;
    }

    /** 在吸附、裁切和叠贴前共用同一张旋转图，避免改变原物品的堆叠条件。 */
    public static @Nullable Print print(@Nullable Player player, ItemStack stack) {
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (pattern == null) {
            return null;
        }
        return new Print(pattern, player == null ? 0 : player.getData(PlasticraftAttachments.IMPRINT_ROTATION));
    }

    /** 直角旋转沿用像素网格，剩余角度绕原图中心旋转墨迹，避免重新采样丢失细线和透明孔。 */
    public record Print(ImprintPattern pattern, int angle) {
        public Print {
            angle = Math.floorMod(angle, 360);
            while (angle >= 90) {
                pattern = CLOCKWISE.asMap().computeIfAbsent(pattern, ImprintPattern::clockwise);
                angle -= 90;
            }
        }

        public List<Area> ink() {
            return this.angle == 0 ? ImprintTile.rectangles(this.pattern)
                : ROTATED.asMap().computeIfAbsent(this, print -> print.rotate(ImprintTile.rectangles(print.pattern)));
        }

        List<Area> mask() {
            return this.angle == 0 ? ImprintTile.coverage(this.pattern)
                : MASKS.asMap().computeIfAbsent(this, print -> print.rotate(ImprintTile.coverage(print.pattern)));
        }

        List<Area> rotate(List<Area> areas) {
            double radians = Math.toRadians(this.angle);
            double cos = Math.cos(radians);
            double sin = Math.sin(radians);
            double cx = this.pattern.width() / 2d;
            double cy = this.pattern.height() / 2d;
            var result = new ArrayList<Area>(areas.size());
            for (var area : areas) {
                double x = area.x() - cx;
                double y = area.y() - cy;
                double u = area.endX() - cx;
                double v = area.endY() - cy;
                result.add(Area.polygon(List.of(
                    new Point(cx + x * cos - y * sin, cy + x * sin + y * cos),
                    new Point(cx + u * cos - y * sin, cy + u * sin + y * cos),
                    new Point(cx + u * cos - v * sin, cy + u * sin + v * cos),
                    new Point(cx + x * cos - v * sin, cy + x * sin + v * cos)), area.color()));
            }
            return List.copyOf(result);
        }
    }

    static List<Area> supportedAreas(Level level, ImprintTile tile) {
        Frame frame = new Frame(tile.pos, tile.face, 0, 0, tile.depth);
        return Surface.read(level, tile.pos, frame, tile.depth, false, new HashMap<>()).stickerAreas(tile.coverageAreas());
    }

    static List<Area> wallpaperSupport(ImprintTile sticker, ImprintTile wallpaper) {
        BlockPos offset = wallpaper.pos.subtract(sticker.pos);
        Direction face = sticker.face;
        if (offset.equals(BlockPos.ZERO) && wallpaper.matchesPlane(face, sticker.depth)) {
            return wallpaper.coverageAreas();
        }
        var surface = new Surface(new ArrayList<>(), new ArrayList<>());
        surface.collect(wallpaper.selectionShape().toAabbs(), face,
            offsetAlong(offset, face), offsetAlong(offset, ImprintTile.right(face)), offsetAlong(offset, ImprintTile.down(face)),
            sticker.depth, true);
        return ImprintTile.coverageOf(surface.contact);
    }

    static boolean crossesWallpaper(ImprintTile wallpaper, Direction face, double depth, List<Area> placed) {
        var surface = new Surface(new ArrayList<>(), new ArrayList<>());
        surface.collect(wallpaper.selectionShape().toAabbs(), face, 0, 0, 0, depth - ImprintTile.THICKNESS, false);
        return Area.anyOverlap(placed, surface.blocked);
    }

    private static int offsetAlong(BlockPos offset, Direction direction) {
        return offset.get(direction.getAxis()) * direction.getAxisDirection().getStep();
    }

    /** 完整预览直接使用原图，仅在宿主遮挡或缺格时提交分格墨迹。 */
    public record Preview(boolean valid, Map<BlockPos, List<Area>> pieces) {
        public static final Preview INVALID = new Preview(false, Map.of());
        public static final Preview COMPLETE = new Preview(true, Map.of());
    }

    public static Preview preview(UseOnContext context, Frame frame, Print print) {
        var layout = layout(context, frame, print, true);
        if (layout == null) {
            return Preview.INVALID;
        }
        return layout.pieces.isEmpty() ? Preview.COMPLETE : new Preview(true, layout.pieces);
    }

    private static @Nullable Layout layout(UseOnContext context, Frame frame, Print print, boolean preview) {
        if (!(context.getItemInHand().getItem() instanceof ImprintedSheetItem item)) {
            return null;
        }
        Level level = context.getLevel();
        BlockPos anchor = context.getClickedPos();
        if (!canUseAt(context, anchor) || level.getBlockEntity(anchor) instanceof BondedEntityBlockEntity bonded && bonded.isPlastic()) {
            return null;
        }
        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), anchor, context.isInside());
        boolean onWallpaper = ImprintedSurfaces.hitWallpaper(level, hit);
        if (onWallpaper ? item.wallpaper() : level.getBlockState(anchor).isAir()) {
            return null;
        }
        double contact = contactDepth(context, frame, item.wallpaper());
        Map<BlockPos, List<Area>> pieces = new LinkedHashMap<>();
        Map<BlockPos, HostShapes> hosts = new HashMap<>();
        boolean outline = preview && ImprintTile.coverage(print.pattern).size() < ImprintTile.rectangles(print.pattern).size();
        var footprints = outline ? split(frame, print.mask()) : split(frame, print);
        boolean complete = true;
        for (var entry : footprints.entrySet()) {
            BlockPos pos = entry.getKey();
            var footprint = entry.getValue();
            if (!canUseAt(context, pos) || (item.wallpaper() && frame.depth < ImprintTile.THICKNESS
                && !canUseAt(context, pos.relative(frame.face.getOpposite())))) {
                return null;
            }
            Surface surface = Surface.read(level, pos, frame, contact, item.wallpaper(), hosts);
            List<Area> placed;
            if (item.wallpaper()) {
                if (Area.anyOverlap(footprint, surface.blocked)) {
                    return null;
                }
                placed = footprint;
            } else {
                placed = surface.stickerAreas(footprint);
            }
            complete &= placed == footprint;
            if (placed.isEmpty()) {
                continue;
            }
            if (item.wallpaper()) {
                if (overlaps(level, pos, frame.face, frame.depth, placed)) {
                    return null;
                }
                if (frame.depth < ImprintTile.THICKNESS
                    && overlaps(level, pos.relative(frame.face.getOpposite()), frame.face, frame.depth + 1, placed)) {
                    return null;
                }
            }
            pieces.put(pos, placed);
        }
        if (pieces.isEmpty()) {
            return null;
        }
        if (preview && complete) {
            return new Layout(item.wallpaper(), Map.of());
        }
        if (outline) {
            var ink = split(frame, print);
            pieces.replaceAll((pos, mask) -> mask == footprints.get(pos) ? ink.getOrDefault(pos, List.of())
                : Area.intersect(ink.getOrDefault(pos, List.of()), mask));
        }
        return new Layout(item.wallpaper(), pieces);
    }

    private static boolean overlaps(Level level, BlockPos pos, Direction face, double depth, List<Area> placed) {
        ImprintedSurfaces existing = ImprintedSurfaces.get(level, pos);
        return existing != null && existing.overlaps(pos, face, depth, placed);
    }

    private record Footprint(Frame frame, Print print) {
    }

    static Map<BlockPos, List<Area>> split(Frame frame, Print print) {
        if (print.angle == 0) {
            return split(frame, print.ink());
        }
        // 固定预览时复用格界裁片。支撑面、遮挡和权限依然在每次放置时查询。
        return FOOTPRINTS.asMap().computeIfAbsent(new Footprint(frame, print), key -> {
            var pieces = new LinkedHashMap<BlockPos, ImprintGrid.Builder>();
            var raw = ImprintTile.rectangles(print.pattern);
            split(frame, print.ink(), (pos, x, y, index, part) ->
                pieces.computeIfAbsent(pos, ignored -> new ImprintGrid.Builder(print, x, y)).add(raw.get(index), part));
            var result = new LinkedHashMap<BlockPos, List<Area>>();
            pieces.forEach((pos, builder) -> result.put(pos, builder.build(pieces.size())));
            return Collections.unmodifiableMap(result);
        });
    }

    static Map<BlockPos, List<Area>> split(Frame frame, List<Area> image) {
        Map<BlockPos, List<Area>> pieces = new LinkedHashMap<>();
        split(frame, image, (pos, x, y, index, part) -> pieces.computeIfAbsent(pos, key -> new ArrayList<>()).add(part));
        return pieces;
    }

    /** 裁切时保留原图索引，未被宿主遮挡的斜贴纸可以按原像素同步。 */
    @FunctionalInterface
    private interface Piece {
        void add(BlockPos pos, double x, double y, int index, Area part);
    }

    private static void split(Frame frame, List<Area> image, Piece output) {
        Direction right = ImprintTile.right(frame.face);
        Direction down = ImprintTile.down(frame.face);
        for (int index = 0; index < image.size(); index++) {
            Area area = image.get(index);
            int minX = (int) Math.floor((frame.x + area.x()) / ImprintTile.SIZE);
            int minY = (int) Math.floor((frame.y + area.y()) / ImprintTile.SIZE);
            int endX = (int) Math.ceil((frame.x + area.endX()) / ImprintTile.SIZE);
            int endY = (int) Math.ceil((frame.y + area.endY()) / ImprintTile.SIZE);
            for (int row = minY; row < endY; row++) {
                for (int column = minX; column < endX; column++) {
                    double x = frame.x - column * ImprintTile.SIZE;
                    double y = frame.y - row * ImprintTile.SIZE;
                    var part = area.move(x, y).clip(CELL);
                    if (part != null) {
                        output.add(frame.pos.relative(right, column).relative(down, row), x, y, index, part);
                    }
                }
            }
        }
    }

    private record Layout(boolean wallpaper, Map<BlockPos, List<Area>> pieces) {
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
        private static Surface read(Level level, BlockPos pos, Frame frame, double depth, boolean wallpaper,
                                    Map<BlockPos, HostShapes> hosts) {
            Surface surface = new Surface(new ArrayList<>(), new ArrayList<>());
            Direction face = frame.face;
            // 栅栏等碰撞箱可以从切向邻格伸进纸面；同一次规划只读取每个宿主形状一次。
            for (int n = -1; n <= 1; n++) {
                for (int v = -1; v <= 1; v++) {
                    for (int u = -1; u <= 1; u++) {
                        BlockPos owner = pos.relative(face, n).relative(ImprintTile.right(face), u).relative(ImprintTile.down(face), v);
                        var host = hosts.computeIfAbsent(owner, key -> HostShapes.read(level, key, wallpaper));
                        if (!wallpaper) {
                            surface.collect(host.outline, face, n, u, v, depth, host.supportsSticker);
                        }
                        if (wallpaper || host.collision != host.outline) {
                            surface.collect(host.collision, face, n, u, v, depth, false);
                        }
                    }
                }
            }
            var existing = wallpaper ? null : ImprintedSurfaces.get(level, pos);
            if (existing != null) {
                surface.collectWallpaper(existing.tilesAt(pos), face, frame.depth);
            }
            return surface;
        }

        private void collectWallpaper(List<ImprintTile> tiles, Direction face, double depth) {
            var paper = new ArrayList<Area>();
            for (var tile : tiles) {
                if (tile.wallpaper && tile.matchesPlane(face, depth)) {
                    paper.addAll(tile.coverageAreas());
                }
            }
            if (!paper.isEmpty()) {
                // 同一处可能同时有墙纸和方块支撑，半透明墨迹只能裁出一份。
                var blocks = ImprintTile.coverageOf(this.contact);
                this.contact.clear();
                this.contact.addAll(blocks);
                this.contact.addAll(Area.subtract(paper, blocks));
            }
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
                        contact.add(projection);
                    } else {
                        blocked.add(projection);
                    }
                }
            }
        }

        private List<Area> stickerAreas(List<Area> footprint) {
            var mask = ImprintTile.coverageOf(this.contact);
            var placed = mask.size() == 1 && CELL.equals(mask.getFirst()) ? footprint : Area.intersect(footprint, mask);
            var visible = Area.subtract(placed, ImprintTile.coverageOf(this.blocked));
            return footprint instanceof ImprintGrid && visible.equals(footprint) ? footprint : visible;
        }
    }

    private record HostShapes(List<AABB> collision, List<AABB> outline, boolean supportsSticker) {
        private static HostShapes read(Level level, BlockPos pos, boolean wallpaper) {
            if (!level.hasChunkAt(pos)) {
                return new HostShapes(List.of(), List.of(), false);
            }
            var state = level.getBlockState(pos);
            VoxelShape solid = state.getCollisionShape(level, pos);
            var boxes = solid.toAabbs();
            VoxelShape outline = wallpaper ? solid : state.getShape(level, pos);
            boolean bondedPlastic = !wallpaper && state.hasBlockEntity()
                && level.getBlockEntity(pos) instanceof BondedEntityBlockEntity bonded && bonded.isPlastic();
            return new HostShapes(boxes, outline == solid ? boxes : outline.toAabbs(), !bondedPlastic);
        }
    }
}
