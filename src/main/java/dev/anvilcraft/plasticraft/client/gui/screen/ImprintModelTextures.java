package dev.anvilcraft.plasticraft.client.gui.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.DecoratedPotPatterns;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import javax.imageio.stream.MemoryCacheImageInputStream;

final class ImprintModelTextures {
    private final Minecraft client = Minecraft.getInstance();
    private final Map<ResourceLocation, Texture> sprites = new LinkedHashMap<>();

    List<Texture> find(ItemStack stack) {
        Set<ResourceLocation> roots = new LinkedHashSet<>();
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        ResourceLocation itemModel = item.withPrefix("item/");
        roots.add(itemModel);
        collectModels(read(itemModel.withPath(path -> "models/" + path + ".json")), roots);
        if (stack.getItem() instanceof BlockItem blockItem) {
            var block = blockItem.getBlock();
            var state = block.defaultBlockState();
            collectQuads(client.getBlockRenderer().getBlockModel(state), state);
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            collectModels(read(id.withPath(path -> "blockstates/" + path + ".json")), roots);
        }
        var model = client.getItemRenderer().getModel(stack, client.level, client.player, 0);
        for (var pass : model.getRenderPasses(stack, false)) {
            collectQuads(pass, null);
        }
        addSpecial(stack);
        var atlas = client.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        for (ResourceLocation sprite : declaredSprites(roots, id -> read(id.withPath(path -> "models/" + path + ".json")))) {
            add(atlas.apply(sprite));
        }
        add(model.getParticleIcon());
        return List.copyOf(sprites.values());
    }

    private void collectQuads(BakedModel model, @Nullable BlockState state) {
        for (Direction side : Direction.values()) {
            model.getQuads(state, side, RandomSource.create(42)).forEach(quad -> add(quad.getSprite()));
        }
        model.getQuads(state, null, RandomSource.create(42)).forEach(quad -> add(quad.getSprite()));
    }

    static Set<ResourceLocation> declaredSprites(Set<ResourceLocation> roots, Function<ResourceLocation, @Nullable JsonObject> readModel) {
        // 烘焙物品只暴露当前状态，方块变体和物品条件模型的其它贴图从生效的资源包补全。
        Set<ResourceLocation> result = new LinkedHashSet<>();
        Map<ResourceLocation, Map<String, String>> models = new HashMap<>();
        for (ResourceLocation root : roots) {
            Map<String, String> bindings = modelTextures(root, new HashSet<>(), models, readModel);
            for (String value : bindings.values()) {
                if (value.startsWith("#")) {
                    continue;
                }
                ResourceLocation sprite = ResourceLocation.tryParse(value);
                if (sprite != null) {
                    result.add(sprite);
                }
            }
        }
        return result;
    }

    private void add(TextureAtlasSprite sprite) {
        ResourceLocation id = sprite.contents().name();
        if (!id.equals(MissingTextureAtlasSprite.getLocation()) && sprite.contents().width() <= ImprintTextureBrowser.MAX_IMAGE
            && sprite.contents().height() <= ImprintTextureBrowser.MAX_IMAGE) {
            sprites.computeIfAbsent(id, key -> {
                int firstFrame = sprite.contents().getUniqueFrames().findFirst().orElseThrow();
                return new Texture(key, sprite.contents().width(), sprite.contents().height(),
                    sprite, (x, y) -> FastColor.ABGR32.fromArgb32(sprite.getPixelRGBA(firstFrame, x, y)));
            });
        }
    }

    static void collectModels(@Nullable JsonElement node, Set<ResourceLocation> roots) {
        if (node == null) {
            return;
        }
        if (node.isJsonArray()) {
            node.getAsJsonArray().forEach(child -> collectModels(child, roots));
        } else if (node.isJsonObject()) {
            JsonObject object = node.getAsJsonObject();
            object.entrySet().forEach(entry -> {
                JsonElement child = entry.getValue();
                if ((entry.getKey().equals("model") || entry.getKey().equals("base")) && child.isJsonPrimitive()) {
                    ResourceLocation id = ResourceLocation.tryParse(child.getAsString());
                    if (id != null) {
                        roots.add(id);
                    }
                } else {
                    collectModels(child, roots);
                }
            });
        }
    }

    private void addSpecial(ItemStack stack) {
        var patterns = stack.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
        if (stack.is(Items.SHIELD)) {
            add((patterns.layers().isEmpty() && !stack.has(DataComponents.BASE_COLOR)
                ? ModelBakery.NO_PATTERN_SHIELD : ModelBakery.SHIELD_BASE).sprite());
            patterns.layers().forEach(layer -> add(Sheets.getShieldMaterial(layer.pattern()).sprite()));
        }
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return;
        }
        var block = blockItem.getBlock();
        if (block instanceof AbstractSkullBlock skull) {
            var profile = stack.get(DataComponents.PROFILE);
            addResource(skull.getType() == SkullBlock.Types.PLAYER && profile != null
                ? DefaultPlayerSkin.get(profile.gameProfile()).texture()
                : SkullBlockRenderer.SKIN_BY_TYPE.get(skull.getType()));
        } else if (block instanceof BedBlock bed) {
            add(Sheets.BED_TEXTURES[bed.getColor().getId()].sprite());
        } else if (block instanceof ShulkerBoxBlock shulker) {
            var color = shulker.getColor();
            add((color == null ? Sheets.DEFAULT_SHULKER_TEXTURE_LOCATION : Sheets.SHULKER_TEXTURE_LOCATION.get(color.getId())).sprite());
        } else if (block instanceof SignBlock sign) {
            add((sign instanceof CeilingHangingSignBlock ? Sheets.getHangingSignMaterial(sign.type())
                : Sheets.getSignMaterial(sign.type())).sprite());
        } else if (block instanceof AbstractBannerBlock) {
            add(Sheets.BANNER_BASE.sprite());
            patterns.layers().forEach(layer -> add(Sheets.getBannerMaterial(layer.pattern()).sprite()));
        } else if (block == Blocks.DECORATED_POT) {
            add(Sheets.DECORATED_POT_BASE.sprite());
            add(Sheets.DECORATED_POT_SIDE.sprite());
            for (var decoration : stack.getOrDefault(DataComponents.POT_DECORATIONS, PotDecorations.EMPTY).ordered()) {
                var material = Sheets.getDecoratedPotMaterial(DecoratedPotPatterns.getPatternFromItem(decoration));
                if (material != null) {
                    add(material.sprite());
                }
            }
        } else if (block == Blocks.ENDER_CHEST) {
            add(Sheets.ENDER_CHEST_LOCATION.sprite());
        } else if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST) {
            boolean trapped = block == Blocks.TRAPPED_CHEST;
            add((trapped ? Sheets.CHEST_TRAP_LOCATION : Sheets.CHEST_LOCATION).sprite());
            add((trapped ? Sheets.CHEST_TRAP_LOCATION_LEFT : Sheets.CHEST_LOCATION_LEFT).sprite());
            add((trapped ? Sheets.CHEST_TRAP_LOCATION_RIGHT : Sheets.CHEST_LOCATION_RIGHT).sprite());
        }
    }

    private void addResource(@Nullable ResourceLocation file) {
        if (file == null || sprites.containsKey(file)) {
            return;
        }
        var resource = client.getResourceManager().getResource(file);
        if (resource.isPresent()) {
            try (var stream = resource.get().open(); var input = new MemoryCacheImageInputStream(stream)) {
                var loaded = ImprintTextureBrowser.readImage(input);
                int width = loaded.width();
                int[] pixels = loaded.preview().getRGB(0, 0, width, loaded.height(), null, 0, width);
                sprites.put(file, new Texture(file, width, loaded.height(), null, (x, y) -> pixels[y * width + x]));
            } catch (IOException exception) {
                AnvilcraftPlasticraft.LOGGER.warn("读取特殊模型贴图 {} 失败", file, exception);
            }
        }
    }

    record Texture(ResourceLocation id, int width, int height, @Nullable TextureAtlasSprite sprite, IntBinaryOperator pixels) {
        int pixel(int x, int y) {
            return pixels.applyAsInt(x, y);
        }

        void draw(GuiGraphics graphics, int x, int y, int w, int h) {
            if (sprite == null) {
                MoldingGuiGraphics.withAlphaBlend(() -> graphics.blit(id, x, y, 0, 0, w, h, w, h));
            } else {
                MoldingGuiGraphics.withAlphaBlend(() -> graphics.blit(x, y, 0, w, h, sprite));
            }
        }
    }

    private static Map<String, String> modelTextures(ResourceLocation id, Set<ResourceLocation> parents,
                                                     Map<ResourceLocation, Map<String, String>> models,
                                                     Function<ResourceLocation, @Nullable JsonObject> readModel) {
        Map<String, String> cached = models.get(id);
        if (cached != null) {
            return cached;
        }
        if (!parents.add(id)) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        JsonObject json = readModel.apply(id);
        if (json != null) {
            if (json.has("parent") && json.get("parent").isJsonPrimitive()) {
                ResourceLocation parent = ResourceLocation.tryParse(json.get("parent").getAsString());
                if (parent != null) {
                    result.putAll(modelTextures(parent, parents, models, readModel));
                }
            }
            if (json.has("textures") && json.get("textures").isJsonObject()) {
                json.getAsJsonObject("textures").entrySet().forEach(entry -> {
                    JsonElement material = entry.getValue();
                    if (material.isJsonObject()) {
                        material = material.getAsJsonObject().get("sprite");
                    }
                    if (material != null && material.isJsonPrimitive()) {
                        result.put(entry.getKey(), material.getAsString());
                    }
                });
            }
        }
        models.put(id, result);
        return result;
    }

    private @Nullable JsonObject read(ResourceLocation file) {
        var resource = client.getResourceManager().getResource(file);
        if (resource.isEmpty()) {
            return null;
        }
        try (var reader = resource.get().openAsReader()) {
            JsonElement result = JsonParser.parseReader(reader);
            return result.isJsonObject() ? result.getAsJsonObject() : null;
        } catch (IOException | JsonParseException exception) {
            AnvilcraftPlasticraft.LOGGER.warn("读取压印模型资源 {} 失败", file, exception);
            return null;
        }
    }
}
