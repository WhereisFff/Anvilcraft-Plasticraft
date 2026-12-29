package dev.anvilcraft.plasticraft.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.Plastic3DPrintingComponentBlock;
import dev.anvilcraft.plasticraft.block.entity.Plastic3DPrintingComponentBlockEntity;
import dev.anvilcraft.plasticraft.client.renderer.FluidRenderOpacity;
import dev.anvilcraft.plasticraft.client.renderer.PlasticBlockModel;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.client.renderer.PlasticVertexSource;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.dubhe.anvilcraft.client.support.FluidRenderHelper;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** 在 cg 体积内绘制储存的塑料熔体；有电时再用全亮类型绘制拆出的屏幕和眼睛。 */
public final class Plastic3DPrintingComponentRenderer
    extends PlasticBlockEntityRenderer<Plastic3DPrintingComponentBlockEntity> {
    public static final PlasticBlockModel EYE_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_component_eye")
    );
    public static final PlasticBlockModel SCREEN_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_component_screen")
    );
    private static final float TANK_INSET = 0.02F / 16.0F;
    private static final float TANK_MIN_X = 4.0F / 16.0F + TANK_INSET;
    private static final float TANK_MAX_X = 12.0F / 16.0F - TANK_INSET;
    private static final float TANK_MIN_Y = 4.0F / 16.0F + TANK_INSET;
    private static final float TANK_MAX_Y = 9.0F / 16.0F - TANK_INSET;
    private static final float TANK_MIN_Z = 2.0F / 16.0F + TANK_INSET;
    private static final float TANK_MAX_Z = 10.0F / 16.0F - TANK_INSET;


    public Plastic3DPrintingComponentRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void extractGeometry(
        Plastic3DPrintingComponentBlockEntity component,
        float partialTick,
        PoseStack poseStack,
        PlasticRenderGeometry bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        renderDynamicParts(
            component.getBlockState(),
            component.layers(),
            component.capacity(),
            poseStack,
            bufferSource,
            packedLight
        );
    }

    public static void renderDynamicParts(
        BlockState state,
        MeltLayers layers,
        int capacity,
        PoseStack poseStack,
        PlasticVertexSource bufferSource,
        int packedLight
    ) {
        Direction facing = state.hasProperty(Plastic3DPrintingComponentBlock.FACING)
            ? state.getValue(Plastic3DPrintingComponentBlock.FACING)
            : Direction.NORTH;
        boolean powered = state.hasProperty(Plastic3DPrintingComponentBlock.POWERED)
            && state.getValue(Plastic3DPrintingComponentBlock.POWERED);
        poseStack.pushPose();
        poseStack.mulPose(MachineModelTransforms.facing(facing));
        renderMelt(layers, capacity, poseStack, bufferSource, packedLight);
        if (powered) {
            renderStandaloneModel(
                poseStack, bufferSource, SCREEN_MODEL, RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS)
            );
            renderStandaloneModel(poseStack, bufferSource, EYE_MODEL, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS));
        }
        poseStack.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(Plastic3DPrintingComponentBlockEntity component) {
        return new AABB(component.getBlockPos()).inflate(0.25D).expandTowards(0.0D, 0.25D, 0.0D);
    }

    private static void renderMelt(
        MeltLayers layers,
        int capacity,
        PoseStack poseStack,
        PlasticVertexSource bufferSource,
        int packedLight
    ) {
        float bottom = TANK_MIN_Y;
        int amount = 0;
        for (int i = 0; i < layers.size(); i++) {
            var fluid = layers.get(i);
            amount += fluid.getAmount();
            float fill = Math.min(1, (float) amount / capacity);
            float top = Mth.lerp(fill, TANK_MIN_Y, TANK_MAX_Y);
            FluidRenderHelper.INSTANCE.renderFluidBox(
                FluidRenderOpacity.model(fluid).stillMaterial().sprite(), FluidResource.of(fluid),
                TANK_MIN_X,
                bottom,
                TANK_MIN_Z,
                TANK_MAX_X,
                top,
                TANK_MAX_Z,
                FluidRenderOpacity.tint(fluid), FluidRenderOpacity.vertices(bufferSource, FluidRenderOpacity.renderType(fluid)),
                poseStack.last(), packedLight, true, false
            );
            bottom = top;
        }
    }

    private static void renderStandaloneModel(
        PoseStack poseStack,
        PlasticVertexSource bufferSource,
        PlasticBlockModel location,
        RenderType renderType
    ) {
        BlockStateModel model = location.baked();
        PlasticBlockModel.render(
            poseStack.last(),
            bufferSource.getBuffer(renderType),
            model,
            0.0F,
            0.0F,
            0.0F,
            LightCoordsUtil.pack(15, 0),
            OverlayTexture.NO_OVERLAY
        );
    }
}
