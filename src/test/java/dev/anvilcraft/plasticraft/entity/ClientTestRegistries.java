package dev.anvilcraft.plasticraft.entity;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;

import java.util.List;

final class ClientTestRegistries {
    static final RegistryAccess ACCESS = registries();

    private ClientTestRegistries() {
    }

    private static RegistryAccess registries() {
        var lookup = VanillaRegistries.createWorldLookup();
        return new RegistryAccess.ImmutableRegistryAccess(List.of(
            BuiltInRegistries.ITEM, BuiltInRegistries.FLUID,
            copy(lookup, Registries.DIMENSION_TYPE), copy(lookup, Registries.BIOME), copy(lookup, Registries.DAMAGE_TYPE)
        ));
    }

    private static <T> Registry<T> copy(HolderLookup.Provider lookup, ResourceKey<Registry<T>> key) {
        var registry = new MappedRegistry<>(key, Lifecycle.stable());
        lookup.lookupOrThrow(key).listElements().forEach(entry -> Registry.register(registry, entry.key(), entry.value()));
        return registry.freeze();
    }
}
