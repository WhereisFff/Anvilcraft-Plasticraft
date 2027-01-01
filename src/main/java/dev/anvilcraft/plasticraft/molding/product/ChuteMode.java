package dev.anvilcraft.plasticraft.molding.product;

import net.minecraft.util.StringRepresentable;

/** 磁化后可为每个局部管口保存的输送方向。 */
public enum ChuteMode implements StringRepresentable {
    INPUT("input"),
    OUTPUT("output"),
    OVERFLOW("overflow");

    public static final StringRepresentable.EnumCodec<ChuteMode> CODEC = StringRepresentable.fromEnum(ChuteMode::values);
    private final String name;

    ChuteMode(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    public ChuteMode next() {
        return switch (this) {
            case INPUT -> OUTPUT;
            case OUTPUT -> OVERFLOW;
            case OVERFLOW -> INPUT;
        };
    }
}
