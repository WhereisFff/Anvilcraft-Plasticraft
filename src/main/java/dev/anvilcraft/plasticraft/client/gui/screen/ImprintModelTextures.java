package dev.anvilcraft.plasticraft.client.gui.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SkullBlock;
import org.jspecify.annotations.Nullable;

import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;

final class ImprintModelTextures {
    private final Minecraft client = Minecraft.getInstance();
    private final Map<Identifier, Texture> sprites = new LinkedHashMap<>();

    List<Texture> find(ItemStack stack) {
        SubmittedTextures submitted = new SubmittedTextures();
        if (stack.getItem() instanceof BlockItem blockItem) {
            var state = blockItem.getBlock().defaultBlockState();
            var block = new BlockModelRenderState();
            client.getBlockModelResolver().update(block, state, DisplayRenderer.BLOCK_DISPLAY_CONTEXT);
            block.submit(new PoseStack(), submitted, 0, 0, 0);
            for (var command : submitted.collector.getBlockModelSubmits()) {
                for (var part : command.modelParts()) {
                    for (Direction side : Direction.values()) {
                        part.getQuads(side).forEach(quad -> add(quad.materialInfo().sprite()));
                    }
                    part.getQuads(null).forEach(quad -> add(quad.materialInfo().sprite()));
                }
            }
        }
        var item = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.GUI, client.level, client.player, 0);
        item.submit(new PoseStack(), submitted, 0, 0, 0);
        for (var command : submitted.collector.getItemSubmits()) {
            for (var quad : command.quads()) {
                add(quad.materialInfo().sprite());
            }
        }
        Set<Identifier> roots = new LinkedHashSet<>();
        Set<JsonObject> special = new LinkedHashSet<>();
        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        if (model != null) {
            collectModels(read(model.withPath(path -> "items/" + path + ".json")), roots, special);
        }
        if (stack.getItem() instanceof BlockItem blockItem) {
            Identifier block = BuiltInRegistries.BLOCK.getKey(blockItem.getBlock());
            collectModels(read(block.withPath(path -> "blockstates/" + path + ".json")), roots, special);
        }
        special.forEach(node -> addSpecial(node, stack));
        TextureAtlas blocks = client.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        TextureAtlas items = client.getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS);
        for (Identifier sprite : declaredSprites(roots, id -> read(id.withPath(path -> "models/" + path + ".json")))) {
            add(blocks.getSprite(sprite));
            add(items.getSprite(sprite));
        }
        var particle = item.pickParticleMaterial(RandomSource.create(0));
        if (particle != null) {
            add(particle.sprite());
        }
        return List.copyOf(sprites.values());
    }

    static Set<Identifier> declaredSprites(Set<Identifier> roots, Function<Identifier, @Nullable JsonObject> readModel) {
        // 烘焙物品只暴露当前状态，方块变体和物品条件模型的其它贴图从生效的资源包补全。
        Set<Identifier> result = new LinkedHashSet<>();
        Map<Identifier, Map<String, String>> models = new HashMap<>();
        for (Identifier root : roots) {
            Map<String, String> bindings = modelTextures(root, new HashSet<>(), models, readModel);
            for (String value : bindings.values()) {
                if (value.startsWith("#")) {
                    continue;
                }
                Identifier sprite = Identifier.tryParse(value);
                if (sprite != null) {
                    result.add(sprite);
                }
            }
        }
        return result;
    }

    private void add(TextureAtlasSprite sprite) {
        Identifier id = sprite.contents().name();
        if (!id.equals(MissingTextureAtlasSprite.getLocation()) && sprite.contents().width() <= ImprintTextureBrowser.MAX_IMAGE
            && sprite.contents().height() <= ImprintTextureBrowser.MAX_IMAGE) {
            sprites.computeIfAbsent(id, key -> {
                int firstFrame = sprite.contents().getUniqueFrames().getInt(0);
                return new Texture(key, sprite.contents().width(), sprite.contents().height(),
                    sprite, (x, y) -> sprite.getPixelRGBA(firstFrame, x, y));
            });
        }
    }

    static void collectModels(@Nullable JsonElement node, Set<Identifier> roots, Set<JsonObject> special) {
        if (node == null) {
            return;
        }
        if (node.isJsonArray()) {
            node.getAsJsonArray().forEach(child -> collectModels(child, roots, special));
        } else if (node.isJsonObject()) {
            JsonObject object = node.getAsJsonObject();
            if (Identifier.withDefaultNamespace("special").equals(identifier(object, "type"))
                && object.has("model") && object.get("model").isJsonObject()) {
                special.add(object.getAsJsonObject("model"));
            }
            object.entrySet().forEach(entry -> {
                JsonElement child = entry.getValue();
                if ((entry.getKey().equals("model") || entry.getKey().equals("base")) && child.isJsonPrimitive()) {
                    Identifier id = Identifier.tryParse(child.getAsString());
                    if (id != null) {
                        roots.add(id);
                    }
                } else {
                    collectModels(child, roots, special);
                }
            });
        }
    }

    private static @Nullable Identifier identifier(JsonObject object, String field) {
        return object.has(field) && object.get(field).isJsonPrimitive() ? Identifier.tryParse(object.get(field).getAsString()) : null;
    }

    private void addSpecial(JsonObject node, ItemStack stack) {
        Identifier type = identifier(node, "type");
        if (type == null || !type.getNamespace().equals("minecraft")) {
            return;
        }
        Identifier texture = identifier(node, "texture");
        if (type.getPath().equals("head")) {
            if (texture != null) {
                addResource(texture.withPath(path -> "textures/entity/" + path + ".png"));
            } else if (node.has("kind") && node.get("kind").isJsonPrimitive()) {
                var kind = SkullBlock.Type.TYPES.get(node.get("kind").getAsString());
                if (kind != null) {
                    addResource(SkullBlockRenderer.SKIN_BY_TYPE.get(kind));
                }
            }
        } else if (type.getPath().equals("player_head")) {
            var profile = stack.get(DataComponents.PROFILE);
            addResource(profile == null ? DefaultPlayerSkin.getDefaultTexture()
                : DefaultPlayerSkin.get(profile.partialProfile()).with(profile.skinPatch()).body().texturePath());
        } else if (texture != null) {
            specialSprites(type, texture, (atlas, sprite) -> add(client.getAtlasManager().getAtlasOrThrow(atlas).getSprite(sprite)));
        }
    }

    static void specialSprites(Identifier type, Identifier texture, BiConsumer<Identifier, Identifier> output) {
        switch (type.getPath()) {
            case "chest" -> {
                Identifier chest = texture.withPrefix("entity/chest/");
                output.accept(AtlasIds.CHESTS, chest);
                output.accept(AtlasIds.CHESTS, chest.withSuffix("_left"));
                output.accept(AtlasIds.CHESTS, chest.withSuffix("_right"));
            }
            case "bed" -> output.accept(AtlasIds.BEDS, texture.withPrefix("entity/bed/"));
            case "shulker_box" -> output.accept(AtlasIds.SHULKER_BOXES, texture.withPrefix("entity/shulker/"));
            case "standing_sign" -> output.accept(AtlasIds.SIGNS, texture.withPrefix("entity/signs/"));
            case "hanging_sign" -> output.accept(AtlasIds.SIGNS, texture.withPrefix("entity/signs/hanging/"));
            default -> {
            }
        }
    }

    private void addResource(@Nullable Identifier file) {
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

    // 箱子、床和带图案的盾牌等由特殊渲染器直接提交模型，烘焙四边形中没有这些贴图。
    private final class SubmittedTextures extends SubmitNodeStorage {
        private final SubmitNodeCollection collector = new SubmitNodeCollection(this) {
            @Override
            public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay,
                                        int tint, @Nullable TextureAtlasSprite sprite, int outline,
                                        ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
                if (sprite != null) {
                    add(sprite);
                }
            }

            @Override
            public void submitModelPart(ModelPart part, PoseStack pose, RenderType type, int light, int overlay,
                                        @Nullable TextureAtlasSprite sprite, boolean sheeted, boolean foil, int tint,
                                        ModelFeatureRenderer.@Nullable CrumblingOverlay breaking, int outline) {
                if (sprite != null) {
                    add(sprite);
                }
            }
        };

        @Override
        public SubmitNodeCollection order(int order) {
            return collector;
        }
    }

    record Texture(Identifier id, int width, int height, @Nullable TextureAtlasSprite sprite, IntBinaryOperator pixels) {
        int pixel(int x, int y) {
            return pixels.applyAsInt(x, y);
        }

        void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
            if (sprite == null) {
                graphics.blit(id, x, y, x + w, y + h, 0, 1, 0, 1);
            } else {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
            }
        }
    }

    private static Map<String, String> modelTextures(Identifier id, Set<Identifier> parents,
                                                     Map<Identifier, Map<String, String>> models,
                                                     Function<Identifier, @Nullable JsonObject> readModel) {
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
                Identifier parent = Identifier.tryParse(json.get("parent").getAsString());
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

    private @Nullable JsonObject read(Identifier file) {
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
