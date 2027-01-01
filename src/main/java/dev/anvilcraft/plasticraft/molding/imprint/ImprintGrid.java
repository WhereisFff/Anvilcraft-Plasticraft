package dev.anvilcraft.plasticraft.molding.imprint;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.serialization.DataResult;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement.Print;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.RandomAccess;

/** 只被格界裁切的斜贴纸按原图矩形同步，每格共用一份角度和偏移。 */
public final class ImprintGrid extends AbstractList<Area> implements RandomAccess {
    private static final Cache<ByteBuffer, ImprintGrid> DECODED = CacheBuilder.newBuilder().maximumSize(128).weakValues().build();
    private static final Cache<List<ByteBuffer>, List<Area>> JOINED = CacheBuilder.newBuilder().maximumSize(8).build();
    static final int FORMAT = -1;
    private static final int HEADER = Integer.BYTES + 4 + 2 * Double.BYTES;
    private static final int STRIDE = 8;
    static final StreamCodec<ByteBuf, List<Area>> STREAM_CODEC = ByteBufCodecs.byteArray(HEADER + ImprintPattern.SIZE * ImprintPattern.SIZE
        * STRIDE).map(bytes -> decode(ByteBuffer.wrap(bytes)).getOrThrow(), areas -> {
            var data = ((ImprintGrid) areas).encoded();
            var bytes = new byte[data.remaining()];
            data.get(bytes);
            return bytes;
        });
    private static final Area CELL = new Area(0, 0, ImprintTile.SIZE, ImprintTile.SIZE, -1);
    private final ByteBuffer encoded;
    private final List<Area> parts;
    private final Print print;
    private final double x;
    private final double y;
    private final boolean pixels;
    private final int cells;
    private volatile @Nullable List<Area> mask;
    private volatile @Nullable Selection selection;

    private record Selection(Direction face, double depth, boolean wallpaper, VoxelShape shape) {
    }

    private ImprintGrid(ByteBuffer encoded, List<Area> parts, Print print, double x, double y, boolean pixels) {
        this.encoded = encoded.asReadOnlyBuffer();
        this.cells = encoded.get(encoded.position() + Integer.BYTES);
        this.parts = List.copyOf(parts);
        this.print = print;
        this.x = x;
        this.y = y;
        this.pixels = pixels;
    }

    @Override
    public Area get(int index) {
        return this.parts.get(index);
    }

    @Override
    public int size() {
        return this.parts.size();
    }

    public boolean unitPixels() {
        return this.pixels;
    }

    public int cells() {
        return this.cells;
    }

    VoxelShape selection(ImprintTile tile) {
        var known = this.selection;
        if (known != null && known.face == tile.face && known.depth == tile.depth && known.wallpaper == tile.wallpaper) {
            return known.shape;
        }
        var shape = tile.voxelMask();
        this.selection = new Selection(tile.face, tile.depth, tile.wallpaper, shape);
        return shape;
    }

    /** 同一区段内的完整图案可还原到首格的局部坐标，跨格像素只提交一次。 */
    public List<Area> joined(List<ImprintTile> tiles) {
        var cells = tiles.stream().map(tile -> ((ImprintGrid) tile.areas()).encoded).toList();
        return JOINED.asMap().computeIfAbsent(cells, ignored -> this.merge(tiles));
    }

    private List<Area> merge(List<ImprintTile> tiles) {
        int[] pixels = this.print.pattern().pixels();
        for (int i = 1; i < tiles.size(); i++) {
            var grid = (ImprintGrid) tiles.get(i).areas();
            if (grid.print.pattern() == this.print.pattern()) {
                continue;
            }
            var part = grid.print.pattern();
            for (int y = 0; y < part.height(); y++) {
                for (int x = 0; x < part.width(); x++) {
                    int color = part.argb(x, y);
                    if (color != 0) {
                        pixels[y * part.width() + x] = color;
                    }
                }
            }
        }
        var image = new ImprintPattern(this.print.pattern().width(), this.print.pattern().height(), pixels);
        return new Print(image, this.print.angle()).ink().stream().map(area -> area.move(this.x, this.y)).toList();
    }

    ByteBuffer encoded() {
        return this.encoded.duplicate();
    }

    List<Area> mask() {
        var value = this.mask;
        if (value == null) {
            var result = new ArrayList<Area>();
            for (var area : this.print.mask()) {
                if (area.endX() + this.x <= 0 || area.x() + this.x >= ImprintTile.SIZE
                    || area.endY() + this.y <= 0 || area.y() + this.y >= ImprintTile.SIZE) {
                    continue;
                }
                var part = area.move(this.x, this.y).clip(CELL);
                if (part != null) {
                    result.add(part);
                }
            }
            this.mask = value = List.copyOf(result);
        }
        return value;
    }

    static final class Builder {
        private final Print print;
        private final double x;
        private final double y;
        private final List<Area> parts = new ArrayList<>();
        private final List<Area> source = new ArrayList<>();

        Builder(Print print, double x, double y) {
            this.print = print;
            this.x = x;
            this.y = y;
        }

        void add(Area original, Area part) {
            this.parts.add(part);
            this.source.add(original);
        }

        ImprintGrid build(int cells) {
            int width = this.print.pattern().width();
            int height = this.print.pattern().height();
            int bytes = (width * height + 7) / 8;
            boolean pixels = this.source.stream().allMatch(a -> a.endX() - a.x() == 1 && a.endY() - a.y() == 1);
            boolean dense = pixels && bytes < this.parts.size() * Integer.BYTES;
            int size = dense ? bytes + this.parts.size() * Integer.BYTES : this.parts.size() * STRIDE;
            var buffer = ByteBuffer.allocate(HEADER + size);
            buffer.putInt(FORMAT).put((byte) cells).put((byte) (dense ? -this.print.angle() : this.print.angle()))
                .put((byte) width).put((byte) height).putDouble(this.x).putDouble(this.y);
            if (dense) {
                buffer.position(HEADER + bytes);
            }
            for (var area : this.source) {
                if (dense) {
                    int bit = (int) area.y() * width + (int) area.x();
                    int index = HEADER + (bit >> 3);
                    buffer.put(index, (byte) (buffer.get(index) | 1 << (bit & 7)));
                } else {
                    buffer.put((byte) area.x()).put((byte) area.y()).put((byte) area.endX()).put((byte) area.endY());
                }
                buffer.putInt(area.color());
            }
            return new ImprintGrid(buffer.flip(), this.parts, this.print, this.x, this.y, pixels);
        }
    }

    static DataResult<List<Area>> decode(ByteBuffer buffer) {
        int size = buffer.remaining() - HEADER;
        if (size <= 0 || size > ImprintPattern.SIZE * ImprintPattern.SIZE * STRIDE) {
            return DataResult.error(() -> "Invalid imprint grid length");
        }
        var known = DECODED.getIfPresent(buffer);
        if (known != null) {
            return DataResult.success(known);
        }
        var data = buffer.duplicate();
        if (data.getInt() != FORMAT) {
            return DataResult.error(() -> "Invalid imprint grid format");
        }
        int cells = data.get();
        int tag = data.get();
        int angle = Math.abs(tag);
        int width = data.get();
        int height = data.get();
        double x = data.getDouble();
        double y = data.getDouble();
        if (cells < 1 || angle <= 0 || angle >= 90 || width < 1 || width > ImprintPattern.SIZE || height < 1 || height > ImprintPattern.SIZE
            || !Double.isFinite(x) || !Double.isFinite(y)) {
            return DataResult.error(() -> "Invalid imprint grid transform");
        }
        int bytes = (width * height + 7) / 8;
        if (tag < 0 ? size < bytes : size % STRIDE != 0) {
            return DataResult.error(() -> "Invalid imprint grid data");
        }
        BitSet bits = null;
        if (tag < 0) {
            bits = BitSet.valueOf(data.slice(data.position(), bytes));
            data.position(data.position() + bytes);
            if (bits.isEmpty() || bits.length() > width * height || bits.cardinality() * Integer.BYTES != data.remaining()) {
                return DataResult.error(() -> "Invalid imprint pixel mask");
            }
        }
        var source = new ArrayList<Area>(bits == null ? size / STRIDE : bits.cardinality());
        int[] values = new int[width * height];
        boolean pixels = true;
        int bit = -1;
        while (data.hasRemaining()) {
            if (bits != null) {
                bit = bits.nextSetBit(bit + 1);
            }
            int u = bits == null ? data.get() : bit % width;
            int v = bits == null ? data.get() : bit / width;
            int right = bits == null ? data.get() : u + 1;
            int bottom = bits == null ? data.get() : v + 1;
            int color = data.getInt();
            if (u < 0 || v < 0 || right <= u || bottom <= v || right > width || bottom > height || color >>> 24 == 0) {
                return DataResult.error(() -> "Invalid imprint grid pixel");
            }
            pixels &= right - u == 1 && bottom - v == 1;
            for (int row = v; row < bottom; row++) {
                Arrays.fill(values, row * width + u, row * width + right, color);
            }
            source.add(new Area(u, v, right, bottom, color));
        }
        var print = new Print(new ImprintPattern(width, height, values), angle);
        var parts = new ArrayList<Area>(source.size());
        for (var area : print.rotate(source)) {
            var part = area.move(x, y).clip(CELL);
            if (part == null) {
                return DataResult.error(() -> "Imprint grid pixel outside cell");
            }
            parts.add(part);
        }
        var grid = new ImprintGrid(buffer, parts, print, x, y, pixels);
        DECODED.put(grid.encoded, grid);
        return DataResult.success(grid);
    }
}
