package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/** 为同时渲染的树脂物品模型添加贴纸，沿用该模型的显示变换。 */
public final class StickerItemRenderer implements SpecialModelRenderer<StickerItemRenderer.Ink> {
    private static final RenderPipeline TRANSLUCENT_SHELL = RenderPipelines.ITEM_TRANSLUCENT.toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/sticker_item_shell"))
        .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).build();
    // 磁性铁砧包含镂空的磁芯，原版固定物品缓冲区会到帧末才绘制。
    private static final BiFunction<RenderType, Identifier, RenderType> SHELL = Util.memoize((type, atlas) -> {
        var setup = RenderSetup.builder(type.hasBlending() ? TRANSLUCENT_SHELL : type.pipeline())
            .withTexture("Sampler0", atlas).useLightmap().setOutputTarget(type.outputTarget());
        if (type.hasBlending()) {
            setup.sortOnUpload();
        }
        return RenderType.create("sticker_item_shell", setup.createRenderSetup());
    });
    // 随壳面混色后再写其深度。保留透明阶段的提交次序，让前方贴纸仍能遮住闪光。
    private static final RenderPipeline FOIL_DEPTH = RenderPipelines.ITEM_TRANSLUCENT.toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/sticker_item_foil_depth"))
        .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_NONE))
        .build();
    private static final Function<Identifier, RenderType> SHELL_DEPTH = Util.memoize(atlas -> RenderType.create(
        "sticker_item_foil_depth", RenderSetup.builder(FOIL_DEPTH).withTexture("Sampler0", atlas).useLightmap()
            .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET).createRenderSetup()));
    // 独立缓冲区随贴纸排序切换材质，原版固定闪光缓冲区会延迟到所有贴纸之后才绘制。
    private static final Function<OutputTarget, RenderType> SORTED_FOIL = Util.memoize(target -> RenderType.create(
        "sticker_item_glint", RenderSetup.builder(RenderPipelines.GLINT).withTexture("Sampler0", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
            .setTextureTransform(TextureTransform.GLINT_TEXTURING).setOutputTarget(target).createRenderSetup()));
    private final List<BakedQuad> shell;

    private StickerItemRenderer(List<BakedQuad> shell) {
        this.shell = shell;
    }

    public static void registerShellPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(TRANSLUCENT_SHELL);
        event.registerPipeline(FOIL_DEPTH);
    }

    /** 图集比较物品模型时只需检查不可变贴纸列表的身份。 */
    public record Ink(List<EntitySticker> sheets, Object identity) {
        Ink(List<EntitySticker> sheets) {
            this(sheets, StickerAppearance.identity(sheets));
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return other instanceof Ink that && this.identity == that.identity;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this.identity);
        }
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (var point : CuboidItemModelWrapper.computeExtents(this.shell)) {
            output.accept(point);
        }
    }

    @Override
    public Ink extractArgument(ItemStack stack) {
        return new Ink(stack.getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of()));
    }

    @Override
    public void submit(
        @Nullable Ink ink,
        PoseStack pose,
        SubmitNodeCollector collector,
        int light,
        int overlay,
        boolean foil,
        int outlineColor
    ) {
        if (ink == null) {
            return;
        }
        PlasticRenderGeometry geometry = new PlasticRenderGeometry();
        var local = new PoseStack();
        var outlines = new PlasticRenderGeometry();
        if (!this.shell.isEmpty()) {
            var instance = new QuadInstance();
            instance.setColor(-1);
            instance.setLightCoords(light);
            instance.setOverlayCoords(overlay);
            for (var quad : this.shell) {
                var material = quad.materialInfo();
                var type = material.itemRenderType();
                geometry.getBuffer(SHELL.apply(type, material.sprite().atlasLocation())).putBakedQuad(local.last(), quad, instance);
                if (outlineColor != 0) {
                    type.outline().ifPresent(outline -> {
                        instance.setColor(outlineColor);
                        outlines.getBuffer(outline).putBakedQuad(local.last(), quad, instance);
                        instance.setColor(-1);
                    });
                }
            }
            if (foil) {
                for (var quad : this.shell) {
                    var material = quad.materialInfo();
                    if (material.itemRenderType().hasBlending()) {
                        geometry.getBuffer(SHELL_DEPTH.apply(material.sprite().atlasLocation())).putBakedQuad(local.last(), quad, instance);
                    }
                }
                for (var quad : this.shell) {
                    var target = ItemFeatureRenderer.getFoilRenderType(quad.materialInfo().itemRenderType(), true).outputTarget();
                    geometry.getBuffer(SORTED_FOIL.apply(target)).putBakedQuad(local.last(), quad, instance);
                }
            }
        }
        EntityStickerRenderer.render(ink.sheets, local, geometry, light, overlay,
            this.shell.isEmpty() ? EntityStickerRenderer.Pass.OPAQUE_HOST : EntityStickerRenderer.Pass.GLASS_ITEM);
        var camera = Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
        geometry.submit(pose, collector, camera);
        outlines.submit(pose, collector, camera);
    }

    /** 与树脂物品的普通模型使用同一基础模型。 */
    public record Unbaked(Optional<Identifier> shell) implements SpecialModelRenderer.Unbaked<Ink> {
        public static final Unbaked INSTANCE = new Unbaked(Optional.empty());
        public static final MapCodec<Unbaked> CODEC = Identifier.CODEC.optionalFieldOf("shell").xmap(Unbaked::new, Unbaked::shell);

        @Override
        public SpecialModelRenderer<Ink> bake(BakingContext context) {
            if (this.shell.isEmpty()) {
                return new StickerItemRenderer(List.of());
            }
            var baker = ((ItemModel.BakingContext) context).blockModelBaker();
            var model = baker.getModel(this.shell.orElseThrow());
            return new StickerItemRenderer(model.bakeTopGeometry(model.getTopTextureSlots(), baker, BlockModelRotation.IDENTITY).getAll());
        }

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }
    }
}
