package dev.anvilcraft.plasticraft.molding.model;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** 蓝图和成品共用的贴图数据。每张图只保存一次，服务端按尺寸和帧表限制解压量。 */
public final class MoldingTextures {
    public static final int MAX_IMAGES = 64;
    public static final int MAX_PIXELS = 1024 * 1024;
    public static final int MAX_FRAMES = 1024;
    private static final int MAX_BYTES = 256 * 1024;
    private static final int CHUNK = 32768;
    public static final MoldingTextures EMPTY = new MoldingTextures(List.of(), new byte[0], 0);
    public static final Codec<MoldingTextures> CODEC = Codec.STRING.listOf(0, 12).comapFlatMap(
        MoldingTextures::fromChunks, MoldingTextures::chunks
    );

    private final List<Image> images;
    private final byte[] encoded;
    private final int pixelsOffset;
    private final int hash;

    private MoldingTextures(List<Image> images, byte[] encoded, int pixelsOffset) {
        this.images = List.copyOf(images);
        this.encoded = encoded;
        this.pixelsOffset = pixelsOffset;
        this.hash = Arrays.hashCode(encoded);
    }

    public List<Image> images() {
        return this.images;
    }

    public boolean isEmpty() {
        return this.images.isEmpty();
    }

    public int byteSize() {
        return this.encoded.length;
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeByteArray(this.encoded);
    }

    public void writeDigest(DataOutputStream output) throws IOException {
        output.writeInt(this.encoded.length);
        output.write(this.encoded);
    }

    public static MoldingTextures read(FriendlyByteBuf buffer) {
        return decode(buffer.readByteArray(MAX_BYTES));
    }

    private static DataResult<MoldingTextures> fromChunks(List<String> chunks) {
        try {
            for (String chunk : chunks) {
                if (chunk.length() > CHUNK) {
                    return DataResult.error(() -> "Oversized molding texture section");
                }
            }
            return DataResult.success(decode(Base64.getDecoder().decode(String.join("", chunks))));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(() -> "Invalid molding texture: " + exception.getMessage());
        }
    }

    private List<String> chunks() {
        // NBT 字符串长度受无符号短整数限制，按固定长度分段也能避免逐字节 JSON 数组。
        String value = Base64.getEncoder().encodeToString(this.encoded);
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < value.length(); i += CHUNK) {
            chunks.add(value.substring(i, Math.min(value.length(), i + CHUNK)));
        }
        return chunks;
    }

    public static MoldingTextures create(List<Image> images, List<int[]> pixels) {
        if (images.isEmpty()) {
            return EMPTY;
        }
        if (images.size() > MAX_IMAGES || images.size() != pixels.size()) {
            throw new IllegalArgumentException("Invalid molding texture count");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream header = new DataOutputStream(bytes);
            header.writeByte(images.size());
            int total = 0;
            for (int i = 0; i < images.size(); i++) {
                Image image = images.get(i);
                total += image.pixels();
                if (total > MAX_PIXELS || image.pixels() != pixels.get(i).length) {
                    throw new IllegalArgumentException("Invalid molding texture size");
                }
                header.writeShort(image.width);
                header.writeShort(image.height);
                header.writeShort(image.frames);
                header.writeBoolean(image.interpolate);
                header.writeShort(image.sequence.size());
                for (Frame frame : image.sequence) {
                    header.writeShort(frame.index);
                    header.writeShort(frame.ticks);
                }
            }
            int offset = bytes.size();
            try (var output = new DataOutputStream(new DeflaterOutputStream(bytes))) {
                for (int[] image : pixels) {
                    byte[] data = new byte[image.length * Integer.BYTES];
                    ByteBuffer.wrap(data).asIntBuffer().put(image);
                    output.write(data);
                }
            }
            if (bytes.size() > MAX_BYTES) {
                throw new IllegalArgumentException("Compressed molding textures exceed 256 KiB");
            }
            return new MoldingTextures(images, bytes.toByteArray(), offset);
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to compress molding pixels", exception);
        }
    }

    private static MoldingTextures decode(byte[] bytes) {
        if (bytes.length == 0) {
            return EMPTY;
        }
        if (bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("Oversized molding textures");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int count = input.readUnsignedByte();
            if (count == 0 || count > MAX_IMAGES) {
                throw new IllegalArgumentException("Invalid molding texture count");
            }
            List<Image> images = new ArrayList<>(count);
            int pixels = 0;
            for (int i = 0; i < count; i++) {
                int width = input.readUnsignedShort();
                int height = input.readUnsignedShort();
                int frames = input.readUnsignedShort();
                boolean interpolate = input.readBoolean();
                int length = input.readUnsignedShort();
                if (length == 0 || length > MAX_FRAMES) {
                    throw new IllegalArgumentException("Invalid molding texture sequence");
                }
                List<Frame> sequence = new ArrayList<>(length);
                for (int j = 0; j < length; j++) {
                    sequence.add(new Frame(input.readUnsignedShort(), input.readUnsignedShort()));
                }
                Image image = new Image(width, height, frames, interpolate, sequence);
                pixels += image.pixels();
                if (pixels > MAX_PIXELS) {
                    throw new IllegalArgumentException("Too many molding texture pixels");
                }
                images.add(image);
            }
            var result = new MoldingTextures(images, bytes, bytes.length - input.available());
            // 验证解压长度时限定读取量，避免客户端接收无法显示或异常膨胀的压缩数据。
            try (var stream = result.openPixels()) {
                stream.skipNBytes((long) pixels * Integer.BYTES);
                if (stream.read() != -1) {
                    throw new IllegalArgumentException("Unexpected trailing molding pixels");
                }
            }
            return result;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Invalid molding texture data", exception);
        }
    }

    private InflaterInputStream openPixels() {
        return new InflaterInputStream(new ByteArrayInputStream(this.encoded, this.pixelsOffset, this.encoded.length - this.pixelsOffset));
    }

    public List<int[]> pixels() {
        if (this.isEmpty()) {
            return List.of();
        }
        List<int[]> result = new ArrayList<>(this.images.size());
        try (var input = new DataInputStream(this.openPixels())) {
            for (Image image : this.images) {
                int[] pixels = new int[image.pixels()];
                byte[] bytes = new byte[pixels.length * Integer.BYTES];
                input.readFully(bytes);
                ByteBuffer.wrap(bytes).asIntBuffer().get(pixels);
                result.add(pixels);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot unpack molding texture", exception);
        }
        return result;
    }

    @Override
    public boolean equals(@Nullable Object value) {
        return this == value || value instanceof MoldingTextures other && this.hash == other.hash
            && Arrays.equals(this.encoded, other.encoded);
    }

    @Override
    public int hashCode() {
        return this.hash;
    }

    /** 各帧按连续矩形保存，帧表允许重复和变速播放。 */
    public record Image(int width, int height, int frames, boolean interpolate, List<Frame> sequence) {
        public Image {
            sequence = List.copyOf(sequence);
            if (width < 1 || height < 1 || width > 1024 || height > 1024 || frames < 1 || frames > MAX_FRAMES
                || (long) width * height * frames > MAX_PIXELS || sequence.isEmpty() || sequence.size() > MAX_FRAMES) {
                throw new IllegalArgumentException("Invalid molding image dimensions");
            }
            for (Frame frame : sequence) {
                if (frame.index < 0 || frame.index >= frames || frame.ticks < 1 || frame.ticks > 65535) {
                    throw new IllegalArgumentException("Invalid molding animation frame");
                }
            }
        }

        public int pixels() {
            return this.width * this.height * this.frames;
        }
    }

    /** 帧序号与该帧在游戏中持续的刻数。 */
    public record Frame(int index, int ticks) {
    }
}
