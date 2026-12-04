package dev.anvilcraft.plasticraft.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.PlasticImprintingComponentBlock;
import dev.anvilcraft.plasticraft.block.entity.PlasticImprintingComponentBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** 压印台的全息画布随控制器朝向转动，通电时保持全亮。 */
public final class PlasticImprintingComponentRenderer implements BlockEntityRenderer<PlasticImprintingComponentBlockEntity> {
    public static final ModelResourceLocation SCREEN_MODEL = ModelResourceLocation.standalone(
        AnvilcraftPlasticraft.of("block/imprint_component_screen"));

    public PlasticImprintingComponentRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(PlasticImprintingComponentBlockEntity component, float partialTick,
                                   PoseStack pose, MultiBufferSource geometry, int light, int overlay) {
        BlockState state = component.getBlockState();
        if (state.getValue(PlasticImprintingComponentBlock.POWERED)) {
            pose.pushPose();
            pose.mulPose(MachineModelTransforms.facing(state.getValue(PlasticImprintingComponentBlock.FACING)));
            var minecraft = Minecraft.getInstance();
            minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), geometry.getBuffer(Sheets.translucentCullBlockSheet()),
                null, minecraft.getModelManager().getModel(SCREEN_MODEL), 1, 1, 1, LightTexture.FULL_BRIGHT, overlay);
            pose.popPose();
        }
    }

    @Override
    public AABB getRenderBoundingBox(PlasticImprintingComponentBlockEntity component) {
        return new AABB(component.getBlockPos()).expandTowards(0, 2f / 16, 0);
    }
}
