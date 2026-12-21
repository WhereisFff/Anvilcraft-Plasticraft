package dev.anvilcraft.plasticraft.client.button;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.sources.PalettedPermutations;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.item.DyeColor;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.resource.JarContentsPackResources;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ButtonCapTextureTest {
    @Test
    void blockAtlasSuppliesEachDyedCapModel() throws IOException {
        var mod = ModList.get().getModFileById(AnvilcraftPlasticraft.MOD_ID);
        var location = new PackLocationInfo(AnvilcraftPlasticraft.MOD_ID, Component.empty(), PackSource.DEFAULT, Optional.empty());
        var pack = new JarContentsPackResources(location, mod.getFile().getContents(), "");
        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack));
             var atlas = resources.openAsReader(Identifier.withDefaultNamespace("atlases/blocks.json"))) {
            var loader = SpriteResourceLoader.create(Set.of());
            var sprites = new HashSet<Identifier>();
            var output = new SpriteSource.Output() {
                @Override
                public void add(Identifier id, SpriteSource.DiscardableLoader supplier) {
                    try (var sprite = supplier.get(loader)) {
                        assertNotNull(sprite, id.toString());
                        sprites.add(sprite.name());
                    }
                }

                @Override
                public void removeAll(Predicate<Identifier> predicate) {
                    sprites.removeIf(predicate);
                }
            };
            for (var entry : JsonParser.parseReader(atlas).getAsJsonObject().getAsJsonArray("sources")) {
                if (entry.getAsJsonObject().get("type").getAsString().equals("minecraft:paletted_permutations")) {
                    PalettedPermutations.MAP_CODEC.codec().parse(JsonOps.INSTANCE, entry).getOrThrow().run(resources, output);
                }
            }
            for (var color : DyeColor.values()) {
                String suffix = color == DyeColor.RED ? "" : "_" + color.getSerializedName();
                var model = AnvilcraftPlasticraft.of("models/block/big_red_button_cap" + suffix + ".json");
                try (var reader = resources.openAsReader(model)) {
                    var slots = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("textures");
                    var texture = Identifier.parse(slots.get("0").getAsString());
                    assertTrue(sprites.remove(texture), model + " 缺少独立的盖子纹理：" + texture);
                }
            }
        }
    }
}
