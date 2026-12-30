package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.blueprint.BlueprintException;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingBottleCap;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.molding.type.MoldingSeat;
import dev.anvilcraft.plasticraft.molding.type.MoldingTray;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** 从模组内置蓝图创建各材料、各功能类型的创造模式演示制品。 */
public final class MoldedPlasticDemoItemStacks {
    private static final String RESOURCE_ROOT = "/data/anvilcraftplasticraft/molding/demo/";
    private static final List<DemoDefinition> DEFINITIONS = List.of(
        new DemoDefinition("crate.json", MoldingProductTypes.CRATE_ID),
        new DemoDefinition("fluid-tank.json", MoldingProductTypes.TANK_ID),
        new DemoDefinition("anvil.json", MoldingProductTypes.ANVIL_ID),
        new DemoDefinition("cauldron.json", MoldingProductTypes.CAULDRON_ID),
        new DemoDefinition(MoldingProductTypes.TRAY_ID, MoldingTray::defaultModel),
        new DemoDefinition(MoldingProductTypes.SEAT_ID, MoldingSeat::defaultModel),
        new DemoDefinition(MoldingProductTypes.BOTTLE_CAP_ID, MoldingBottleCap::defaultModel)
    );
    // 大型塑料炼药锅只能由玩家自制大开口模型升级得到，故不列入创造栏演示制品
    public static final List<ResourceLocation> PRODUCT_TYPES = List.of(
        MoldingProductTypes.NORMAL_ID,
        MoldingProductTypes.CRATE_ID,
        MoldingProductTypes.TANK_ID,
        MoldingProductTypes.ANVIL_ID,
        MoldingProductTypes.CAULDRON_ID,
        MoldingProductTypes.TRAY_ID,
        MoldingProductTypes.SEAT_ID,
        MoldingProductTypes.BOTTLE_CAP_ID
    );

    private MoldedPlasticDemoItemStacks() {
    }

    /** 进度加载早于流体组件绑定，等到渲染图标时再用青色通用塑料构造无贴图的皇家铁砧。 */
    public static MoldedPlasticData advancementAnvil() {
        return AdvancementIcon.ANVIL;
    }

    private static final class AdvancementIcon {
        private static final MoldedPlasticData ANVIL = create();

        private static MoldedPlasticData create() {
            var model = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.ANVIL_ID)
                .withElements(List.of(
                    MoldingElement.cube("Base", new MoldingVec3(2, 0, 2), new MoldingVec3(14, 4, 14)),
                    MoldingElement.cube("Core", new MoldingVec3(6, 4, 6), new MoldingVec3(10, 10, 10)),
                    MoldingElement.cube("Front", new MoldingVec3(5, 4, 4), new MoldingVec3(11, 10, 6)),
                    MoldingElement.cube("Back", new MoldingVec3(5, 4, 10), new MoldingVec3(11, 10, 12)),
                    MoldingElement.cube("Top", new MoldingVec3(3, 10, 0), new MoldingVec3(13, 16, 16))
                ));
            var data = load(new DemoDefinition(MoldingProductTypes.ANVIL_ID, () -> model));
            var melt = data.material();
            PlasticMeltColor.set(melt, DyeColor.CYAN);
            return data.withMaterial(melt);
        }
    }

    public static List<ItemStack> all() {
        return all(PlasticMaterial.UNIVERSAL);
    }

    public static List<ItemStack> all(PlasticMaterial material) {
        return DemoDataHolder.DATA.stream().map(data -> createStack(data, material, DyeColor.WHITE)).toList();
    }

    public static List<ItemStack> creativeProducts(PlasticMaterial material) {
        return PRODUCT_TYPES.stream()
            .map(type -> product(material, type).orElseThrow())
            .toList();
    }

    public static Optional<ItemStack> product(PlasticMaterial material, ResourceLocation type) {
        return product(material, type, DyeColor.WHITE);
    }

    public static Optional<ItemStack> product(PlasticMaterial material, ResourceLocation type, DyeColor color) {
        if (MoldingProductTypes.NORMAL_ID.equals(type)) {
            return Optional.of(material.productStack(color));
        }
        for (int index = 0; index < DEFINITIONS.size(); index++) {
            if (DEFINITIONS.get(index).type().equals(type)) {
                return Optional.of(createStack(DemoDataHolder.DATA.get(index), material, color));
            }
        }
        return Optional.empty();
    }

    public static boolean isProductType(ResourceLocation type) {
        return PRODUCT_TYPES.contains(type);
    }

    public static Optional<PlasticMaterial> materialOfProduct(ItemStack stack) {
        return PlasticMaterial.fromKey(PlasticItemData.getMaterial(stack))
            .filter(material -> stack.is(material.productBlock().asItem()));
    }

    private static ItemStack createStack(MoldedPlasticData data, PlasticMaterial material, DyeColor color) {
        FluidStack moldedMaterial = new FluidStack(material.melt(), data.material().getAmount());
        if (material.supportsDyeing()) {
            PlasticMeltColor.set(moldedMaterial, color);
        }
        ItemStack stack = material.productStack(color);
        MoldedPlasticData.set(stack, data.withMaterial(moldedMaterial));
        PlasticItemData.markDemonstrationModel(stack);
        return stack;
    }

    private static MoldedPlasticData load(DemoDefinition definition) {
        EditableMoldingModel model = definition.model().get();
        BakedMoldingModel baked = MoldingModelBaker.bake(model);
        int meltMillibuckets = baked.analysis().minimumMeltMillibuckets();
        MoldedPlasticData data = MoldedPlasticData.manufacture(
            model, baked, new FluidStack(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), meltMillibuckets), meltMillibuckets
        );
        if (!definition.type().equals(model.requestedType()) || !definition.type().equals(data.finalType())) {
            throw new IllegalStateException("Invalid molded plastic demonstration model " + definition.type() + ": " + model.name());
        }
        return data;
    }

    private static EditableMoldingModel loadModel(String fileName) {
        String path = RESOURCE_ROOT + fileName;
        try (InputStream input = MoldedPlasticDemoItemStacks.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IllegalStateException("Missing molded plastic demonstration blueprint " + path);
            }
            String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            MoldingBlueprint blueprint = MoldingBlueprintCodec.decode(text);
            return blueprint.model();
        } catch (IOException | BlueprintException exception) {
            throw new IllegalStateException("Unable to load molded plastic demonstration blueprint " + path, exception);
        }
    }

    private record DemoDefinition(ResourceLocation type, Supplier<EditableMoldingModel> model) {
        private DemoDefinition(String fileName, ResourceLocation type) {
            this(type, () -> loadModel(fileName));
        }
    }

    private static final class DemoDataHolder {
        private static final List<MoldedPlasticData> DATA = DEFINITIONS.stream()
            .map(MoldedPlasticDemoItemStacks::load)
            .toList();
    }
}
