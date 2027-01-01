package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import it.unimi.dsi.fastutil.doubles.Double2IntLinkedOpenHashMap;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** 规则像素共用双精度坐标表，带斜边的图块保存裁切后的凸片顶点。 */
final class ImprintAreaCodec {
    private static final int LIMIT = 1 << 16;
    private static final Codec<List<Area>> RECTANGLES = Codec.BYTE_BUFFER.flatXmap(ImprintAreaCodec::read, ImprintAreaCodec::write);
    private static final Codec<Area> POLYGON = RecordCodecBuilder.<Area>create(instance -> instance.group(
        Point.CODEC.listOf(2, LIMIT).fieldOf("vertices").forGetter(area -> area.polygon().isEmpty()
            ? List.of(new Point(area.x(), area.y()), new Point(area.endX(), area.endY())) : area.polygon()),
        Codec.INT.fieldOf("color").forGetter(Area::color)
    ).apply(instance, (ring, color) -> ring.size() == 2
        ? new Area(ring.getFirst().u(), ring.getFirst().v(), ring.getLast().u(), ring.getLast().v(), color)
        : Area.polygon(ring, color))).validate(area -> valid(area)
            && (area.polygon().isEmpty() || StickerSurface.signedArea(area.polygon()) > 0)
        ? DataResult.success(area) : DataResult.error(() -> "Invalid imprint polygon"));
    static final Codec<List<Area>> CODEC = Codec.either(RECTANGLES, POLYGON.listOf(1, LIMIT))
        .xmap(Either::unwrap, areas -> !(areas instanceof ImprintGrid) && areas.stream().anyMatch(area -> !area.polygon().isEmpty())
            ? Either.right(areas) : Either.left(areas));

    private ImprintAreaCodec() {
    }

    private static DataResult<ByteBuffer> write(List<ImprintTile.Area> areas) {
        if (areas instanceof ImprintGrid grid) {
            return DataResult.success(grid.encoded());
        }
        if (areas.size() > LIMIT) {
            return DataResult.error(() -> "Too many imprint rectangles");
        }
        var indices = new Double2IntLinkedOpenHashMap();
        for (var area : areas) {
            if (!valid(area)) {
                return DataResult.error(() -> "Invalid imprint rectangle");
            }
            indices.putIfAbsent(area.x(), indices.size());
            indices.putIfAbsent(area.y(), indices.size());
            indices.putIfAbsent(area.endX(), indices.size());
            indices.putIfAbsent(area.endY(), indices.size());
        }
        if (indices.size() > LIMIT) {
            return DataResult.error(() -> "Too many imprint coordinates");
        }
        int bits = indices.size() <= 256 ? 8 : 16;
        var data = ByteBuffer.allocate(4 + indices.size() * Double.BYTES + areas.size() * (4 + bits / 2));
        data.putInt(indices.size());
        var coordinates = indices.keySet().iterator();
        while (coordinates.hasNext()) {
            data.putDouble(coordinates.nextDouble());
        }
        for (var area : areas) {
            long bounds = indices.get(area.x());
            bounds = (bounds << bits) | indices.get(area.y());
            bounds = (bounds << bits) | indices.get(area.endX());
            bounds = (bounds << bits) | indices.get(area.endY());
            if (bits == 8) {
                data.putInt((int) bounds);
            } else {
                data.putLong(bounds);
            }
            data.putInt(area.color());
        }
        return DataResult.success(data.flip());
    }

    private static DataResult<List<ImprintTile.Area>> read(ByteBuffer input) {
        var data = input.duplicate();
        if (data.remaining() < Integer.BYTES) {
            return DataResult.error(() -> "Missing imprint coordinate table");
        }
        int count = data.getInt();
        if (count == ImprintGrid.FORMAT) {
            return ImprintGrid.decode(input);
        }
        if (count < 0 || count > LIMIT || count * Double.BYTES > data.remaining()) {
            return DataResult.error(() -> "Invalid imprint coordinate count");
        }
        int bits = count <= 256 ? 8 : 16;
        int stride = 4 + bits / 2;
        int size = data.remaining() - count * Double.BYTES;
        if (size % stride != 0 || size / stride > LIMIT || count > 4 * (size / stride)) {
            return DataResult.error(() -> "Invalid imprint rectangle count");
        }
        double[] coords = new double[count];
        for (int i = 0; i < count; i++) {
            double value = data.getDouble();
            if (!(value >= 0 && value <= ImprintTile.SIZE)) {
                return DataResult.error(() -> "Invalid imprint coordinate");
            }
            coords[i] = value;
        }
        int mask = (1 << bits) - 1;
        var areas = new ArrayList<ImprintTile.Area>(size / stride);
        while (data.hasRemaining()) {
            long bounds = bits == 8 ? Integer.toUnsignedLong(data.getInt()) : data.getLong();
            int x = (int) (bounds >>> (3 * bits)) & mask;
            int y = (int) (bounds >>> (2 * bits)) & mask;
            int endX = (int) (bounds >>> bits) & mask;
            int endY = (int) bounds & mask;
            if (x >= count || y >= count || endX >= count || endY >= count) {
                return DataResult.error(() -> "Unknown imprint coordinate index");
            }
            var area = new ImprintTile.Area(coords[x], coords[y], coords[endX], coords[endY], data.getInt());
            if (!valid(area)) {
                return DataResult.error(() -> "Invalid imprint rectangle");
            }
            areas.add(area);
        }
        return DataResult.success(List.copyOf(areas));
    }

    private static boolean valid(ImprintTile.Area a) {
        return a.x() >= 0 && a.x() < a.endX() && a.endX() <= ImprintTile.SIZE
            && a.y() >= 0 && a.y() < a.endY() && a.endY() <= ImprintTile.SIZE && (a.color() >>> 24) != 0;
    }
}
