package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.stream.IntStream;

/** 压印草图和制品共用的不可变像素图。透明像素保留孔洞，不消耗熔体。 */
public record ImprintPattern(int width, int height, int[] pixels) {
    public static final int SIZE = 48;
    public static final ImprintPattern EMPTY = new ImprintPattern(SIZE, SIZE, new int[SIZE * SIZE]);
    private static final Codec<Integer> DIMENSION = Codec.intRange(1, SIZE);
    public static final Codec<ImprintPattern> CODEC = RecordCodecBuilder.<Raw>create(instance -> instance.group(
        DIMENSION.fieldOf("width").forGetter(Raw::width),
        DIMENSION.fieldOf("height").forGetter(Raw::height),
        Codec.INT_STREAM.fieldOf("pixels").forGetter(Raw::pixels)
    ).apply(instance, Raw::new)).comapFlatMap(raw -> {
        int[] values = raw.pixels.limit(SIZE * SIZE + 1).toArray();
        return values.length == raw.width * raw.height
            ? DataResult.success(new ImprintPattern(raw.width, raw.height, values))
            : DataResult.error(() -> "Invalid imprint pixel count");
    }, pattern -> new Raw(pattern.width, pattern.height, Arrays.stream(pattern.pixels)));
    public static final StreamCodec<ByteBuf, ImprintPattern> STREAM_CODEC = StreamCodec.of(
        (buffer, pattern) -> {
            if (pattern == EMPTY) {
                buffer.writeByte(0);
                return;
            }
            buffer.writeByte(pattern.width);
            buffer.writeByte(pattern.height);
            for (int pixel : pattern.pixels) {
                buffer.writeInt(pixel);
            }
        },
        buffer -> {
            int width = buffer.readUnsignedByte();
            if (width == 0) {
                return EMPTY;
            }
            int height = buffer.readUnsignedByte();
            checkDimensions(width, height);
            int[] pixels = new int[width * height];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = buffer.readInt();
            }
            return new ImprintPattern(width, height, pixels);
        }
    );

    public ImprintPattern {
        checkDimensions(width, height);
        if (width * height != pixels.length) {
            throw new IllegalArgumentException("Invalid imprint pixel count");
        }
        pixels = pixels.clone();
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) == 0) {
                pixels[i] = 0;
            }
        }
    }

    private static void checkDimensions(int width, int height) {
        if (width < 1 || height < 1 || width > SIZE || height > SIZE) {
            throw new IllegalArgumentException("Invalid imprint dimensions " + width + "x" + height);
        }
    }

    @Override
    public int[] pixels() {
        return this.pixels.clone();
    }

    public int argb(int x, int y) {
        return this.pixels[y * this.width + x];
    }

    ImprintPattern clockwise() {
        int[] rotated = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                rotated[x * height + height - 1 - y] = argb(x, y);
            }
        }
        return new ImprintPattern(height, width, rotated);
    }

    public int meltCost() {
        int count = 0;
        for (int pixel : this.pixels) {
            if (pixel != 0) {
                count++;
            }
        }
        return count;
    }

    public ImprintPattern cropped() {
        return this.croppedBounds().pattern();
    }

    /** 成品省去透明外边距，工作台用原点把同一份像素放回画布。 */
    public Bounds croppedBounds() {
        int left = this.width;
        int top = this.height;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < this.height; y++) {
            for (int x = 0; x < this.width; x++) {
                if (this.argb(x, y) != 0) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        if (right < left || (left == 0 && top == 0 && right + 1 == this.width && bottom + 1 == this.height)) {
            return new Bounds(this, 0, 0);
        }
        int w = right - left + 1;
        int h = bottom - top + 1;
        int[] result = new int[w * h];
        for (int y = 0; y < h; y++) {
            System.arraycopy(this.pixels, (top + y) * this.width + left, result, y * w, w);
        }
        return new Bounds(new ImprintPattern(w, h, result), left, top);
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof ImprintPattern that && this.width == that.width && this.height == that.height
            && Arrays.equals(this.pixels, that.pixels);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * this.width + this.height) + Arrays.hashCode(this.pixels);
    }

    public record Bounds(ImprintPattern pattern, int originX, int originY) {
    }

    private record Raw(int width, int height, IntStream pixels) {
    }
}
