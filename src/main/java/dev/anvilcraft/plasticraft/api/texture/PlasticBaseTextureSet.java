package dev.anvilcraft.plasticraft.api.texture;

import java.util.Objects;

/** 按目标表面尺寸提供对应规格的塑料灰度基础贴图。 */
public final class PlasticBaseTextureSet {
    static final int SMALL_SIZE = 8;
    static final int STANDARD_SIZE = 16;
    private static final int LARGE_SIZE = 32;
    private static final int MAXIMUM_SIZE = 48;

    private final PlasticGrayscaleImage small;
    private final PlasticGrayscaleImage standard;
    private final PlasticGrayscaleImage large;
    private final PlasticGrayscaleImage maximum;

    private PlasticBaseTextureSet(
        PlasticGrayscaleImage small,
        PlasticGrayscaleImage standard,
        PlasticGrayscaleImage large,
        PlasticGrayscaleImage maximum
    ) {
        this.small = requireSize(small, SMALL_SIZE);
        this.standard = requireSize(standard, STANDARD_SIZE);
        this.large = requireSize(large, LARGE_SIZE);
        this.maximum = requireSize(maximum, MAXIMUM_SIZE);
    }

    public static PlasticBaseTextureSet of(
        PlasticGrayscaleImage small,
        PlasticGrayscaleImage standard,
        PlasticGrayscaleImage large,
        PlasticGrayscaleImage maximum
    ) {
        return new PlasticBaseTextureSet(small, standard, large, maximum);
    }

    /**
     * 短边决定能容纳的边框和凹槽宽度，长边只需延展中段。
     */
    public PlasticGrayscaleImage select(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Plastic texture target dimensions must be positive");
        }
        int side = Math.min(width, height);
        // 过早换用标准图会裁去靠近中心的两组斜向反光。
        if (side < (SMALL_SIZE + STANDARD_SIZE) / 2) {
            return this.small;
        }
        if (side <= STANDARD_SIZE) {
            return this.standard;
        }
        if (side <= LARGE_SIZE) {
            return this.large;
        }
        return this.maximum;
    }

    private static PlasticGrayscaleImage requireSize(PlasticGrayscaleImage image, int expectedSize) {
        Objects.requireNonNull(image, "image");
        if (image.width() != expectedSize || image.height() != expectedSize) {
            throw new PlasticTextureResourceException(
                "Plastic base texture must be " + expectedSize + "x" + expectedSize + " pixels"
            );
        }
        return image;
    }
}
