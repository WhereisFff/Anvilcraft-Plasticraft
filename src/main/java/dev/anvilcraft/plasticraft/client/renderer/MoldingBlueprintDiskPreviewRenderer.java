package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorSceneMesh;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorScenePart;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorVertex;
import dev.anvilcraft.plasticraft.client.molding.scene.MoldingSceneBuilder;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDisk;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.dubhe.anvilcraft.client.gui.tooltip.StructurePreviewPlacement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** 在结构磁盘悬浮窗中渲染自包含成型蓝图。 */
final class MoldingBlueprintDiskPreviewRenderer {
    private static final float ROTATION_SPEED = 2.0F;
    private static final int MODEL_COLOR = 0xFF75BFFF;
    private static String cachedToken = "";
    private static @Nullable Preview cachedPreview;

    private MoldingBlueprintDiskPreviewRenderer() {
    }

    static @Nullable Preview preview(ItemStack stack) {
        String token = MoldingBlueprintDisk.previewToken(stack);
        if (token.isEmpty()) {
            return null;
        }
        if (token.equals(cachedToken)) {
            return cachedPreview;
        }
        cachedToken = token;
        cachedPreview = MoldingBlueprintDisk.read(stack)
            .flatMap(blueprint -> MoldingModelBounds.visible(blueprint.model())
                .map(bounds -> createPreview(blueprint, bounds)))
            .orElse(null);
        return cachedPreview;
    }

    private static Preview createPreview(MoldingBlueprint blueprint, MoldingModelBounds bounds) {
        return new Preview(
            bounds,
            MoldingSceneBuilder.buildWorldSurfaces(blueprint.modelHash().hashCode(), blueprint.model())
        );
    }

    static void renderModel(
        GuiGraphicsExtractor graphics,
        Preview preview,
        StructurePreviewPlacement placement,
        long gameTime
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        MoldingVec3 size = preview.bounds.sizePixels();
        MoldingVec3 center = preview.bounds.minimum().add(preview.bounds.maximum()).scale(0.5D);
        double horizontalSize = Math.max(1.0D, Math.max(size.x(), size.z()));
        double verticalSize = Math.max(1.0D, size.y());
        float modelSize = placement.size() * 0.75F;
        float scaleX = (float) (modelSize / (horizontalSize * Mth.SQRT_OF_TWO));
        float scaleY = (float) (modelSize / verticalSize);
        float scale = Math.min(scaleX, scaleY);

        DeltaTracker tracker = minecraft.getDeltaTracker();
        float rotation = (gameTime + tracker.getGameTimeDeltaPartialTick(true))
            * ROTATION_SPEED + 45.0F;
        PoseStack pose = new PoseStack();
        pose.scale(-1, -1, 1);
        pose.mulPose(Axis.XP.rotationDegrees(-30.0F));
        pose.mulPose(Axis.YP.rotationDegrees(rotation));
        pose.translate(-center.x(), -center.y(), -center.z());

        PlasticRenderGeometry buffers = new PlasticRenderGeometry();
        RenderType renderType = PlasticPreviewRenderTypes.coloredQuads();
        VertexConsumer consumer = buffers.getBuffer(renderType);
        for (EditorScenePart part : preview.mesh.parts()) {
            int[] indices = part.indices();
            for (int index : indices) {
                EditorVertex vertex = part.vertices().get(index);
                consumer.addVertex(pose.last().pose(), vertex.x(), vertex.y(), vertex.z())
                    .setColor(tint(vertex.color()));
            }
        }
        PlasticGeometryPicture.add(graphics, buffers, placement.x(), placement.y(), placement.size(), placement.size(), scale);
    }

    private static int tint(int sourceColor) {
        int brightness = sourceColor >> 16 & 0xFF;
        int red = ((MODEL_COLOR >> 16) & 0xFF) * brightness / 255;
        int green = ((MODEL_COLOR >> 8) & 0xFF) * brightness / 255;
        int blue = (MODEL_COLOR & 0xFF) * brightness / 255;
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    record Preview(MoldingModelBounds bounds, EditorSceneMesh mesh) {
    }
}
