package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;

public final class StickerItemRenderer extends BlockEntityWithoutLevelRenderer {
    static final RenderType FOIL_DEPTH = RenderType.create("sticker_item_foil_depth", DefaultVertexFormat.NEW_ENTITY,
        VertexFormat.Mode.QUADS, 1536, false, false, RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeEntityTranslucentCullShader))
            .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, true))
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setOverlayState(RenderStateShard.OVERLAY)
            .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET)
            .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
            .createCompositeState(false));
    private static StickerItemRenderer instance;

    private StickerItemRenderer(Minecraft minecraft) {
        super(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels());
    }

    public static StickerItemRenderer getInstance() {
        if (instance == null) {
            instance = new StickerItemRenderer(Minecraft.getInstance());
        }
        return instance;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        var client = Minecraft.getInstance();
        var transparent = stack.is(PlasticraftBlocks.RESIN_ANVIL.asItem());
        if (stack.getItem() instanceof ImprintedSheetItem sheet) {
            var id = AnvilcraftPlasticraft.of(sheet.wallpaper() ? "item/plastic_wallpaper_base" : "item/plastic_sticker_base");
            var model = client.getModelManager().getModel(ModelResourceLocation.standalone(id));
            for (var pass : model.getRenderPasses(stack, true)) {
                for (var type : pass.getRenderTypes(stack, true)) {
                    client.getItemRenderer().renderModelLists(pass, stack, light, overlay, pose,
                        ItemRenderer.getFoilBufferDirect(buffers, type, true, stack.hasFoil()));
                }
            }
            return;
        }
        boolean magnetic = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.DEFAULT).value() == 1
            || PlasticItemData.isMagnetized(stack);
        BlockState state = PlasticEntityRenderTransforms.canonicalize(Block.byItem(stack.getItem()).defaultBlockState())
            .setValue(AbstractPlasticEntityBlock.MAGNETIZED, magnetic);
        StickerGeometry sorted = transparent && !stack.getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of()).isEmpty()
            ? new StickerGeometry() : null;
        PoseStack local = sorted == null ? pose : new PoseStack();
        MultiBufferSource output = sorted == null ? buffers : sorted;
        RenderType type = transparent ? Sheets.translucentItemSheet() : Sheets.cutoutBlockSheet();
        var shell = ItemRenderer.getFoilBufferDirect(output, type, true, sorted == null && stack.hasFoil());
        renderResin(state, stack, local, shell, light, overlay);
        if (sorted != null && stack.hasFoil()) {
            renderResin(state, stack, local, output.getBuffer(FOIL_DEPTH), light, overlay);
            renderResin(state, stack, local, output.getBuffer(RenderType.glint()), light, overlay);
        }
        if (stack.is(PlasticraftBlocks.HARDENED_RESIN_CRATE.asItem())) {
            // 树脂箱使用方块模型，贴纸仍按成型蓝图的工作区坐标保存。
            var bounds = MoldedPlasticDemoItemStacks.resinCrate().surfaceBounds();
            local.pushPose();
            local.translate(-bounds.minX, -bounds.minY, -bounds.minZ);
            renderStickers(stack, local, output, light, overlay, false);
            local.popPose();
        } else {
            renderStickers(stack, local, output, light, overlay, transparent);
        }
        if (sorted != null) {
            sorted.draw(pose, buffers, context == ItemDisplayContext.GUI, StickerRenderTarget.forItem(context));
        }
    }

    private static void renderResin(BlockState state, ItemStack stack, PoseStack pose, VertexConsumer out, int light, int overlay) {
        var client = Minecraft.getInstance();
        var model = client.getBlockRenderer().getBlockModel(state);
        var random = RandomSource.create(42);
        for (var side : Direction.values()) {
            random.setSeed(42);
            client.getItemRenderer().renderQuadList(pose, out, model.getQuads(state, side, random, ModelData.EMPTY, null),
                stack, light, overlay);
        }
        random.setSeed(42);
        client.getItemRenderer().renderQuadList(pose, out, model.getQuads(state, null, random, ModelData.EMPTY, null),
            stack, light, overlay);
    }

    public static void renderStickers(ItemStack stack, PoseStack pose, MultiBufferSource buffers,
                                      int light, int overlay, boolean transparent) {
        EntityStickerRenderer.render(stack.getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of()),
            pose, buffers, light, overlay, transparent ? EntityStickerRenderer.Pass.GLASS_ITEM : EntityStickerRenderer.Pass.OPAQUE_HOST);
    }
}
