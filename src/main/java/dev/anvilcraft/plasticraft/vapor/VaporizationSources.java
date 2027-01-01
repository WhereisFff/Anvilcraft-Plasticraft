package dev.anvilcraft.plasticraft.vapor;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 大型炼药锅气化方法的全局注册表。 */
public final class VaporizationSources {
    private static final Map<ResourceLocation, VaporizationSource> SOURCES = new LinkedHashMap<>();
    private static volatile List<VaporizationSource> ordered = List.of();

    private VaporizationSources() {
    }

    public static synchronized void register(VaporizationSource source) {
        Objects.requireNonNull(source, "source");
        ResourceLocation id = Objects.requireNonNull(source.id(), "source.id()");
        if (SOURCES.putIfAbsent(id, source) != null) {
            throw new IllegalArgumentException("A vaporization source is already registered as " + id);
        }
        List<VaporizationSource> result = new ArrayList<>(SOURCES.values());
        result.sort(Comparator.comparingInt(VaporizationSource::priority).reversed()
            .thenComparing(entry -> entry.id().toString()));
        ordered = List.copyOf(result);
    }

    public static List<VaporizationSource> getSources() {
        return ordered;
    }
}
