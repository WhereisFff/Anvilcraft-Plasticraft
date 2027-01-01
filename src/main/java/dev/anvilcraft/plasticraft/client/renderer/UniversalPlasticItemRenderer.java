package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.Interner;
import com.google.common.collect.Interners;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.client.renderer.MoldedPlasticMeshRenderer.PreparedTankFluids;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticCauldronState;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.item.ResinAnvilItem;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticGeometry;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 在同一物品 ID 上渲染旧方块外形和动态制造外形。 */
public final class UniversalPlasticItemRenderer implements SpecialModelRenderer<UniversalPlasticItemRenderer.Appearance> {
    private static final int TANK_FLUID_ORDER = -1;
    private final Map<Direction, Cache<MoldedPlasticData, PreparedTankFluids>> tankFluids = new EnumMap<>(Direction.class);
    private final Cache<MoldedPlasticData, MoldedPlasticData> components = CacheBuilder.newBuilder().weakKeys().weakValues().build();
    private final Interner<MoldedPlasticData> models = Interners.newWeakInterner();

    public enum Unbaked implements SpecialModelRenderer.Unbaked<Appearance> {
        INSTANCE;

        public static final MapCodec<Unbaked> CODEC = MapCodec.unit(INSTANCE);

        @Override
        public SpecialModelRenderer<Appearance> bake(BakingContext context) {
            return new UniversalPlasticItemRenderer();
        }

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (int corner = 0; corner < 8; corner++) {
            output.accept(new Vector3f(corner & 1, corner >> 1 & 1, corner >> 2));
        }
    }

    @Override
    public Appearance extractArgument(ItemStack stack) {
        var state = Block.byItem(stack.getItem()).defaultBlockState();
        if (state.hasProperty(DyeableMaterial.COLOR)) {
            state = state.setValue(DyeableMaterial.COLOR, PlasticMeltColor.get(stack));
        }
        boolean magnetic = PlasticItemData.isMagnetized(stack);
        if (state.hasProperty(AbstractPlasticEntityBlock.MAGNETIZED)) {
            state = state.setValue(AbstractPlasticEntityBlock.MAGNETIZED, magnetic);
        }
        var component = stack.get(PlasticraftDataComponents.MOLDED_PLASTIC.get());
        if (component == null && PlasticItemData.isAdvancementIcon(stack)) {
            component = MoldedPlasticDemoItemStacks.advancementAnvil();
        }
        var data = component == null ? null : this.components.asMap().computeIfAbsent(component, this.models::intern);
        Direction outlet = data != null && MoldingProductTypes.isCauldron(data.finalType())
            ? MoldedPlasticCauldronState.get(stack).flatMap(MoldedPlasticCauldronState::outletSide).orElse(null) : null;
        List<EntitySticker> sheets = stack.getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of());
        var modes = magnetic && data != null && MoldingProductTypes.isChute(data.finalType())
            ? ChutePortRenderer.itemModes(data, ChuteContents.get(stack).modes())
            : List.<ChuteMode>of();
        return new Appearance(state, data, outlet, stack.getItem() instanceof ResinAnvilItem, new StickerItemRenderer.Ink(sheets), modes);
    }

    /** 原版物品图集每帧比较模型标识；不可变组件可直接用引用识别外观变化。 */
    public record Appearance(BlockState state, @Nullable MoldedPlasticData data, @Nullable Direction outlet, boolean resin,
                             StickerItemRenderer.Ink ink, List<ChuteMode> modes) {
        @Override
        public boolean equals(@Nullable Object other) {
            return other instanceof Appearance that && this.state == that.state && this.data == that.data
                && this.resin == that.resin && this.outlet == that.outlet && this.ink.equals(that.ink) && this.modes.equals(that.modes);
        }

        @Override
        public int hashCode() {
            int model = 31 * System.identityHashCode(this.state) + System.identityHashCode(this.data);
            int surface = 31 * (31 * model + System.identityHashCode(this.outlet)) + this.ink.hashCode();
            return 31 * surface + this.modes.hashCode();
        }
    }

    @Override
    public void submit(@Nullable Appearance stack, PoseStack parent, SubmitNodeCollector collector,
                       int light, int overlay, boolean foil, int outlineColor) {
        if (stack == null) {
            return;
        }
        PlasticRenderGeometry geometry = new PlasticRenderGeometry();
        this.renderItem(stack, new PoseStack(), geometry, light, overlay);
        geometry.submit(parent, collector, Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState);
    }

    private void renderItem(Appearance stack, PoseStack pose, PlasticRenderGeometry buffers, int packedLight, int packedOverlay) {
        var data = stack.data;
        if (data == null) {
            this.renderItemSurface(stack, pose, buffers, packedLight, packedOverlay);
            return;
        }
        AABB bounds = bounds(stack);
        double largestSize = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
        if (!Double.isFinite(largestSize) || largestSize <= 0) {
            return;
        }
        Vec3 center = bounds.getCenter();
        float scale = (float) (1.0D / largestSize);
        pose.pushPose();
        pose.translate(0.5D, 0.5D, 0.5D);
        pose.scale(scale, scale, scale);
        pose.translate(-center.x, -center.y, -center.z);
        this.renderItemSurface(stack, pose, buffers, packedLight, packedOverlay);
        pose.popPose();
    }

    private void renderItemSurface(Appearance stack, PoseStack pose, PlasticRenderGeometry buffers, int light, int overlay) {
        this.renderBody(stack, pose, buffers, light, overlay, Direction.UP);
        var stickers = stickers(stack);
        if (stickers != null) {
            stickers.render(pose, buffers, null, light, overlay);
        }
    }

    public static EntityStickerRenderer.@Nullable Surface stickers(Appearance stack) {
        var data = stack.data;
        if (stack.ink.sheets().isEmpty()) {
            return null;
        }
        return EntityStickerRenderer.surface(stack.ink.sheets(), data == null ? null : MoldedPlasticGeometry.get(data), transparent(stack));
    }

    private static boolean transparent(Appearance stack) {
        if (stack.data == null) {
            return stack.resin || PlasticEntityRenderHelper.isTransparent(stack.state);
        }
        var material = PlasticMaterial.fromMeltOrNull(stack.data.materialView());
        return material != null && material.isTransparent();
    }

    public static AABB bounds(Appearance stack) {
        var data = stack.data;
        if (data == null) {
            return new AABB(0, 0, 0, 1, 1, 1);
        }
        AABB bounds = MoldedTrayComponentRenderer.renderBounds(data);
        Direction outlet = stack.outlet;
        if (outlet != null) {
            bounds = bounds.minmax(MoldedPlasticMeshRenderer.cauldronOutletBounds(data, outlet));
        }
        return bounds;
    }

    /** 安装物保留局部坐标，由按钮底座统一移动本体和贴纸。 */
    public void renderBody(Appearance stack, PoseStack pose, PlasticRenderGeometry buffers, int packedLight, int packedOverlay,
                              Direction fluidUp) {
        MoldedPlasticData data = stack.data;
        if (data == null) {
            BlockState state = stack.state;
            if (transparent(stack)) {
                renderClearPlasticBlock(state, pose, buffers, packedLight, packedOverlay);
            } else {
                PlasticBlockModel.render(
                    state,
                    pose,
                    buffers,
                    packedLight,
                    packedOverlay
                );
            }
            return;
        }
        Direction outlet = stack.outlet;
        boolean tank = MoldingProductTypes.isTank(data.finalType());
        if (tank && !data.limitOverride() && !data.contents().isEmpty()) {
            var cache = this.tankFluids.computeIfAbsent(fluidUp, direction -> CacheBuilder.newBuilder().weakKeys().build());
            PreparedTankFluids prepared = cache.asMap().computeIfAbsent(data, value ->
                MoldedPlasticMeshRenderer.prepareTankFluids(value, fluidUp.getUnitVec3()));
            MoldedPlasticMeshRenderer.renderItemTankFluids(
                prepared, pose, type -> buffers.getBuffer(type, TANK_FLUID_ORDER), packedLight
            );
        }
        boolean translucent = transparent(stack);
        boolean magnetized = stack.state.hasProperty(AbstractPlasticEntityBlock.MAGNETIZED)
            && stack.state.getValue(AbstractPlasticEntityBlock.MAGNETIZED);
        MoldedPlasticMeshRenderer.render(
            data,
            pose,
            buffers,
            packedLight,
            0xFFFFFFFF,
            translucent,
            magnetized && stack.modes.isEmpty(),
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
        if (!stack.modes.isEmpty()) {
            ChutePortRenderer.render(data, stack.modes, pose, buffers, packedLight);
        }
        MoldedTrayComponentRenderer.render(
            data,
            pose,
            buffers,
            packedLight,
            packedOverlay
        );
    }

    private static void renderClearPlasticBlock(
        BlockState state,
        PoseStack pose,
        MultiBufferSource buffers,
        int packedLight,
        int packedOverlay
    ) {
        BlockStateModel model = PlasticBlockModel.of(state);
        PlasticBlockModel.render(
            pose.last(),
            buffers.getBuffer(Sheets.translucentBlockItemSheet()),
            model,
            1.0F,
            1.0F,
            1.0F,
            packedLight,
            packedOverlay
        );
    }
}
