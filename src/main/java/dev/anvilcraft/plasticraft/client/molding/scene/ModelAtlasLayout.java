package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** 视口和制品共享单帧的图集位置。每张图留出一圈边缘像素，左上角留给无贴图表面。 */
public record ModelAtlasLayout(int width, int height, List<Region> regions) {
    public static final ModelAtlasLayout EMPTY = new ModelAtlasLayout(1, 1, List.of());

    public static ModelAtlasLayout of(MoldingTextures textures) {
        if (textures.isEmpty()) {
            return EMPTY;
        }
        var images = textures.images();
        int total = 0;
        int widest = 1;
        for (var image : images) {
            total += (image.width() + 2) * (image.height() + 2);
            widest = Math.max(widest, image.width() + 2);
        }
        int width = Math.max(widest, (int) Math.ceil(Math.sqrt(total)));
        Region[] regions = new Region[images.size()];
        var order = IntStream.range(0, images.size()).boxed()
            .sorted(Comparator.comparingInt((Integer index) -> images.get(index).height()).reversed()).toList();
        int x = 0;
        int y = 1;
        int rowHeight = 0;
        for (int index : order) {
            var image = images.get(index);
            if (x + image.width() + 2 > width) {
                x = 0;
                y += rowHeight;
                rowHeight = 0;
            }
            regions[index] = new Region(x + 1, y + 1, image.width(), image.height());
            x += image.width() + 2;
            rowHeight = Math.max(rowHeight, image.height() + 2);
        }
        return new ModelAtlasLayout(width, y + rowHeight, List.copyOf(Arrays.asList(regions)));
    }

    public float u(int index, float u) {
        if (index < 0) {
            return 0.5f / this.width;
        }
        Region region = this.regions.get(index);
        return (region.x + Math.clamp(u, 0, 1) * region.width) / this.width;
    }

    public float v(int index, float v) {
        if (index < 0) {
            return 0.5f / this.height;
        }
        Region region = this.regions.get(index);
        return (region.y + Math.clamp(v, 0, 1) * region.height) / this.height;
    }

    /** 图集里单帧的有效区域，不含扩边。 */
    public record Region(int x, int y, int width, int height) {
    }
}
