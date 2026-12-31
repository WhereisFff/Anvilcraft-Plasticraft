package dev.anvilcraft.plasticraft.data;

import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.registrum.providers.RegistrumAdvancementProvider;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftTriggers;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.api.advancement.AdvancementLineHelper;
import dev.dubhe.anvilcraft.api.advancement.AdvancementLineHelper.AdvancementHelper;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.Objects;

import static dev.anvilcraft.plasticraft.init.PlasticraftTriggers.performed;
import static net.minecraft.advancements.AdvancementType.CHALLENGE;
import static net.minecraft.advancements.AdvancementType.GOAL;
import static net.minecraft.advancements.AdvancementType.TASK;

/** 主线从树脂铁砧延伸到成型舱，材料收集和工具玩法在对应工序分支。 */
final class PlasticraftAdvancementData {
    private final RegistrumAdvancementProvider provider;

    private PlasticraftAdvancementData(RegistrumAdvancementProvider provider) {
        this.provider = provider;
    }

    static void register() {
        AnvilcraftPlasticraft.REGISTRUM.addDataGenerator(ProviderType.ADVANCEMENT, provider ->
            new PlasticraftAdvancementData(provider).generate());
    }

    private void generate() {
        var registries = Objects.requireNonNull(this.provider.getProvider());
        var root = new AdvancementLineHelper(AnvilcraftPlasticraft.MOD_ID, registries);
        root.next().display(
            rootIcon(),
            title("root"),
            description("root"),
            AnvilcraftPlasticraft.of("gui/background/advancement"),
            TASK,
            false,
            false,
            false
        ).playerFirstDetected("join").save(this.provider, "root");

        this.resin(root);
        this.refining(root);
        var cauldron = PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asItem();
        this.save(root.next().hasItems("cauldron", cauldron), "resin_cauldron", cauldron, TASK);
        this.molding(root);
    }

    private static ItemStackTemplate rootIcon() {
        var components = DataComponentPatch.builder()
            .set(DataComponents.CUSTOM_DATA, PlasticItemData.advancementIcon())
            .build();
        return new ItemStackTemplate(PlasticraftBlocks.UNIVERSAL_PLASTIC.asItem(), components);
    }

    private void resin(AdvancementLineHelper line) {
        var anvil = PlasticraftBlocks.RESIN_ANVIL.asItem();
        this.save(line.next().hasItems("anvil", anvil), "resin_anvil", anvil, TASK);
        line.createBranch().next()
            .display(Items.SPAWNER, title("capture_spawner"), description("capture_spawner"), GOAL, true)
            .addCriterion("capture", performed(PlasticraftTriggers.CAPTURE_SPAWNER))
            .save(this.provider, "capture_spawner");

        var tools = line.createBranch();
        var hammer = PlasticraftItems.RESIN_ANVIL_HAMMER.get();
        this.save(tools.next().hasItems("hammer", hammer), "resin_hammer", hammer, TASK);
        this.save(tools.next().addCriterion("recoil", performed(PlasticraftTriggers.HAMMER_RECOIL)), "recoil", Items.FIREWORK_ROCKET, GOAL);
        var hardened = PlasticraftBlocks.HARDEND_RESIN_ANVIL.asItem();
        this.save(line.next().hasItems("hardened", hardened), "hardened_anvil", hardened, TASK);
    }

    private void refining(AdvancementLineHelper line) {
        var resin = PlasticraftBlocks.HIGH_VISCOSITY_RESIN_BLOCK.asItem();
        this.save(line.next().hasItemAny("has_", resin, PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get()).requireAny(),
            "sticky_resin", resin, TASK);
        var tower = PlasticraftBlocks.CONDENSER_TOWER.asItem();
        this.save(line.next()
            .inWorldRecipe("assemble", AnvilcraftPlasticraft.of("multiblock/condenser_tower"))
            .inWorldRecipe("convert", AnvilcraftPlasticraft.of("multiblock_conversion/condenser_tower"))
            .hasItems("tower", tower)
            .requireAny(), "condenser_tower", tower, GOAL);

        this.save(line.createBranch().next().addCriterion("level_up", performed(PlasticraftTriggers.EXPERIENCE_VAPOR)),
            "experience_vapor", Items.EXPERIENCE_BOTTLE, CHALLENGE);
        this.materials(line.createBranch());
    }

    private void materials(AdvancementLineHelper line) {
        var oil = PlasticraftItems.PLASTIC_OIL_BUCKET.get();
        var essence = PlasticraftItems.CRUDE_OIL_ACID_BUCKET.get();
        this.save(line.createBranch().next()
            .hasItems("fuel", PlasticraftItems.HIGH_HEAT_FUEL_BUCKET.get())
            .hasItems("oil", oil)
            .hasItems("essence", essence)
            .requireAll()
            .rewards(AdvancementRewards.Builder.experience(50)), "all_fractions", essence, CHALLENGE);
        this.save(line.next().hasItems("oil", oil), "plastic_oil", oil, TASK);

        this.material(line.createBranch(), PlasticMaterial.CLEAR);
        this.material(line.createBranch(), PlasticMaterial.ELASTIC);
        var metals = line.createBranch();
        this.material(metals, PlasticMaterial.UNIVERSAL);
        this.material(metals.createBranch(), PlasticMaterial.ENGINEERING);
        this.material(metals, PlasticMaterial.HEAT_RESISTANT);

        var granules = line.next();
        for (PlasticMaterial material : PlasticMaterial.values()) {
            granules.hasItems(material.key(), material.granule());
        }
        this.save(granules.requireAll().rewards(AdvancementRewards.Builder.experience(100)),
            "all_granules", PlasticraftItems.UNIVERSAL_PLASTIC_GRANULE.get(), CHALLENGE);
    }

    private void material(AdvancementLineHelper line, PlasticMaterial material) {
        this.save(line.next().hasItemAny("has_", material.bucket(), material.granule(), material.productBlock()).requireAny(),
            material.key(), material.bucket(), TASK);
    }

    private void molding(AdvancementLineHelper line) {
        var chamber = PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get();
        this.save(line.next().playerPlace("place", chamber), "molding_chamber", chamber, TASK);
        var printing = line.createBranch();
        var printer = PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get();
        this.save(printing.next().playerPlace("install", printer), "printing", printer, TASK);
        this.save(printing.next().addCriterion("install", performed(PlasticraftTriggers.INSTALL_BOTTLE_CAP)),
            "bottle_cap", ModBlocks.BIG_RED_BUTTON.asItem(), GOAL);

        var imprinting = line.createBranch();
        var press = PlasticraftBlocks.PLASTIC_IMPRINTING_COMPONENT.get();
        this.save(imprinting.next().playerPlace("install", press), "imprinting", press, TASK);
        this.save(imprinting.next()
            .addCriterion("sticker", performed(PlasticraftTriggers.APPLY_STICKER))
            .addCriterion("wallpaper", performed(PlasticraftTriggers.APPLY_WALLPAPER))
            .requireAll(), "decorate", PlasticraftItems.PLASTIC_STICKER.get(), GOAL);

        var placed = PlasticraftTriggers.PLACE_MOLDED_PRODUCT.get();
        this.save(line.next().addCriterion("place", placed.anyProduct()),
            "molded_product", PlasticraftBlocks.UNIVERSAL_PLASTIC.asItem(), GOAL);
        this.save(line.createBranch().next()
            .addCriterion("crate", placed.product(MoldingProductTypes.CRATE_ID))
            .addCriterion("tank", placed.product(MoldingProductTypes.TANK_ID))
            .requireAll(), "storage", ModBlocks.FLUID_TANK.asItem(), GOAL);
        this.save(line.createBranch().next().addCriterion("tray", placed.product(MoldingProductTypes.TRAY_ID)),
            "redstone_tray", Items.REPEATER, TASK);
        this.save(line.next()
            .addCriterion("anvil", placed.product(MoldingProductTypes.ANVIL_ID))
            .addCriterion("cauldron", placed.product(MoldingProductTypes.CAULDRON_ID))
            .addCriterion("large_cauldron", placed.product(MoldingProductTypes.LARGE_CAULDRON_ID))
            .requireAll()
            .rewards(AdvancementRewards.Builder.experience(200)), "workshop", ModBlocks.LARGE_CAULDRON.asItem(), CHALLENGE);
    }

    private void save(AdvancementHelper step, String id, ItemLike icon, AdvancementType type) {
        step.display(icon, title(id), description(id), type).save(this.provider, id);
    }

    private static Component title(String id) {
        return Component.translatable("advancements.anvilcraftplasticraft." + id + ".title");
    }

    private static Component description(String id) {
        return Component.translatable("advancements.anvilcraftplasticraft." + id + ".description");
    }
}
