package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.api.texture.PlasticColorPalette;
import dev.anvilcraft.plasticraft.item.CreativeColorVariantItem;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.util.ARGB;
import net.minecraft.util.CommonColors;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** 服务端与编辑器使用模组随附的材料色板，使已印出的色值与观察者的资源包无关。 */
public final class ImprintPalette {
    public static final int ALL_PIGMENTS = 0xffff;
    private static final Map<PlasticMaterial, PlasticColorPalette> PALETTES = loadPalettes();
    private static final Map<PlasticMaterial, Int2IntMap> SHADE_PIGMENTS = indexShades();

    private ImprintPalette() {
    }

    public static int shade(PlasticMaterial material, DyeColor color, int shade) {
        return PALETTES.get(material).colorAt(CreativeColorVariantItem.paletteRow(color), shade);
    }

    public static int representativeColor(DyeColor dye) {
        return ARGB.opaque(CommonColors.TEXTURE_TINT_COLORS.pick(dye));
    }

    /** 色相以度计，饱和度和明度取 0 至 1。 */
    public static int hsvToRgb(float hue, float saturation, float value) {
        return Color.HSBtoRGB((hue % 360f) / 360f, Math.clamp(saturation, 0f, 1f), Math.clamp(value, 0f, 1f));
    }

    /** 忽略透明度，依次返回色相角度、饱和度和明度。无彩色的色相取 0。 */
    public static float[] rgbToHsv(int argb) {
        int red = ARGB.red(argb);
        int green = ARGB.green(argb);
        int blue = ARGB.blue(argb);
        int max = Math.max(red, Math.max(green, blue));
        int range = max - Math.min(red, Math.min(green, blue));
        if (range == 0) {
            return new float[]{0f, 0f, max / 255f};
        }
        // 在最后一次除法之前保留整数精度，使正好位于分区边界的 RGB 值归入同一侧。
        int hueNumerator;
        if (max == red) {
            hueNumerator = green - blue;
            if (hueNumerator < 0) {
                hueNumerator += 6 * range;
            }
        } else if (max == green) {
            hueNumerator = 2 * range + blue - red;
        } else {
            hueNumerator = 4 * range + red - green;
        }
        return new float[]{60f * hueNumerator / range, (float) range / max, max / 255f};
    }

    public static DyeColor ownerDye(int argb) {
        float[] hsv = rgbToHsv(argb);
        return ownerDye(hsv[0], hsv[1], hsv[2]);
    }

    public static DyeColor ownerDye(float hue, float saturation, float value) {
        if (value < 0.22f) {
            return DyeColor.BLACK;
        }
        if (saturation < 0.16f) {
            if (value < 0.48f) {
                return DyeColor.GRAY;
            }
            return value < 0.78f ? DyeColor.LIGHT_GRAY : DyeColor.WHITE;
        }
        float angle = hue % 360f;
        if (angle < 0f) {
            angle += 360f;
        }
        if (angle >= 350f || angle < 15f) {
            return saturation < 0.55f && value >= 0.68f ? DyeColor.PINK : DyeColor.RED;
        }
        if (angle < 42f) {
            return value < 0.60f ? DyeColor.BROWN : DyeColor.ORANGE;
        }
        if (angle < 68f) {
            return DyeColor.YELLOW;
        }
        if (angle < 155f) {
            return value < 0.62f ? DyeColor.GREEN : DyeColor.LIME;
        }
        if (angle < 190f) {
            return DyeColor.CYAN;
        }
        if (angle < 222f) {
            return DyeColor.LIGHT_BLUE;
        }
        if (angle < 262f) {
            return DyeColor.BLUE;
        }
        if (angle < 292f) {
            return DyeColor.PURPLE;
        }
        return angle < 325f ? DyeColor.MAGENTA : DyeColor.PINK;
    }

    /** 熔体只在暂存槽内提供颜色，永久颜料记录用于判定是否还可投入染料。 */
    public static int effectivePigmentMask(@Nullable DyeColor base, int pigmentMask) {
        return base == null ? pigmentMask : pigmentMask | (1 << base.getId());
    }

    public static boolean isDyeUnlocked(DyeColor dye, @Nullable DyeColor base, int pigmentMask) {
        return dye == base || (pigmentMask & (1 << dye.getId())) != 0;
    }

    /** 色相条显示该色相上任一饱和度和明度可用的有彩色染料。 */
    public static boolean hueHasUnlocked(float hue, @Nullable DyeColor base, int pigmentMask) {
        DyeColor bright = ownerDye(hue, 1f, 1f);
        if (isDyeUnlocked(bright, base, pigmentMask)) {
            return true;
        }
        return switch (bright) {
            case RED -> isDyeUnlocked(DyeColor.PINK, base, pigmentMask);
            case ORANGE -> isDyeUnlocked(DyeColor.BROWN, base, pigmentMask);
            case LIME -> isDyeUnlocked(DyeColor.GREEN, base, pigmentMask);
            default -> false;
        };
    }

    public static boolean allowsColor(int argb, PlasticMaterial material, @Nullable DyeColor base, int pigmentMask) {
        int unlocked = effectivePigmentMask(base, pigmentMask);
        if (argb == 0 || unlocked == ALL_PIGMENTS) {
            return true;
        }
        if (ARGB.alpha(argb) != 255) {
            return false;
        }
        return isDyeUnlocked(ownerDye(argb), base, pigmentMask)
            || (SHADE_PIGMENTS.get(material).get(argb) & unlocked) != 0;
    }

    public static boolean allows(ImprintPattern pattern, @Nullable ImprintPattern previous, PlasticMaterial material,
                                 @Nullable DyeColor base, int pigmentMask) {
        if (effectivePigmentMask(base, pigmentMask) == ALL_PIGMENTS) {
            return true;
        }
        for (int y = 0; y < pattern.height(); y++) {
            for (int x = 0; x < pattern.width(); x++) {
                int pixel = pattern.argb(x, y);
                if (previous != null && x < previous.width() && y < previous.height() && pixel == previous.argb(x, y)) {
                    continue;
                }
                if (!allowsColor(pixel, material, base, pigmentMask)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Map<PlasticMaterial, Int2IntMap> indexShades() {
        var masks = new EnumMap<PlasticMaterial, Int2IntMap>(PlasticMaterial.class);
        for (PlasticMaterial material : PlasticMaterial.values()) {
            Int2IntMap shades = new Int2IntOpenHashMap();
            for (DyeColor dye : DyeColor.VALUES) {
                for (int level = 0; level < 16; level++) {
                    int argb = shade(material, dye, level);
                    shades.put(argb, shades.get(argb) | (1 << dye.getId()));
                }
            }
            masks.put(material, shades);
        }
        return masks;
    }

    private static Map<PlasticMaterial, PlasticColorPalette> loadPalettes() {
        var palettes = new EnumMap<PlasticMaterial, PlasticColorPalette>(PlasticMaterial.class);
        for (PlasticMaterial material : PlasticMaterial.values()) {
            palettes.put(material, load(material));
        }
        return palettes;
    }

    private static PlasticColorPalette load(PlasticMaterial material) {
        String path = "/assets/anvilcraftplasticraft/" + material.paletteTexture().getPath();
        try (InputStream stream = ImprintPalette.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing imprint palette " + path);
            }
            var image = ImageIO.read(stream);
            if (image == null || image.getWidth() != 16 || image.getHeight() != 16) {
                throw new IllegalStateException("Invalid imprint palette " + path);
            }
            return PlasticColorPalette.fromArgb(16, 16, image.getRGB(0, 0, 16, 16, null, 0, 16));
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read imprint palette " + path, exception);
        }
    }
}
