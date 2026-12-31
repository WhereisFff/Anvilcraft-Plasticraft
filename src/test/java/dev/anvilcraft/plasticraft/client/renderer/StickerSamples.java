package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.StickerSurface;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class StickerSamples {
    static final StickerSurface CUBE = StickerSurface.of(PlasticEntityGeometry.of(Shapes.block()));

    private StickerSamples() {
    }

    static List<EntitySticker> noise(int seed, boolean transparent) {
        var stickers = new ArrayList<EntitySticker>();
        for (var direction : Direction.values()) {
            var normal = Vec3.atLowerCornerOf(direction.getUnitVec3i());
            var center = new Vec3(0.5, 0.5, 0.5).add(normal.scale(0.5));
            var plane = new EntitySticker.Plane(normal, normal.dot(center));
            int[] pixels = new int[16 * 16];
            for (int index = 0; index < pixels.length; index++) {
                pixels[index] = noiseColor(seed, direction, index, transparent);
            }
            var patches = CUBE.paint(plane, plane.project(center), new ImprintPattern(16, 16, pixels));
            stickers.add(new EntitySticker(UUID.randomUUID(), transparent ? PlasticMaterial.CLEAR : PlasticMaterial.UNIVERSAL,
                DyeColor.WHITE, plane, patches));
        }
        return List.copyOf(stickers);
    }

    static int noiseColor(int seed, Direction direction, int index, boolean transparent) {
        int rgb = (seed * 1531 + direction.ordinal() * 257 + index) & 0xFFFFFF;
        rgb = ((rgb ^ (rgb >>> 11)) * 0x45D9F3B) & 0xFFFFFF;
        rgb = ((rgb ^ (rgb >>> 7)) * 0x119DE1F3) & 0xFFFFFF;
        return (transparent ? 0xA0000000 : 0xFF000000) | (rgb ^ (rgb >>> 13));
    }

    static List<EntitySticker> copies(List<EntitySticker> stickers) {
        return stickers.stream().map(sheet -> new EntitySticker(UUID.randomUUID(), sheet.material(), sheet.color(),
            sheet.plane(), sheet.patches())).toList();
    }

    static List<EntitySticker> regions(int count, boolean overlap) {
        var plane = new EntitySticker.Plane(new Vec3(0, 1, 0), 1);
        var stickers = new ArrayList<EntitySticker>();
        for (int index = 0; index < count; index++) {
            int[] pixels = new int[256];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int region = x * 6 / 16 + y * 5 / 16 * 6;
                    if (overlap || count == 1 || index == region) {
                        pixels[y * 16 + x] = noiseColor(index + 1, Direction.UP, y * 16 + x, false);
                    }
                }
            }
            var patches = CUBE.paint(plane, new EntitySticker.Point(0.5, 0.5), new ImprintPattern(16, 16, pixels));
            stickers.add(new EntitySticker(UUID.randomUUID(), PlasticMaterial.UNIVERSAL, DyeColor.WHITE, plane, patches));
        }
        return List.copyOf(stickers);
    }

    static List<EntitySticker> islands(int count) {
        var plane = new EntitySticker.Plane(new Vec3(0, 1, 0), 1);
        var pieces = new ArrayList<EntitySticker>();
        for (int index = 0; index < count; index++) {
            int[] pixels = new int[256];
            for (int island = index; island < 30; island += count) {
                int pixel = island / 6 * 32 + island % 6 * 2;
                pixels[pixel] = noiseColor(19, Direction.UP, pixel, false);
            }
            var patches = CUBE.paint(plane, new EntitySticker.Point(0.5, 0.5), new ImprintPattern(16, 16, pixels));
            pieces.add(new EntitySticker(UUID.randomUUID(), PlasticMaterial.UNIVERSAL, DyeColor.WHITE, plane, patches));
        }
        return List.copyOf(pieces);
    }
}
