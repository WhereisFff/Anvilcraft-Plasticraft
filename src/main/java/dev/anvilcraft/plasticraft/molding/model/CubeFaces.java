package dev.anvilcraft.plasticraft.molding.model;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** 立方体六面依次为西、东、下、上、北、南，和制造网格使用相同的顺序。 */
public record CubeFaces(List<FaceUv> faces) {
    public static final CubeFaces EMPTY = new CubeFaces(List.of());
    public static final Codec<CubeFaces> CODEC = Codec.STRING.comapFlatMap(value -> {
        if (value.length() > 144) {
            return DataResult.error(() -> "Oversized cube UV data");
        }
        try {
            return DataResult.success(new CubeFaces(FaceUv.unpack(Base64.getDecoder().decode(value), 6)));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }, cube -> Base64.getEncoder().encodeToString(FaceUv.pack(cube.faces)));

    public CubeFaces {
        faces = List.copyOf(faces);
        if (faces.stream().anyMatch(face -> face.cut() != null)) {
            throw new IllegalArgumentException("A source cube requires rectangular UVs");
        }
        if (!faces.isEmpty() && faces.size() != 6) {
            throw new IllegalArgumentException("Incomplete molding face list");
        }
    }

    public FaceUv get(int face) {
        return this.faces.isEmpty() ? FaceUv.PLAIN : this.faces.get(face);
    }

    public FaceUv sheet(MoldingElement element, boolean back, boolean mirrored) {
        int axis = element.from().x() == element.to().x() ? 0 : element.from().y() == element.to().y() ? 1 : 2;
        boolean negative = back != mirrored;
        FaceUv face = this.get(2 * axis + (negative ? 0 : 1));
        if (negative) {
            face = face.shift(1);
        }
        return mirrored ? face.reversed() : face;
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeBoolean(!this.faces.isEmpty());
        for (FaceUv face : this.faces) {
            face.write(buffer);
        }
    }

    public static CubeFaces read(FriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return EMPTY;
        }
        List<FaceUv> faces = new ArrayList<>(6);
        for (int i = 0; i < 6; i++) {
            faces.add(FaceUv.read(buffer));
        }
        return new CubeFaces(faces);
    }
}
