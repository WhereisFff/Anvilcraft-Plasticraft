package dev.anvilcraft.plasticraft.client;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureCache;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.client.button.BigRedButtonBlockEntityRenderer;
import dev.anvilcraft.plasticraft.client.button.MountedBlockProjection;
import dev.anvilcraft.plasticraft.client.button.MountedButtonItemModel;
import dev.anvilcraft.plasticraft.client.event.PlasticraftPlacementPreviewRenderer;
import dev.anvilcraft.plasticraft.client.hud.AdhesiveBondHud;
import dev.anvilcraft.plasticraft.client.hud.BondedBlockTooltipProvider;
import dev.anvilcraft.plasticraft.client.hud.ImprintHud;
import dev.anvilcraft.plasticraft.client.particle.EnhancedPlasmaJetsParticle;
import dev.anvilcraft.plasticraft.client.particle.ExperienceVaporParticle;
import dev.anvilcraft.plasticraft.client.particle.FluidVaporParticle;
import dev.anvilcraft.plasticraft.client.particle.GaseousOilFlameParticle;
import dev.anvilcraft.plasticraft.client.renderer.AdhesivePatchRenderer;
import dev.anvilcraft.plasticraft.client.renderer.DynamicPlasticTextureManager;
import dev.anvilcraft.plasticraft.client.renderer.GranuleInHand;
import dev.anvilcraft.plasticraft.client.renderer.HighViscosityResinFluidExtension;
import dev.anvilcraft.plasticraft.client.renderer.IgnitedFluidFlameRenderer;
import dev.anvilcraft.plasticraft.client.renderer.ImprintedSurfaceRenderer;
import dev.anvilcraft.plasticraft.client.renderer.MoldingAtlas;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPreviewRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.PlasticTextureSpriteSource;
import dev.anvilcraft.plasticraft.client.renderer.StickerAtlas;
import dev.anvilcraft.plasticraft.client.renderer.StickerItemRenderer;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTypes;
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
import dev.anvilcraft.plasticraft.client.renderer.entity.ResinAnvilRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.UniversalPlasticEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingViewportBackend1211;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingViewportResources;
import dev.anvilcraft.plasticraft.client.selection.PlasticSelectionGeometry;
import dev.anvilcraft.plasticraft.client.selection.PlasticSelectionIntegration;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.PlasticraftParticles;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.item.PlasticraftCreativeTabState;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.api.tooltip.HudTooltipManager;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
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
        modEventBus.addListener(BigRedButtonBlockEntityRenderer::reload);
        modEventBus.addListener(PlasticSelectionIntegration::reload);
        modEventBus.addListener(PlasticraftPlacementPreviewRenderer::reload);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerParticleProviders);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerGuiLayers);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerReloadListeners);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerBlockColors);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerItemColors);
        modEventBus.addListener(AnvilcraftPlasticraftClient::registerClientExtensions);
        modEventBus.addListener(MoldingViewportBackend1211::registerShaders);
        modEventBus.addListener(PlasticPreviewRenderTypes::registerShader);
        modEventBus.addListener(StickerRenderTypes::registerShader);
        modEventBus.addListener(PlasticTextureSpriteSource::registerType);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, GranuleInHand::renderHand);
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
        MountedBlockProjection.clear();
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            BigRedButtonBlockEntityRenderer.registerRenderer();
            PlasticSelectionIntegration.register();
            HudTooltipManager.INSTANCE.registerBlockTooltip(new BondedBlockTooltipProvider());
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(),
                RenderType.translucent()
            );
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.FLOWING_LIQUID_HIGH_VISCOSITY_RESIN.get(),
                RenderType.translucent()
            );
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.HIGH_HEAT_FUEL.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.FLOWING_HIGH_HEAT_FUEL.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.PLASTIC_OIL.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.FLOWING_PLASTIC_OIL.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.CRUDE_OIL_ACID.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.FLOWING_CRUDE_OIL_ACID.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.FLOWING_UNIVERSAL_PLASTIC_MELT.get(),
                RenderType.cutout()
            );
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.ENGINEERING_PLASTIC_MELT.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.FLOWING_ENGINEERING_PLASTIC_MELT.get(),
                RenderType.cutout()
            );
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.HEAT_RESISTANT_PLASTIC_MELT.get(),
                RenderType.cutout()
            );
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.FLOWING_HEAT_RESISTANT_PLASTIC_MELT.get(),
                RenderType.cutout()
            );
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.CLEAR_PLASTIC_MELT.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.FLOWING_CLEAR_PLASTIC_MELT.get(),
                RenderType.translucent()
            );
            ItemBlockRenderTypes.setRenderLayer(PlasticraftBlocks.CLEAR_PLASTIC.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftFluids.ELASTIC_PLASTIC_MELT.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(
                PlasticraftFluids.FLOWING_ELASTIC_PLASTIC_MELT.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(PlasticraftBlocks.ELASTIC_PLASTIC.get(), RenderType.translucent());
            for (var block : List.of(PlasticraftBlocks.HARDEND_RESIN_ANVIL, PlasticraftBlocks.RESIN_ANVIL,
                PlasticraftBlocks.HARDEND_RESIN_CAULDRON, PlasticraftBlocks.HARDENED_RESIN_CRATE)) {
                ItemProperties.register(block.asItem(), AnvilcraftPlasticraft.of("has_stickers"),
                    (stack, level, entity, seed) -> stack.has(PlasticraftDataComponents.ENTITY_STICKERS.get()) ? 1 : 0);
            }
            for (PlasticMaterial material : PlasticMaterial.values()) {
                ItemProperties.register(
                    material.productBlock().asItem(),
                    AnvilcraftPlasticraft.of("plastic_color"),
                    (stack, level, entity, seed) -> PlasticMeltColor.get(stack).getId()
                );
            }
        });
    }

    private static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        for (PlasticMaterial material : PlasticMaterial.values()) {
            registerMeltCauldronColor(event, material, material.meltCauldron());
        }
    }

    private static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        for (PlasticMaterial material : PlasticMaterial.values()) {
            registerGranuleColor(event, material, material.granule());
            registerMeltBucketColor(event, material, material.bucket());
        }
    }

    private static void registerMeltCauldronColor(
        RegisterColorHandlersEvent.Block event,
        PlasticMaterial material,
        Block block
    ) {
        event.register(
            (state, level, pos, tintIndex) -> tintIndex == 0
                ? materialTint(
                    material,
                    state.getValue(UniversalPlasticMeltCauldronBlock.COLOR)
                )
                : 0xFFFFFFFF,
            block
        );
    }

    private static void registerGranuleColor(
        RegisterColorHandlersEvent.Item event,
        PlasticMaterial material,
        Item item
    ) {
        event.register(
            (stack, tintIndex) -> tintIndex == 0
                ? material.isTransparent()
                    ? PlasticPaletteTintManager.INSTANCE.transparentTint(material, PlasticMeltColor.get(stack))
                    : PlasticPaletteTintManager.INSTANCE.tint(material, PlasticMeltColor.get(stack))
                : 0xFFFFFFFF,
            item
        );
    }

    private static void registerMeltBucketColor(
        RegisterColorHandlersEvent.Item event,
        PlasticMaterial material,
        Item item
    ) {
        event.register(
            (stack, tintIndex) -> tintIndex == 1
                ? materialTint(material, PlasticMeltColor.get(stack))
                : 0xFFFFFFFF,
            item
        );
    }

    private static int materialTint(PlasticMaterial material, DyeColor color) {
        return material.isTransparent()
            ? PlasticPaletteTintManager.INSTANCE.transparentTint(material, color)
            : PlasticPaletteTintManager.INSTANCE.tint(material, color);
    }

    private static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return MountedButtonItemModel.getInstance();
            }
        }, ModBlocks.BIG_RED_BUTTON.asItem());
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return StickerItemRenderer.getInstance();
            }
        }, PlasticraftItems.PLASTIC_STICKER.get(), PlasticraftItems.PLASTIC_WALLPAPER.get(),
            PlasticraftBlocks.RESIN_ANVIL.asItem(), PlasticraftBlocks.HARDEND_RESIN_ANVIL.asItem(),
            PlasticraftBlocks.HARDEND_RESIN_CAULDRON.asItem(), PlasticraftBlocks.HARDENED_RESIN_CRATE.asItem());
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return UniversalPlasticItemRenderer.getInstance();
            }
        }, PlasticraftBlocks.UNIVERSAL_PLASTIC.asItem(), PlasticraftBlocks.ENGINEERING_PLASTIC.asItem(),
            PlasticraftBlocks.CLEAR_PLASTIC.asItem(), PlasticraftBlocks.HEAT_RESISTANT_PLASTIC.asItem(),
            PlasticraftBlocks.ELASTIC_PLASTIC.asItem());
    }

    private static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (String name : List.of("lapis_ore", "deepslate_lapis_ore")) {
            event.register(ModelResourceLocation.standalone(AnvilcraftPlasticraft.of("block/wip_display/" + name)));
        }
        event.register(PlasticMoldingChamberRenderer.PRINTER_FRAME_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_GLASS_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_GUI_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_X_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_Y_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_Z_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_Z_EYE_MODEL);
        event.register(Plastic3DPrintingComponentRenderer.EYE_MODEL);
        event.register(Plastic3DPrintingComponentRenderer.SCREEN_MODEL);
        event.register(PlasticImprintingComponentRenderer.SCREEN_MODEL);
        ImprintWarehouseRenderer.registerModels(event);
        event.register(ModelResourceLocation.standalone(AnvilcraftPlasticraft.of("item/plastic_wallpaper_base")));
        event.register(ModelResourceLocation.standalone(AnvilcraftPlasticraft.of("item/plastic_sticker_base")));
        event.register(PlasticMoldingChamberRenderer.PRINTER_DOOR_LEFT_MODEL);
        event.register(PlasticMoldingChamberRenderer.PRINTER_DOOR_RIGHT_MODEL);
        event.register(HardenedResinCauldronRenderer.OUTLET_MODEL);
        event.register(AdhesivePatchRenderer.MODEL);
        event.register(IgnitedFluidFlameRenderer.BLUE_FLAME_MODEL);
        event.register(IgnitedFluidFlameRenderer.LARGE_BLUE_FLAME_MODEL);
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

    private static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(MoldingViewportResources.INSTANCE);
        event.registerReloadListener(PlasticPaletteTintManager.INSTANCE);
        event.registerReloadListener(DynamicPlasticTextureManager.INSTANCE);
        event.registerReloadListener(StickerAtlas.INSTANCE);
        event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> {
        });
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PlasticraftEntities.HARDEND_RESIN_ANVIL.get(), HardenedResinAnvilRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.HARDEND_RESIN_CAULDRON.get(), HardenedResinCauldronRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.RESIN_ANVIL.get(), ResinAnvilRenderer::new);
        event.registerEntityRenderer(PlasticraftEntities.HARDENED_RESIN_CRATE.get(), UniversalPlasticEntityRenderer::new);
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
        ResourceLocation texture = AnvilcraftPlasticraft.of("fluid/" + textureName);
        return new HighViscosityResinFluidExtension(
            texture,
            0xFFFFFFFF,
            1f,
            0xFFFFFFFF,
            false
        );
    }
}
