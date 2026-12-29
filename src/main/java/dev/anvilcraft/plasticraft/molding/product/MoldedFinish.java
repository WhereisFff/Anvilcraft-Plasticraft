package dev.anvilcraft.plasticraft.molding.product;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.ManufacturedMoldingGeometry;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.DyeColor;

import java.util.ArrayList;
import java.util.List;

/** 记录实际用料决定的表面颜色，分界面使用制品的局部坐标，随制品一同旋转。 */
public record MoldedFinish(List<Band> bands) {
    public static final MoldedFinish PLAIN = new MoldedFinish(List.of());
    public static final Codec<MoldedFinish> CODEC = Band.CODEC.listOf(0, MeltLayers.MAX_BANDS)
        .xmap(MoldedFinish::new, MoldedFinish::bands);

    public MoldedFinish {
        bands = List.copyOf(bands);
        float previous = 0;
        for (Band band : bands) {
            if (!Float.isFinite(band.top()) || band.top() < previous) {
                throw new IllegalArgumentException("Invalid molded band height");
            }
            previous = band.top();
        }
    }

    static MoldedFinish layered(MeltLayers layers, BakedMoldingModel baked, ManufacturedMoldingGeometry geometry, int cells) {
        if (layers.size() < 2) {
            return PLAIN;
        }
        double bottom = geometry.collisionHulls().stream().mapToDouble(hull -> hull.bounds().minimum().y()).min().orElse(0);
        double top = geometry.collisionHulls().stream().mapToDouble(hull -> hull.bounds().maximum().y()).max().orElse(0);
        // 极薄的制品可能跨不到一个完整像素。此时用实际高度在这一层内插值。
        List<Band> bands = new ArrayList<>(layers.size());
        int consumed = 0;
        for (int i = 0; i < layers.size(); i++) {
            consumed += layers.amountAt(i);
            double fraction = (double) consumed / layers.amount();
            double boundary = top - bottom <= 1 ? bottom + (top - bottom) * fraction : baked.cutHeight(cells * fraction, bottom);
            bands.add(new Band(layers.color(i), (float) Math.min(top, boundary)));
        }
        return new MoldedFinish(bands);
    }

    public boolean mixed() {
        return this.bands.size() > 1;
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.bands.size());
        for (Band band : this.bands) {
            DyeColor.STREAM_CODEC.encode(buffer, band.color());
            buffer.writeFloat(band.top());
        }
    }

    static MoldedFinish read(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MeltLayers.MAX_BANDS) {
            throw new IllegalArgumentException("Invalid molded band count");
        }
        List<Band> bands = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            bands.add(new Band(DyeColor.STREAM_CODEC.decode(buffer), buffer.readFloat()));
        }
        return count == 0 ? PLAIN : new MoldedFinish(bands);
    }

    /** 上界以模型像素为单位，最后一层延伸到所有外表面。 */
    public record Band(DyeColor color, float top) {
        private static final Codec<Band> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DyeColor.CODEC.fieldOf("color").forGetter(Band::color),
            Codec.FLOAT.fieldOf("top").forGetter(Band::top)
        ).apply(instance, Band::new));
    }
}
