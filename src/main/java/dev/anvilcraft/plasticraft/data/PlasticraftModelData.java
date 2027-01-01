package dev.anvilcraft.plasticraft.data;

import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.providers.RegistrumBlockstateProvider;
import dev.anvilcraft.lib.v2.registrum.providers.RegistrumItemModelProvider;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticShape;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.block.Layered4LevelCauldronBlock;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.ModelProvider;

/** 只在生成资源时访问客户端模型构造器，避免注册方块时加载渲染类型。 */
public final class PlasticraftModelData {
    private PlasticraftModelData() {
    }

    public static void poweredMachine(RegistrumBlockstateProvider provider, Block block, String on, String off) {
        // 只切换机身的供电外观，屏幕由方块实体绘制。
        ModelFile powered = provider.models().getExistingFile(provider.modLoc("block/" + on));
        ModelFile unpowered = provider.models().getExistingFile(provider.modLoc("block/" + off));
        provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
            .modelFile(state.getValue(BlockStateProperties.POWERED) ? powered : unpowered)
            .rotationY(((int) state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
            .build());
    }

    public static void region(RegistrumBlockstateProvider provider, Block block, String name) {
        provider.simpleBlock(block, provider.models().getBuilder(name));
    }

    public static void resin(RegistrumBlockstateProvider provider, Block block) {
        provider.simpleBlock(block, provider.models().getExistingFile(provider.modLoc("block/high_viscosity_resin")));
    }

    public static void existingBlockItem(RegistrumItemModelProvider provider, String name, String parent) {
        provider.withExistingParent(name, provider.modLoc("block/" + parent));
    }

    public static void fluid(RegistrumBlockstateProvider provider, Block block, String name, String textureName) {
        ResourceLocation texture = provider.modLoc("fluid/" + textureName);
        if (textureName.endsWith("_plastic_melt")) {
            provider.models().existingFileHelper.trackGenerated(texture, ModelProvider.TEXTURE);
        }
        provider.simpleBlock(block, provider.models().getBuilder(name).texture("particle", texture));
    }

    public static void layeredCauldron(RegistrumBlockstateProvider provider, Block block, String name, String texture) {
        ModelFile[] models = layeredCauldronModels(provider, name, texture);
        provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
            .modelFile(models[state.getValue(Layered4LevelCauldronBlock.LEVEL) - 1])
            .build());
    }

    public static void granule(RegistrumItemModelProvider provider, DataGenContext<Item, ?> context, boolean translucent) {
        ResourceLocation texture = provider.modLoc("item/" + context.getName());
        provider.existingFileHelper.trackGenerated(texture, ModelProvider.TEXTURE);
        var model = provider.generated(context, texture);
        if (translucent) {
            model.renderType("minecraft:translucent");
        }
    }

    public static void plasticItem(RegistrumItemModelProvider provider, String name) {
        var base = provider.getBuilder(name).parent(new ModelFile.UncheckedModelFile(
            ResourceLocation.withDefaultNamespace("builtin/entity")
        ));
        addUniversalPlasticItemTransforms(base);
    }

    /** 为通用塑料物品固定标准显示变换，避免掉落物按一格实体原尺寸渲染。 */
    private static void addUniversalPlasticItemTransforms(ModelBuilder<?> model) {
        model.transforms()
            .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                .rotation(75f, 45f, 0f)
                .translation(0f, 2.5F, 0f)
                .scale(0.375F)
                .end()
            .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                .rotation(75f, 45f, 0f)
                .translation(0f, 2.5F, 0f)
                .scale(0.375F)
                .end()
            .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                .rotation(0f, 45f, 0f)
                .scale(0.4F)
                .end()
            .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                .rotation(0f, -135f, 0f)
                .scale(0.4F)
                .end()
            .transform(ItemDisplayContext.GROUND)
                .translation(0f, 3f, 0f)
                .scale(0.25F)
                .end()
            .transform(ItemDisplayContext.GUI)
                .rotation(30f, -45f, 0f)
                .scale(0.625F)
                .end()
            .transform(ItemDisplayContext.FIXED)
                .scale(0.5F)
                .end()
            .end();
    }

    private static ModelFile[] layeredCauldronModels(
        RegistrumBlockstateProvider provider,
        String name,
        String contentTexture
    ) {
        if (contentTexture.endsWith("_plastic_melt")) {
            provider.models().existingFileHelper.trackGenerated(
                provider.modLoc(contentTexture),
                ModelProvider.TEXTURE
            );
        }
        String renderType = contentTexture.equals("fluid/clear_plastic_melt")
            || contentTexture.equals("fluid/elastic_plastic_melt")
            ? "minecraft:translucent"
            : contentTexture.endsWith("_plastic_melt")
                ? "minecraft:cutout"
                : "minecraft:translucent";
        ModelFile[] models = new ModelFile[4];
        for (int level = 1; level <= 4; level++) {
            String parent = level == 4
                ? "minecraft:block/template_cauldron_full"
                : "anvilcraft:block/template_cauldron_level" + level + "of4";
            models[level - 1] = provider.models()
                .getBuilder(name + "_level" + level)
                .parent(new ModelFile.UncheckedModelFile(parent))
                .texture("bottom", "minecraft:block/cauldron_bottom")
                .texture("content", "anvilcraftplasticraft:" + contentTexture)
                .texture("inside", "minecraft:block/cauldron_inner")
                .texture("particle", "minecraft:block/cauldron_side")
                .texture("side", "minecraft:block/cauldron_side")
                .texture("top", "minecraft:block/cauldron_top")
                .renderType(renderType);
        }
        return models;
    }

    public static void plasticBlock(
        RegistrumBlockstateProvider provider,
        Block block,
        String name,
        PlasticMaterial material
    ) {
        // 每种塑料都按十六种熔体颜色烘焙模型，几何与确定性 UV 由公共形状定义提供。
        int modelCount = material.hasColorState() ? DyeColor.values().length : 1;
        ModelFile[] models = new ModelFile[modelCount];
        ModelFile[] magneticModels = new ModelFile[modelCount];
        for (DyeColor color : material.hasColorState() ? DyeColor.values() : new DyeColor[]{DyeColor.WHITE}) {
            ResourceLocation sprite = material.sprite(color);
            provider.models().existingFileHelper.trackGenerated(sprite, ModelProvider.TEXTURE);
            var model = provider.models()
                .getBuilder(name + "_" + color.getName())
                .texture("particle", sprite)
                .texture("plastic", sprite);
            if (material.isTransparent()) {
                model.renderType("minecraft:translucent");
            }
            var element = model.element().from(0f, 0f, 0f).to(16f, 16f, 16f);
            for (Direction direction : Direction.values()) {
                var region = UniversalPlasticShape.uv(direction);
                element.face(direction)
                    .uvs(
                        region.modelU0(UniversalPlasticShape.TEXTURE_LAYOUT.atlasWidth()),
                        region.modelV0(UniversalPlasticShape.TEXTURE_LAYOUT.atlasHeight()),
                        region.modelU1(UniversalPlasticShape.TEXTURE_LAYOUT.atlasWidth()),
                        region.modelV1(UniversalPlasticShape.TEXTURE_LAYOUT.atlasHeight())
                    )
                    .texture("#plastic")
                    .end();
            }
            element.end();
            if (material == PlasticMaterial.ELASTIC) {
                // 弹性塑料的内芯与半透明外壳间隔两个像素，保留树脂制品的双层轮廓。
                var inner = model.element().from(2f, 2f, 2f).to(14f, 14f, 14f);
                for (Direction direction : Direction.values()) {
                    var region = UniversalPlasticShape.uv(direction);
                    inner.face(direction)
                        .uvs(
                            region.modelU0(UniversalPlasticShape.TEXTURE_LAYOUT.atlasWidth()),
                            region.modelV0(UniversalPlasticShape.TEXTURE_LAYOUT.atlasHeight()),
                            region.modelU1(UniversalPlasticShape.TEXTURE_LAYOUT.atlasWidth()),
                            region.modelV1(UniversalPlasticShape.TEXTURE_LAYOUT.atlasHeight())
                        )
                        .texture("#plastic")
                        .end();
                }
                inner.end();
            }
            ResourceLocation magneticSprite = material.magneticSprite(color);
            provider.models().existingFileHelper.trackGenerated(magneticSprite, ModelProvider.TEXTURE);
            var magnetic = provider.models().getBuilder(name + "_" + color.getName() + "_magnetic")
                .parent(model)
                .texture("particle", magneticSprite)
                .texture("plastic", magneticSprite);
            if (material.isTransparent()) {
                magnetic.renderType("minecraft:translucent");
            }
            int index = material.hasColorState() ? color.getId() : 0;
            models[index] = model;
            magneticModels[index] = magnetic;
        }
        provider.getVariantBuilder(block).forAllStatesExcept(state -> {
            int index = material.hasColorState() ? state.getValue(DyeableMaterial.COLOR).getId() : 0;
            ModelFile model = state.getValue(AbstractPlasticEntityBlock.MAGNETIZED) ? magneticModels[index] : models[index];
            return ConfiguredModel.builder().modelFile(model).build();
        }, UniversalPlasticBlock.CHUTE);
    }
}
