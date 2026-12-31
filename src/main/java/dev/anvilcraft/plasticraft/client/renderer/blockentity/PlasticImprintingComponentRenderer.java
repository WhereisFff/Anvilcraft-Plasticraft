package dev.anvilcraft.plasticraft.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.PlasticImprintingComponentBlock;
import dev.anvilcraft.plasticraft.block.entity.PlasticImprintingComponentBlockEntity;
import dev.anvilcraft.plasticraft.client.renderer.PlasticBlockModel;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** 压印台的全息画布随控制器朝向转动，通电时保持全亮。 */
public final class PlasticImprintingComponentRenderer extends PlasticBlockEntityRenderer<PlasticImprintingComponentBlockEntity> {
    public static final PlasticBlockModel SCREEN_MODEL = new PlasticBlockModel(AnvilcraftPlasticraft.of("block/imprint_component_screen"));

    public PlasticImprintingComponentRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void extractGeometry(PlasticImprintingComponentBlockEntity component, float partialTick,
                                   PoseStack pose, PlasticRenderGeometry geometry, int light, int overlay) {
        BlockState state = component.getBlockState();
        if (state.getValue(PlasticImprintingComponentBlock.POWERED)) {
            pose.pushPose();
            pose.mulPose(MachineModelTransforms.facing(state.getValue(PlasticImprintingComponentBlock.FACING)));
            PlasticBlockModel.render(pose.last(),
                geometry.getBuffer(RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS)), SCREEN_MODEL.baked(),
                1, 1, 1, LightCoordsUtil.FULL_BRIGHT, overlay);
            pose.popPose();
        }
    }

    @Override
    public AABB getRenderBoundingBox(PlasticImprintingComponentBlockEntity component) {
        return new AABB(component.getBlockPos()).expandTowards(0, 2f / 16, 0);
    }
}
