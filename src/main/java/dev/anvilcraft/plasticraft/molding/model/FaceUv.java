package dev.anvilcraft.plasticraft.molding.model;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.jspecify.annotations.Nullable;

import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 以单帧为单位的归一化 UV。起点和方向保留了面的旋转、镜像与顶点绕序。 */
public record FaceUv(int texture, float u0, float v0, float u1, float v1, int turn, @Nullable CutCorners cut) {
    public static final FaceUv PLAIN = new FaceUv(-1, 0, 0, 1, 1, 0);
    public static final FaceUv HIDDEN = new FaceUv(-2, 0, 0, 1, 1, 0);

    public static final int MAX_BYTES = 34;
    private static final int CUT_UV = 8;
    private static final int SHORT_UV = 64;
    private static final int SCALE = 1024;

    /** 斜切后的四个角不再构成矩形，额外保存第二、第四角的采样点。 */
    public record CutCorners(float secondU, float secondV, float fourthU, float fourthV) {
        public CutCorners {
            if (!Float.isFinite(secondU) || !Float.isFinite(secondV) || !Float.isFinite(fourthU) || !Float.isFinite(fourthV)) {
                throw new IllegalArgumentException("Invalid cut face UV");
            }
        }
    }

    public FaceUv(int texture, float u0, float v0, float u1, float v1, int turn) {
        this(texture, u0, v0, u1, v1, turn, null);
    }

    public FaceUv {
        if (texture < 0) {
            u0 = v0 = 0;
            u1 = v1 = 1;
            turn = 0;
            cut = null;
        }
        if (texture < -2 || texture >= MoldingTextures.MAX_IMAGES || turn < 0 || turn > 7
            || !Float.isFinite(u0) || !Float.isFinite(u1) || !Float.isFinite(v0) || !Float.isFinite(v1)) {
            throw new IllegalArgumentException("Invalid molding face UV");
        }
    }

    public FaceUv reversed() {
        return this.texture < 0 ? this : new FaceUv(this.texture, this.u0, this.v0, this.u1, this.v1,
            this.corner(3) | (this.turn ^ 4) & 4, this.cut);
    }

    public FaceUv shift(int offset) {
        return this.texture < 0 ? this : new FaceUv(this.texture, this.u0, this.v0, this.u1, this.v1,
            this.corner(offset) | this.turn & 4, this.cut);
    }

    private int corner(int index) {
        return (this.turn + (this.turn < 4 ? index : -index)) & 3;
    }

    public float u(int index) {
        return switch (this.corner(index)) {
            case 0 -> this.u0;
            case 1 -> this.cut == null ? this.u0 : this.cut.secondU;
            case 2 -> this.u1;
            default -> this.cut == null ? this.u1 : this.cut.fourthU;
        };
    }

    public float v(int index) {
        return switch (this.corner(index)) {
            case 0 -> this.v0;
            case 1 -> this.cut == null ? this.v1 : this.cut.secondV;
            case 2 -> this.v1;
            default -> this.cut == null ? this.v0 : this.cut.fourthV;
        };
    }

    public float u(float x, float y) {
        return this.u(0) + (this.u(1) - this.u(0)) * x + (this.u(3) - this.u(0)) * y;
    }

    public float v(float x, float y) {
        return this.v(0) + (this.v(1) - this.v(0)) * x + (this.v(3) - this.v(0)) * y;
    }

    public void write(DataOutput output) throws IOException {
        output.writeByte(this.texture);
        if (this.texture >= 0) {
            output.writeFloat(this.u0);
            output.writeFloat(this.v0);
            output.writeFloat(this.u1);
            output.writeFloat(this.v1);
            output.writeByte(this.turn);
        }
    }

    // 纹理索引只占六位。常用的像素边界能用定点数无损传输，自由 UV 仍用浮点数。
    private static boolean fitsShort(float value) {
        return Float.compare((short) (value * SCALE) / (float) SCALE, value) == 0;
    }

    public void write(ByteBuf buffer) {
        if (this.texture < 0) {
            buffer.writeByte(this.texture);
            return;
        }
        if (fitsShort(this.u0) && fitsShort(this.v0) && fitsShort(this.u1) && fitsShort(this.v1)) {
            buffer.writeByte(this.texture | SHORT_UV);
            buffer.writeShort((int) (this.u0 * SCALE));
            buffer.writeShort((int) (this.v0 * SCALE));
            buffer.writeShort((int) (this.u1 * SCALE));
            buffer.writeShort((int) (this.v1 * SCALE));
        } else {
            buffer.writeByte(this.texture);
            buffer.writeFloat(this.u0);
            buffer.writeFloat(this.v0);
            buffer.writeFloat(this.u1);
            buffer.writeFloat(this.v1);
        }
        buffer.writeByte(this.cut == null ? this.turn : this.turn | CUT_UV);
        if (this.cut != null) {
            buffer.writeFloat(this.cut.secondU).writeFloat(this.cut.secondV).writeFloat(this.cut.fourthU).writeFloat(this.cut.fourthV);
        }
    }

    public static FaceUv read(ByteBuf buffer) {
        int texture = buffer.readByte();
        if (texture == -1 || texture == -2) {
            return texture == -1 ? PLAIN : HIDDEN;
        }
        boolean compact = texture >= SHORT_UV;
        float u0 = compact ? buffer.readShort() / (float) SCALE : buffer.readFloat();
        float v0 = compact ? buffer.readShort() / (float) SCALE : buffer.readFloat();
        float u1 = compact ? buffer.readShort() / (float) SCALE : buffer.readFloat();
        float v1 = compact ? buffer.readShort() / (float) SCALE : buffer.readFloat();
        int turn = buffer.readUnsignedByte();
        var cut = (turn & CUT_UV) == 0 ? null
            : new CutCorners(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
        return new FaceUv(compact ? texture - SHORT_UV : texture, u0, v0, u1, v1, turn & ~CUT_UV, cut);
    }

    public static byte[] pack(List<FaceUv> faces) {
        var buffer = Unpooled.buffer(18 * faces.size());
        try {
            for (var face : faces) {
                face.write(buffer);
            }
            return ByteBufUtil.getBytes(buffer, 0, buffer.readableBytes(), false);
        } finally {
            buffer.release();
        }
    }

    public static List<FaceUv> unpack(byte[] bytes, int maxFaces) {
        if (bytes.length > maxFaces * MAX_BYTES) {
            throw new IllegalArgumentException("Oversized molding UV data");
        }
        var buffer = Unpooled.wrappedBuffer(bytes);
        try {
            List<FaceUv> faces = new ArrayList<>();
            while (buffer.isReadable() && faces.size() < maxFaces) {
                faces.add(read(buffer));
            }
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Too many molding faces");
            }
            return List.copyOf(faces);
        } catch (IndexOutOfBoundsException exception) {
            throw new IllegalArgumentException("Incomplete molding UV data", exception);
        } finally {
            buffer.release();
        }
    }
}
