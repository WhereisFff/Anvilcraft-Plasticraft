package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** 为同时渲染的树脂物品模型添加贴纸，沿用该模型的显示变换。 */
public final class StickerItemRenderer implements SpecialModelRenderer<StickerItemRenderer.Ink> {
    private final List<BakedQuad> shell;

    private StickerItemRenderer(List<BakedQuad> shell) {
        this.shell = shell;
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
                var type = foil ? material.itemGlintRenderType() : material.itemRenderType();
                geometry.getBuffer(type).putBakedQuad(local.last(), quad, instance);
                if (outlineColor != 0) {
                    material.itemRenderType().outline().ifPresent(outline -> {
                        instance.setColor(outlineColor);
                        outlines.getBuffer(outline).putBakedQuad(local.last(), quad, instance);
                        instance.setColor(-1);
                    });
                }
            }
        }
        EntityStickerRenderer.render(ink.sheets, local, geometry, light, overlay,
            this.shell.isEmpty() ? EntityStickerRenderer.Pass.OPAQUE_HOST : EntityStickerRenderer.Pass.GLASS_ITEM);
        var camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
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
