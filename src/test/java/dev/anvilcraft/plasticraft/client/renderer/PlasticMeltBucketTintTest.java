package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.lib.v2.registrum.util.CreativeVariantPickerRegistry;
import dev.anvilcraft.plasticraft.item.CreativeColorVariantItem;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PlasticMeltBucketTintTest {
    @Test
    void meltBucketsExposeColoredFluidStacks() throws Exception {
        ResourceManager rm = new ResourceManager() {
            @Override
            public Set<String> getNamespaces() {
                return Set.of("anvilcraftplasticraft");
            }

            @Override
            public List<Resource> getResourceStack(ResourceLocation location) {
                return getResource(location).map(List::of).orElse(List.of());
            }

            @Override
            public Map<ResourceLocation, Resource> listResources(String path, Predicate<ResourceLocation> filter) {
                return Map.of();
            }

            @Override
            public Map<ResourceLocation, List<Resource>> listResourceStacks(String path, Predicate<ResourceLocation> filter) {
                return Map.of();
            }

            @Override
            public Stream<PackResources> listPacks() {
                return Stream.empty();
            }

            @Override
            public Optional<Resource> getResource(ResourceLocation location) {
                String path = "/assets/" + location.getNamespace() + "/" + location.getPath();
                if (PlasticMeltBucketTintTest.class.getResource(path) == null) {
                    return Optional.empty();
                }
                return Optional.of(new Resource(null, () -> {
                    InputStream in = PlasticMeltBucketTintTest.class.getResourceAsStream(path);
                    if (in == null) {
                        throw new java.io.FileNotFoundException(path);
                    }
                    return in;
                }));
            }
        };
        PlasticPaletteTintManager.INSTANCE.onResourceManagerReload(rm);

        for (PlasticMaterial material : PlasticMaterial.values()) {

            ItemStack base = material.bucket().getDefaultInstance();
            List<ItemStack> pickerVariants = CreativeVariantPickerRegistry.createVariants(base).orElseThrow();
            assertEquals(16, pickerVariants.size(), material + " picker variant count");

            var ext = new UniversalPlasticMeltFluidExtension(
                material,
                material.paletteTexture(),
                !material.isTransparent(),
                material == PlasticMaterial.CLEAR ? 0x99E7F6FF : material == PlasticMaterial.ELASTIC ? 0x99FFFFFF : 0xFFFFFFFF
            );
            int whiteTint = ext.getTintColor(FluidUtil.getFluidContained(pickerVariants.getFirst()).orElseThrow());
            for (int i = 0; i < pickerVariants.size(); i++) {
                ItemStack variant = pickerVariants.get(i);
                DyeColor expected = CreativeColorVariantItem.CREATIVE_COLOR_ORDER.get(i);
                assertEquals(expected, PlasticMeltColor.get(variant), material + " picker color " + expected);
                var handler = variant.getCapability(Capabilities.FluidHandler.ITEM);
                assertNotNull(handler, material + " handler");
                FluidStack contained = FluidUtil.getFluidContained(variant).orElseThrow();
                assertFalse(contained.isEmpty(), material + " contained empty");
                assertEquals(material.melt(), contained.getFluid(), material + " fluid");
                assertEquals(expected, PlasticMeltColor.get(contained), material + " fluid color " + expected);
                int tint = ext.getTintColor(contained);
                if (expected == DyeColor.RED || expected == DyeColor.BLUE || expected == DyeColor.WHITE) {
                    System.out.printf("MATERIAL=%s COLOR=%s TINT=0x%08X%n", material, expected, tint);
                }
                if (expected != DyeColor.WHITE) {
                    assertNotEquals(whiteTint, tint, material + " tint for " + expected);
                }
            }
        }
    }
}
