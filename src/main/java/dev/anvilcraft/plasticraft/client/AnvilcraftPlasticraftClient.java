package dev.anvilcraft.plasticraft.client;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureCache;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.client.button.BigRedButtonBlockEntityRenderer;
import dev.anvilcraft.plasticraft.client.event.PlasticraftPlacementPreviewRenderer;
import dev.anvilcraft.plasticraft.client.hud.AdhesiveBondHud;
import dev.anvilcraft.plasticraft.client.hud.BondedBlockTooltipProvider;
import dev.anvilcraft.plasticraft.client.hud.ImprintHud;
import dev.anvilcraft.plasticraft.client.particle.EnhancedPlasmaJetsParticle;
import dev.anvilcraft.plasticraft.client.particle.ExperienceVaporParticle;
import dev.anvilcraft.plasticraft.client.particle.FluidVaporParticle;
import dev.anvilcraft.plasticraft.client.particle.GaseousOilFlameParticle;
import dev.anvilcraft.plasticraft.client.renderer.AdhesivePatchRenderer;
import dev.anvilcraft.plasticraft.client.renderer.ClearPlasticRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.DynamicPlasticTextureManager;
import dev.anvilcraft.plasticraft.client.renderer.GranuleInHand;
import dev.anvilcraft.plasticraft.client.renderer.GranuleRenderer;
import dev.anvilcraft.plasticraft.client.renderer.HighViscosityResinFluidExtension;
import dev.anvilcraft.plasticraft.client.renderer.IgnitedFluidFlameRenderer;
import dev.anvilcraft.plasticraft.client.renderer.ImprintedSurfaceRenderer;
import dev.anvilcraft.plasticraft.client.renderer.MoldingAtlas;
import dev.anvilcraft.plasticraft.client.renderer.PlasticGeometryPicture;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteItemTint;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPreviewRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.PlasticTextureSpriteSource;
import dev.anvilcraft.plasticraft.client.renderer.StickerAtlas;
import dev.anvilcraft.plasticraft.client.renderer.StickerItemRenderer;
import dev.anvilcraft.plasticraft.client.renderer.UniversalPlasticItemRenderer;
import dev.anvilcraft.plasticraft.client.renderer.UniversalPlasticMeltFluidExtension;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.BondedEntityBlockEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.CondenserTowerBlockEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.HighHeatFuelCauldronBlockEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.ImprintWarehouseRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.Plastic3DPrintingComponentRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.PlasticImprintingComponentRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.PlasticMoldingChamberRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.HardenedResinAnvilRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.HardenedResinCauldronRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.client.renderer.entity.ResinAnvilRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.UniversalPlasticEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingProjectionRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingViewportRenderer;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingViewportResources;
import dev.anvilcraft.plasticraft.client.selection.PlasticSelectionGeometry;
import dev.anvilcraft.plasticraft.client.selection.PlasticSelectionIntegration;
import dev.anvilcraft.plasticraft.init.PlasticraftParticles;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.item.PlasticraftCreativeTabState;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.mixin.WipBlockEntityRendererMixin;
import dev.dubhe.anvilcraft.api.tooltip.HudTooltipManager;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/** 注册 Plasticraft 的客户端渲染、色板和界面入口。 */
@Mod(value = AnvilcraftPlasticraft.MOD_ID, dist = Dist.CLIENT)
public final class AnvilcraftPlasticraftClient {
    public AnvilcraftPlasticraftClient(IEventBus modEventBus, ModContainer ignoredContainer) {
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerRenderers);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerFluidExtensions);
        modEventBus.addListener(AnvilcraftPlasticraftClient::clientSetup);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerAdditionalModels);
        modEventBus.addListener(BigRedButtonBlockEntityRenderer::registerModels);
        modEventBus.addListener(PlasticSelectionIntegration::reload);
        modEventBus.addListener(PlasticraftPlacementPreviewRenderer::reload);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerParticleProviders);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerGuiLayers);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerReloadListeners);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerBlockColors);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerItemColors);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerSpecialModels);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerFluidModels);
        modEventBus.addListener(ClearPlasticRenderTypes::register);
        modEventBus.addListener(StickerItemRenderer::registerShellPipelines);
        modEventBus.addListener(PlasticPreviewRenderTypes::register);
        modEventBus.addListener(MoldingProjectionRenderTypes::register);
        modEventBus.addListener(MoldingViewportRenderer::register);
        modEventBus.addListener(PlasticGeometryPicture::register);
        modEventBus.addListener(GranuleInHand::register);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, GranuleInHand::renderHand);
        modEventBus.addListener(PlasticTextureSpriteSource::registerType);
        NeoForge.EVENT_BUS.addListener(PlasticItemTooltipHandler::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(AnvilcraftPlasticraftClient::clearPlasticTextureCache);
        NeoForge.EVENT_BUS.addListener(StickerAtlas.INSTANCE::clientTick);
        NeoForge.EVENT_BUS.addListener(MoldingAtlas::clientTick);
        AnvilCraftClientApiBootstrap.register();
        // 硬化树脂和树脂均为固定颜色材料，不注册方块或物品着色处理器。
        // 后续支持调色板的材料在此按需注册。
    }

    private static void clearPlasticTextureCache(ClientPlayerNetworkEvent.LoggingOut event) {
        PlasticTextureCache.clear();
        DynamicPlasticTextureManager.INSTANCE.clear();
        StickerAtlas.INSTANCE.clear();
        ImprintedSurfaceRenderer.clearEntityAim();
        MoldingViewportResources.INSTANCE.closeAll();
        PlasticraftCreativeTabState.reset();
        PlasticSelectionGeometry.clear();
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // Registrum 在客户端初始化事件内注册原装按钮，排队到该事件结束后再安装扩展渲染器。
            BigRedButtonBlockEntityRenderer.registerRenderer();
            PlasticSelectionIntegration.register();
            HudTooltipManager.INSTANCE.registerBlockTooltip(new BondedBlockTooltipProvider());
        });
    }

    private static void registerBlockColors(RegisterColorHandlersEvent.BlockTintSources event) {
        for (PlasticMaterial material : PlasticMaterial.values()) {
            event.register(List.of(state -> PlasticPaletteItemTint.color(material,
                state.getValue(UniversalPlasticMeltCauldronBlock.COLOR))), material.meltCauldron());
        }
    }

    private static void registerItemColors(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(AnvilcraftPlasticraft.of("palette"), PlasticPaletteItemTint.CODEC);
    }

    private static void registerSpecialModels(RegisterSpecialModelRendererEvent event) {
        event.register(AnvilcraftPlasticraft.of("plastic_bead"), GranuleRenderer.Unbaked.CODEC);
        event.register(AnvilcraftPlasticraft.of("plastic"), UniversalPlasticItemRenderer.Unbaked.CODEC);
        event.register(AnvilcraftPlasticraft.of("entity_stickers"), StickerItemRenderer.Unbaked.CODEC);
    }

    private static void registerFluidModels(RegisterFluidModelsEvent event) {
        for (var entry : PlasticraftFluids.FLUIDS.getEntries()) {
            var fluid = entry.get();
            var extension = (HighViscosityResinFluidExtension) IClientFluidTypeExtensions.of(fluid);
            event.register(extension.model(), fluid);
        }
    }

    private static void registerAdditionalModels(ModelEvent.RegisterStandalone event) {
        for (String name : List.of("lapis_ore", "deepslate_lapis_ore")) {
            Identifier id = AnvilcraftPlasticraft.of("block/wip_display/" + name);
            var key = WipBlockEntityRendererMixin.plasticraft$modelKeys()
                .computeIfAbsent(id, model -> new StandaloneModelKey<BlockStateModel>(model::toString));
            event.register(key, SimpleUnbakedStandaloneModel.blockStateModel(id));
        }
        PlasticMoldingChamberRenderer.PRINTER_FRAME_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_GLASS_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_GUI_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_X_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_Y_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_Z_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_Z_EYE_MODEL.register(event);
        Plastic3DPrintingComponentRenderer.EYE_MODEL.register(event);
        Plastic3DPrintingComponentRenderer.SCREEN_MODEL.register(event);
        PlasticImprintingComponentRenderer.SCREEN_MODEL.register(event);
        ImprintWarehouseRenderer.registerModels(event);
        PlasticMoldingChamberRenderer.PRINTER_DOOR_LEFT_MODEL.register(event);
        PlasticMoldingChamberRenderer.PRINTER_DOOR_RIGHT_MODEL.register(event);
        HardenedResinCauldronRenderer.OUTLET_MODEL.register(event);
        AdhesivePatchRenderer.MODEL.register(event);
        IgnitedFluidFlameRenderer.BLUE_FLAME_MODEL.register(event);
        IgnitedFluidFlameRenderer.LARGE_BLUE_FLAME_MODEL.register(event);
        IgnitedFluidFlameRenderer.ORDINARY_FLAME_MODEL.register(event);
        PlasticEntityRenderHelper.HAMMER_AXIS_MODEL.register(event);
    }

    private static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(PlasticraftParticles.FLUID_VAPOR.get(), FluidVaporParticle.Provider::new);
        event.registerSpriteSet(PlasticraftParticles.DYNAMIC_FLUID_VAPOR.get(), FluidVaporParticle.DynamicProvider::new);
        event.registerSpriteSet(PlasticraftParticles.ENHANCED_PLASMA_JETS.get(), EnhancedPlasmaJetsParticle.Provider::new);
        event.registerSpecial(PlasticraftParticles.EXPERIENCE_VAPOR.get(), new ExperienceVaporParticle.Provider(false));
        event.registerSpecial(PlasticraftParticles.EXPERIENCE_VAPOR_OUTLET.get(), new ExperienceVaporParticle.Provider(true));
        event.registerSpriteSet(PlasticraftParticles.GASEOUS_OIL_FLAME.get(), GaseousOilFlameParticle.Provider::new);
    }

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(AnvilcraftPlasticraft.of("adhesive_bond_hud"), AdhesiveBondHud::render);
        event.registerAboveAll(AnvilcraftPlasticraft.of("imprint_hud"), ImprintHud::render);
    }

    private static void registerReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(AnvilcraftPlasticraft.of("molding_viewport"), MoldingViewportResources.INSTANCE);
        event.addListener(AnvilcraftPlasticraft.of("plastic_palette"), PlasticPaletteTintManager.INSTANCE);
        event.addListener(AnvilcraftPlasticraft.of("dynamic_plastic"), DynamicPlasticTextureManager.INSTANCE);
        event.addListener(AnvilcraftPlasticraft.of("sticker_atlas"), StickerAtlas.INSTANCE);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PlasticraftEntities.HARDEND_RESIN_ANVIL.get(), HardenedResinAnvilRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(), HardenedResinCauldronRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.HARDENED_RESIN_CRATE.get(), UniversalPlasticEntityRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.RESIN_ANVIL.get(), ResinAnvilRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), UniversalPlasticEntityRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.ENGINEERING_PLASTIC.get(), UniversalPlasticEntityRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.HEAT_RESISTANT_PLASTIC.get(), UniversalPlasticEntityRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.CLEAR_PLASTIC.get(), UniversalPlasticEntityRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.ELASTIC_PLASTIC.get(), UniversalPlasticEntityRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.BONDED_SEAT.get(), NoopRenderer::new);
        event.registerBlockEntityRenderer(
            PlasticraftBlockEntities.PLASTIC_3D_PRINTING_COMPONENT.get(),
            Plastic3DPrintingComponentRenderer::new
        );
        event.registerBlockEntityRenderer(
            PlasticraftBlockEntities.PLASTIC_IMPRINTING_COMPONENT.get(),
            PlasticImprintingComponentRenderer::new
        );
        event.registerBlockEntityRenderer(PlasticraftBlockEntities.PLASTIC_MOLDING_CHAMBER.get(), PlasticMoldingChamberRenderer::new);
        event.registerBlockEntityRenderer(PlasticraftBlockEntities.BONDED_ENTITY.get(), BondedEntityBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(PlasticraftBlockEntities.CONDENSER_TOWER.get(), CondenserTowerBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(
            PlasticraftBlockEntities.HIGH_HEAT_FUEL_CAULDRON.get(),
            HighHeatFuelCauldronBlockEntityRenderer::new
        );
    }

    private static void registerFluidExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(
            new HighViscosityResinFluidExtension(),
            PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN_TYPE
        );
        event.registerFluidType(fluidExtension("high_heat_fuel"), PlasticraftFluids.HIGH_HEAT_FUEL_TYPE);
        event.registerFluidType(fluidExtension("plastic_oil"), PlasticraftFluids.PLASTIC_OIL_TYPE);
        event.registerFluidType(fluidExtension("oil_essence"), PlasticraftFluids.CRUDE_OIL_ACID_TYPE);
        event.registerFluidType(new UniversalPlasticMeltFluidExtension(), PlasticraftFluids.UNIVERSAL_PLASTIC_MELT_TYPE);
        event.registerFluidType(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.ENGINEERING,
                AnvilcraftPlasticraft.of("fluid/engineering_plastic_melt"),
                true,
                0xFFFFFFFF
            ),
            PlasticraftFluids.ENGINEERING_PLASTIC_MELT_TYPE
        );
        event.registerFluidType(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.HEAT_RESISTANT,
                AnvilcraftPlasticraft.of("fluid/heat_resistant_plastic_melt"),
                true,
                0xFFFFFFFF
            ),
            PlasticraftFluids.HEAT_RESISTANT_PLASTIC_MELT_TYPE
        );
        event.registerFluidType(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.CLEAR,
                AnvilcraftPlasticraft.of("fluid/clear_plastic_melt"),
                false,
                0x99E7F6FF
            ),
            PlasticraftFluids.CLEAR_PLASTIC_MELT_TYPE
        );
        event.registerFluidType(
            new UniversalPlasticMeltFluidExtension(
                PlasticMaterial.ELASTIC,
                AnvilcraftPlasticraft.of("fluid/elastic_plastic_melt"),
                false,
                0x99FFFFFF
            ),
            PlasticraftFluids.ELASTIC_PLASTIC_MELT_TYPE
        );
    }

    private static HighViscosityResinFluidExtension fluidExtension(String textureName) {
        Identifier texture = AnvilcraftPlasticraft.of("fluid/" + textureName);
        return new HighViscosityResinFluidExtension(
            texture,
            0xFFFFFFFF,
            1f,
            0xFFFFFFFF,
            false
        );
    }
}
