package dev.anvilcraft.plasticraft.api.texture;

import java.util.Arrays;
import java.util.TreeSet;

/**
 * 已验证并按亮度排序的灰度基础贴图。
 *
 * <p>资源可以提供 1 至 16 个真实灰度值，并以每一级在 {@code 0..255} 中的绝对亮度为映射基准。
 * 映射不会把资源当前使用的局部亮度范围强行拉伸到完整色板；相邻灰度落入同一色阶时，
 * 则按原有明暗顺序为它们保留独立色阶。</p>
 */
public final class PlasticGrayscaleImage {
    public static final int MAX_LEVELS = 16;

    private final int width;
    private final int height;
    private final int[] levels;
    private final byte[] pixelLevels;

    private PlasticGrayscaleImage(
        int width,
        int height,
        int[] levels,
        byte[] pixelLevels
    ) {
        this.width = width;
        this.height = height;
        this.levels = levels;
        this.pixelLevels = pixelLevels;
    }

    /** 从标准 {@code 0xAARRGGBB} 像素创建并验证灰度资源。 */
    public static PlasticGrayscaleImage fromArgb(int width, int height, int[] pixels) {
        validateDimensions(width, height, pixels);
        TreeSet<Integer> uniqueLevels = new TreeSet<>();
        for (int index = 0; index < pixels.length; index++) {
            int pixel = pixels[index];
            int alpha = pixel >>> 24;
            int red = pixel >> 16 & 0xFF;
            int green = pixel >> 8 & 0xFF;
            int blue = pixel & 0xFF;
            if (alpha != 0xFF) {
                throw new PlasticTextureResourceException(
                    "Plastic base texture pixel " + index + " is not fully opaque"
                );
            }
            if (red != green || green != blue) {
                throw new PlasticTextureResourceException(
                    "Plastic base texture pixel " + index + " is not grayscale"
                );
            }
            uniqueLevels.add(red);
            if (uniqueLevels.size() > MAX_LEVELS) {
                throw new PlasticTextureResourceException(
                    "Plastic base texture contains more than " + MAX_LEVELS + " grayscale levels"
                );
            }
        }
        if (uniqueLevels.isEmpty()) {
            throw new PlasticTextureResourceException("Plastic base texture contains no pixels");
        }

        int[] levels = uniqueLevels.stream().mapToInt(Integer::intValue).toArray();
        byte[] normalizedLevels = orderedNormalizedLevels(levels);
        byte[] pixelLevels = new byte[pixels.length];
        for (int index = 0; index < pixels.length; index++) {
            int gray = pixels[index] & 0xFF;
            pixelLevels[index] = normalizedLevels[Arrays.binarySearch(levels, gray)];
        }
        return new PlasticGrayscaleImage(width, height, levels, pixelLevels);
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    /** 返回资源中原样识别到的有序灰度值副本。 */
    public int[] levels() {
        return this.levels.clone();
    }

    public int levelCount() {
        return this.levels.length;
    }

    /** 按绝对亮度基准与源图灰度顺序映射到生成器的 0 至 15 灰度空间。 */
    public int normalizedLevelAt(int x, int y) {
        int wrappedX = Math.floorMod(x, this.width);
        int wrappedY = Math.floorMod(y, this.height);
        return this.pixelLevels[wrappedY * this.width + wrappedX];
    }

    /**
     * 按相同的纹素密度保留四角，延展中段，避免斜向反光和凹槽随长宽比变形。
     */
    public int normalizedLevelAtResampled(int x, int y, int targetWidth, int targetHeight) {
        if (targetWidth <= 0 || targetHeight <= 0) {
            throw new IllegalArgumentException("Plastic texture target dimensions must be positive");
        }
        int side = Math.min(targetWidth, targetHeight);
        int localX = Math.floorMod(x, targetWidth);
        int localY = Math.floorMod(y, targetHeight);
        int sourceX = resampleCoordinate(localX, targetWidth, this.width, side);
        int sourceY = resampleCoordinate(localY, targetHeight, this.height, side);
        int body = this.pixelLevels[sourceY * this.width + sourceX];
        if (targetWidth != 2 && targetHeight != 2) {
            return body;
        }
        // 两个纹素无法同时容纳两道边和主体，分别混入靠近各自一侧的轮廓。
        int edgeX = targetWidth == 2 ? localX * (this.width - 1) : sourceX;
        int edgeY = targetHeight == 2 ? localY * (this.height - 1) : sourceY;
        return (body + this.pixelLevels[edgeY * this.width + edgeX] + 1) / 2;
    }

    private static int resampleCoordinate(int coordinate, int length, int source, int side) {
        if (length == source && (side == length || source <= PlasticBaseTextureSet.STANDARD_SIZE)) {
            return coordinate;
        }
        if (source == 1) {
            return 0;
        }
        if (length <= 2) {
            return (source - length) / 2 + coordinate;
        }
        // 小规格的凹槽与高光只有一个纹素宽，从两端原样取样。
        boolean small = source <= PlasticBaseTextureSet.STANDARD_SIZE;
        int span = small ? Math.min(source, length) : Math.min(length, Math.max(side, PlasticBaseTextureSet.SMALL_SIZE));
        int corner = span <= 4 ? 1 : span / 2;
        int distance = Math.min(coordinate, length - 1 - coordinate);
        if (distance >= corner) {
            if (length == span || source <= PlasticBaseTextureSet.SMALL_SIZE) {
                return (source - 1) / 2;
            }
            // 中间四分之一避开两端的斜反光，镜像平铺保留材料的细颗粒。
            int band = source / 4;
            int phase = (coordinate - corner) % (2 * band);
            return (source - band) / 2 + Math.min(phase, 2 * band - 1 - phase);
        }
        int offset = small ? distance : (int) Math.round((double) distance * (source - 1) / (span - 1));
        return coordinate < corner ? offset : source - 1 - offset;
    }

    private static byte[] orderedNormalizedLevels(int[] levels) {
        byte[] result = new byte[levels.length];
        int previous = -1;
        for (int index = 0; index < levels.length; index++) {
            int absoluteLevel = Math.round((float) levels[index] * (MAX_LEVELS - 1) / 255.0F);
            int maximumLevel = MAX_LEVELS - levels.length + index;
            int orderedLevel = Math.min(maximumLevel, Math.max(absoluteLevel, previous + 1));
            result[index] = (byte) orderedLevel;
            previous = orderedLevel;
        }
        return result;
    }

    private static void validateDimensions(int width, int height, int[] pixels) {
        if (width <= 0 || height <= 0) {
            throw new PlasticTextureResourceException("Plastic base texture dimensions must be positive");
        }
        if (pixels == null || pixels.length != width * height) {
            throw new PlasticTextureResourceException("Plastic base texture pixel count does not match its dimensions");
        }
    }
}
