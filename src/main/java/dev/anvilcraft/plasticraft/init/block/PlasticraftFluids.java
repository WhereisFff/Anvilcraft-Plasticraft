package dev.anvilcraft.plasticraft.init.block;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.renderer.HighViscosityResinFluidExtension;
import dev.anvilcraft.plasticraft.client.renderer.UniversalPlasticMeltFluidExtension;
import dev.anvilcraft.plasticraft.fluid.StationaryPlasticMeltFluid;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.fluid.WaterMovementFlowingFluid;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.WaterFluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Plasticraft 的可储存与可放置流体注册。 */
public final class PlasticraftFluids {
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, AnvilcraftPlasticraft.MOD_ID);

    public static final DeferredHolder<Fluid, BaseFlowingFluid> LIQUID_HIGH_VISCOSITY_RESIN = FLUIDS.register(
        "liquid_high_viscosity_resin",
        () -> new WaterMovementFlowingFluid(
            properties("liquid_high_viscosity_resin", PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.key()).canDrown(false),
            PlasticraftBlocks.LIQUID_HIGH_VISCOSITY_RESIN, 40, 2, 3, 0.01
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> HIGH_HEAT_FUEL = FLUIDS.register(
        "high_heat_fuel",
        () -> new WaterMovementFlowingFluid(
            properties("high_heat_fuel", PlasticraftItems.HIGH_HEAT_FUEL_BUCKET.key())
                .fallDistanceMultiplier(0.5f).supportsBoating(true),
            PlasticraftBlocks.HIGH_HEAT_FUEL, 10, 3, BaseFlowingFluid.DEFAULT_DROP_OFF, WaterFluid.FLOW_SCALE
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> PLASTIC_OIL = FLUIDS.register(
        "plastic_oil",
        () -> new WaterMovementFlowingFluid(
            properties("plastic_oil", PlasticraftItems.PLASTIC_OIL_BUCKET.key())
                .fallDistanceMultiplier(0.5f).supportsBoating(true),
            PlasticraftBlocks.PLASTIC_OIL, 12, 3, BaseFlowingFluid.DEFAULT_DROP_OFF, WaterFluid.FLOW_SCALE
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> CRUDE_OIL_ACID = FLUIDS.register(
        "crude_oil_acid",
        () -> new WaterMovementFlowingFluid(
            properties("crude_oil_acid", PlasticraftItems.CRUDE_OIL_ACID_BUCKET.key())
                .fallDistanceMultiplier(0.5f).supportsBoating(true),
            PlasticraftBlocks.CRUDE_OIL_ACID, 12, 3, BaseFlowingFluid.DEFAULT_DROP_OFF, WaterFluid.FLOW_SCALE
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> UNIVERSAL_PLASTIC_MELT = FLUIDS.register(
        "universal_plastic_melt",
        () -> new StationaryPlasticMeltFluid(
            properties("universal_plastic_melt", PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.key()).canDrown(false),
            PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> ENGINEERING_PLASTIC_MELT = FLUIDS.register(
        "engineering_plastic_melt",
        () -> new StationaryPlasticMeltFluid(
            properties("engineering_plastic_melt", PlasticraftItems.ENGINEERING_PLASTIC_MELT_BUCKET.key()).canDrown(false),
            PlasticraftBlocks.ENGINEERING_PLASTIC_MELT
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> HEAT_RESISTANT_PLASTIC_MELT = FLUIDS.register(
        "heat_resistant_plastic_melt",
        () -> new StationaryPlasticMeltFluid(
            properties("heat_resistant_plastic_melt", PlasticraftItems.HEAT_RESISTANT_PLASTIC_MELT_BUCKET.key()).canDrown(false),
            PlasticraftBlocks.HEAT_RESISTANT_PLASTIC_MELT
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> CLEAR_PLASTIC_MELT = FLUIDS.register(
        "clear_plastic_melt",
        () -> new StationaryPlasticMeltFluid(
            properties("clear_plastic_melt", PlasticraftItems.CLEAR_PLASTIC_MELT_BUCKET.key()).canDrown(false),
            PlasticraftBlocks.CLEAR_PLASTIC_MELT
        )
    );

    public static final DeferredHolder<Fluid, BaseFlowingFluid> ELASTIC_PLASTIC_MELT = FLUIDS.register(
        "elastic_plastic_melt",
        () -> new StationaryPlasticMeltFluid(
            properties("elastic_plastic_melt", PlasticraftItems.ELASTIC_PLASTIC_MELT_BUCKET.key()).canDrown(false),
            PlasticraftBlocks.ELASTIC_PLASTIC_MELT
        )
    );

    private PlasticraftFluids() {
    }

    private static Fluid.Properties properties(String name, ResourceKey<Item> bucket) {
        return Fluid.Properties.of()
            .descriptionId("block.anvilcraftplasticraft." + name)
            .bucketItem(bucket)
            .drag(0.8f)
            .fallDistanceMultiplier(0)
            .explosionResistance(100)
            .soundEvent(SoundEvents.BUCKET_FILL)
            .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY);
    }

    public static void register(IEventBus modEventBus) {
        FLUIDS.register(modEventBus);
    }

    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluid(
            new HighViscosityResinFluidExtension(),
            LIQUID_HIGH_VISCOSITY_RESIN
        );
        event.registerFluid(fluidExtension("high_heat_fuel"), HIGH_HEAT_FUEL);
        event.registerFluid(fluidExtension("plastic_oil"), PLASTIC_OIL);
        event.registerFluid(fluidExtension("oil_essence"), CRUDE_OIL_ACID);
        event.registerFluid(new UniversalPlasticMeltFluidExtension(), UNIVERSAL_PLASTIC_MELT);
        event.registerFluid(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.ENGINEERING,
                AnvilcraftPlasticraft.of("fluid/engineering_plastic_melt"),
                true,
                0xFFFFFFFF
            ),
            ENGINEERING_PLASTIC_MELT
        );
        event.registerFluid(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.HEAT_RESISTANT,
                AnvilcraftPlasticraft.of("fluid/heat_resistant_plastic_melt"),
                true,
                0xFFFFFFFF
            ),
            HEAT_RESISTANT_PLASTIC_MELT
        );
        event.registerFluid(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.CLEAR,
                AnvilcraftPlasticraft.of("fluid/clear_plastic_melt"),
                false,
                0x99E7F6FF
            ),
            CLEAR_PLASTIC_MELT
        );
        event.registerFluid(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.ELASTIC,
                AnvilcraftPlasticraft.of("fluid/elastic_plastic_melt"),
                false,
                0x99FFFFFF
            ),
            ELASTIC_PLASTIC_MELT
        );
    }

    private static HighViscosityResinFluidExtension fluidExtension(String textureName) {
        Identifier texture = AnvilcraftPlasticraft.of("fluid/" + textureName);
        return new HighViscosityResinFluidExtension(
            texture,
            0xFFFFFFFF,
            1.0F,
            0xFFFFFFFF,
            false
        );
    }

    public static Identifier liquidHighViscosityResinId() {
        return LIQUID_HIGH_VISCOSITY_RESIN.getId();
    }
}
