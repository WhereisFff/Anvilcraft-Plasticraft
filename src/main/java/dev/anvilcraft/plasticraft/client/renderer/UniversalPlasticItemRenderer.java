package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticCauldronState;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticGeometry;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import org.jspecify.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 在同一物品 ID 上渲染旧方块外形和动态制造外形。 */
public final class UniversalPlasticItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static UniversalPlasticItemRenderer instance;
    private final Cache<MoldedPlasticData, MoldedPlasticMeshRenderer.PreparedTankFluids> tankFluids =
        CacheBuilder.newBuilder().weakKeys().build();

    private UniversalPlasticItemRenderer(Minecraft minecraft) {
        super(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels());
    }

    public static UniversalPlasticItemRenderer getInstance() {
        if (instance == null) instance = new UniversalPlasticItemRenderer(Minecraft.getInstance());
        return instance;
    }

    @Override
    public void renderByItem(
        ItemStack stack,
        ItemDisplayContext displayContext,
        PoseStack pose,
        MultiBufferSource buffers,
        int packedLight,
        int packedOverlay
    ) {
        MoldedPlasticData data = MoldedPlasticData.get(stack).orElse(null);
        if (data == null && PlasticItemData.isAdvancementIcon(stack)) {
            data = MoldedPlasticDemoItemStacks.advancementAnvil();
        }
        var sheets = stack.get(PlasticraftDataComponents.ENTITY_STICKERS.get());
        boolean translucent = data == null ? PlasticEntityRenderHelper.isTransparent(Block.byItem(stack.getItem()).defaultBlockState())
            : PlasticMaterial.fromMelt(data.material()).map(PlasticMaterial::isTransparent).orElse(false);
        var surface = sheets == null || sheets.isEmpty() ? null
            : EntityStickerRenderer.surface(sheets, data == null ? null : MoldedPlasticGeometry.get(data), translucent);
        if (surface != null && translucent) {
            var geometry = new StickerGeometry();
            renderItem(stack, data, surface, true, new PoseStack(), geometry, packedLight, packedOverlay);
            geometry.draw(pose, buffers, displayContext == ItemDisplayContext.GUI, StickerRenderTarget.forItem(displayContext));
        } else {
            renderItem(stack, data, surface, translucent, pose, buffers, packedLight, packedOverlay);
        }
    }

    private void renderItem(ItemStack stack, @Nullable MoldedPlasticData data, EntityStickerRenderer.@Nullable Surface surface,
                            boolean translucent, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        boolean magnetized = PlasticItemData.isMagnetized(stack);
        if (data == null) {
            Block productBlock = Block.byItem(stack.getItem());
            BlockState state = productBlock.defaultBlockState().trySetValue(AbstractPlasticEntityBlock.MAGNETIZED, magnetized);
            if (state.hasProperty(DyeableMaterial.COLOR)) {
                state = state.setValue(DyeableMaterial.COLOR, PlasticMeltColor.get(stack));
            }
            if (translucent) {
                renderClearPlasticBlock(state, pose, buffers, packedLight, packedOverlay);
            } else {
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    state,
                    pose,
                    buffers,
                    packedLight,
                    packedOverlay
                );
            }
            if (surface != null) {
                surface.renderShell(pose, buffers, packedLight, packedOverlay, false);
            }
            return;
        }
        AABB bounds = MoldedTrayComponentRenderer.renderBounds(data);
        Direction outlet = MoldingProductTypes.isCauldron(data.finalType())
            ? MoldedPlasticCauldronState.get(stack).flatMap(MoldedPlasticCauldronState::outletSide).orElse(null)
            : null;
        if (outlet != null) bounds = bounds.minmax(MoldedPlasticMeshRenderer.cauldronOutletBounds(data, outlet));
        double largestSize = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
        if (!Double.isFinite(largestSize) || largestSize <= 0.0D) return;
        Vec3 center = bounds.getCenter();
        float scale = (float) (1.0D / largestSize);
        pose.pushPose();
        pose.translate(0.5D, 0.5D, 0.5D);
        pose.scale(scale, scale, scale);
        pose.translate(-center.x, -center.y, -center.z);
        if (MoldingProductTypes.isTank(data.finalType()) && !data.limitOverride() && !data.contents().isEmpty()) {
            var layers = this.tankFluids.asMap().computeIfAbsent(data,
                tank -> MoldedPlasticMeshRenderer.prepareTankFluids(tank, new Vec3(0, 1, 0)));
            MoldedPlasticMeshRenderer.renderItemTankFluids(layers, pose, buffers, packedLight, translucent);
        }
        boolean magneticChute = magnetized && MoldingProductTypes.isChute(data.finalType());
        MoldedPlasticMeshRenderer.render(
            data,
            pose,
            buffers,
            packedLight,
            0xFFFFFFFF,
            translucent,
            magnetized && !magneticChute,
            null
        );
        if (outlet != null) {
            MoldedPlasticMeshRenderer.renderCauldronOutlet(
                data,
                outlet,
                pose,
                buffers,
                packedLight,
                translucent,
                magnetized
            );
        }
        if (magneticChute) {
            ChutePortRenderer.render(data, ChutePortRenderer.itemModes(data, ChuteContents.get(stack).modes()), pose, buffers, packedLight);
        }
        MoldedTrayComponentRenderer.render(
            data,
            Minecraft.getInstance().getBlockRenderer(),
            pose,
            buffers,
            packedLight,
            packedOverlay
        );
        if (surface != null) {
            surface.renderShell(pose, buffers, packedLight, packedOverlay, false);
        }
        pose.popPose();
    }

    private static void renderClearPlasticBlock(
        BlockState state,
        PoseStack pose,
        MultiBufferSource buffers,
        int packedLight,
        int packedOverlay
    ) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = dispatcher.getBlockModel(state);
        dispatcher.getModelRenderer().renderModel(
            pose.last(),
            buffers.getBuffer(Sheets.translucentItemSheet()),
            state,
            model,
            1.0F,
            1.0F,
            1.0F,
            packedLight,
            packedOverlay
        );
    }
}
