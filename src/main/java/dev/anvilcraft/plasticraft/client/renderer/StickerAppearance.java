package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.Interner;
import com.google.common.collect.Interners;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import net.minecraft.world.item.DyeColor;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** 物品组件和同步列表以身份命中；新列表只在首次出现时比较其可见内容。 */
final class StickerAppearance<T> {
    private static final Cache<List<EntitySticker>, Set<Chart>> IDENTITIES = CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<List<Sheet>, Set<Chart>> COPIES = CacheBuilder.newBuilder().maximumSize(256).weakValues().build();
    private static final Interner<Set<Chart>> CONTENT = Interners.newWeakInterner();
    private final Cache<Object, T> appearances = CacheBuilder.newBuilder().weakKeys().build();
    private final Function<List<EntitySticker>, T> bake;

    StickerAppearance(Function<List<EntitySticker>, T> bake) {
        this.bake = bake;
    }

    T get(List<EntitySticker> stickers) {
        Object key = identity(stickers);
        T cached = this.appearances.getIfPresent(key);
        if (cached != null) {
            return cached;
        }
        return this.appearances.asMap().computeIfAbsent(key, ignored -> this.bake.apply(stickers));
    }

    static Object identity(List<EntitySticker> stickers) {
        return charts(stickers);
    }

    static List<StickerRaster.Tile> tiles(List<EntitySticker> stickers) {
        return charts(stickers).stream().map(Chart::tile).toList();
    }

    private static Set<Chart> charts(List<EntitySticker> stickers) {
        var known = IDENTITIES.getIfPresent(stickers);
        if (known != null) {
            return known;
        }
        var sheets = stickers.stream().map(sheet -> new Sheet(sheet.material(), sheet.color(), sheet.plane(),
            sheet.patches(), sheet.ink())).toList();
        var result = COPIES.asMap().computeIfAbsent(sheets, ignored -> {
            var surfaces = new LinkedHashSet<Chart>();
            for (var tile : StickerRaster.bake(stickers)) {
                surfaces.add(new Chart(tile, tile.image().origin(), tile.image().texel()));
            }
            return CONTENT.intern(Collections.unmodifiableSet(surfaces));
        });
        IDENTITIES.put(stickers, result);
        return result;
    }

    void clear() {
        this.appearances.invalidateAll();
    }

    void cleanUp() {
        IDENTITIES.cleanUp();
        COPIES.cleanUp();
        this.appearances.cleanUp();
    }

    static void clearContents() {
        IDENTITIES.invalidateAll();
        COPIES.invalidateAll();
    }

    private record Chart(StickerRaster.Tile tile, EntitySticker.Point origin, double texel) {
    }

    private record Sheet(PlasticMaterial material, DyeColor color, EntitySticker.Plane plane, List<EntitySticker.Patch> patches,
                         Optional<EntitySticker.Ink> ink) {
    }
}
