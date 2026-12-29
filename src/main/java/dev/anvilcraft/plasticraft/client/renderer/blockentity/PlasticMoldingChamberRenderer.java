package dev.anvilcraft.plasticraft.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberStructure;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorDrawPhase;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorSceneMesh;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorScenePart;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorVertex;
import dev.anvilcraft.plasticraft.client.molding.scene.MoldingSceneBuilder;
import dev.anvilcraft.plasticraft.client.renderer.ClearPlasticRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.FluidRenderOpacity;
import dev.anvilcraft.plasticraft.client.renderer.MoldingAtlas;
import dev.anvilcraft.plasticraft.client.renderer.PlasticBlockModel;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPreviewRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.client.renderer.PrintingSurface;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingProjectionRenderTypes;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintedGeometry;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingDoorState;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.dubhe.anvilcraft.client.support.FluidRenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** 用同一世界坐标系绘制编辑投影、粘土模具和逐体素打印机构。 */
public final class PlasticMoldingChamberRenderer extends PlasticBlockEntityRenderer<PlasticMoldingChamberBlockEntity> {
    private static final int CLEAR_PLASTIC_PREVIEW_ALPHA = 0x88000000;
    public static final PlasticBlockModel PRINTER_FRAME_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse")
    );
    public static final PlasticBlockModel PRINTER_GLASS_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_glass")
    );
    public static final PlasticBlockModel PRINTER_GUI_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_gui")
    );
    public static final PlasticBlockModel PRINTER_X_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_x")
    );
    public static final PlasticBlockModel PRINTER_Y_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_y")
    );
    public static final PlasticBlockModel PRINTER_Z_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_z")
    );
    public static final PlasticBlockModel PRINTER_Z_EYE_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_z_eye")
    );
    public static final PlasticBlockModel PRINTER_DOOR_LEFT_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_door_left")
    );
    public static final PlasticBlockModel PRINTER_DOOR_RIGHT_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/print_warehouse_door_right")
    );
    public static final MoldingVec3 PRINTER_MODEL_ORIGIN = new MoldingVec3(16.0D, 16.0D, 16.0D);
    private static final double WORLD_PROJECTION_LIFT_PIXELS = 0.05D;
    private static final float PROJECTION_HOLOGRAM_ALPHA = 0.55F;
    private static final double PRINTER_RENDER_MAX_Y = 58.0D;
    private static final double PRINTER_DOOR_TRAVEL = 16;
    private static final float TANK_MIN_X = 10.6F / 16.0F;
    private static final float TANK_MAX_X = 14.4F / 16.0F;
    private static final float TANK_MIN_Y = 5.05F / 16.0F;
    private static final float TANK_MAX_Y = 10.95F / 16.0F;
    private static final float TANK_MIN_Z = 7.1F / 16.0F;
    private static final float TANK_MAX_Z = 10.9F / 16.0F;
    private static final float TANK_ORIGIN_X = 12.5F / 16.0F;
    private static final float TANK_ORIGIN_Y = 8.0F / 16.0F;
    private static final float TANK_ORIGIN_Z = 7.0F / 16.0F;

    private final Map<PlasticMoldingChamberBlockEntity, CachedProjection> projectionCache = new WeakHashMap<>();
    private final Map<PlasticMoldingChamberBlockEntity, CachedRenderBounds> boundsCache = new WeakHashMap<>();
    private final Map<PlasticMoldingChamberBlockEntity, CachedPrintedGeometry> printedCache = new WeakHashMap<>();

    public PlasticMoldingChamberRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void extractGeometry(
        PlasticMoldingChamberBlockEntity chamber,
        float partialTick,
        PoseStack poseStack,
        PlasticRenderGeometry bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        renderStagingTank(chamber, poseStack, bufferSource, packedLight);
        if (showsImprintWarehouse(chamber)) {
            ImprintWarehouseRenderer.render(chamber, partialTick, poseStack, bufferSource, packedLight);
            return;
        }
        if (chamber.showsWorldProjection()) {
            renderProjection(chamber, poseStack, bufferSource);
        }
        if (chamber.isPrintingProcess()) {
            renderPrintedSurface(chamber, poseStack, bufferSource, packedLight);
        }
        if (chamber.printingComponentPresent()) {
            this.renderPrinter(chamber, partialTick, poseStack, bufferSource, packedLight);
        }
        if (chamber.hasMoldCollision()) {
            renderMold(chamber, partialTick, poseStack, bufferSource);
        }
    }

    private static boolean showsImprintWarehouse(PlasticMoldingChamberBlockEntity chamber) {
        return chamber.imprintingComponentPresent() && !chamber.printingDischargeOpen()
            && (!chamber.isLocked() || chamber.cycleFormingMode() == MoldingFormingMode.IMPRINTING);
    }

    private static void renderStagingTank(
        PlasticMoldingChamberBlockEntity chamber,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight
    ) {
        var layers = chamber.stagingLayers();
        if (layers.isEmpty()) {
            return;
        }
        Direction facing = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        float blockRotation = (facing.toYRot() + 180.0F) % 360.0F;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-blockRotation));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        poseStack.translate(TANK_ORIGIN_X, TANK_ORIGIN_Y, TANK_ORIGIN_Z);
        poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
        poseStack.translate(-TANK_ORIGIN_X, -TANK_ORIGIN_Y, -TANK_ORIGIN_Z);
        float fluidBottom = TANK_MIN_Y;
        int amount = 0;
        for (int i = 0; i < layers.size(); i++) {
            FluidStack fluid = layers.get(i);
            amount += fluid.getAmount();
            float fill = (float) amount / PlasticMoldingChamberBlockEntity.STAGING_TANK_CAPACITY;
            float fluidTop = Mth.lerp(fill, TANK_MIN_Y, TANK_MAX_Y);
            var model = FluidRenderOpacity.model(fluid);
            RenderType layer = FluidRenderOpacity.renderType(fluid);
            var tint = model.fluidTintSource();
            FluidRenderHelper.INSTANCE.renderFluidBox(
                model.stillMaterial().sprite(),
                FluidResource.of(fluid),
                TANK_MIN_X,
                fluidBottom,
                TANK_MIN_Z,
                TANK_MAX_X,
                fluidTop,
                TANK_MAX_Z,
                tint == null ? -1 : tint.colorAsStack(fluid),
                FluidRenderOpacity.vertices(bufferSource, layer),
                poseStack.last(),
                packedLight,
                true,
                false
            );
            fluidBottom = fluidTop;
        }
        poseStack.popPose();
    }

    private void renderProjection(
        PlasticMoldingChamberBlockEntity chamber,
        PoseStack poseStack,
        PlasticRenderGeometry bufferSource
    ) {
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        Vector3d directionToCamera = worldDirectionToCamera(chamber, front);
        Vector3d cameraPosition = new Vector3d(directionToCamera).mul(16.0D).add(24.0D, 24.0D, 24.0D);
        CachedProjection cached = this.projectionCache.get(chamber);
        boolean printing = chamber.isLocked()
            ? chamber.cycleFormingMode() == MoldingFormingMode.PRINTING
            : chamber.formingMode() == MoldingFormingMode.PRINTING;
        if (cached == null || cached.revision != chamber.revision()) {
            cached = new CachedProjection(
                chamber.revision(),
                MoldingSceneBuilder.buildWorldSurfaces(chamber.revision(), chamber.model())
            );
            this.projectionCache.put(chamber, cached);
        }
        EditorSceneMesh guides = MoldingSceneBuilder.buildWorldGuides(
            directionToCamera,
            worldUnitsPerPixel(directionToCamera.length()) * 16.0D,
            cameraPosition,
            printing && !chamber.hasSpaceOvercompressor()
        );
        Matrix4f pose = poseStack.last().pose();
        renderHologramSurfaces(cached.mesh, chamber, front, pose, bufferSource);
        renderMesh(guides, chamber, front, pose, bufferSource, false);
    }

    private void renderPrintedSurface(
        PlasticMoldingChamberBlockEntity chamber,
        PoseStack poseStack,
        PlasticRenderGeometry bufferSource,
        int packedLight
    ) {
        int completed = Math.min(chamber.printingProgress(), chamber.printingTotal());
        if (completed <= 0) return;
        String modelHash = chamber.bakedModel().modelHash();
        CachedPrintedGeometry cached = this.printedCache.get(chamber);
        if (cached == null || !cached.modelHash.equals(modelHash)) {
            try {
                cached = new CachedPrintedGeometry(
                    modelHash,
                    MoldingPrintedGeometry.prepare(chamber.model(), chamber.printingPlan())
                );
            } catch (RuntimeException exception) {
                AnvilcraftPlasticraft.LOGGER.debug(
                    "Unable to build plastic printing preview at {}",
                    chamber.getBlockPos(),
                    exception
                );
                cached = CachedPrintedGeometry.empty(modelHash);
            }
            this.printedCache.put(chamber, cached);
        }
        cached.geometry.advanceTo(completed);
        if (cached.geometry.isEmpty()) return;

        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        Matrix4f pose = poseStack.last().pose();
        if (chamber.compressedPrint()) {
            Vec3 center = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(front, 24, 0, 24);
            float base = (float) (MoldingModelBounds.PRINTING_WORKSPACE_VERTICAL_MIN / MoldingModelBounds.PIXELS_PER_BLOCK);
            pose = new Matrix4f(pose).translate((float) center.x, base, (float) center.z)
                .scale((float) MoldingModelBounds.PRINT_SCALE)
                .translate((float) -center.x, 0, (float) -center.z);
        }
        int skyDarken = chamber.getLevel() == null ? 0 : chamber.getLevel().getSkyDarken();
        float brightness = worldBrightness(packedLight, skyDarken);
        FluidStack material = chamber.printingMaterial();
        if (material.isEmpty()) material = chamber.batchFluid();
        boolean transparent = PlasticMaterial.fromMelt(material)
            .map(PlasticMaterial::isTransparent)
            .orElse(false);
        var layers = chamber.printingLayers();
        if (layers.size() > 1 || chamber.creativeOverrideLocked() && !chamber.model().textures().isEmpty()) {
            if (cached.surface == null || !cached.surface.layers().equals(layers)) {
                cached.surface = new PrintingSurface(chamber.model(), chamber.bakedModel(), layers, chamber.creativeOverrideLocked());
            }
            renderColorPrint(bufferSource, pose, front, cached.surface, cached.geometry, completed, transparent, brightness);
            return;
        }
        int baseColor = (transparent ? CLEAR_PLASTIC_PREVIEW_ALPHA : 0xFF000000)
            | DyeableMaterial.tint(PlasticMeltColor.get(material));
        if (transparent) {
            renderPrintedGeometry(
                MoldingProjectionRenderTypes.depth(bufferSource, true),
                pose,
                front,
                cached.geometry,
                0xFFFFFFFF,
                1.0F
            );
            renderPrintedGeometry(
                MoldingProjectionRenderTypes.color(bufferSource, true),
                pose,
                front,
                cached.geometry,
                baseColor,
                brightness
            );
            return;
        }
        renderPrintedGeometry(
            MoldingProjectionRenderTypes.opaque(bufferSource),
            pose,
            front,
            cached.geometry,
            baseColor,
            brightness
        );
    }

    private static void renderColorPrint(
        PlasticRenderGeometry buffers, Matrix4f pose, Direction front, PrintingSurface surface, MoldingPrintedGeometry geometry,
        int completed, boolean transparent, float brightness
    ) {
        var texture = surface.texture();
        for (var part : surface.parts(completed, geometry, texture.translucentImages())) {
            var type = transparent || part.translucent() ? ClearPlasticRenderTypes.molded(texture.id())
                : RenderTypes.entityCutoutCull(texture.id());
            var consumer = buffers.getBuffer(type);
            float[] vertices = part.vertices();
            int base = (transparent ? CLEAR_PLASTIC_PREVIEW_ALPHA : 0xFF000000) | part.tint() & 0xFFFFFF;
            for (int i = 0; i < vertices.length; i += 32) {
                double diffuse = Math.max(0, vertices[i + 3] * -0.4 + vertices[i + 4] * 0.85 + vertices[i + 5] * -0.35);
                int color = modulateColor(base, (float) ((0.45 + 0.55 * diffuse) * brightness));
                for (int j = i; j < i + 32; j += 8) {
                    var offset = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
                        front, vertices[j], vertices[j + 1], vertices[j + 2]);
                    consumer.addVertex(pose, (float) offset.x, (float) offset.y, (float) offset.z).setColor(color)
                        .setUv(vertices[j + 6], vertices[j + 7]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(0, 1, 0);
                }
            }
        }
    }

    private static void renderPrintedGeometry(
        VertexConsumer consumer,
        Matrix4f pose,
        Direction front,
        MoldingPrintedGeometry geometry,
        int baseColor,
        float brightness
    ) {
        for (MoldingPrintedGeometry.PrintedTriangle triangle : geometry.surfaceTriangles()) {
            renderPrintedTriangle(consumer, pose, front, triangle, baseColor, brightness);
        }
        for (MoldingPrintedGeometry.PrintedTriangle triangle : geometry.capTriangles()) {
            renderPrintedTriangle(consumer, pose, front, triangle, baseColor, brightness);
        }
    }

    private static void renderPrintedTriangle(
        VertexConsumer consumer,
        Matrix4f pose,
        Direction front,
        MoldingPrintedGeometry.PrintedTriangle triangle,
        int baseColor,
        float brightness
    ) {
        int color = shadePrintedColor(baseColor, triangle.normal(), brightness);
        renderTriangle(consumer, pose, front, triangle, color, false);
        if (triangle.doubleSided()) renderTriangle(consumer, pose, front, triangle, color, true);
    }

    private static void renderTriangle(
        VertexConsumer consumer,
        Matrix4f pose,
        Direction front,
        MoldingPrintedGeometry.PrintedTriangle triangle,
        int color,
        boolean reverse
    ) {
        MoldingVec3 first = reverse ? triangle.third() : triangle.first();
        MoldingVec3 second = triangle.second();
        MoldingVec3 third = reverse ? triangle.first() : triangle.third();
        addMappedVertex(consumer, pose, front, first, color);
        addMappedVertex(consumer, pose, front, second, color);
        addMappedVertex(consumer, pose, front, third, color);
        addMappedVertex(consumer, pose, front, third, color);
    }

    private static void renderExpansionGlow(VertexConsumer glow, Matrix4f pose, Direction front) {
        // 水平光幕遮住截面的尺寸差，上下渐隐的光晕让平视舱门时也能看见交界。
        for (Direction side : Direction.Plane.HORIZONTAL) {
            renderGlowBand(glow, pose, front, side, 0, 0, 0x604C0CA2);
            renderGlowBand(glow, pose, front, side, 24, 0, 0x609225EA);
            renderGlowBand(glow, pose, front, side, 18, 2, 0x009225EA);
            renderGlowBand(glow, pose, front, side, 18, -2, 0x009225EA);
        }
    }

    private static void renderGlowBand(
        VertexConsumer glow, Matrix4f pose, Direction front, Direction side, int radius, int height, int color
    ) {
        Direction along = side.getClockWise();
        for (int corner = 0; corner < 4; corner++) {
            boolean rim = corner == 0 || corner == 3;
            int distance = rim ? 16 : radius;
            int offset = corner < 2 ? -distance : distance;
            double x = 24 + side.getStepX() * distance + along.getStepX() * offset;
            double z = 24 + side.getStepZ() * distance + along.getStepZ() * offset;
            addMappedVertex(glow, pose, front, new MoldingVec3(x, (rim ? 0 : height) - 0.02, z), rim ? 0xE3E5ACFF : color);
        }
    }

    private void renderPrinter(
        PlasticMoldingChamberBlockEntity chamber,
        float partialTick,
        PoseStack poseStack,
        PlasticRenderGeometry bufferSource,
        int packedLight
    ) {
        MoldingVec3 head = printingHead(chamber, partialTick);
        MoldingVec3 movement = head.subtract(MoldingPrinterMotion.DEFAULT_POSITION);
        double moveX = movement.x();
        double moveY = movement.y();
        double moveZ = movement.z();
        double doorProgress = chamber.printingDoorProgress(partialTick);
        if (chamber.compressedPrint() && chamber.printingDoorState() == MoldingPrintingDoorState.OPEN) {
            Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
            VertexConsumer glow = MoldingProjectionRenderTypes.color(bufferSource, false);
            renderExpansionGlow(glow, poseStack.last().pose(), front);
        }
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.cutoutBlockSheet(),
            PRINTER_FRAME_MODEL, 0.0D, 0.0D, 0.0D
        );
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.cutoutBlockSheet(),
            PRINTER_Y_MODEL, 0.0D, moveY, 0.0D
        );
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.cutoutBlockSheet(),
            PRINTER_X_MODEL, moveX, moveY, 0.0D
        );
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.cutoutBlockSheet(),
            PRINTER_Z_MODEL, moveX, moveY, moveZ
        );
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.translucentBlockSheet(),
            PRINTER_GLASS_MODEL, 0.0D, 0.0D, 0.0D
        );
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.cutoutBlockSheet(),
            PRINTER_DOOR_LEFT_MODEL, doorProgress * PRINTER_DOOR_TRAVEL, 0.0D, 0.0D
        );
        renderPrinterModel(
            chamber, poseStack, bufferSource, packedLight, Sheets.cutoutBlockSheet(),
            PRINTER_DOOR_RIGHT_MODEL, -doorProgress * PRINTER_DOOR_TRAVEL, 0.0D, 0.0D
        );
        renderPrinterEye(chamber, poseStack, bufferSource, moveX, moveY, moveZ);
    }

    private static MoldingVec3 printingHead(PlasticMoldingChamberBlockEntity chamber, float partialTick) {
        Level level = chamber.getLevel();
        if (level == null) return MoldingPrinterMotion.DEFAULT_POSITION;
        return chamber.printingMotion().position(level.getGameTime() + partialTick);
    }

    private void renderPrinterModel(
        PlasticMoldingChamberBlockEntity chamber,
        PoseStack poseStack,
        PlasticRenderGeometry bufferSource,
        int packedLight,
        RenderType renderType,
        PlasticBlockModel modelLocation,
        double moveX,
        double moveY,
        double moveZ
    ) {
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        Vec3 origin = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
            front,
            PRINTER_MODEL_ORIGIN.x() + moveX,
            PRINTER_MODEL_ORIGIN.y() + moveY,
            PRINTER_MODEL_ORIGIN.z() + moveZ
        );
        BlockStateModel model = modelLocation.baked();
        poseStack.pushPose();
        poseStack.translate(origin.x, origin.y, origin.z);
        if (modelLocation == PRINTER_GLASS_MODEL) {
            renderGlass(poseStack.last(), bufferSource, model, renderType, packedLight);
        } else {
            PlasticBlockModel.render(poseStack.last(), bufferSource.getBuffer(renderType), model,
                1, 1, 1, packedLight, OverlayTexture.NO_OVERLAY);
        }
        poseStack.popPose();
    }

    private static void renderGlass(PoseStack.Pose pose, PlasticRenderGeometry geometry, BlockStateModel model,
                                    RenderType glass, int light) {
        VertexConsumer inside = geometry.getBuffer(glass, -3);
        VertexConsumer outside = geometry.getBuffer(glass);
        QuadInstance instance = new QuadInstance();
        instance.setLightCoords(light);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
        instance.setColor(-1);
        for (BakedQuad quad : PlasticBlockModel.quads(model)) {
            // 内壁朝舱中心，只在模型后方可见，必须在透明打印件写入深度前混合。
            var point = quad.position0();
            Direction normal = quad.direction();
            double plane = normal.getAxis().choose(point.x(), point.y(), point.z());
            boolean inward = (plane - 0.5) * normal.getAxisDirection().getStep() < 0;
            (inward ? inside : outside).putBakedQuad(pose, quad, instance);
        }
    }

    private void renderPrinterEye(
        PlasticMoldingChamberBlockEntity chamber,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        double moveX,
        double moveY,
        double moveZ
    ) {
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        Vec3 origin = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
            front,
            PRINTER_MODEL_ORIGIN.x() + moveX,
            PRINTER_MODEL_ORIGIN.y() + moveY,
            PRINTER_MODEL_ORIGIN.z() + moveZ
        );
        BlockStateModel model = PRINTER_Z_EYE_MODEL.baked();
        poseStack.pushPose();
        poseStack.translate(origin.x, origin.y, origin.z);
        PlasticBlockModel.render(
            poseStack.last(),
            bufferSource.getBuffer(Sheets.cutoutBlockSheet()),
            model,
            0.0F,
            0.0F,
            0.0F,
            LightCoordsUtil.pack(15, 0),
            OverlayTexture.NO_OVERLAY
        );
        poseStack.popPose();
    }

    private static void addMappedVertex(
        VertexConsumer consumer,
        Matrix4f pose,
        Direction front,
        MoldingVec3 point,
        int color
    ) {
        Vec3 offset = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
            front,
            point.x(),
            point.y(),
            point.z()
        );
        consumer.addVertex(pose, (float) offset.x, (float) offset.y, (float) offset.z).setColor(color);
    }

    private static int shadePrintedColor(int color, MoldingVec3 normal, float worldBrightness) {
        double diffuse = Math.max(
            0.0D,
            normal.x() * -0.4D + normal.y() * 0.85D + normal.z() * -0.35D
        );
        float brightness = (float) ((0.45D + 0.55D * diffuse) * worldBrightness);
        return modulateColor(color, brightness);
    }

    private static void renderMold(
        PlasticMoldingChamberBlockEntity chamber,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource
    ) {
        Level level = chamber.getLevel();
        if (level == null) return;
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        int completedLayers = Math.round(
            chamber.moldFillFraction(partialTick) * PlasticMoldingChamberBlockEntity.MOLD_FILL_LAYERS
        );
        for (BlockPos region : PlasticMoldingChamberStructure.regionPositions(chamber.getBlockPos(), front)) {
            int layer = region.getY() - chamber.getBlockPos().getY();
            if (layer >= completedLayers) continue;
            BlockPos offset = region.subtract(chamber.getBlockPos());
            poseStack.pushPose();
            poseStack.translate(offset.getX(), offset.getY(), offset.getZ());
            PlasticBlockModel.render(
                Blocks.CLAY.defaultBlockState(),
                poseStack,
                bufferSource,
                LevelRenderer.getLightCoords(level, region),
                OverlayTexture.NO_OVERLAY
            );
            poseStack.popPose();
        }
    }

    private static void renderHologramSurfaces(
        EditorSceneMesh mesh,
        PlasticMoldingChamberBlockEntity chamber,
        Direction front,
        Matrix4f pose,
        PlasticRenderGeometry bufferSource
    ) {
        Level level = chamber.getLevel();
        int skyDarken = level == null ? 0 : level.getSkyDarken();
        Map<BlockPos, Float> lightCache = level == null ? Map.of() : new HashMap<>();
        submitHologramSurfaces(mesh, chamber, front, pose, bufferSource, lightCache, skyDarken, true);
        submitHologramSurfaces(mesh, chamber, front, pose, bufferSource, lightCache, skyDarken, false);
    }

    private static void submitHologramSurfaces(
        EditorSceneMesh mesh,
        PlasticMoldingChamberBlockEntity chamber,
        Direction front,
        Matrix4f pose,
        PlasticRenderGeometry bufferSource,
        Map<BlockPos, Float> lightCache,
        int skyDarken,
        boolean depthPass
    ) {
        Level level = chamber.getLevel();
        for (EditorScenePart part : mesh.parts()) {
            boolean volume = part.phase() == EditorDrawPhase.MANUFACTURING_SURFACE;
            if (!volume && part.phase() != EditorDrawPhase.ZERO_THICKNESS_SURFACE) continue;
            boolean textured = !part.textures().isEmpty();
            if (textured && depthPass) {
                continue;
            }
            VertexConsumer consumer = textured
                ? bufferSource.getBuffer(ClearPlasticRenderTypes.molded(MoldingAtlas.get(part.textures()).id()), -1)
                : depthPass ? MoldingProjectionRenderTypes.depth(bufferSource, volume)
                    : MoldingProjectionRenderTypes.color(bufferSource, volume);
            for (EditorVertex vertex : part.geometry()) {
                Vec3 offset = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
                    front,
                    vertex.x(),
                    vertex.y() + WORLD_PROJECTION_LIFT_PIXELS,
                    vertex.z()
                );
                int color = 0xFFFFFFFF;
                if (!depthPass) {
                    BlockPos worldPos = BlockPos.containing(
                        offset.add(Vec3.atLowerCornerOf(chamber.getBlockPos()))
                    );
                    float brightness = level == null ? 1.0F : lightCache.computeIfAbsent(
                        worldPos,
                        pos -> worldBrightness(LevelRenderer.getLightCoords(level, pos), skyDarken)
                    );
                    color = hologramColor(vertex.color(), brightness);
                }
                consumer.addVertex(pose, (float) offset.x, (float) offset.y, (float) offset.z)
                    .setColor(color);
                if (textured) {
                    consumer.setUv(vertex.u(), vertex.v()).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(0, 1, 0);
                }
            }
        }
    }

    private static void renderMesh(
        EditorSceneMesh mesh,
        PlasticMoldingChamberBlockEntity chamber,
        Direction front,
        Matrix4f pose,
        MultiBufferSource bufferSource,
        boolean useWorldLight
    ) {
        Level level = chamber.getLevel();
        int skyDarken = level == null ? 0 : level.getSkyDarken();
        Map<BlockPos, Float> lightCache = useWorldLight && level != null ? new HashMap<>() : Map.of();
        VertexConsumer consumer = bufferSource.getBuffer(PlasticPreviewRenderTypes.coloredQuads());
        for (EditorScenePart part : mesh.parts()) {
            for (EditorVertex vertex : part.geometry()) {
                Vec3 offset = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
                    front,
                    vertex.x(),
                    vertex.y() + WORLD_PROJECTION_LIFT_PIXELS,
                    vertex.z()
                );
                BlockPos worldPos = BlockPos.containing(
                    offset.add(Vec3.atLowerCornerOf(chamber.getBlockPos()))
                );
                float brightness = useWorldLight && level != null ? lightCache.computeIfAbsent(
                    worldPos,
                    pos -> worldBrightness(LevelRenderer.getLightCoords(level, pos), skyDarken)
                ) : 1.0F;
                consumer.addVertex(pose, (float) offset.x, (float) offset.y, (float) offset.z)
                    .setColor(modulateColor(vertex.color(), brightness));
            }
        }
    }

    private static float worldBrightness(int packedLight, int skyDarken) {
        int skyLight = Math.max(0, LightCoordsUtil.sky(packedLight) - skyDarken);
        int light = Math.max(LightCoordsUtil.block(packedLight), skyLight);
        return 0.18F + 0.82F * light / 15.0F;
    }

    private static int hologramColor(int color, float brightness) {
        int shaded = modulateColor(color, brightness);
        int alpha = Math.round(255.0F * PROJECTION_HOLOGRAM_ALPHA);
        return alpha << 24 | shaded & 0x00FFFFFF;
    }

    private static int modulateColor(int color, float brightness) {
        int alpha = color >>> 24;
        int red = Math.clamp(Math.round(((color >> 16) & 0xFF) * brightness), 0, 255);
        int green = Math.clamp(Math.round(((color >> 8) & 0xFF) * brightness), 0, 255);
        int blue = Math.clamp(Math.round((color & 0xFF) * brightness), 0, 255);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public boolean shouldRender(PlasticMoldingChamberBlockEntity chamber, Vec3 cameraPosition) {
        int distance = this.getViewDistance();
        return this.getRenderBoundingBox(chamber).distanceToSqr(cameraPosition) < distance * distance;
    }

    @Override
    public AABB getRenderBoundingBox(PlasticMoldingChamberBlockEntity chamber) {
        Direction front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        boolean printing = chamber.printingComponentPresent();
        EditableMoldingModel model = chamber.model();
        CachedRenderBounds cached = this.boundsCache.get(chamber);
        if (cached != null && cached.front == front && cached.printing == printing && cached.model == model) {
            return cached.bounds;
        }

        BlockPos controller = chamber.getBlockPos();
        AABB bounds = PlasticMoldingChamberStructure.regionBounds(controller, front);
        if (printing) {
            double pixelsPerBlock = MoldingModelBounds.PIXELS_PER_BLOCK;
            bounds = bounds.inflate(PRINTER_DOOR_TRAVEL / pixelsPerBlock, 0, 0)
                .expandTowards(0, PRINTER_RENDER_MAX_Y / pixelsPerBlock - bounds.getYsize(), 0);
        }
        Optional<MoldingModelBounds> modelBounds = MoldingModelBounds.all(model);
        if (modelBounds.isPresent()) {
            MoldingModelBounds range = modelBounds.get();
            MoldingVec3 min = range.minimum();
            MoldingVec3 max = range.maximum();
            bounds = bounds.minmax(new AABB(
                PlasticMoldingChamberStructure.worldAlignedProjectionOffset(front, min.x(), min.y(), min.z()),
                PlasticMoldingChamberStructure.worldAlignedProjectionOffset(front, max.x(), max.y(), max.z())
            ).move(controller));
        }
        bounds = bounds.minmax(new AABB(controller)).inflate(0.5d);
        this.boundsCache.put(chamber, new CachedRenderBounds(front, printing, model, bounds));
        return bounds;
    }

    private static Vector3d worldDirectionToCamera(
        PlasticMoldingChamberBlockEntity chamber,
        Direction front
    ) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        Vec3 center = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(front, 24.0D, 24.0D, 24.0D)
            .add(Vec3.atLowerCornerOf(chamber.getBlockPos()));
        Vec3 direction = camera.subtract(center);
        return new Vector3d(direction.x, direction.y, direction.z);
    }

    private static double worldUnitsPerPixel(double distanceBlocks) {
        Minecraft minecraft = Minecraft.getInstance();
        double verticalFov = Math.toRadians(minecraft.options.fov().get());
        int framebufferHeight = Math.max(1, minecraft.getWindow().getHeight());
        return 2.0D * Math.tan(verticalFov * 0.5D) * Math.max(distanceBlocks, 0.25D) / framebufferHeight;
    }

    private record CachedProjection(long revision, EditorSceneMesh mesh) {
    }

    private record CachedRenderBounds(Direction front, boolean printing, EditableMoldingModel model, AABB bounds) {
    }

    private static final class CachedPrintedGeometry {
        private final String modelHash;
        private final MoldingPrintedGeometry geometry;
        private @Nullable PrintingSurface surface;

        private CachedPrintedGeometry(String modelHash, MoldingPrintedGeometry geometry) {
            this.modelHash = modelHash;
            this.geometry = geometry;
        }

        private static CachedPrintedGeometry empty(String modelHash) {
            return new CachedPrintedGeometry(modelHash, MoldingPrintedGeometry.empty());
        }
    }
}
