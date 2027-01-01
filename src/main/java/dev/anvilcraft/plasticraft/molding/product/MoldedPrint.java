package dev.anvilcraft.plasticraft.molding.product;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.molding.machine.PrintingPalette;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import net.minecraft.network.FriendlyByteBuf;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** 打印成品携带原图和实际供料的调色方案。双面薄片依次保存正面和背面，避免改变碰撞形状。 */
public record MoldedPrint(PrintingPalette palette, MoldingTextures textures, List<FaceUv> faces) {
    public static final int MAX_FACES = 6 * EditableMoldingModel.MAX_ELEMENTS;
    private static final Codec<List<FaceUv>> FACES = Codec.BYTE_BUFFER.comapFlatMap(input -> {
        if (input.remaining() > MAX_FACES * FaceUv.MAX_BYTES) {
            return DataResult.error(() -> "Too many printed faces");
        }
        try {
            byte[] bytes = new byte[input.remaining()];
            input.duplicate().get(bytes);
            return DataResult.success(FaceUv.unpack(bytes, MAX_FACES));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }, faces -> ByteBuffer.wrap(FaceUv.pack(faces)));
    private static final Codec<PrintingPalette> PALETTE = Codec.STRING.comapFlatMap(name -> {
        for (var palette : PrintingPalette.values()) {
            if (palette != PrintingPalette.MELT && palette.name().equals(name)) {
                return DataResult.success(palette);
            }
        }
        return DataResult.error(() -> "Unknown printed palette");
    }, PrintingPalette::name);
    static final Codec<MoldedPrint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        PALETTE.fieldOf("palette").forGetter(MoldedPrint::palette),
        MoldingTextures.CODEC.fieldOf("images").forGetter(MoldedPrint::textures),
        FACES.fieldOf("uv").forGetter(MoldedPrint::faces)
    ).apply(instance, MoldedPrint::new));

    public MoldedPrint {
        faces = List.copyOf(faces);
        if (palette == PrintingPalette.MELT || textures.isEmpty() || faces.isEmpty() || faces.size() > MAX_FACES) {
            throw new IllegalArgumentException("Invalid printed finish");
        }
        boolean textured = false;
        for (var face : faces) {
            if (face.texture() >= textures.images().size()) {
                throw new IllegalArgumentException("Unknown printed image");
            }
            textured |= face.texture() >= 0;
        }
        if (!textured) {
            throw new IllegalArgumentException("Missing printed image");
        }
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(this.palette);
        this.textures.write(buffer);
        buffer.writeVarInt(this.faces.size());
        for (var face : this.faces) {
            face.write(buffer);
        }
    }

    static MoldedPrint read(FriendlyByteBuf buffer) {
        var palette = buffer.readEnum(PrintingPalette.class);
        var textures = MoldingTextures.read(buffer);
        int count = buffer.readVarInt();
        if (count < 1 || count > MAX_FACES) {
            throw new IllegalArgumentException("Invalid printed surface count");
        }
        List<FaceUv> faces = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            faces.add(FaceUv.read(buffer));
        }
        return new MoldedPrint(palette, textures, faces);
    }
}
