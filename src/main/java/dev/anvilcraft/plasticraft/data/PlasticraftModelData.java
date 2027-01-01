package dev.anvilcraft.plasticraft.data;

import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumBlockModelGenerator;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumItemModelGenerator;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticShape;
import dev.anvilcraft.plasticraft.client.renderer.GranuleRenderer;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteItemTint;
import dev.anvilcraft.plasticraft.client.renderer.StickerItemRenderer;
import dev.anvilcraft.plasticraft.client.renderer.UniversalPlasticItemRenderer;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.block.cauldron.Layered4LevelCauldronBlock;
import dev.dubhe.anvilcraft.client.renderer.item.HasMobBlockItemRenderer;
import dev.dubhe.anvilcraft.util.registrater.ModelProviderUtil;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.client.data.models.model.ModelTemplate;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.properties.conditional.HasComponent;
import net.minecraft.client.renderer.item.properties.numeric.CustomModelDataProperty;
import net.minecraft.client.renderer.item.properties.select.DisplayContext;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.template.ElementBuilder;

import java.util.List;
import java.util.Optional;

/** 集中声明方块与物品模型数据生成器，避免注册表类在专用服务端加载客户端类型。 */
public final class PlasticraftModelData {
    private PlasticraftModelData() {
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrumBlockModelGenerator> poweredMachine(
        String on,
        String off
    ) {
        return (ctx, provider) -> provider.blockStateOutput.accept(MultiVariantGenerator.dispatch(ctx.get())
            .with(PropertyDispatch.initial(PlasticMoldingChamberBlock.POWERED)
                .generate(powered -> BlockModelGenerators.plainVariant(provider.modLoc("block/" + (powered ? on : off)))))
            .with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING));
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrumBlockModelGenerator> existingBlock(
        Identifier model
    ) {
        return (ctx, gen) -> gen.create(ctx.get(), model);
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrumBlockModelGenerator> existingModBlock(
        String path
    ) {
        return (ctx, gen) -> gen.create(ctx.get(), gen.modLoc(path));
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrumBlockModelGenerator> fluid(
        String texture
    ) {
        return (ctx, provider) -> provider.create(
            ctx.get(),
            provider.getBuilder().texture(TextureSlot.PARTICLE, provider.modLoc(texture)).build(ctx.get())
        );
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrumBlockModelGenerator> layeredCauldron(
        String texture
    ) {
        return (ctx, provider) -> {
            boolean translucent = !texture.endsWith("_plastic_melt")
                || texture.endsWith("clear_plastic_melt") || texture.endsWith("elastic_plastic_melt");
            provider.blockStateOutput.accept(MultiVariantGenerator.dispatch(ctx.get())
                .with(PropertyDispatch.initial(Layered4LevelCauldronBlock.LEVEL).generate(level -> {
                    Identifier parent = level == 4 ? provider.mcLoc("block/template_cauldron_full")
                        : Identifier.fromNamespaceAndPath("anvilcraft", "block/template_cauldron_level" + level + "of4");
                    Identifier model = provider.getBuilder().parent(parent)
                        .texture(TextureSlot.BOTTOM, provider.mcLoc("block/cauldron_bottom"))
                        .texture(TextureSlot.CONTENT, provider.modLoc(texture), translucent)
                        .texture(TextureSlot.INSIDE, provider.mcLoc("block/cauldron_inner"))
                        .texture(TextureSlot.PARTICLE, provider.mcLoc("block/cauldron_side"))
                        .texture(TextureSlot.SIDE, provider.mcLoc("block/cauldron_side"))
                        .texture(TextureSlot.TOP, provider.mcLoc("block/cauldron_top"))
                        .build(provider.modLoc("block/" + ctx.getName() + "_level" + level));
                    return BlockModelGenerators.plainVariant(model);
                })));
        };
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrumBlockModelGenerator> plasticBlock(
        PlasticMaterial material
    ) {
        return (ctx, provider) -> {
            Block block = ctx.get();
            String name = ctx.getName();
            if (material.hasColorState()) {
                provider.blockStateOutput.accept(MultiVariantGenerator.dispatch(block)
                    .with(PropertyDispatch.initial(DyeableMaterial.COLOR, AbstractPlasticEntityBlock.MAGNETIZED)
                        .generate((color, magnetic) ->
                            BlockModelGenerators.plainVariant(plasticBlockModel(provider, name, material, color, magnetic)))));
            } else {
                provider.blockStateOutput.accept(MultiVariantGenerator.dispatch(block)
                    .with(PropertyDispatch.initial(AbstractPlasticEntityBlock.MAGNETIZED)
                        .generate(magnetic ->
                            BlockModelGenerators.plainVariant(plasticBlockModel(provider, name, material, DyeColor.WHITE, magnetic)))));
            }
        };
    }

    public static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> existingBlockItem() {
        return (ctx, gen) -> gen.createWithExistingModel(ctx.get(), gen.modLoc("block/" + ctx.getName()));
    }

    public static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> existingItem() {
        return (ctx, gen) -> gen.createWithExistingModel(ctx.get(), gen.modLoc("item/" + ctx.getName()));
    }

    public static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> existingItem(
        String path
    ) {
        return (ctx, gen) -> gen.createWithExistingModel(ctx.get(), gen.modLoc(path));
    }

    public static <T extends BlockItem> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> hasMobBlockItem(
        String modelPath
    ) {
        return (ctx, gen) -> gen.itemModelOutput.accept(ctx.get(), ItemModelUtils.specialModel(
            gen.modLoc(modelPath), new HasMobBlockItemRenderer.Unbaked(ctx.get().getBlock())
        ));
    }

    public static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> plasticItem(
        PlasticMaterial material
    ) {
        return (ctx, generator) -> {
            var base = new ModelTemplate(Optional.of(generator.modLoc("item/plastic")), Optional.empty(), TextureSlot.PARTICLE);
            var model = base.create(ModelLocationUtils.getModelLocation(ctx.get()),
                TextureMapping.particle(new Material(material.sprite(DyeColor.WHITE))), generator.modelOutput);
            generator.itemModelOutput.accept(ctx.get(), ItemModelUtils.specialModel(model, UniversalPlasticItemRenderer.Unbaked.INSTANCE));
        };
    }

    public static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> magneticItem() {
        return (ctx, generator) -> {
            Item item = ctx.get();
            var base = generator.modLoc("item/" + ctx.getName());
            boolean translucent = item == PlasticraftBlocks.RESIN_ANVIL.asItem();
            generator.itemModelOutput.accept(item, ItemModelUtils.rangeSelect(
                new CustomModelDataProperty(0),
                stickerModel(base, translucent),
                ItemModelUtils.override(stickerModel(base.withSuffix("_magnetic"), translucent), 1)
            ));
        };
    }

    public static <T extends Item> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> granule(
        boolean translucent
    ) {
        return (ctx, generator) -> {
            var id = generator.modLoc("item/" + ctx.getName());
            var texture = new TextureMapping().put(TextureSlot.LAYER0, new Material(id, translucent));
            var sprite = ModelTemplates.FLAT_ITEM.create(id, texture, generator.modelOutput);
            var bead = ItemModelUtils.specialModel(generator.modLoc("item/plastic_bead"), GranuleRenderer.Unbaked.INSTANCE);
            generator.itemModelOutput.accept(ctx.get(), ItemModelUtils.select(new DisplayContext(),
                ItemModelUtils.tintedModel(sprite, PlasticPaletteItemTint.INSTANCE),
                ItemModelUtils.when(List.of(
                    ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                ), bead)));
        };
    }

    public static <T extends BucketItem> NonNullBiConsumer<DataGenContext<Item, T>, RegistrumItemModelGenerator> bucket() {
        return (ctx, gen) -> ModelProviderUtil.bucket().accept(
            new DataGenContext<>(ctx::get, ctx.getName(), ctx.getId()), gen
        );
    }

    private static ItemModel.Unbaked stickerModel(Identifier base, boolean translucent) {
        ItemModel.Unbaked model = ItemModelUtils.plainModel(base);
        var painted = translucent ? ItemModelUtils.specialModel(base, new StickerItemRenderer.Unbaked(Optional.of(base)))
            : ItemModelUtils.composite(model, ItemModelUtils.specialModel(base, StickerItemRenderer.Unbaked.INSTANCE));
        return ItemModelUtils.conditional(
            new HasComponent(PlasticraftDataComponents.ENTITY_STICKERS.get(), false),
            painted,
            model
        );
    }

    private static Identifier plasticBlockModel(
        RegistrumBlockModelGenerator provider,
        String name,
        PlasticMaterial material,
        DyeColor color,
        boolean magnetic
    ) {
        Identifier model = provider.modLoc("block/" + name + "_" + color.getName());
        Identifier sprite = magnetic ? material.magneticSprite(color) : material.sprite(color);
        TextureSlot plastic = TextureSlot.create("plastic");
        var builder = provider.getBuilder().texture(TextureSlot.PARTICLE, sprite, material.isTransparent())
            .texture(plastic, sprite, material.isTransparent());
        if (magnetic) {
            return builder.parent(model).build(model.withSuffix("_magnetic"));
        }
        return builder.transformTemplate(template -> {
            template.element(element -> plasticCube(element, plastic, 0, 16));
            if (material == PlasticMaterial.ELASTIC) {
                template.element(element -> plasticCube(element, plastic, 2, 14));
            }
        }).build(model);
    }

    private static void plasticCube(ElementBuilder cube, TextureSlot plastic, int min, int max) {
        cube.from(min, min, min).to(max, max, max).allFaces((direction, face) -> {
            var region = UniversalPlasticShape.uv(direction);
            var layout = UniversalPlasticShape.TEXTURE_LAYOUT;
            face.texture(plastic).uvs(
                region.modelU0(layout.atlasWidth()), region.modelV0(layout.atlasHeight()),
                region.modelU1(layout.atlasWidth()), region.modelV1(layout.atlasHeight())
            );
        });
    }
}
