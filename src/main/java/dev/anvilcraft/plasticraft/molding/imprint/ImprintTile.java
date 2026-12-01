package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** 每个宿主格只保存裁到格内的着色矩形，跨格像素在两侧保留原图连续坐标。 */
public final class ImprintTile {
    public static final int SIZE = 16;
    public static final double THICKNESS = 1d / 64;
    static final double EPSILON = 1.0E-6;
    private static final Codec<PlasticMaterial> MATERIAL = Codec.STRING.comapFlatMap(key -> PlasticMaterial.fromKey(key)
        .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown plastic material " + key)), PlasticMaterial::key);
    static final Codec<ImprintTile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BlockPos.CODEC.fieldOf("pos").forGetter(tile -> tile.pos),
        BlockPos.CODEC.fieldOf("anchor").forGetter(tile -> tile.anchor),
        UUIDUtil.CODEC.fieldOf("sheet").forGetter(tile -> tile.sheetId),
        Direction.CODEC.fieldOf("face").forGetter(tile -> tile.face),
        Codec.doubleRange(Math.nextUp(0d), 1 + THICKNESS).fieldOf("depth").forGetter(tile -> tile.depth),
        Codec.BOOL.fieldOf("wallpaper").forGetter(tile -> tile.wallpaper),
        MATERIAL.fieldOf("material").forGetter(tile -> tile.material),
        DyeColor.CODEC.fieldOf("color").forGetter(tile -> tile.color),
        ImprintAreaCodec.CODEC.fieldOf("areas").forGetter(tile -> tile.areas)
    ).apply(instance, ImprintTile::new));

    final BlockPos pos;
    final BlockPos anchor;
    final UUID sheetId;
    final Direction face;
    final double depth;
    final boolean wallpaper;
    final VoxelShape shape;
    private final PlasticMaterial material;
    private final DyeColor color;
    private final List<Area> areas;
    private final VoxelShape selection;

    ImprintTile(BlockPos pos, BlockPos anchor, UUID sheetId, Direction face, double depth, boolean wallpaper,
                PlasticMaterial material, DyeColor color, List<Area> areas) {
        this.pos = pos.immutable();
        this.anchor = anchor.immutable();
        this.sheetId = sheetId;
        this.face = face;
        this.depth = depth;
        this.wallpaper = wallpaper;
        this.material = material;
        this.color = color;
        this.areas = List.copyOf(areas);
        VoxelShape volume = Shapes.empty();
        double back = Math.max(0, backDepth());
        for (Area area : areas) {
            Vec3 a = point(area.x, area.y, back);
            Vec3 b = point(area.endX, area.endY, Math.min(1, depth));
            volume = Shapes.joinUnoptimized(volume, Shapes.box(
                Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z),
                Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)
            ), BooleanOp.OR);
        }
        this.selection = volume.optimize();
        this.shape = wallpaper ? this.selection : Shapes.empty();
    }

    public BlockPos pos() {
        return this.pos;
    }

    public UUID sheetId() {
        return this.sheetId;
    }

    public Direction face() {
        return this.face;
    }

    public double depth() {
        return this.depth;
    }

    public double backDepth() {
        return depth - (wallpaper ? THICKNESS : 1d / 1024);
    }

    public boolean wallpaper() {
        return this.wallpaper;
    }

    public PlasticMaterial material() {
        return this.material;
    }

    public DyeColor color() {
        return this.color;
    }

    public List<Area> areas() {
        return this.areas;
    }

    public VoxelShape selectionShape() {
        return this.selection;
    }

    public boolean contains(double u, double v) {
        return this.areas.stream().anyMatch(area -> u >= area.x - EPSILON && u <= area.endX + EPSILON
            && v >= area.y - EPSILON && v <= area.endY + EPSILON);
    }

    public Vec3 point(double u, double v, double normal) {
        return point(this.face, u, v, normal);
    }

    public static Vec3 point(Direction face, double u, double v, double normal) {
        double x = u / SIZE;
        double y = v / SIZE;
        return switch (face) {
            case SOUTH -> new Vec3(x, 1 - y, normal);
            case NORTH -> new Vec3(1 - x, 1 - y, 1 - normal);
            case WEST -> new Vec3(1 - normal, 1 - y, x);
            case EAST -> new Vec3(normal, 1 - y, 1 - x);
            case UP -> new Vec3(x, normal, y);
            case DOWN -> new Vec3(x, 1 - normal, 1 - y);
        };
    }

    public static Direction right(Direction face) {
        return switch (face) {
            case NORTH -> Direction.WEST;
            case EAST -> Direction.NORTH;
            case WEST -> Direction.SOUTH;
            default -> Direction.EAST;
        };
    }

    public static Direction down(Direction face) {
        return switch (face) {
            case UP -> Direction.SOUTH;
            case DOWN -> Direction.NORTH;
            default -> Direction.DOWN;
        };
    }

    static List<Area> rectangles(ImprintPattern pattern) {
        List<Area> result = new ArrayList<>();
        int[] pixels = pattern.pixels();
        int width = pattern.width();
        for (int y = 0; y < pattern.height(); y++) {
            for (int x = 0; x < width; x++) {
                int color = pixels[y * width + x];
                if (color == 0) {
                    continue;
                }
                int endX = x + 1;
                while (endX < width && pixels[y * width + endX] == color) {
                    endX++;
                }
                int endY = y;
                while (endY < pattern.height()) {
                    int u = x;
                    while (u < endX && pixels[endY * width + u] == color) {
                        u++;
                    }
                    if (u != endX) {
                        break;
                    }
                    Arrays.fill(pixels, endY * width + x, endY * width + endX, 0);
                    endY++;
                }
                result.add(new Area(x, y, endX, endY, color));
            }
        }
        return result;
    }

    public record Area(double x, double y, double endX, double endY, int color) {
        Area move(double dx, double dy) {
            return new Area(x + dx, y + dy, endX + dx, endY + dy, color);
        }

        @Nullable Area clip(Area bounds) {
            double startX = Math.max(x, bounds.x);
            double startY = Math.max(y, bounds.y);
            double maxX = Math.min(endX, bounds.endX);
            double maxY = Math.min(endY, bounds.endY);
            return maxX - startX > EPSILON && maxY - startY > EPSILON ? new Area(startX, startY, maxX, maxY, color) : null;
        }

        void subtract(Area blocked, List<Area> output) {
            Area cut = clip(blocked);
            if (cut == null) {
                output.add(this);
                return;
            }
            if (cut.y - y > EPSILON) {
                output.add(new Area(x, y, endX, cut.y, color));
            }
            if (endY - cut.endY > EPSILON) {
                output.add(new Area(x, cut.endY, endX, endY, color));
            }
            if (cut.x - x > EPSILON) {
                output.add(new Area(x, cut.y, cut.x, cut.endY, color));
            }
            if (endX - cut.endX > EPSILON) {
                output.add(new Area(cut.endX, cut.y, endX, cut.endY, color));
            }
        }
    }
}
