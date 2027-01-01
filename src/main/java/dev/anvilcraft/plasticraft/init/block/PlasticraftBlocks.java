package dev.anvilcraft.plasticraft.init.block;

import dev.anvilcraft.lib.v2.registrum.providers.loot.RegistrumBlockLootTables;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.ClearPlasticBlock;
import dev.anvilcraft.plasticraft.block.ClearPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.block.ElasticPlasticBlock;
import dev.anvilcraft.plasticraft.block.EngineeringPlasticBlock;
import dev.anvilcraft.plasticraft.block.HardenedResinAnvilBlock;
import dev.anvilcraft.plasticraft.block.HardenedResinCauldronBlock;
import dev.anvilcraft.plasticraft.block.HardenedResinCrateBlock;
import dev.anvilcraft.plasticraft.block.HeatResistantPlasticBlock;
import dev.anvilcraft.plasticraft.block.HighHeatFuelCauldronBlock;
import dev.anvilcraft.plasticraft.block.HighViscosityResinBlock;
import dev.anvilcraft.plasticraft.block.HighViscosityResinCauldronBlock;
import dev.anvilcraft.plasticraft.block.HighViscosityResinFluidBlock;
import dev.anvilcraft.plasticraft.block.Plastic3DPrintingComponentBlock;
import dev.anvilcraft.plasticraft.block.PlasticImprintingComponentBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingRegionBlock;
import dev.anvilcraft.plasticraft.block.PlasticOilCauldronBlock;
import dev.anvilcraft.plasticraft.block.ResinAnvilBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltFluidBlock;
import dev.anvilcraft.plasticraft.data.PlasticraftModelData;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItemTags;
import dev.anvilcraft.plasticraft.item.ClearPlasticBlockItem;
import dev.anvilcraft.plasticraft.item.ElasticPlasticBlockItem;
import dev.anvilcraft.plasticraft.item.EngineeringPlasticBlockItem;
import dev.anvilcraft.plasticraft.item.HardenedResinAnvilItem;
import dev.anvilcraft.plasticraft.item.HardenedResinCauldronItem;
import dev.anvilcraft.plasticraft.item.HardenedResinCrateItem;
import dev.anvilcraft.plasticraft.item.HeatResistantPlasticBlockItem;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBlockItem;
import dev.anvilcraft.plasticraft.item.PlasticMoldingChamberItem;
import dev.anvilcraft.plasticraft.item.PlasticMoldingComponentItem;
import dev.anvilcraft.plasticraft.item.ResinAnvilItem;
import dev.anvilcraft.plasticraft.item.UniversalPlasticBlockItem;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.block.item.SimpleMultiPartBlockItem;
import dev.dubhe.anvilcraft.block.multipart.SimpleMultiPartBlock;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.init.block.ModBlockTags;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.util.DataGenUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;

import java.util.function.Supplier;

/** Plasticraft 可移动制品的方块和物品注册。 */
public final class PlasticraftBlocks {
    public static final BlockEntry<PlasticMoldingChamberBlock> PLASTIC_MOLDING_CHAMBER = AnvilcraftPlasticraft.REGISTRUM
        .block("plastic_molding_chamber", PlasticMoldingChamberBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(properties -> properties
            .noOcclusion()
            .strength(5.0F, 1200.0F)
            .sound(SoundType.METAL)
            .pushReaction(PushReaction.BLOCK))
        .lang("Plastic Molding Chamber")
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, ModBlockTags.HAMMER_REMOVABLE)
        .loot(RegistrumBlockLootTables::dropSelf)
        .blockstate((ctx, gen) ->
            PlasticraftModelData.poweredMachine(gen, ctx.get(), "plastic_molding_chamber", "plastic_molding_chamber_off"))
        .item(PlasticMoldingChamberItem::new)
        .model((ctx, gen) -> PlasticraftModelData.existingBlockItem(gen, ctx.getName(), ctx.getName()))
        .build()
        .register();

    public static final BlockEntry<Plastic3DPrintingComponentBlock> PLASTIC_3D_PRINTING_COMPONENT =
        AnvilcraftPlasticraft.REGISTRUM
            .block("plastic_3d_printing_component", Plastic3DPrintingComponentBlock::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(properties -> properties
                .noOcclusion()
                .strength(5.0F, 1200.0F)
                .sound(SoundType.METAL)
                .pushReaction(PushReaction.BLOCK))
            .lang("Plastic 3D Printing Component")
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, ModBlockTags.HAMMER_REMOVABLE)
            .loot(RegistrumBlockLootTables::dropSelf)
            .blockstate((ctx, gen) -> PlasticraftModelData.poweredMachine(gen, ctx.get(), "print_component_body", "print_component_off"))
            .item(PlasticMoldingComponentItem::new)
            .model((ctx, gen) -> PlasticraftModelData.existingBlockItem(gen, ctx.getName(), "print_component"))
            .build()
            .register();
    public static final BlockEntry<PlasticImprintingComponentBlock> PLASTIC_IMPRINTING_COMPONENT =
        AnvilcraftPlasticraft.REGISTRUM
            .block("plastic_imprinting_component", PlasticImprintingComponentBlock::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(properties -> properties
                .noOcclusion()
                .strength(5.0F, 1200.0F)
                .sound(SoundType.METAL)
                .pushReaction(PushReaction.BLOCK))
            .lang("Plastic Imprinting Component")
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, ModBlockTags.HAMMER_REMOVABLE)
            .loot(RegistrumBlockLootTables::dropSelf)
            .blockstate((ctx, gen) ->
                PlasticraftModelData.poweredMachine(gen, ctx.get(), "imprint_component_body", "imprint_component_off"))
            .item(PlasticMoldingComponentItem::new)
            .model((ctx, gen) -> PlasticraftModelData.existingBlockItem(gen, ctx.getName(), "plastic_imprinting_component"))
            .build()
            .register();

    public static final BlockEntry<PlasticMoldingRegionBlock> PLASTIC_MOLDING_REGION = AnvilcraftPlasticraft.REGISTRUM
        .block("plastic_molding_region", PlasticMoldingRegionBlock::new)
        .initialProperties(() -> Blocks.BARRIER)
        .properties(properties -> properties
            .mapColor(MapColor.NONE)
            .noOcclusion()
            .strength(-1.0F, 3600000.0F)
            .pushReaction(PushReaction.BLOCK)
            .noLootTable())
        .lang("Plastic Molding Region")
        .tag(ModBlockTags.HAMMER_REMOVABLE)
        .blockstate((ctx, gen) -> PlasticraftModelData.region(gen, ctx.get(), ctx.getName()))
        .register();

    public static final BlockEntry<CondenserTowerBlock> CONDENSER_TOWER = AnvilcraftPlasticraft.REGISTRUM
        .block("condenser_tower", CondenserTowerBlock::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .properties(properties -> properties
            .noOcclusion()
            .strength(5.0F, 1200.0F)
            .sound(SoundType.METAL))
        .lang("Condenser Tower")
        .loot(SimpleMultiPartBlock::loot)
        .blockstate(DataGenUtil::noExtraModelOrState)
        .item(SimpleMultiPartBlockItem<Cube3x3PartHalf>::new)
        .properties(properties -> properties.stacksTo(16))
        .model(DataGenUtil::noExtraModelOrState)
        .build()
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, ModBlockTags.HAMMER_REMOVABLE)
        .register();

    public static final BlockEntry<HighViscosityResinBlock> HIGH_VISCOSITY_RESIN_BLOCK = AnvilcraftPlasticraft.REGISTRUM
        .block("high_viscosity_resin_block", HighViscosityResinBlock::new)
        .initialProperties(ModBlocks.RESIN_BLOCK::get)
        .properties(properties -> properties
            .mapColor(MapColor.COLOR_ORANGE)
            .noOcclusion()
            .sound(SoundType.HONEY_BLOCK))
        .lang("High-Viscosity Resin Block")
        .blockstate((ctx, gen) -> PlasticraftModelData.resin(gen, ctx.get()))
        .item(HighViscosityResinBlockItem::new)
        .model((ctx, gen) -> PlasticraftModelData.existingBlockItem(gen, ctx.getName(), "high_viscosity_resin"))
        .build()
        .tag(PlasticraftBlockTags.RESIN_SHOCK_COMPATIBLE, ModBlockTags.HAMMER_REMOVABLE)
        .register();

    public static final BlockEntry<HighViscosityResinCauldronBlock> LIQUID_HIGH_VISCOSITY_RESIN_CAULDRON = AnvilcraftPlasticraft.REGISTRUM
        .block("liquid_high_viscosity_resin_cauldron", HighViscosityResinCauldronBlock::new)
        .initialProperties(() -> Blocks.CAULDRON)
        .lang("Liquid High-Viscosity Resin Cauldron")
        .blockstate(DataGenUtil::noExtraModelOrState)
        .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
        .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
        .register();

    public static final BlockEntry<HighViscosityResinFluidBlock> LIQUID_HIGH_VISCOSITY_RESIN = AnvilcraftPlasticraft.REGISTRUM
        .block(
            "liquid_high_viscosity_resin",
            properties -> new HighViscosityResinFluidBlock(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), properties)
        )
        .properties(properties -> properties
            .mapColor(MapColor.COLOR_ORANGE)
            .replaceable()
            .noCollission()
            .pushReaction(PushReaction.DESTROY)
            .noLootTable()
            .liquid()
            .sound(SoundType.EMPTY)
            .strength(100.0F))
        .lang("Liquid High-Viscosity Resin")
        .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), "liquid_high_viscosity_resin"))
        .register();

    public static final BlockEntry<LiquidBlock> HIGH_HEAT_FUEL = fluidBlock(
        "high_heat_fuel",
        PlasticraftFluids.HIGH_HEAT_FUEL,
        "high_heat_fuel",
        MapColor.COLOR_YELLOW,
        "High-Heat Fuel"
    );
    public static final BlockEntry<HighHeatFuelCauldronBlock> HIGH_HEAT_FUEL_CAULDRON = AnvilcraftPlasticraft.REGISTRUM
        .block("high_heat_fuel_cauldron", HighHeatFuelCauldronBlock::new)
        .initialProperties(() -> Blocks.CAULDRON)
        .lang("High-Heat Fuel Cauldron")
        .blockstate(DataGenUtil::noExtraModelOrState)
        .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
        .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
        .register();
    public static final BlockEntry<LiquidBlock> PLASTIC_OIL = fluidBlock(
        "plastic_oil",
        PlasticraftFluids.PLASTIC_OIL,
        "plastic_oil",
        MapColor.COLOR_LIGHT_BLUE,
        "Plastic Oil"
    );
    public static final BlockEntry<PlasticOilCauldronBlock> PLASTIC_OIL_CAULDRON = AnvilcraftPlasticraft.REGISTRUM
        .block("plastic_oil_cauldron", PlasticOilCauldronBlock::new)
        .initialProperties(() -> Blocks.CAULDRON)
        .lang("Plastic Oil Cauldron")
        .blockstate((ctx, gen) -> PlasticraftModelData.layeredCauldron(gen, ctx.get(), ctx.getName(), "fluid/plastic_oil"))
        .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
        .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
        .register();
    public static final BlockEntry<UniversalPlasticMeltFluidBlock> UNIVERSAL_PLASTIC_MELT = AnvilcraftPlasticraft.REGISTRUM
        .block(
            "universal_plastic_melt",
            properties -> new UniversalPlasticMeltFluidBlock(
                PlasticraftFluids.UNIVERSAL_PLASTIC_MELT,
                properties,
                PlasticMaterial.UNIVERSAL
            )
        )
        .properties(properties -> properties
            .mapColor(MapColor.SNOW)
            .replaceable()
            .noCollission()
            .pushReaction(PushReaction.DESTROY)
            .noLootTable()
            .liquid()
            .sound(SoundType.EMPTY)
            .strength(100.0F))
        .lang("Universal Plastic Melt")
        .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), "universal_plastic_melt"))
        .register();
    public static final BlockEntry<UniversalPlasticMeltCauldronBlock> UNIVERSAL_PLASTIC_MELT_CAULDRON = AnvilcraftPlasticraft.REGISTRUM
        .block(
            "universal_plastic_melt_cauldron",
            properties -> new UniversalPlasticMeltCauldronBlock(properties, PlasticMaterial.UNIVERSAL)
        )
        .initialProperties(() -> Blocks.CAULDRON)
        .lang("Universal Plastic Melt Cauldron")
        .blockstate((ctx, gen) -> PlasticraftModelData.layeredCauldron(gen, ctx.get(), ctx.getName(), "fluid/universal_plastic_melt"))
        .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
        .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
        .register();
    public static final BlockEntry<UniversalPlasticBlock> UNIVERSAL_PLASTIC = AnvilcraftPlasticraft.REGISTRUM
        .block("universal_plastic", UniversalPlasticBlock::new)
        .initialProperties(() -> Blocks.WHITE_CONCRETE)
        .properties(properties -> properties
            .mapColor(MapColor.SNOW)
            .noOcclusion()
            .strength(1.5F, 3.0F)
            .sound(SoundType.BONE_BLOCK)
            .pushReaction(PushReaction.NORMAL))
        .lang("Universal Plastic Block")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            PlasticraftBlockTags.PLASTIC_PRODUCTS,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE
        )
        .loot(RegistrumBlockLootTables::dropSelf)
        .blockstate((ctx, gen) -> PlasticraftModelData.plasticBlock(gen, ctx.get(), ctx.getName(), PlasticMaterial.UNIVERSAL))
        .item((block, properties) -> new UniversalPlasticBlockItem(
            block,
            properties,
            PlasticraftEntities.UNIVERSAL_PLASTIC,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_PRODUCTS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model((ctx, gen) -> PlasticraftModelData.plasticItem(gen, ctx.getName()))
        .build()
        .register();
    public static final BlockEntry<UniversalPlasticMeltFluidBlock> ENGINEERING_PLASTIC_MELT =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "engineering_plastic_melt",
                properties -> new UniversalPlasticMeltFluidBlock(
                    PlasticraftFluids.ENGINEERING_PLASTIC_MELT,
                    properties,
                    PlasticMaterial.ENGINEERING
                )
            )
            .properties(properties -> properties
                .mapColor(MapColor.COLOR_LIGHT_BLUE)
                .replaceable()
                .noCollission()
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()
                .sound(SoundType.EMPTY)
                .strength(100.0F))
            .lang("Engineering Plastic Melt")
            .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), "engineering_plastic_melt"))
            .register();
    public static final BlockEntry<UniversalPlasticMeltCauldronBlock> ENGINEERING_PLASTIC_MELT_CAULDRON =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "engineering_plastic_melt_cauldron",
                properties -> new UniversalPlasticMeltCauldronBlock(properties, PlasticMaterial.ENGINEERING)
            )
            .initialProperties(() -> Blocks.CAULDRON)
            .lang("Engineering Plastic Melt Cauldron")
            .blockstate((ctx, gen) -> PlasticraftModelData.layeredCauldron(gen, ctx.get(), ctx.getName(), "fluid/engineering_plastic_melt"))
            .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
            .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
            .register();
    public static final BlockEntry<EngineeringPlasticBlock> ENGINEERING_PLASTIC = AnvilcraftPlasticraft.REGISTRUM
        .block("engineering_plastic", EngineeringPlasticBlock::new)
        .initialProperties(() -> Blocks.LIGHT_BLUE_CONCRETE)
        .properties(properties -> properties
            .mapColor(MapColor.COLOR_LIGHT_BLUE)
            .noOcclusion()
            .strength(2.5F, 6.0F)
            .sound(SoundType.BONE_BLOCK)
            .pushReaction(PushReaction.NORMAL))
        .lang("Engineering Plastic Block")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            PlasticraftBlockTags.PLASTIC_PRODUCTS,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE
        )
        .loot(RegistrumBlockLootTables::dropSelf)
        .blockstate((ctx, gen) -> PlasticraftModelData.plasticBlock(gen, ctx.get(), ctx.getName(), PlasticMaterial.ENGINEERING))
        .item((block, properties) -> new EngineeringPlasticBlockItem(
            block,
            properties,
            PlasticraftEntities.ENGINEERING_PLASTIC,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_PRODUCTS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model((ctx, gen) -> PlasticraftModelData.plasticItem(gen, ctx.getName()))
        .build()
        .register();
    public static final BlockEntry<UniversalPlasticMeltFluidBlock> HEAT_RESISTANT_PLASTIC_MELT =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "heat_resistant_plastic_melt",
                properties -> new UniversalPlasticMeltFluidBlock(
                    PlasticraftFluids.HEAT_RESISTANT_PLASTIC_MELT,
                    properties,
                    PlasticMaterial.HEAT_RESISTANT
                )
            )
            .properties(properties -> properties
                .mapColor(MapColor.COLOR_YELLOW)
                .replaceable()
                .noCollission()
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()
                .sound(SoundType.EMPTY)
                .strength(100.0F))
            .lang("Heat-Resistant Plastic Melt")
            .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), "heat_resistant_plastic_melt"))
            .register();
    public static final BlockEntry<UniversalPlasticMeltCauldronBlock> HEAT_RESISTANT_PLASTIC_MELT_CAULDRON =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "heat_resistant_plastic_melt_cauldron",
                properties -> new UniversalPlasticMeltCauldronBlock(properties, PlasticMaterial.HEAT_RESISTANT)
            )
            .initialProperties(() -> Blocks.CAULDRON)
            .lang("Heat-Resistant Plastic Melt Cauldron")
            .blockstate((ctx, gen) ->
                PlasticraftModelData.layeredCauldron(gen, ctx.get(), ctx.getName(), "fluid/heat_resistant_plastic_melt"))
            .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
            .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
            .register();
    public static final BlockEntry<HeatResistantPlasticBlock> HEAT_RESISTANT_PLASTIC =
        AnvilcraftPlasticraft.REGISTRUM
            .block("heat_resistant_plastic", HeatResistantPlasticBlock::new)
            .initialProperties(() -> Blocks.YELLOW_CONCRETE)
            .properties(properties -> properties
                .mapColor(MapColor.COLOR_YELLOW)
                .noOcclusion()
                .strength(3.5F, 10.0F)
                .sound(SoundType.BONE_BLOCK)
                .pushReaction(PushReaction.NORMAL))
            .lang("Heat-Resistant Plastic Block")
            .tag(
                BlockTags.MINEABLE_WITH_PICKAXE,
                PlasticraftBlockTags.PLASTIC_PRODUCTS,
                ModBlockTags.END_PORTAL_UNABLE_CHANGE
            )
            .loot(RegistrumBlockLootTables::dropSelf)
            .blockstate((ctx, gen) -> PlasticraftModelData.plasticBlock(gen, ctx.get(), ctx.getName(), PlasticMaterial.HEAT_RESISTANT))
            .item((block, properties) -> new HeatResistantPlasticBlockItem(
                block,
                properties,
                PlasticraftEntities.HEAT_RESISTANT_PLASTIC,
                block::defaultBlockState
            ))
            .properties(Item.Properties::fireResistant)
            .tag(PlasticraftItemTags.PLASTIC_PRODUCTS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
            .model((ctx, gen) -> PlasticraftModelData.plasticItem(gen, ctx.getName()))
            .build()
            .register();
    public static final BlockEntry<UniversalPlasticMeltFluidBlock> CLEAR_PLASTIC_MELT =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "clear_plastic_melt",
                properties -> new UniversalPlasticMeltFluidBlock(
                    PlasticraftFluids.CLEAR_PLASTIC_MELT,
                    properties,
                    PlasticMaterial.CLEAR
                )
            )
            .properties(properties -> properties
                .mapColor(MapColor.NONE)
                .replaceable()
                .noCollission()
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()
                .sound(SoundType.EMPTY)
                .strength(100.0F))
            .lang("Clear Plastic Melt")
            .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), "clear_plastic_melt"))
            .register();
    public static final BlockEntry<ClearPlasticMeltCauldronBlock> CLEAR_PLASTIC_MELT_CAULDRON =
        AnvilcraftPlasticraft.REGISTRUM
            .block("clear_plastic_melt_cauldron", ClearPlasticMeltCauldronBlock::new)
            .initialProperties(() -> Blocks.CAULDRON)
            .lang("Clear Plastic Melt Cauldron")
            .blockstate((ctx, gen) -> PlasticraftModelData.layeredCauldron(gen, ctx.get(), ctx.getName(), "fluid/clear_plastic_melt"))
            .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
            .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
            .register();
    public static final BlockEntry<ClearPlasticBlock> CLEAR_PLASTIC = AnvilcraftPlasticraft.REGISTRUM
        .block("clear_plastic", ClearPlasticBlock::new)
        .initialProperties(() -> Blocks.GLASS)
        .properties(properties -> properties
            .mapColor(MapColor.NONE)
            .noOcclusion()
            .strength(1.5F, 3.0F)
            .sound(SoundType.BONE_BLOCK)
            .pushReaction(PushReaction.NORMAL))
        .lang("Clear Plastic Block")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            PlasticraftBlockTags.PLASTIC_PRODUCTS,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE,
            ModBlockTags.SPECTRAL_CAN_THROUGH,
            ModBlockTags.LASER_CAN_PASS_THROUGH
        )
        .loot(RegistrumBlockLootTables::dropSelf)
        .blockstate((ctx, gen) -> PlasticraftModelData.plasticBlock(gen, ctx.get(), ctx.getName(), PlasticMaterial.CLEAR))
        .item((block, properties) -> new ClearPlasticBlockItem(
            block,
            properties,
            PlasticraftEntities.CLEAR_PLASTIC,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_PRODUCTS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model((ctx, gen) -> PlasticraftModelData.plasticItem(gen, ctx.getName()))
        .build()
        .register();
    public static final BlockEntry<UniversalPlasticMeltFluidBlock> ELASTIC_PLASTIC_MELT =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "elastic_plastic_melt",
                properties -> new UniversalPlasticMeltFluidBlock(
                    PlasticraftFluids.ELASTIC_PLASTIC_MELT,
                    properties,
                    PlasticMaterial.ELASTIC
                )
            )
            .properties(properties -> properties
                .mapColor(MapColor.NONE)
                .replaceable()
                .noCollission()
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()
                .sound(SoundType.EMPTY)
                .strength(100.0F))
            .lang("Elastic Plastic Melt")
            .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), "elastic_plastic_melt"))
            .register();
    public static final BlockEntry<UniversalPlasticMeltCauldronBlock> ELASTIC_PLASTIC_MELT_CAULDRON =
        AnvilcraftPlasticraft.REGISTRUM
            .block(
                "elastic_plastic_melt_cauldron",
                properties -> new UniversalPlasticMeltCauldronBlock(properties, PlasticMaterial.ELASTIC)
            )
            .initialProperties(() -> Blocks.CAULDRON)
            .lang("Elastic Plastic Melt Cauldron")
            .blockstate((ctx, gen) -> PlasticraftModelData.layeredCauldron(gen, ctx.get(), ctx.getName(), "fluid/elastic_plastic_melt"))
            .loot((tables, block) -> tables.dropOther(block, Items.CAULDRON))
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.CAULDRONS)
            .onRegister(block -> Item.BY_BLOCK.put(block, Items.CAULDRON))
            .register();
    public static final BlockEntry<ElasticPlasticBlock> ELASTIC_PLASTIC = AnvilcraftPlasticraft.REGISTRUM
        .block("elastic_plastic", ElasticPlasticBlock::new)
        .initialProperties(() -> ModBlocks.RESIN_BLOCK.get())
        .properties(properties -> properties
            .mapColor(MapColor.NONE)
            .noOcclusion()
            .friction(0.6F)
            .strength(1.5F, 3.0F)
            .sound(SoundType.SLIME_BLOCK)
            .pushReaction(PushReaction.NORMAL))
        .lang("Elastic Plastic Block")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            PlasticraftBlockTags.PLASTIC_PRODUCTS,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE
        )
        .loot(RegistrumBlockLootTables::dropSelf)
        .blockstate((ctx, gen) -> PlasticraftModelData.plasticBlock(gen, ctx.get(), ctx.getName(), PlasticMaterial.ELASTIC))
        .item((block, properties) -> new ElasticPlasticBlockItem(
            block,
            properties,
            PlasticraftEntities.ELASTIC_PLASTIC,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_PRODUCTS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model((ctx, gen) -> PlasticraftModelData.plasticItem(gen, ctx.getName()))
        .build()
        .register();
    public static final BlockEntry<LiquidBlock> CRUDE_OIL_ACID = fluidBlock(
        "crude_oil_acid",
        PlasticraftFluids.CRUDE_OIL_ACID,
        "oil_essence",
        MapColor.COLOR_BLACK,
        "Crude Oil Essence"
    );

    public static final BlockEntry<HardenedResinAnvilBlock> HARDEND_RESIN_ANVIL = AnvilcraftPlasticraft.REGISTRUM
        .block("hardend_resin_anvil", HardenedResinAnvilBlock::new)
        .initialProperties(() -> Blocks.ANVIL)
        .properties(properties -> properties
            .noOcclusion()
            .strength(5.0F, 1200.0F)
            .pushReaction(PushReaction.NORMAL))
        .lang("Hardened Resin Anvil")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            BlockTags.ANVIL,
            ModBlockTags.NON_MAGNETIC,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE
        )
        .blockstate(DataGenUtil::noExtraModelOrState)
        .item((block, properties) -> new HardenedResinAnvilItem(
            block,
            properties,
            PlasticraftEntities.HARDEND_RESIN_ANVIL,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_ANVILS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS, ItemTags.ANVIL)
        .model(DataGenUtil::noExtraModelOrState)
        .build()
        .register();

    public static final BlockEntry<HardenedResinCauldronBlock> HARDEND_RESIN_CAULDRON = AnvilcraftPlasticraft.REGISTRUM
        .block("hardend_resin_cauldron", HardenedResinCauldronBlock::new)
        .initialProperties(() -> Blocks.CAULDRON)
        .properties(properties -> properties
            .noOcclusion()
            .strength(2.0F, 20.0F)
            .pushReaction(PushReaction.NORMAL))
        .lang("Hardened Resin Cauldron")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            BlockTags.CAULDRONS,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE
        )
        .blockstate(DataGenUtil::noExtraModelOrState)
        .item((block, properties) -> new HardenedResinCauldronItem(
            block,
            properties,
            PlasticraftEntities.HARDEND_RESIN_CAULDRON,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_CAULDRONS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model(DataGenUtil::noExtraModelOrState)
        .build()
        .register();

    public static final BlockEntry<HardenedResinCrateBlock> HARDENED_RESIN_CRATE = AnvilcraftPlasticraft.REGISTRUM
        .block("hardened_resin_crate", HardenedResinCrateBlock::new)
        .initialProperties(() -> Blocks.CAULDRON)
        .properties(properties -> properties.noOcclusion().strength(2f, 20f).pushReaction(PushReaction.NORMAL))
        .lang("Hardened Resin Crate")
        .tag(BlockTags.MINEABLE_WITH_PICKAXE, ModBlockTags.END_PORTAL_UNABLE_CHANGE)
        .loot(RegistrumBlockLootTables::dropSelf)
        .blockstate(DataGenUtil::noExtraModelOrState)
        .item(HardenedResinCrateItem::new)
        .tag(PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model(DataGenUtil::noExtraModelOrState)
        .build()
        .register();

    public static final BlockEntry<ResinAnvilBlock> RESIN_ANVIL = AnvilcraftPlasticraft.REGISTRUM
        .block("resin_anvil", ResinAnvilBlock::new)
        .initialProperties(() -> Blocks.ANVIL)
        .properties(properties -> properties
            .noOcclusion()
            .strength(4.0F, 80.0F)
            .pushReaction(PushReaction.NORMAL))
        .lang("Resin Anvil")
        .tag(
            BlockTags.MINEABLE_WITH_PICKAXE,
            BlockTags.ANVIL,
            ModBlockTags.NON_MAGNETIC,
            PlasticraftBlockTags.RESIN_SHOCK_COMPATIBLE,
            ModBlockTags.END_PORTAL_UNABLE_CHANGE
        )
        .blockstate(DataGenUtil::noExtraModelOrState)
        .item((block, properties) -> new ResinAnvilItem(
            block,
            properties.component(
                DataComponents.CUSTOM_MODEL_DATA,
                new CustomModelData(0)
            ),
            PlasticraftEntities.RESIN_ANVIL,
            block::defaultBlockState
        ))
        .tag(PlasticraftItemTags.PLASTIC_ANVILS, PlasticraftItemTags.BUOYANT_PLASTIC_ITEMS)
        .model(DataGenUtil::noExtraModelOrState)
        .build()
        .register();

    private PlasticraftBlocks() {
    }

    private static BlockEntry<LiquidBlock> fluidBlock(
        String id,
        Supplier<? extends FlowingFluid> source,
        String textureName,
        MapColor mapColor,
        String name
    ) {
        return AnvilcraftPlasticraft.REGISTRUM.block(id, properties -> new LiquidBlock(source.get(), properties))
            .initialProperties(() -> Blocks.WATER)
            .properties(properties -> properties
                .mapColor(mapColor)
                .replaceable()
                .noCollission()
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()
                .sound(SoundType.EMPTY))
            .lang(name)
            .blockstate((ctx, gen) -> PlasticraftModelData.fluid(gen, ctx.get(), ctx.getName(), textureName))
            .register();
    }

    public static void register() {
        // 类加载时，静态条目会挂接到 Registrum 事件总线。
    }

    public static void registerDispenserBehavior(FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> {
            DispenserBlock.registerBehavior(RESIN_ANVIL.asItem(), ResinAnvilItem::dispense);
            DispenserBlock.registerBehavior(HIGH_VISCOSITY_RESIN_BLOCK.asItem(), HighViscosityResinBlockItem::dispense);
            HighViscosityResinCauldronBlock.registerInteractions();
            HighHeatFuelCauldronBlock.registerInteractions();
            PlasticOilCauldronBlock.registerInteractions();
            UniversalPlasticMeltCauldronBlock.registerInteractions();
        });
    }
}
