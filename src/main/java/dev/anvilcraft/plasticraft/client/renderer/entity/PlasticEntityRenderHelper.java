package dev.anvilcraft.plasticraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.client.renderer.ChutePortRenderer;
import dev.anvilcraft.plasticraft.client.renderer.ClearPlasticRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.EntityStickerRenderer;
import dev.anvilcraft.plasticraft.client.renderer.MoldedPlasticMeshRenderer;
import dev.anvilcraft.plasticraft.client.renderer.StickerGeometry;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.HardenedResinCrateEntity;
import dev.anvilcraft.plasticraft.entity.ResinAnvilEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.client.init.ModRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.jspecify.annotations.Nullable;

/** 实体化塑料制品共用的方块模型渲染逻辑。 */
public final class PlasticEntityRenderHelper {
    private PlasticEntityRenderHelper() {
    }

    public static void renderBlock(
        AbstractPlasticEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers,
        int packedLight
    ) {
        BlockState state = PlasticEntityRenderTransforms.canonicalize(entity.getDisplayState());
        BakedModel model = dispatcher.getBlockModel(state);
        RenderType renderType = isTransparent(state)
            ? ClearPlasticRenderTypes.block()
            : entity instanceof ResinAnvilEntity
                ? (ClearPlasticRenderTypes.isDeferredPassActive()
                    ? ClearPlasticRenderTypes.molded(TextureAtlas.LOCATION_BLOCKS) : Sheets.translucentItemSheet())
                : Sheets.cutoutBlockSheet();
        var sorted = beginStickers(entity, pose, buffers, packedLight);
        final int first = sorted != null && isTransparent(state) ? sorted.beginCube() : -1;
        VertexConsumer consumer = (sorted == null ? buffers : sorted).getBuffer(renderType);
        if (entity instanceof UniversalPlasticEntity universal) {
            consumer = TransparentPlasticFaceCullingVertexConsumer.wrapWithBlockFaceShading(universal, consumer);
        }
        int tint = entity.getDisplayTint();
        float red = (float) (tint >> 16 & 0xFF) / 255.0F;
        float green = (float) (tint >> 8 & 0xFF) / 255.0F;
        float blue = (float) (tint & 0xFF) / 255.0F;
        dispatcher.getModelRenderer().renderModel(
            blockPose(entity, pose),
            consumer,
            state,
            model,
            red,
            green,
            blue,
            packedLight,
            OverlayTexture.NO_OVERLAY
        );
        TransparentPlasticFaceCullingVertexConsumer.finish(consumer);
        finishStickers(entity, pose, buffers, packedLight, sorted);
        if (first >= 0) {
            sorted.endCube(first, pose);
        }
    }

    /** 实体、轮盘缩略图和终点预览必须从同一份同步模型数据选择外观。 */
    public static void renderModel(
        AbstractPlasticEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers,
        int packedLight
    ) {
        if (entity instanceof UniversalPlasticEntity universal
            && !(entity instanceof HardenedResinCrateEntity)
            && universal.getMoldedData().isPresent()) {
            var sorted = beginStickers(entity, pose, buffers, packedLight);
            var data = universal.getMoldedData().orElseThrow();
            final int first = sorted != null && data.contents().isEmpty() ? sorted.beginCube() : -1;
            boolean magneticChute = universal.isMagnetized() && universal.isMoldedChute();
            MoldedPlasticMeshRenderer.render(
                data,
                pose,
                sorted == null ? buffers : sorted,
                packedLight,
                0xFFFFFFFF,
                isTransparent(universal),
                universal.isMagnetized() && !magneticChute,
                universal
            );
            if (magneticChute) {
                ChutePortRenderer.render(data, universal.chute().layout().modes(), pose, sorted == null ? buffers : sorted, packedLight);
            }
            finishStickers(entity, pose, buffers, packedLight, sorted);
            if (first >= 0) {
                var shape = entity.plasticraft$getGeometry();
                if (shape.convexShapes().size() == 1 && shape.sheetFaces().isEmpty() && shape.interactionVolumes().isEmpty()) {
                    sorted.endConvex(first, pose, shape.convexShapes().getFirst());
                }
            }
            return;
        }
        renderBlock(entity, dispatcher, pose, buffers, packedLight);
    }

    private static @Nullable StickerGeometry beginStickers(AbstractPlasticEntity entity, PoseStack pose,
                                                         MultiBufferSource buffers, int light) {
        if (ClearPlasticRenderTypes.isDeferredPassActive() && buffers instanceof StickerGeometry shared) {
            return shared;
        }
        if (entity.stickers().isEmpty()
            || !(entity instanceof ResinAnvilEntity || entity instanceof UniversalPlasticEntity plastic && isTransparent(plastic))) {
            return null;
        }
        EntityStickerRenderer.render(entity.stickers(), pose, buffers, light, OverlayTexture.NO_OVERLAY,
            EntityStickerRenderer.Pass.OPAQUE_DEPTH);
        return new StickerGeometry();
    }

    private static void finishStickers(AbstractPlasticEntity entity, PoseStack pose, MultiBufferSource buffers,
                                       int light, @Nullable StickerGeometry sorted) {
        if (entity.stickers().isEmpty()) {
            return;
        }
        if (sorted == null) {
            EntityStickerRenderer.renderOpaque(entity.stickers(), entity.plasticraft$getGeometry(), pose, buffers,
                light, OverlayTexture.NO_OVERLAY);
        } else {
            EntityStickerRenderer.render(entity.stickers(), pose, sorted, light, OverlayTexture.NO_OVERLAY,
                EntityStickerRenderer.Pass.TRANSLUCENT_SHELL);
            if (sorted != buffers) {
                sorted.draw(new PoseStack(), buffers, false, StickerRenderTarget.CURRENT);
            }
        }
    }

    /** 逐帧多次问询，因此避开熔体栈复制和 Optional 链。 */
    public static boolean isTransparent(UniversalPlasticEntity entity) {
        if (isTransparent(entity.getDisplayState())) return true;
        MoldedPlasticData data = entity.getMoldedData().orElse(null);
        if (data == null) return false;
        PlasticMaterial material = PlasticMaterial.fromMeltOrNull(data.materialView());
        return material != null && material.isTransparent();
    }

    public static boolean isTransparent(BlockState state) {
        return state.is(PlasticraftBlocks.CLEAR_PLASTIC.get()) || state.is(PlasticraftBlocks.ELASTIC_PLASTIC.get());
    }

    /** 使用本体铁砧锤的蓝色半透明材质渲染方向预览。 */
    public static void renderHammerPreviewModel(
        AbstractPlasticEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers
    ) {
        renderHammerPreviewModel(entity, dispatcher, pose, buffers, true);
    }

    public static void renderHammerPreviewModel(
        AbstractPlasticEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers,
        boolean valid
    ) {
        if (entity instanceof UniversalPlasticEntity universal
            && !(entity instanceof HardenedResinCrateEntity)
            && universal.getMoldedData().isPresent()) {
            MoldedPlasticMeshRenderer.renderPreview(
                universal.getMoldedData().orElseThrow(),
                pose,
                buffers,
                valid,
                universal.isMagnetized()
            );
            return;
        }
        BlockState state = PlasticEntityRenderTransforms.canonicalize(entity.getDisplayState());
        BakedModel model = dispatcher.getBlockModel(state);
        renderHammerPreviewModel(state, model, dispatcher, blockPose(entity, pose), buffers, valid);
    }

    // 碰撞和贴纸在蓝图工作区内定位，方块模型从局部原点开始。
    private static PoseStack.Pose blockPose(AbstractPlasticEntity entity, PoseStack pose) {
        if (entity instanceof HardenedResinCrateEntity crate && crate.getMoldedData().isPresent()) {
            var bounds = crate.getMoldedData().orElseThrow().surfaceBounds();
            var local = pose.last().copy();
            local.pose().translate((float) bounds.minX, (float) bounds.minY, (float) bounds.minZ);
            return local;
        }
        return pose.last();
    }

    /** 合法姿态沿用本体淡蓝覆盖，碰撞姿态用红色顶点色将其转为淡红覆盖。 */
    public static void renderHammerPreviewModel(
        BlockState state,
        BakedModel model,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers,
        boolean valid
    ) {
        renderHammerPreviewModel(state, model, dispatcher, pose.last(), buffers, valid);
    }

    private static void renderHammerPreviewModel(BlockState state, BakedModel model, BlockRenderDispatcher dispatcher,
                                                 PoseStack.Pose pose, MultiBufferSource buffers, boolean valid) {
        int greenBlue = valid ? 255 : 26;
        VertexConsumer consumer = new PreviewColorVertexConsumer(
            buffers.getBuffer(ModRenderTypes.TRANSLUCENT_COLORED_OVERLAY),
            255,
            greenBlue,
            greenBlue
        );
        dispatcher.getModelRenderer().renderModel(
            pose,
            consumer,
            state,
            model,
            1.0F,
            1.0F,
            1.0F,
            LightTexture.FULL_BLOCK,
            OverlayTexture.NO_OVERLAY
        );
    }

    /** 使用同一蓝色半透明材质渲染普通下落方块的终点虚影。 */
    public static void renderFallingPreviewModel(
        FallingBlockEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers
    ) {
        renderFallingPreviewModel(entity, dispatcher, pose, buffers, true);
    }

    public static void renderFallingPreviewModel(
        FallingBlockEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers,
        boolean valid
    ) {
        BlockState state = entity.getBlockState();
        BakedModel model = dispatcher.getBlockModel(state);
        VertexConsumer source = buffers.getBuffer(ModRenderTypes.TRANSLUCENT_COLORED_OVERLAY);
        VertexConsumer consumer = valid ? source : new PreviewColorVertexConsumer(source, 255, 26, 26);
        dispatcher.getModelRenderer().renderModel(
            pose.last(),
            consumer,
            state,
            model,
            1.0F,
            1.0F,
            1.0F,
            LightTexture.FULL_BLOCK,
            OverlayTexture.NO_OVERLAY
        );
    }

    /** 渲染固定在世界坐标轴上的蓝色方向轴。 */
    private static final class PreviewColorVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int red;
        private final int green;
        private final int blue;

        private PreviewColorVertexConsumer(VertexConsumer delegate, int red, int green, int blue) {
            this.delegate = delegate;
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            this.delegate.setColor(this.red, this.green, this.blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            this.delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            this.delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.delegate.setNormal(x, y, z);
            return this;
        }
    }
}
