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
import java.util.Optional;

/** 记录实际用料决定的表面颜色，分界面使用制品的局部坐标，随制品一同旋转。 */
public record MoldedFinish(List<Band> bands, Optional<MoldedPrint> print) {
    public static final MoldedFinish PLAIN = new MoldedFinish(List.of(), Optional.empty());
    public static final Codec<MoldedFinish> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Band.CODEC.listOf(0, MeltLayers.MAX_BANDS).optionalFieldOf("bands", List.of()).forGetter(MoldedFinish::bands),
        MoldedPrint.CODEC.optionalFieldOf("print").forGetter(MoldedFinish::print)
    ).apply(instance, MoldedFinish::new));

    public MoldedFinish {
        bands = List.copyOf(bands);
        if (bands.size() > MeltLayers.MAX_BANDS) {
            throw new IllegalArgumentException("Too many molded bands");
        }
        if (print.isPresent() && !bands.isEmpty()) {
            throw new IllegalArgumentException("Printed surfaces cannot also have melt bands");
        }
        float previous = 0;
        for (Band band : bands) {
            if (!Float.isFinite(band.top()) || band.top() < previous) {
                throw new IllegalArgumentException("Invalid molded band height");
            }
            previous = band.top();
        }
    }

    public static MoldedFinish layered(MeltLayers layers, BakedMoldingModel baked, ManufacturedMoldingGeometry geometry, int cells) {
        if (layers.size() < 2) {
            return PLAIN;
        }
        double bottom = geometry.collisionHulls().stream().mapToDouble(hull -> hull.bounds().minimum().y()).min().orElse(0);
        double top = geometry.collisionHulls().stream().mapToDouble(hull -> hull.bounds().maximum().y()).max().orElse(0);
        if (geometry.collisionHulls().isEmpty()) {
            // 仅有薄片的模型没有体素体积，改用可见表面范围分配各色高度。
            bottom = Double.POSITIVE_INFINITY;
            top = Double.NEGATIVE_INFINITY;
            for (var face : geometry.surfaceMesh()) {
                double first = face.first().y();
                double second = face.second().y();
                double third = face.third().y();
                double fourth = face.fourth().y();
                bottom = Math.min(bottom, Math.min(Math.min(first, second), Math.min(third, fourth)));
                top = Math.max(top, Math.max(Math.max(first, second), Math.max(third, fourth)));
            }
        }
        // 极薄的制品可能跨不到一个完整像素。此时用实际高度在这一层内插值。
        List<Band> bands = new ArrayList<>(layers.size());
        int consumed = 0;
        for (int i = 0; i < layers.size(); i++) {
            consumed += layers.amountAt(i);
            double fraction = (double) consumed / layers.amount();
            double boundary = cells == 0 || top - bottom <= 1
                ? bottom + (top - bottom) * fraction
                : baked.cutHeight(cells * fraction, bottom);
            bands.add(new Band(layers.color(i), (float) Math.min(top, boundary)));
        }
        return new MoldedFinish(bands, Optional.empty());
    }

    static MoldedFinish printed(MoldedPrint print) {
        return new MoldedFinish(List.of(), Optional.of(print));
    }

    public boolean mixed() {
        return this.print.isPresent() || this.bands.size() > 1;
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.print.isPresent());
        if (this.print.isPresent()) {
            this.print.orElseThrow().write(buffer);
            return;
        }
        buffer.writeVarInt(this.bands.size());
        for (Band band : this.bands) {
            DyeColor.STREAM_CODEC.encode(buffer, band.color());
            buffer.writeFloat(band.top());
        }
    }

    static MoldedFinish read(FriendlyByteBuf buffer) {
        if (buffer.readBoolean()) {
            return printed(MoldedPrint.read(buffer));
        }
        int count = buffer.readVarInt();
        if (count < 0 || count > MeltLayers.MAX_BANDS) {
            throw new IllegalArgumentException("Invalid molded band count");
        }
        List<Band> bands = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            bands.add(new Band(DyeColor.STREAM_CODEC.decode(buffer), buffer.readFloat()));
        }
        return count == 0 ? PLAIN : new MoldedFinish(bands, Optional.empty());
    }

    /** 上界以模型像素为单位，最后一层延伸到所有外表面。 */
    public record Band(DyeColor color, float top) {
        private static final Codec<Band> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DyeColor.CODEC.fieldOf("color").forGetter(Band::color),
            Codec.FLOAT.fieldOf("top").forGetter(Band::top)
        ).apply(instance, Band::new));
    }
}
